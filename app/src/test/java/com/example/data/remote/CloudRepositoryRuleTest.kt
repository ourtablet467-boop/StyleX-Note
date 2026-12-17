package com.example.data.remote

import com.example.base.FirestoreEmulatorTestBase
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class CloudRepositoryRuleTest : FirestoreEmulatorTestBase() {

    @Test
    fun syncNotebook_authenticatedOwner_succeedsAndEmits() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val repo = CloudRepository(firestore, auth)
        val nbId = "nb_${UUID.randomUUID().toString().replace("-", "").take(10)}"

        val syncResult = withTimeout(DEFAULT_TIMEOUT_MS) {
            repo.syncNotebook(
                notebookId = nbId,
                title = "Organic Chemistry",
                templateType = "GRID",
                pageCount = 2,
                contentJson = "{\"pages\":[]}",
                isShared = false
            )
        }
        assertTrue(syncResult.isSuccess)

        val emitted = withTimeout(FLOW_TIMEOUT_MS) {
            repo.observeCloudNotebooks().first { list -> list.any { it.id == nbId } }
        }
        assertEquals("Organic Chemistry", emitted.first { it.id == nbId }.title)
    }

    @Test
    fun observeCloudNotebooks_unauthenticatedUser_failsWithPermissionDenied() = runBlocking {
        auth.signOut()
        val repo = CloudRepository(firestore, auth)

        var caught: Throwable? = null
        try {
            withTimeout(FLOW_TIMEOUT_MS) {
                repo.observeCloudNotebooks().first()
            }
        } catch (e: Throwable) {
            caught = e
        }
        val isIllegalStateOrPermDenied = caught is IllegalStateException ||
            caught?.unwrapFirestoreException()?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        assertTrue("Expected auth gate or PERMISSION_DENIED, got $caught", isIllegalStateOrPermDenied)
    }

    @Test
    fun createSharedNote_crossUserPrivateRead_denied() = runBlocking {
        signInTestUser(ALICE_EMAIL)
        val aliceRepo = CloudRepository(firestore, auth)
        val shareId = "sh_${UUID.randomUUID().toString().replace("-", "").take(10)}"

        val res = withTimeout(DEFAULT_TIMEOUT_MS) {
            aliceRepo.createOrUpdateSharedNote(
                shareId = shareId,
                ownerName = "Alice",
                title = "Confidential Research",
                previewText = "Internal notes",
                accessMode = "private",
                pageCount = 1
            )
        }
        assertTrue("createOrUpdateSharedNote failed: ${res.exceptionOrNull()}", res.isSuccess)

        signInTestUser(BOB_EMAIL)
        var permDenied = false
        try {
            withTimeout(DEFAULT_TIMEOUT_MS) {
                firestore.collection("shared_notes").document(shareId).get().let { task ->
                    com.google.android.gms.tasks.Tasks.await(task)
                }
            }
        } catch (e: Exception) {
            val fsEx = e.unwrapFirestoreException()
            permDenied = fsEx?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
        }
        assertTrue("Expected PERMISSION_DENIED for cross-user private note read", permDenied)
    }

    private companion object {
        const val ALICE_EMAIL = "alice_stylex@test.com"
        const val BOB_EMAIL = "bob_stylex@test.com"
        const val DEFAULT_TIMEOUT_MS = 5000L
        const val FLOW_TIMEOUT_MS = 3500L
    }
}
