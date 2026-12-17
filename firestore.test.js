const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write user profiles, notebooks, or shared notes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("notebooks").get());
  await assertFails(unauthDb.collection("shared_notes").get());
});

test("User cannot self-upgrade planTier to premium on create or update", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date();
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      planTier: "premium",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      planTier: "free",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      planTier: "premium",
      updatedAt: new Date(),
    })
  );
});

test("Owner can CRUD notebooks and cross-user access is denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date();

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notebooks")
      .doc("nb_1")
      .set({
        userId: ALICE_UID,
        title: "Calculus Notes",
        templateType: "GRID",
        pageCount: 2,
        contentJson: "{}",
        isShared: false,
        createdAt: now,
        updatedAt: now,
      })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notebooks").get()
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("notebooks").doc("nb_1").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("notebooks").get()
  );
});

test("Shared notes enforce ownerId filter on list and accessMode privacy on get", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date();

  await assertSucceeds(
    aliceDb.collection("shared_notes").doc("share_priv").set({
      ownerId: ALICE_UID,
      ownerName: "Alice",
      title: "Private Draft",
      previewText: "Secret",
      accessMode: "private",
      pageCount: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("shared_notes").doc("share_pub").set({
      ownerId: ALICE_UID,
      ownerName: "Alice",
      title: "Study Guide",
      previewText: "Public view",
      accessMode: "view",
      pageCount: 3,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(bobDb.collection("shared_notes").doc("share_priv").get());
  await assertSucceeds(bobDb.collection("shared_notes").doc("share_pub").get());
  await assertFails(aliceDb.collection("shared_notes").get());
  await assertSucceeds(
    aliceDb.collection("shared_notes").where("ownerId", "==", ALICE_UID).get()
  );
});

test("Shadow update with ghost field fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date();
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("notebooks")
      .doc("nb_ghost")
      .set({
        userId: ALICE_UID,
        title: "Test",
        templateType: "BLANK",
        pageCount: 1,
        contentJson: "{}",
        isShared: false,
        isVerified: true,
        createdAt: now,
        updatedAt: now,
      })
  );
});
