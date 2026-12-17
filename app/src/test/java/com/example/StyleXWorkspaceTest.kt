package com.example

import android.content.Context
import android.graphics.Bitmap
import android.os.Looper
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.LocalWorkspaceRepository
import com.example.data.local.StyleXDatabase
import com.example.data.local.WorkspacePreferences
import com.example.data.local.WorkspaceSettingsState
import com.example.data.model.AudioBookmark
import com.example.data.model.AudioRecordingItem
import com.example.data.model.CanvasImageItem
import com.example.data.model.CanvasShape
import com.example.data.model.CanvasStroke
import com.example.data.model.CanvasTapeItem
import com.example.data.model.CanvasTextBox
import com.example.data.model.CuratedColourCollections
import com.example.data.model.DocumentCategory
import com.example.data.model.EraserMode
import com.example.data.model.HighlighterStraightMode
import com.example.data.model.HighlighterTip
import com.example.data.model.InputMode
import com.example.data.model.LaserMode
import com.example.data.model.LassoConfig
import com.example.data.model.LassoMode
import com.example.data.model.LineHeadType
import com.example.data.model.NotebookPage
import com.example.data.model.PaperTemplate
import com.example.data.model.PenLineType
import com.example.data.model.PenVariant
import com.example.data.model.PencilHardness
import com.example.data.model.ShapeCategory
import com.example.data.model.ShapeKind
import com.example.data.model.StrokePoint
import com.example.data.model.TapeDrawMode
import com.example.data.model.TapePattern
import com.example.data.model.ToolType
import com.example.data.remote.AiAssistantRepository
import com.example.data.remote.CloudRepository
import com.example.ui.annotation.AnnotationCanvas
import com.example.ui.annotation.AnnotationViewModel
import com.example.ui.annotation.ClipboardStorerPopover
import com.example.ui.annotation.ColorPickerTarget
import com.example.ui.annotation.EraserStudioPopover
import com.example.ui.annotation.FloatingAudioSyncDock
import com.example.ui.annotation.FloatingStudyClockPill
import com.example.ui.annotation.HighlighterStudioPopover
import com.example.ui.annotation.InkEngine
import com.example.ui.annotation.LaserPresentationStudioPopover
import com.example.ui.annotation.LassoScreenshotPreviewDialog
import com.example.ui.annotation.LassoSettingsPopover
import com.example.ui.annotation.ScreenshotCapturePayload
import com.example.ui.annotation.ShapeStudioPopover
import com.example.ui.annotation.StyleXTapeStudioPopover
import com.example.ui.annotation.WorkspacePanel
import com.example.ui.annotation.WorkspacePanelOverlay
import com.example.ui.home.HomeDrawerSection
import com.example.ui.home.HomeViewModel
import com.example.ui.home.MainDestination
import com.example.ui.home.MainHomeUiState
import com.example.ui.home.StyleXRootApp
import com.example.ui.theme.StyleXTheme
import com.example.util.AudioRecorderManager
import com.example.util.ScientificCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class StyleXWorkspaceTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Before
    fun ensureFirebaseInitialized() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(
                context,
                FirebaseOptions.Builder()
                    .setApplicationId("com.aistudio.stylexnote.kxmpzq")
                    .setProjectId("demo-no-project")
                    .setApiKey("fake-api-key")
                    .build()
            )
        }
    }

    @Test
    fun scientificCalculator_evaluatesFunctionsAndHandlesErrors() {
        val sin30 = ScientificCalculator.evaluate("sin(30)", isDegrees = true)
        assertTrue(sin30.isSuccess)
        assertEquals(0.5, sin30.getOrThrow(), 1e-6)

        val lnE = ScientificCalculator.evaluate("ln(e)", isDegrees = false)
        assertTrue(lnE.isSuccess)
        assertEquals(1.0, lnE.getOrThrow(), 1e-6)

        val precedence = ScientificCalculator.evaluate("2+3*4", isDegrees = true)
        assertTrue(precedence.isSuccess)
        assertEquals(14.0, precedence.getOrThrow(), 1e-6)

        val divByZero = ScientificCalculator.evaluate("10/0", isDegrees = true)
        assertTrue(divByZero.isFailure)
    }

    @Test
    fun mainNavigation_hasExactlyFiveDestinations_andDefaultInputModeIsFinger() {
        assertEquals(
            listOf("HOME", "BOOKSTORE", "CLASSROOM", "SHARE", "PROFILE"),
            MainDestination.entries.map { it.label }
        )
        assertEquals(InputMode.FINGER, WorkspaceSettingsState().defaultInputMode)

        composeRule.setContent {
            StyleXTheme {
                StyleXRootApp()
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("nav_tab_home").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_bookstore").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_classroom").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_share").assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_profile").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w750dp-h1000dp-port")
    fun adaptiveLayout_keepsBottomBarInPortraitTablet_andRailInLandscape() {
        // Portrait tablet size (750dp x 1000dp): must retain bottom NavigationBar
        composeRule.setContent {
            StyleXTheme {
                StyleXRootApp()
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("main_navigation_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("main_navigation_rail").assertDoesNotExist()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w960dp-h540dp-land")
    fun adaptiveLayout_switchesToNavigationRailInLandscape() {
        composeRule.setContent {
            StyleXTheme {
                StyleXRootApp()
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("main_navigation_rail").assertIsDisplayed()
        composeRule.onNodeWithTag("main_navigation_bar").assertDoesNotExist()
    }

    @Test
    fun homeDrawerAndCreatePopup_displayUpdatedOptionsWithoutDuplicates() {
        composeRule.setContent {
            StyleXTheme {
                StyleXRootApp()
            }
        }
        composeRule.waitForIdle()

        // 1. Open Hamburger Drawer and verify requested items
        composeRule.onNodeWithTag("home_hamburger_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_navigation_drawer").assertIsDisplayed()
        composeRule.onNodeWithTag("drawer_item_home").assertExists()
        composeRule.onNodeWithTag("drawer_item_notebook").assertExists()
        composeRule.onNodeWithTag("drawer_item_classroom").assertExists()
        composeRule.onNodeWithTag("drawer_item_favourites").assertExists()
        composeRule.onNodeWithTag("drawer_item_profile").assertExists()
        composeRule.onNodeWithTag("drawer_item_settings").assertExists()
        composeRule.onNodeWithTag("drawer_item_trash").assertExists()
        composeRule.onNodeWithTag("drawer_item_recent").assertExists()

        composeRule.onNodeWithTag("drawer_item_home").performClick()
        composeRule.waitForIdle()

        // 2. Tap "+ Create" card to open the cleaned Create Popup menu
        composeRule.onNodeWithTag("home_new_notebook_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_create_popup").assertIsDisplayed()
        composeRule.onNodeWithText("Create new note").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("No bound note").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Import files").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Import image").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Take photo").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Quick Note").performScrollTo().assertIsDisplayed()

        assertTrue(
            "Create New Folder should not appear in + Create popup",
            composeRule.onAllNodesWithText("Create New Folder").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Import PDF should be merged under Import files in + Create popup",
            composeRule.onAllNodesWithText("Import PDF").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun annotationWorkspace_hidesMainNav_showsToolbarAndOrderedMoreMenu() {
        composeRule.setContent {
            StyleXTheme {
                StyleXRootApp()
            }
        }
        composeRule.waitForIdle()

        // Tap "+ Create" -> "Create new note" -> "Create & Open"
        composeRule.onNodeWithTag("home_new_notebook_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("create_opt_standard").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Create & Open").performClick()
        composeRule.waitForIdle()

        // Main 5-tab navigation must be hidden inside Annotation Workspace
        composeRule.onNodeWithTag("annotation_workspace_root").assertIsDisplayed()
        composeRule.onNodeWithTag("main_navigation_bar").assertDoesNotExist()
        composeRule.onNodeWithTag("main_navigation_rail").assertDoesNotExist()

        // Toolbar tools are rendered
        composeRule.onNodeWithTag("toolbar_back_button").assertExists()
        composeRule.onNodeWithTag("toolbar_pen_button").assertExists()
        composeRule.onNodeWithTag("toolbar_color_picker_button").assertExists()
        composeRule.onNodeWithTag("toolbar_more_menu_button").assertExists()

        // Open More Menu and verify Part 7 layout rules:
        // Settings must appear ABOVE Upgrade to Premium, and NO About item exists
        composeRule.onNodeWithTag("toolbar_more_menu_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("more_menu_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("more_quick_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("more_pages").assertIsDisplayed()
        composeRule.onNodeWithTag("more_templates").assertIsDisplayed()
        composeRule.onNodeWithTag("more_import_files").assertIsDisplayed()
        composeRule.onNodeWithTag("more_page_margin").assertIsDisplayed()

        val settingsBounds = composeRule.onNodeWithTag("more_settings_button").getUnclippedBoundsInRoot()
        val premiumBounds = composeRule.onNodeWithTag("more_premium_banner").getUnclippedBoundsInRoot()
        assertTrue(
            "Settings (${settingsBounds.top}) must be positioned above Upgrade to Premium (${premiumBounds.top})",
            settingsBounds.top < premiumBounds.top
        )
        assertTrue(
            "More menu must NOT contain an About item",
            composeRule.onAllNodesWithText("About").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "More menu must NOT contain removed Import Photo item",
            composeRule.onAllNodesWithText("Import Photo").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun annotationBottomLeftHud_supportsPageJumpZoomUpTo1300LockAndFullscreenPointer() {
        composeRule.setContent {
            StyleXTheme {
                StyleXRootApp()
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("notebook_card_nb_dna_repair").fetchSemanticsNodes().isNotEmpty()
        }

        // Open seeded 4-page notebook "DNA Damage and Repair"
        composeRule.onNodeWithTag("notebook_card_nb_dna_repair").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("hud_zoom_chip").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        // Verify bottom-left HUD box is shown at bottom-left with all requested controls and NO +/- zoom buttons
        composeRule.onNodeWithTag("bottom_left_hud_box").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_page_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_zoom_chip").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_lock_toggle").assertIsDisplayed()
        composeRule.onNodeWithTag("hud_pointer_toggle").assertIsDisplayed()
        assertTrue(
            "Bottom-left HUD must not have + or - zoom buttons",
            composeRule.onAllNodesWithText("+").fetchSemanticsNodes().isEmpty()
        )

        // Type page number 3 and jump (compact capsule displays stacked "3" and "4")
        composeRule.onNodeWithTag("hud_page_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hud_page_input").performTextReplacement("3")
        composeRule.onNodeWithTag("hud_page_apply").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithContentDescription("Page 3 of 4").assertIsDisplayed()

        // Type zoom 1300% (4-digit max zoom) via keyboard field
        composeRule.onNodeWithTag("hud_zoom_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hud_zoom_input").performTextReplacement("1300")
        composeRule.onNodeWithTag("hud_zoom_apply").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1300%").assertIsDisplayed()

        // Lock viewport and collapse upper toolbar into fullscreen view mode;
        // Pointer tool in bottom-left HUD must still be accessible
        composeRule.onNodeWithTag("hud_lock_toggle").performClick()
        composeRule.onNodeWithTag("toolbar_fullscreen_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("hud_pointer_toggle").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun colorPickerAndPageMargin_openFromWorkspaceAndApply() {
        composeRule.setContent {
            StyleXTheme {
                StyleXRootApp()
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("notebook_card_nb_dna_repair").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("notebook_card_nb_dna_repair").performClick()
        composeRule.waitForIdle()

        // Open Chromatic Studio Color Picker Dialog (only Palette & Colour Sets tabs)
        composeRule.onNodeWithTag("toolbar_color_picker_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("color_picker_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("color_tab_palette").assertIsDisplayed()
        composeRule.onNodeWithTag("color_tab_sets").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("colour_sets_list").assertIsDisplayed()
        assertTrue(
            "Explore More Collections button must be removed",
            composeRule.onAllNodesWithText("Explore More Collections").fetchSemanticsNodes().isEmpty()
        )
        composeRule.onNodeWithTag("color_picker_apply_button").performClick()
        composeRule.waitForIdle()

        // Open Page Margin Adjustment from More Menu
        composeRule.onNodeWithTag("toolbar_more_menu_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_page_margin").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("page_margin_apply_page").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun homeLongPressContextMenu_noBookCoversOrTopBar_andTrashRestoreDelete_workEndToEnd() {
        composeRule.setContent {
            StyleXTheme {
                StyleXRootApp()
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("notebook_card_nb_dna_repair").fetchSemanticsNodes().isNotEmpty()
        }

        // Home must NOT have BOOK COVERS toggle or multi-select top bar button
        assertTrue(
            "BOOK COVERS toggle must be removed from Home",
            composeRule.onAllNodesWithTag("home_book_covers_toggle").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Home header must NOT have multi-select button",
            composeRule.onAllNodesWithTag("home_select_toggle").fetchSemanticsNodes().isEmpty()
        )
        assertTrue(
            "Home must NOT show top multi-select bar",
            composeRule.onAllNodesWithTag("home_multiselect_bar").fetchSemanticsNodes().isEmpty()
        )

        // Long-press on card opens in-place context menu directly on that card -> Move to Trash
        composeRule.onNodeWithTag("notebook_card_nb_dna_repair").performTouchInput {
            longClick()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("note_context_menu_dropdown").assertIsDisplayed()
        composeRule.onNodeWithText("Move to Trash").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("notebook_card_nb_dna_repair").fetchSemanticsNodes().isEmpty()
        }

        // Switch to Trash Bin via Drawer
        composeRule.onNodeWithTag("home_hamburger_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_item_trash").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(450)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("notebook_card_nb_dna_repair").fetchSemanticsNodes().isNotEmpty()
        }

        // Select all in Trash Bin and open Permanent Delete confirmation, then cancel and Restore
        composeRule.onNodeWithTag("home_select_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_multiselect_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("trash_multiselect_delete").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("confirm_delete_forever_button").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("trash_multiselect_restore").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("notebook_card_nb_dna_repair").fetchSemanticsNodes().isEmpty()
        }

        // Return to Home and verify nb_dna_repair is restored
        composeRule.onNodeWithTag("home_hamburger_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_item_home").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(450)
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("notebook_card_nb_dna_repair").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun settingsDialog_allowsSwitchingThemeModes() {
        composeRule.setContent {
            StyleXTheme {
                StyleXRootApp()
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_hamburger_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_item_settings").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(450)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("theme_option_dark").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_option_light").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("theme_option_navy_violet").performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun chromaticStudio_hasExactly18CuratedCollectionsWithFiveSwatches() {
        val collections = CuratedColourCollections.all18
        assertEquals(18, collections.size)
        assertEquals(18, collections.map { it.id }.toSet().size)
        assertTrue(collections.all { it.colors.size == 5 })
    }

    @Test
    fun penEngine_hasStrictly4Pens_perPenPersistence_andAdaptiveSmoothing() {
        assertEquals(
            listOf("FOUNTAIN", "CALLIGRAPHY", "BALLPOINT", "PENCIL"),
            PenVariant.entries.map { it.name }
        )

        val rawPoints = listOf(
            StrokePoint(0f, 0f, 0.5f, 0f, 0L),
            StrokePoint(10f, 6f, 0.55f, 0f, 16L),
            StrokePoint(20f, -4f, 0.6f, 0f, 32L),
            StrokePoint(30f, 5f, 0.55f, 0f, 48L),
            StrokePoint(40f, 0f, 0.5f, 0f, 64L)
        )
        val smoothed = InkEngine.smoothStrokeAdaptive(rawPoints, stabilization = 0.7f)
        assertEquals(rawPoints.size, smoothed.size)
        assertEquals(rawPoints.first().x, smoothed.first().x, 0.001f)
        assertEquals(rawPoints.last().x, smoothed.last().x, 0.001f)
        assertTrue(kotlin.math.abs(smoothed[2].y) < kotlin.math.abs(rawPoints[2].y))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val vm = AnnotationViewModel(
            notebookId = "nb_dna_repair",
            localRepo = repo,
            preferences = prefs,
            cloudRepo = CloudRepository(context),
            aiRepo = AiAssistantRepository(),
            audioManager = AudioRecorderManager(context)
        )
        runBlocking {
            repo.ensureSeededIfEmpty()
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
            vm.setPenVariant(PenVariant.CALLIGRAPHY)
            vm.setColor(0xFFEC4899L)
            vm.setPenVariant(PenVariant.PENCIL)
            vm.setColor(0xFF10B981L)
            var savedSettings = prefs.settingsFlow.first()
            var poll = 0
            while (
                (savedSettings.penConfigs[PenVariant.CALLIGRAPHY]?.colorArgb != 0xFFEC4899L ||
                    savedSettings.penConfigs[PenVariant.PENCIL]?.colorArgb != 0xFF10B981L) &&
                poll < 60
            ) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(50)
                savedSettings = prefs.settingsFlow.first()
                poll++
            }
            assertEquals(0xFFEC4899L, savedSettings.penConfigs[PenVariant.CALLIGRAPHY]?.colorArgb)
            assertEquals(0xFF10B981L, savedSettings.penConfigs[PenVariant.PENCIL]?.colorArgb)
        }
    }

    @Test
    fun viewFullscreenMode_blocksAnnotationsAndClampsZoom50To1300() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val vm = AnnotationViewModel(
            notebookId = "nb_dna_repair",
            localRepo = repo,
            preferences = prefs,
            cloudRepo = CloudRepository(context),
            aiRepo = AiAssistantRepository(),
            audioManager = AudioRecorderManager(context)
        )
        runBlocking {
            repo.ensureSeededIfEmpty()
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
            assertTrue("Notebook should be loaded before testing View/Fullscreen lock", vm.uiState.value.notebook != null)
            val initialStrokes = vm.uiState.value.activePage?.strokes?.size ?: 0
            val initialShapes = vm.uiState.value.activePage?.shapes?.size ?: 0
            val initialTapes = vm.uiState.value.activePage?.tapes?.size ?: 0

            // Collapse toolbar -> View/Fullscreen Mode
            if (!vm.uiState.value.isToolbarCollapsed) {
                vm.toggleToolbarCollapsed()
            }
            assertTrue(vm.uiState.value.isToolbarCollapsed)
            vm.commitStroke(
                rawPoints = listOf(StrokePoint(10f, 10f), StrokePoint(50f, 50f))
            )
            vm.commitShape(10f, 10f, 100f, 100f)
            vm.addTapeStrip(20f, 20f, 120f)
            vm.addOrUpdateTextBox(30f, 30f, "Should Not Insert")
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            assertEquals(initialStrokes, vm.uiState.value.activePage?.strokes?.size ?: 0)
            assertEquals(initialShapes, vm.uiState.value.activePage?.shapes?.size ?: 0)
            assertEquals(initialTapes, vm.uiState.value.activePage?.tapes?.size ?: 0)

            // Quick Pointer & Laser tool remain available in View/Fullscreen mode
            vm.toggleQuickPointer()
            assertTrue(vm.uiState.value.isQuickPointerActive)
            vm.selectTool(ToolType.LASER)
            assertEquals(ToolType.LASER, vm.uiState.value.activeTool)
        }

        // Also verify 50%..1300% HUD zoom bounds via UI
        composeRule.setContent {
            StyleXTheme {
                StyleXRootApp()
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("notebook_card_nb_dna_repair").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("notebook_card_nb_dna_repair").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("hud_zoom_chip").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("hud_zoom_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hud_zoom_input").performTextReplacement("10")
        composeRule.onNodeWithTag("hud_zoom_apply").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("50%").assertIsDisplayed()

        composeRule.onNodeWithTag("hud_zoom_chip").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("hud_zoom_input").performTextReplacement("2000")
        composeRule.onNodeWithTag("hud_zoom_apply").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("1300%").assertIsDisplayed()
    }

    @Test
    fun drawerNavigation_sectionsSeparation_hamburgerEverywhere_andMarketplaceHonesty() {
        assertEquals(HomeDrawerSection.HOME, MainHomeUiState().selectedDrawerSection)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val homeVm = HomeViewModel(repo, prefs, CloudRepository(context))

        runBlocking {
            repo.ensureSeededIfEmpty()
            val bookDoc = homeVm.createBookNotebookFromStore("Bookstore Atlas", PaperTemplate.DOTTED)
            assertEquals(DocumentCategory.BOOK_NOTEBOOK, bookDoc.category)

            val createdFolder = prefs.addFolder("Temp Folder")
            val noteInFolder = homeVm.createNotebook("Folder Note", PaperTemplate.BLANK, folderId = createdFolder.id)
            assertEquals(createdFolder.id, noteInFolder.folderId)

            homeVm.deleteFolderForever(createdFolder.id)
            repeat(8) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
            }
            val noteAfterDelete = repo.getNotebook(noteInFolder.id)
            assertEquals(null, noteAfterDelete?.folderId)
            repo.deleteNotebook(bookDoc.id)
            repo.deleteNotebook(noteInFolder.id)
        }

        composeRule.setContent {
            StyleXTheme {
                StyleXRootApp()
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("notebook_card_nb_dna_repair").fetchSemanticsNodes().isNotEmpty()
        }

        // Verify Hamburger button is accessible on Classroom & Bookstore tabs
        composeRule.onNodeWithTag("nav_tab_classroom").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_hamburger_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_navigation_drawer").assertIsDisplayed()

        // Navigate to Recent -> must NOT show + Create card
        composeRule.onNodeWithTag("drawer_item_recent").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(450)
        composeRule.waitForIdle()
        assertTrue(
            "Recent section must NOT show + Create card",
            composeRule.onAllNodesWithTag("home_new_notebook_button").fetchSemanticsNodes().isEmpty()
        )

        // Navigate to Favourites -> non-favourited Biology folder must NOT appear just because nb_dna_repair is favourited
        composeRule.onNodeWithTag("home_hamburger_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_item_favourites").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(450)
        composeRule.waitForIdle()
        assertTrue(
            "Non-favourited folder fld_bio must NOT appear in Favourites",
            composeRule.onAllNodesWithTag("folder_card_fld_bio").fetchSemanticsNodes().isEmpty()
        )
        composeRule.onNodeWithTag("notebook_card_nb_dna_repair").assertIsDisplayed()

        // Navigate to Folders -> click folder -> must NOT show + Create card inside open folder
        composeRule.onNodeWithTag("home_hamburger_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_item_folders").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(450)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("folder_card_fld_bio").performClick()
        composeRule.waitForIdle()
        assertTrue(
            "Open folder view must NOT show + Create card",
            composeRule.onAllNodesWithTag("home_new_notebook_button").fetchSemanticsNodes().isEmpty()
        )

        // Open Marketplace via drawer & verify honest Rewarded Ad Service Not Configured dialog
        composeRule.onNodeWithTag("home_hamburger_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("drawer_item_marketplace").performScrollTo().performClick()
        composeRule.mainClock.advanceTimeBy(450)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("marketplace_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("marketplace_cta_mp_tool_audio").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Rewarded Ad Service Not Configured").assertIsDisplayed()
    }

    @Test
    fun toolbarColorSection_activeSwatchDropdown_colourSetSync_andFavouriteToggle() {
        composeRule.setContent {
            StyleXTheme {
                StyleXRootApp()
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("notebook_card_nb_dna_repair").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("notebook_card_nb_dna_repair").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("toolbar_color_0").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        // Tap unselected toolbar swatch 2 -> switches active slot without opening palette
        composeRule.onNodeWithTag("toolbar_color_2").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("color_picker_dialog").let { nodes ->
            assertTrue("Tapping unselected swatch should select it without opening popover", nodes.fetchSemanticsNodes().isEmpty())
        }

        // Now active swatch carries the centered dropdown chevron -> tapping opens Colour Palette Popover
        composeRule.onNodeWithTag("toolbar_color_picker_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("color_picker_dialog").assertIsDisplayed()

        // Switch to Colour Sets and select "Forest Vibes"
        composeRule.onNodeWithTag("color_tab_sets").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("colour_sets_list").performScrollToNode(hasTestTag("colour_set_card_forest_vibes"))
        composeRule.onNodeWithTag("colour_set_card_forest_vibes").performClick()
        composeRule.waitForIdle()

        // Click outside on dismiss backdrop -> closes popover cleanly
        composeRule.onNodeWithTag("popover_outside_dismiss_layer").performTouchInput {
            click(Offset(4f, bottom - 4f))
        }
        composeRule.waitForIdle()
        assertTrue(
            "Colour Palette popover must dismiss on outside click",
            composeRule.onAllNodesWithTag("color_picker_dialog").fetchSemanticsNodes().isEmpty()
        )

        // Toggle active colour into ★ Favourites menu
        composeRule.onNodeWithTag("toolbar_fav_colors_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("toolbar_fav_toggle_active").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun penStudio_compactFourPens_controls_andClickOutsideDismiss() {
        composeRule.setContent {
            StyleXTheme {
                StyleXRootApp()
            }
        }
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("notebook_card_nb_dna_repair").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("notebook_card_nb_dna_repair").performClick()
        composeRule.waitUntil(timeoutMillis = 5_000) {
            composeRule.onAllNodesWithTag("toolbar_pen_button").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitForIdle()

        // Pen tool is selected by default -> 1 tap opens Pen Studio popover
        composeRule.onNodeWithTag("toolbar_pen_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pen_studio_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("pen_studio_preview_canvas").assertIsDisplayed()
        composeRule.onNodeWithTag("pen_variant_fountain").assertIsDisplayed()
        composeRule.onNodeWithTag("pen_variant_calligraphy").assertIsDisplayed()
        composeRule.onNodeWithTag("pen_variant_ballpoint").assertIsDisplayed()
        composeRule.onNodeWithTag("pen_variant_pencil").assertIsDisplayed()
        composeRule.onNodeWithTag("pen_chip_0.4").assertIsDisplayed()
        composeRule.onNodeWithTag("pen_chip_0.8").assertIsDisplayed()
        composeRule.onNodeWithTag("pen_chip_1.5").assertIsDisplayed()

        // Switch to Ballpoint and pick Dashed line type
        composeRule.onNodeWithTag("pen_variant_ballpoint").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pen_line_dashed").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Switch to Pencil and pick 4B hardness
        composeRule.onNodeWithTag("pen_variant_pencil").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pen_hardness_4b").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        // Bottom 6 swatches & rainbow wheel are present
        for (idx in 0..5) {
            composeRule.onNodeWithTag("pen_quick_color_$idx").assertIsDisplayed()
        }
        composeRule.onNodeWithTag("pen_studio_color_button").assertIsDisplayed()

        // Tapping another top toolbar icon (Highlighter) executes in 1 tap while Pen Studio is open
        composeRule.onNodeWithTag("toolbar_highlighter_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(
            "1-tap switch to Highlighter must dismiss Pen Studio",
            composeRule.onAllNodesWithTag("pen_studio_panel").fetchSemanticsNodes().isEmpty()
        )

        // Re-open Pen Studio and verify outside click on dismiss backdrop closes without ink dot
        composeRule.onNodeWithTag("toolbar_pen_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("toolbar_pen_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pen_studio_panel").assertIsDisplayed()
        composeRule.onNodeWithTag("popover_outside_dismiss_layer").performTouchInput {
            click(Offset(4f, bottom - 4f))
        }
        composeRule.waitForIdle()
        assertTrue(
            "Pen Studio must dismiss when tapping outside",
            composeRule.onAllNodesWithTag("pen_studio_panel").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun inkEngine_preservesEntryTangent_andInterpolatesCatmullRom_andUpdatesToolbarSet() {
        val raw = listOf(
            StrokePoint(0f, 0f, 0.5f, 0f, 0L),
            StrokePoint(12f, 4f, 0.55f, 0f, 12L),
            StrokePoint(28f, 14f, 0.6f, 0f, 24L),
            StrokePoint(46f, 20f, 0.6f, 0f, 36L),
            StrokePoint(64f, 12f, 0.55f, 0f, 48L)
        )
        val smoothed = InkEngine.smoothStrokeAdaptive(raw, stabilization = 0.85f)
        // First 2 points remain locked so no start-of-stroke hook occurs
        assertEquals(raw[0].x, smoothed[0].x, 0.0001f)
        assertEquals(raw[0].y, smoothed[0].y, 0.0001f)
        assertEquals(raw[1].x, smoothed[1].x, 0.0001f)
        assertEquals(raw[1].y, smoothed[1].y, 0.0001f)

        val dense = InkEngine.interpolateCatmullRom(raw, maxStepPx = 1.5f)
        assertTrue("Catmull-Rom interpolation must densely subdivide sparse input", dense.size > raw.size * 4)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val vm = AnnotationViewModel(
            notebookId = "nb_dna_repair",
            localRepo = repo,
            preferences = prefs,
            cloudRepo = CloudRepository(context),
            aiRepo = AiAssistantRepository(),
            audioManager = AudioRecorderManager(context)
        )
        runBlocking {
            repo.ensureSeededIfEmpty()
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
            val collection = CuratedColourCollections.all18.first { it.id == "forest_vibes" }
            vm.applyColourCollection(collection.id, collection.colors, collection.colors[1])
            assertEquals(collection.colors, vm.uiState.value.activeToolbarColors)
            assertEquals(1, vm.uiState.value.activeToolbarSlot)
            assertEquals(collection.colors[1], vm.uiState.value.activeColorArgb)

            val prevPanel = vm.uiState.value.activePanel
            assertEquals(WorkspacePanel.NONE, prevPanel)
            vm.setPenVariant(PenVariant.BALLPOINT)
            vm.updateActivePenConfig(
                vm.uiState.value.settings.penConfigs[PenVariant.BALLPOINT]!!.copy(lineType = PenLineType.DOTTED)
            )
            repeat(5) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
            }
            vm.setPenVariant(PenVariant.PENCIL)
            vm.updateActivePenConfig(
                vm.uiState.value.settings.penConfigs[PenVariant.PENCIL]!!.copy(pencilHardness = PencilHardness.B4)
            )
            repeat(5) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
            }
            assertEquals(PenLineType.DOTTED, vm.uiState.value.settings.penConfigs[PenVariant.BALLPOINT]?.lineType)
            assertEquals(PencilHardness.B4, vm.uiState.value.settings.penConfigs[PenVariant.PENCIL]?.pencilHardness)
        }
    }

    @Test
    fun geometricShapeRecognizer_detectsLineArrowTriangleRectangleCircleAndStar() {
        // 1. Straight Line
        val linePts = (0..20).map { i ->
            StrokePoint(100f + i * 12f, 200f + kotlin.math.sin(i.toFloat()) * 1.5f, 0.6f, tMs = i * 15L)
        }
        assertEquals(ShapeKind.LINE, InkEngine.recognizeGeometricShape(linePts)?.kind)

        // 2. Arrow (straight shaft + backward barb)
        val arrowPts = mutableListOf<StrokePoint>()
        for (i in 0..20) arrowPts.add(StrokePoint(80f + i * 12f, 200f, 0.6f, tMs = i * 15L))
        for (i in 1..6) arrowPts.add(StrokePoint(320f - i * 8f, 200f - i * 8f, 0.6f, tMs = 400L + i * 15L))
        assertEquals(ShapeKind.ARROW, InkEngine.recognizeGeometricShape(arrowPts)?.kind)

        // 3. Triangle (3 corners, closed)
        val triVertices = listOf(Offset(250f, 100f), Offset(400f, 340f), Offset(100f, 340f), Offset(250f, 100f))
        val triPts = interpolateTestPolyline(triVertices, stepsPerEdge = 12)
        assertEquals(ShapeKind.TRIANGLE, InkEngine.recognizeGeometricShape(triPts)?.kind)

        // 4. Rectangle (4 corners, wide aspect ratio)
        val rectVertices = listOf(
            Offset(100f, 120f),
            Offset(420f, 120f),
            Offset(420f, 280f),
            Offset(100f, 280f),
            Offset(100f, 120f)
        )
        val rectPts = interpolateTestPolyline(rectVertices, stepsPerEdge = 12)
        assertEquals(ShapeKind.RECTANGLE, InkEngine.recognizeGeometricShape(rectPts)?.kind)

        // 5. Circle (360-degree loop)
        val circlePts = (0..48).map { i ->
            val a = 2.0 * kotlin.math.PI * i / 48.0
            StrokePoint(
                x = 260f + (100f * kotlin.math.cos(a)).toFloat(),
                y = 260f + (100f * kotlin.math.sin(a)).toFloat(),
                pressure = 0.6f,
                tMs = i * 12L
            )
        }
        assertEquals(ShapeKind.CIRCLE, InkEngine.recognizeGeometricShape(circlePts)?.kind)

        // 6. 5-Point Star
        val starVertices = (0..10).map { i ->
            val r = if (i % 2 == 0) 130f else 54f
            val a = -kotlin.math.PI / 2 + kotlin.math.PI * i / 5.0
            Offset(280f + (r * kotlin.math.cos(a)).toFloat(), 280f + (r * kotlin.math.sin(a)).toFloat())
        }
        val starPts = interpolateTestPolyline(starVertices, stepsPerEdge = 6)
        assertEquals(ShapeKind.STAR, InkEngine.recognizeGeometricShape(starPts)?.kind)
    }

    @Test
    fun snappedShape_autoSelectsShowsFloatingBar_editsStyle_andDeselectsOnOutsideTap() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val vm = AnnotationViewModel(
            notebookId = "nb_dna_repair",
            localRepo = repo,
            preferences = prefs,
            cloudRepo = CloudRepository(context),
            aiRepo = AiAssistantRepository(),
            audioManager = AudioRecorderManager(context)
        )
        runBlocking {
            repo.ensureSeededIfEmpty()
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
            val rec = InkEngine.RecognizedShapeResult(
                kind = ShapeKind.TRIANGLE,
                left = 140f,
                top = 200f,
                right = 340f,
                bottom = 380f
            )
            vm.snapStrokeToShape(rec)
            Shadows.shadowOf(Looper.getMainLooper()).idle()

            val selectedId = vm.uiState.value.selectedShapeId
            assertTrue("Snapping stroke to shape must auto-select the created shape", selectedId != null)
            val created = vm.uiState.value.activePage?.shapes?.firstOrNull { it.id == selectedId }
            assertEquals(ShapeKind.TRIANGLE, created?.kind)
            assertEquals(false, created?.filled)

            // Toggle Fill, Stroke Thickness, Duplicate, and Deselect
            vm.toggleShapeFilled(selectedId!!)
            vm.setShapeStrokeWidth(selectedId, 14f)
            vm.updateShapeColor(selectedId, 0xFF10B981L)
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val modified = vm.uiState.value.activePage?.shapes?.firstOrNull { it.id == selectedId }
            assertEquals(true, modified?.filled)
            assertEquals(14f, modified?.strokeWidth ?: 0f, 0.01f)
            assertEquals(0xFF10B981L, modified?.colorArgb)

            vm.selectShape(null)
            assertEquals(null, vm.uiState.value.selectedShapeId)
        }
    }

    @Test
    fun canvasNavigationAndHomeGrid_twoInitialPages_appendPull_zoomLock_andAspectRatio() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)

        runBlocking {
            val created = repo.createNotebook("Two Page Note", PaperTemplate.RULED, isInfiniteCanvas = false)
            assertEquals("Standard new notebook must start with 2 pages", 2, created.pages.size)
            assertEquals(com.example.data.model.PageSizePreset.A4.aspectRatio, created.pageAspectRatio, 0.001f)

            val vm = AnnotationViewModel(
                notebookId = created.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = AudioRecorderManager(context)
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
            assertEquals(InputMode.FINGER, vm.uiState.value.inputMode)

            vm.toggleViewportLock()
            assertTrue(vm.uiState.value.isViewportLocked)
            assertEquals("Zoom locked (scrolling enabled)", vm.uiState.value.statusMessage)

            vm.appendPageFromPull()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            assertEquals(3, vm.uiState.value.notebook?.pages?.size)
            assertEquals(2, vm.uiState.value.activePageIndex)
            assertEquals(PaperTemplate.RULED, vm.uiState.value.notebook?.pages?.last()?.template)

            repo.deleteNotebook(created.id)
        }
    }

    @Test
    fun stylexTemplateStudio_homeCreateAndWorkspaceChangeTemplate_workEndToEnd() {
        assertEquals(12, PaperTemplate.studioEntries.size)
        assertEquals(4, PaperTemplate.forCategory(com.example.data.model.TemplateCategory.BASIC).size)
        assertEquals(5, PaperTemplate.forCategory(com.example.data.model.TemplateCategory.EDUCATION).size)
        assertEquals(3, PaperTemplate.forCategory(com.example.data.model.TemplateCategory.MUSIC).size)
        assertEquals(
            listOf("A3", "A4", "A5", "A6", "A7"),
            com.example.data.model.PageSizePreset.studioSizes.map { it.label }
        )

        composeRule.setContent {
            StyleXTheme {
                StyleXRootApp()
            }
        }
        composeRule.waitForIdle()

        // 1. Open StyleX Template Studio from Home (+ Create -> Create new note)
        composeRule.onNodeWithTag("home_new_notebook_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("create_opt_standard").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("stylex_template_studio_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("studio_tab_builtin").assertIsDisplayed()
        composeRule.onNodeWithTag("studio_tab_custom").assertIsDisplayed()
        composeRule.onNodeWithTag("studio_size_selector").assertIsDisplayed()

        // Verify 6 Paper Tints and Density / Line Width controls
        composeRule.onNodeWithTag("template_bg_pure_white").assertIsDisplayed()
        composeRule.onNodeWithTag("template_bg_obsidian_black").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Density: 5").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Line Width: 5").performScrollTo().assertIsDisplayed()

        // Verify all 3 collapsible categories and 12 templates
        composeRule.onNodeWithTag("template_opt_blank").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("template_opt_cornell_a").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("template_opt_cornell_b").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("template_opt_engineering_grid").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("template_opt_music_score").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("template_opt_guitar_score").performScrollTo().assertIsDisplayed()

        // Open Page Size & Orientation Popover and switch to A5 Horizontal Landscape
        composeRule.onNodeWithTag("studio_size_selector").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_size_popover").assertIsDisplayed()
        composeRule.onNodeWithTag("studio_size_a3").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("studio_size_a7").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("studio_orient_landscape").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_size_a5").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Size: A5 (2480 × 1748)").assertIsDisplayed()

        // Switch to Custom tab and verify Import PDF & Import Images
        composeRule.onNodeWithTag("studio_tab_custom").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("studio_import_custom_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("studio_custom_import_pdf").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("studio_custom_import_image").performScrollTo().assertIsDisplayed()

        // Switch back to Built-in, pick Cornell A + Obsidian Black, type title, and Create & Open
        composeRule.onNodeWithTag("studio_tab_builtin").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("template_bg_obsidian_black").performScrollTo().performClick()
        composeRule.onNodeWithTag("template_opt_cornell_a").performScrollTo().performClick()
        composeRule.onNodeWithTag("studio_notebook_title_input").performTextReplacement("Physics Studio Note")
        composeRule.onNodeWithTag("studio_create_open_button").performClick()
        composeRule.waitForIdle()

        // Inside Workspace: Open More Menu -> Change Template -> StyleX Template Studio
        composeRule.onNodeWithTag("annotation_workspace_root").assertIsDisplayed()
        composeRule.onNodeWithTag("toolbar_more_menu_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_templates").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("stylex_template_studio_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("template_bg_warm_cream").performScrollTo().performClick()
        composeRule.onNodeWithTag("template_opt_music_score").performScrollTo().performClick()
        composeRule.onNodeWithTag("template_apply_options_chevron").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("template_set_default_checkbox").performClick()
        composeRule.onNodeWithTag("template_apply_all").performClick()
        composeRule.waitForIdle()

        assertTrue(
            "Template Studio modal must dismiss after Apply to all pages",
            composeRule.onAllNodesWithTag("stylex_template_studio_dialog").fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun audioSync_recordingTagsStrokesWithTimestamps_bookmarks_andInkSyncVisuals() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)

        runBlocking {
            val doc = repo.createNotebook("Audio Sync Lecture", PaperTemplate.RULED, isInfiniteCanvas = false)
            val vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
            assertNotNull(vm.uiState.value.notebook)

            // 1. Start lecture recording -> activeRecordingSessionId set & panel closed
            vm.openPanel(WorkspacePanel.AUDIO_RECORDER)
            vm.startAudioRecording()
            assertTrue(vm.uiState.value.isRecordingAudio)
            assertEquals(WorkspacePanel.NONE, vm.uiState.value.activePanel)
            val sessionId = vm.uiState.value.activeRecordingSessionId
            assertNotNull(sessionId)

            // Wait for at least one 50ms ticker step on Robolectric MainLooper
            repeat(6) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(60))
                kotlinx.coroutines.delay(15)
            }
            assertTrue("Recording elapsed should advance on 50ms ticker", vm.uiState.value.recordingElapsedMs >= 50L)

            // 2. Commit stroke during active recording -> tagged with sessionId & audioTimestampMs
            val capturedTime = vm.uiState.value.recordingElapsedMs
            vm.commitStroke(listOf(StrokePoint(80f, 120f), StrokePoint(220f, 120f)))
            val taggedStroke = vm.uiState.value.activePage?.strokes?.lastOrNull()
            assertNotNull(taggedStroke)
            assertEquals(sessionId, taggedStroke?.recordingSessionId)
            assertTrue((taggedStroke?.audioTimestampMs ?: -1L) >= capturedTime)

            // 3. Pin bookmark & verify Pause freezes sync tagging
            vm.addRecordingBookmark("Key Formula")
            assertEquals(1, vm.uiState.value.activeRecordingBookmarks.size)
            vm.togglePauseResumeAudio()
            assertTrue(vm.uiState.value.isRecordingPaused)
            vm.commitStroke(listOf(StrokePoint(80f, 200f), StrokePoint(180f, 200f)))
            val pausedStroke = vm.uiState.value.activePage?.strokes?.lastOrNull()
            assertNull("Strokes drawn while paused must not get recordingSessionId", pausedStroke?.recordingSessionId)
            vm.togglePauseResumeAudio()
            assertFalse(vm.uiState.value.isRecordingPaused)

            // Move to page 2 and record a second synced stroke at a later timestamp
            vm.jumpToPageNumber(2)
            repeat(5) {
                Shadows.shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(60))
                kotlinx.coroutines.delay(15)
            }
            vm.commitStroke(listOf(StrokePoint(120f, 260f), StrokePoint(260f, 260f)))
            val page2Stroke = vm.uiState.value.notebook?.pages?.get(1)?.strokes?.lastOrNull()
            assertEquals(sessionId, page2Stroke?.recordingSessionId)

            // 4. Stop & Save recording -> AudioRecordingItem keeps same sessionId & bookmarks
            vm.stopAndSaveAudioRecording()
            assertFalse(vm.uiState.value.isRecordingAudio)
            val savedItem = vm.uiState.value.notebook?.audioRecordings?.firstOrNull { it.id == sessionId }
            assertNotNull(savedItem)
            assertEquals(1, savedItem?.bookmarks?.size)

            // 5. Verify InkEngine ghost opacity (20%), 180ms highlight pulse, and hitTestSyncedStroke
            val syncStroke = taggedStroke!!
            val syncTs = syncStroke.audioTimestampMs ?: 0L
            val (beforeAlpha, beforeGlow) = InkEngine.computeAudioSyncVisuals(syncStroke, sessionId, (syncTs - 50L).coerceAtLeast(-1L))
            assertEquals(0.20f, beforeAlpha, 0.001f)
            assertEquals(0f, beforeGlow, 0.001f)

            val (pulseAlpha, pulseGlow) = InkEngine.computeAudioSyncVisuals(syncStroke, sessionId, syncTs + 80L)
            assertTrue("At +80ms stroke must be animating toward 100%", pulseAlpha in 0.20f..1.0f)
            assertTrue("At +80ms 180ms highlight pulse must be active", pulseGlow > 0.2f)

            val (afterAlpha, afterGlow) = InkEngine.computeAudioSyncVisuals(syncStroke, sessionId, syncTs + 500L)
            assertEquals(1.0f, afterAlpha, 0.001f)
            assertEquals(0f, afterGlow, 0.001f)

            val page0 = vm.uiState.value.notebook!!.pages[0]
            assertEquals(syncStroke.id, InkEngine.hitTestSyncedStroke(page0, 150f, 120f, sessionId!!)?.id)
            assertNull(InkEngine.hitTestSyncedStroke(page0, 500f, 500f, sessionId))

            // 6. Verify playback transport, speed cycling, seek, tap-ink-to-seek page jump & stop
            val playbackItem = savedItem!!.copy(durationMs = 30_000L)
            vm.startAudioPlayback(playbackItem)
            assertEquals(sessionId, vm.uiState.value.activePlaybackSessionId)
            assertTrue(vm.uiState.value.isPlaybackPlaying)
            assertTrue(vm.uiState.value.tapInkToSeekEnabled)

            vm.skipAudioPlayback(10_000L)
            assertEquals(10_000L, vm.uiState.value.currentPlaybackMs)
            vm.skipAudioPlayback(-4_000L)
            assertEquals(6_000L, vm.uiState.value.currentPlaybackMs)

            assertEquals(1.0f, vm.uiState.value.playbackSpeed, 0.01f)
            vm.cyclePlaybackSpeed()
            assertEquals(1.25f, vm.uiState.value.playbackSpeed, 0.01f)
            vm.cyclePlaybackSpeed()
            assertEquals(1.5f, vm.uiState.value.playbackSpeed, 0.01f)
            vm.cyclePlaybackSpeed()
            assertEquals(2.0f, vm.uiState.value.playbackSpeed, 0.01f)
            vm.cyclePlaybackSpeed()
            assertEquals(1.0f, vm.uiState.value.playbackSpeed, 0.01f)

            // Jump to page 0 then tap-seek to stroke on page 1 -> auto switches page & seeks timestamp
            vm.jumpToPageNumber(1)
            assertEquals(0, vm.uiState.value.activePageIndex)
            vm.seekToSyncedStroke(page2Stroke!!, pageIndex = 1)
            assertEquals(1, vm.uiState.value.activePageIndex)
            val expectedSeekMs = ((page2Stroke.audioTimestampMs ?: 0L) - 350L).coerceAtLeast(0L)
            assertEquals(expectedSeekMs, vm.uiState.value.currentPlaybackMs)

            vm.toggleTapInkToSeek()
            assertFalse(vm.uiState.value.tapInkToSeekEnabled)
            vm.stopAudioPlayback()
            assertNull(vm.uiState.value.activePlaybackSessionId)

            repo.deleteNotebook(doc.id)
        }
    }

    @Test
    fun floatingAudioSyncDock_rendersRecordingAndPlaybackControlsWithoutBlockingCanvas() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel

        runBlocking {
            val doc = repo.createNotebook("Dock UI Test", PaperTemplate.BLANK)
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
        }

        composeRule.setContent {
            StyleXTheme {
                val state = vm.uiState.collectAsStateWithLifecycle().value
                FloatingAudioSyncDock(state = state, viewModel = vm)
            }
        }
        composeRule.waitForIdle()

        // Start Recording -> Recording Dock shows timer, + Bookmark, Pause, Stop
        composeRule.runOnIdle { vm.startAudioRecording() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("floating_audio_sync_dock").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_dock_timer").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_add_bookmark_button").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertEquals(1, vm.uiState.value.activeRecordingBookmarks.size)

        // Stop & Save -> Dock disappears, then start playback -> Playback Dock shows all controls
        composeRule.onNodeWithTag("audio_record_stop_button").performClick()
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("floating_audio_sync_dock").fetchSemanticsNodes().isEmpty())

        val saved = vm.uiState.value.notebook!!.audioRecordings.first().copy(durationMs = 45_000L)
        composeRule.runOnIdle {
            vm.startAudioPlayback(saved)
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("floating_audio_sync_dock").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_play_pause_button").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_skip_back_10s").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_skip_fwd_10s").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("audio_speed_toggle").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("audio_playback_seekbar").assertIsDisplayed()
        composeRule.onNodeWithTag("audio_tap_ink_seek_toggle").assertIsDisplayed().performClick()
        composeRule.waitForIdle()

        assertEquals(1.25f, vm.uiState.value.playbackSpeed, 0.01f)
        assertFalse(vm.uiState.value.tapInkToSeekEnabled)
        assertTrue(vm.uiState.value.currentPlaybackMs >= 10_000L)

        composeRule.onNodeWithTag("audio_playback_close_button").performClick()
        composeRule.waitForIdle()
        assertNull(vm.uiState.value.activePlaybackSessionId)
    }

    @Test
    fun smartLasso_filteringModesTransformGroupLockFlipZOrderOcrAndScreenshot_workEndToEnd() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)

        runBlocking {
            repo.ensureSeededIfEmpty()
            val doc = repo.createNotebook("Smart Lasso Suite", PaperTemplate.BLANK)
            val stInside = CanvasStroke(
                id = "st_in",
                points = listOf(StrokePoint(100f, 100f), StrokePoint(160f, 140f)),
                colorArgb = 0xFF8B5CF6L,
                width = 4f
            )
            val stPartial = CanvasStroke(
                id = "st_partial",
                points = listOf(StrokePoint(120f, 120f), StrokePoint(360f, 120f)),
                colorArgb = 0xFF06B6D4L,
                width = 4f
            )
            val stLocked = CanvasStroke(
                id = "st_locked",
                points = listOf(StrokePoint(110f, 170f), StrokePoint(170f, 180f)),
                colorArgb = 0xFF8B5CF6L,
                width = 4f,
                locked = true
            )
            val shape1 = CanvasShape(
                id = "sh_1",
                kind = ShapeKind.RECTANGLE,
                left = 105f,
                top = 110f,
                right = 155f,
                bottom = 160f,
                colorArgb = 0xFFEF4444L
            )
            val tb1 = CanvasTextBox(
                id = "tb_1",
                x = 110f,
                y = 120f,
                width = 120f,
                text = "Formula X"
            )
            val img1 = CanvasImageItem(
                id = "img_1",
                uriString = "/tmp/fake.png",
                x = 115f,
                y = 115f,
                width = 60f,
                height = 50f
            )
            val basePage = doc.pages.first().copy(
                strokes = listOf(stInside, stPartial, stLocked),
                shapes = listOf(shape1),
                textBoxes = listOf(tb1),
                images = listOf(img1)
            )
            repo.saveNotebook(doc.copy(pages = listOf(basePage)))
            val vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }

            // 1. Default intersect mode skips locked object; includes unlocked stroke, partial stroke, shape, text, image
            val boxPoly = listOf(
                Offset(80f, 80f),
                Offset(250f, 80f),
                Offset(250f, 220f),
                Offset(80f, 220f)
            )
            vm.selectTool(ToolType.LASSO)
            vm.selectObjectsWithLasso(0, boxPoly)
            var state = vm.uiState.value
            assertTrue("st_in" in state.lassoSelectedStrokeIds)
            assertTrue("st_partial" in state.lassoSelectedStrokeIds)
            assertFalse("st_locked must be skipped when selectLockedObjects=false", "st_locked" in state.lassoSelectedStrokeIds)
            assertTrue("sh_1" in state.lassoSelectedShapeIds)
            assertTrue("tb_1" in state.lassoSelectedTextBoxIds)
            assertTrue("img_1" in state.lassoSelectedImageIds)

            // 2. Full Selection Only skips st_partial (extends to x=360f outside x=250f)
            vm.updateLassoConfig { it.copy(fullSelectionOnly = true, selectLockedObjects = true) }
            vm.selectObjectsWithLasso(0, boxPoly)
            state = vm.uiState.value
            assertTrue("st_in" in state.lassoSelectedStrokeIds)
            assertFalse("st_partial extends outside lasso in Full Selection Only mode", "st_partial" in state.lassoSelectedStrokeIds)
            assertTrue("st_locked selected when selectLockedObjects=true", "st_locked" in state.lassoSelectedStrokeIds)

            // 3. Object Type filters (turn off Shapes & Images)
            vm.updateLassoConfig {
                LassoConfig(
                    mode = LassoMode.RECTANGLE,
                    fullSelectionOnly = false,
                    selectLockedObjects = false,
                    includeHandwriting = true,
                    includeShapes = false,
                    includeText = true,
                    includeImages = false
                )
            }
            vm.selectObjectsWithLasso(0, boxPoly)
            state = vm.uiState.value
            assertTrue(state.lassoSelectedStrokeIds.isNotEmpty())
            assertTrue(state.lassoSelectedTextBoxIds.isNotEmpty())
            assertTrue(state.lassoSelectedShapeIds.isEmpty())
            assertTrue(state.lassoSelectedImageIds.isEmpty())

            // 4. Enable all filters & test Move, Resize, Rotate, Flip, Lock, Group, Duplicate, Z-Order
            vm.updateLassoConfig { LassoConfig(mode = LassoMode.FREEHAND) }
            vm.selectObjectsWithLasso(0, boxPoly)
            val boundsBefore = vm.computeLassoSelectionDocBounds()!!
            vm.moveLassoSelection(20f, 15f, recordUndo = true)
            val boundsAfterMove = vm.computeLassoSelectionDocBounds()!!
            assertEquals(boundsBefore.left + 20f, boundsAfterMove.left, 0.5f)
            assertEquals(boundsBefore.top + 15f, boundsAfterMove.top, 0.5f)

            // Appearance update
            vm.updateSelectedLassoAppearance(colorArgb = 0xFF10B981L, opacity = 0.65f, strokeWidth = 9f)
            val styledStroke = vm.uiState.value.notebook!!.pages[0].strokes.first { it.id == "st_in" }
            assertEquals(0xFF10B981L, styledStroke.colorArgb)
            assertEquals(0.65f, styledStroke.opacity, 0.01f)
            assertEquals(9f, styledStroke.width, 0.1f)

            // Resize & Rotate
            val grownBounds = Rect(
                boundsAfterMove.left,
                boundsAfterMove.top,
                boundsAfterMove.left + boundsAfterMove.width * 1.5f,
                boundsAfterMove.top + boundsAfterMove.height * 1.5f
            )
            vm.resizeLassoSelection(boundsAfterMove, grownBounds, recordUndo = true)
            assertTrue(vm.computeLassoSelectionDocBounds()!!.width > boundsAfterMove.width)
            vm.rotateLassoSelection(90f, grownBounds.center, recordUndo = true)
            val rotatedShape = vm.uiState.value.notebook!!.pages[0].shapes.first { it.id == "sh_1" }
            assertEquals(90f, rotatedShape.rotationDeg, 1f)

            // Flip H / V on image toggles flipH/flipV
            vm.flipSelectedLassoHorizontal()
            vm.flipSelectedLassoVertical()
            val flippedImg = vm.uiState.value.notebook!!.pages[0].images.first { it.id == "img_1" }
            assertTrue(flippedImg.flipH)
            assertTrue(flippedImg.flipV)

            // Group -> clear -> single-tap one item -> whole group gets selected!
            vm.groupSelectedLasso()
            assertTrue(vm.areAnySelectedLassoItemsGrouped())
            vm.clearLassoSelection()
            assertFalse(vm.uiState.value.hasLassoSelection)
            val tapped = vm.selectSingleObjectWithLasso(0, rotatedShape.left + 5f, rotatedShape.top + 5f)
            assertTrue(tapped)
            assertTrue("Group expansion should re-select stroke along with tapped shape", vm.uiState.value.lassoSelectedStrokeIds.isNotEmpty())

            // Duplicate selects newly cloned objects
            val origIds = vm.uiState.value.lassoSelectedStrokeIds
            vm.duplicateSelectedLasso()
            assertFalse(vm.uiState.value.lassoSelectedStrokeIds == origIds)
            assertEquals(origIds.size, vm.uiState.value.lassoSelectedStrokeIds.size)

            // Lock selection prevents move until unlocked
            vm.toggleLockSelectedLasso(true)
            assertTrue(vm.areAllSelectedLassoItemsLocked())
            val lockedBounds = vm.computeLassoSelectionDocBounds()!!
            vm.moveLassoSelection(45f, 45f)
            assertEquals(lockedBounds.left, vm.computeLassoSelectionDocBounds()!!.left, 0.1f)
            vm.toggleLockSelectedLasso(false)
            assertFalse(vm.areAllSelectedLassoItemsLocked())

            // Bring to Front & Send to Back
            vm.bringSelectedLassoToFront()
            val maxZ = vm.uiState.value.notebook!!.pages[0].strokes.maxOf { it.zOrder }
            assertTrue(maxZ > 0)
            vm.sendSelectedLassoToBack()
            val minZ = vm.uiState.value.notebook!!.pages[0].strokes.minOf { it.zOrder }
            assertTrue(minZ < 0)

            // OCR Replace & Convert + Copy/Cut/Paste
            vm.copySelectedLasso()
            assertTrue(vm.uiState.value.hasCopiedCanvasSelection)
            val preConvertCount = vm.uiState.value.notebook!!.pages[0].textBoxes.size
            vm.convertSelectionToText("Converted Line")
            assertEquals(preConvertCount + 1, vm.uiState.value.notebook!!.pages[0].textBoxes.size)

            // Screenshot trigger & Include Background toggle
            vm.openScreenshotCapture(0, 40f, 40f, 220f, 220f)
            assertNotNull(vm.uiState.value.pendingScreenshotCapture)
            assertTrue(vm.uiState.value.pendingScreenshotCapture!!.includeBackground)
            vm.toggleScreenshotIncludeBackground()
            assertFalse(vm.uiState.value.pendingScreenshotCapture!!.includeBackground)
            vm.dismissScreenshotCapture()
            assertNull(vm.uiState.value.pendingScreenshotCapture)

            repo.deleteNotebook(doc.id)
        }
    }

    @Test
    fun lassoPopoverScreenshotDialogSelectionOverlayAndScrollSlider_renderAndSyncCleanly() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            repo.ensureSeededIfEmpty()
            val doc = repo.createNotebook("Lasso UI Test", PaperTemplate.BLANK)
            docId = doc.id
            val stroke = CanvasStroke(
                id = "ui_st_1",
                points = listOf(StrokePoint(80f, 180f), StrokePoint(220f, 260f)),
                colorArgb = 0xFF8B5CF6L,
                width = 6f
            )
            repo.saveNotebook(doc.copy(pages = listOf(doc.pages.first().copy(strokes = listOf(stroke)))))
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
            vm.addPage()
            vm.selectTool(ToolType.LASSO)
            vm.selectObjectsWithLasso(0, listOf(Offset(60f, 160f), Offset(260f, 160f), Offset(260f, 300f), Offset(60f, 300f)))
        }

        try {

        // 1. Verify SmartLassoSelectionOverlay + Floating Capsule Toolbar + Overflow Menu + Right-Edge Scroll Slider
        composeRule.setContent {
            StyleXTheme {
                val state = vm.uiState.collectAsStateWithLifecycle().value
                AnnotationCanvas(
                    state = state,
                    viewModel = vm,
                    onRequestTextEdit = { _, _, _ -> },
                    onSnippetCaptured = {}
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("lasso_selected_box").assertIsDisplayed()
        composeRule.onNodeWithTag("lasso_rotate_handle").assertIsDisplayed()
        listOf("tl", "t", "tr", "r", "br", "b", "bl", "l").forEach { key ->
            composeRule.onNodeWithTag("lasso_handle_$key").assertIsDisplayed()
        }
        composeRule.onNodeWithTag("floating_lasso_toolbar").assertIsDisplayed()
        composeRule.onNodeWithTag("lasso_bar_color").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lasso_style_popover").assertIsDisplayed()

        // Open Overflow More Menu & toggle Keep Aspect Ratio
        composeRule.onNodeWithTag("lasso_bar_more").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("lasso_more_menu").assertIsDisplayed()
        composeRule.onNodeWithTag("lasso_more_flip_h").assertIsDisplayed()
        composeRule.onNodeWithTag("lasso_more_flip_v").assertIsDisplayed()
        composeRule.onNodeWithTag("lasso_more_front").assertIsDisplayed()
        composeRule.onNodeWithTag("lasso_more_back").assertIsDisplayed()
        composeRule.onNodeWithTag("lasso_more_screenshot").assertIsDisplayed()

        // Multi-page document renders Right-Edge Floating Capsule Thumb + HUD synced together
        composeRule.onNodeWithTag("canvas_vertical_page_slider").assertIsDisplayed()
        composeRule.onNodeWithTag("canvas_vertical_page_slider_thumb").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom_left_hud_box").assertIsDisplayed()

        // Wait past 3.5s idle timeout -> HUD & Right-Edge Scroll Slider both auto-hide synchronously
        composeRule.mainClock.advanceTimeBy(3800L)
        composeRule.waitForIdle()
        assertTrue(composeRule.onAllNodesWithTag("bottom_left_hud_box").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithTag("canvas_vertical_page_slider_thumb").fetchSemanticsNodes().isEmpty())
        } finally {
            runBlocking { repo.deleteNotebook(docId) }
        }
    }

    @Test
    fun lassoSettingsPopoverAndScreenshotPreviewDialog_displayAllControls() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            repo.ensureSeededIfEmpty()
            val doc = repo.createNotebook("Lasso Popover Test", PaperTemplate.BLANK)
            docId = doc.id
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
        }

        try {

        val testBitmap = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
        composeRule.setContent {
            StyleXTheme {
                val state = vm.uiState.collectAsStateWithLifecycle().value
                LassoSettingsPopover(state = state, viewModel = vm)
                state.pendingScreenshotCapture?.let { cap ->
                    LassoScreenshotPreviewDialog(
                        capture = cap,
                        previewBitmap = testBitmap,
                        onToggleIncludeBackground = { vm.toggleScreenshotIncludeBackground() },
                        onDismiss = { vm.dismissScreenshotCapture() },
                        onStatusMessage = {}
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("lasso_mode_freehand").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lasso_mode_rectangle").performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("lasso_mode_screenshot").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lasso_select_locked_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lasso_take_screenshot_action").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lasso_full_selection_switch").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lasso_filter_handwriting").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lasso_filter_shapes").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lasso_filter_text").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("lasso_filter_images").performScrollTo().assertIsDisplayed()
        assertEquals(LassoMode.RECTANGLE, vm.uiState.value.lassoConfig.mode)

        // Open Screenshot Preview Dialog & verify Include Background + Copy + Share buttons
        composeRule.runOnIdle { vm.openScreenshotCapture(0, 10f, 10f, 120f, 120f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("screenshot_preview_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("screenshot_include_bg_checkbox").assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        assertFalse(vm.uiState.value.pendingScreenshotCapture!!.includeBackground)
        composeRule.onNodeWithTag("screenshot_copy_btn").assertIsDisplayed()
        composeRule.onNodeWithTag("screenshot_share_btn").assertIsDisplayed()
        } finally {
            runBlocking { repo.deleteNotebook(docId) }
        }
    }

    @Test
    fun shapeStudio_has52PlusShapesAcross8Categories_andEnhancedHoldToShapeRecognizer() {
        // 1. Verify 52+ shapes & all 8 categories
        assertEquals(8, ShapeCategory.entries.size)
        assertTrue(
            "Expected at least 52 ShapeKind entries, got ${ShapeKind.entries.size}",
            ShapeKind.entries.size >= 52
        )
        ShapeCategory.entries.filter { it != ShapeCategory.FAVORITES }.forEach { cat ->
            val count = ShapeKind.entries.count { it.category == cat }
            assertTrue("Category ${cat.name} must not be empty", count >= 5)
        }

        // 2. Diamond / Rhombus
        val diamondPts = interpolateTestPolyline(
            listOf(
                Offset(250f, 100f),
                Offset(390f, 240f),
                Offset(250f, 380f),
                Offset(110f, 240f),
                Offset(250f, 100f)
            ),
            stepsPerEdge = 12
        )
        assertEquals(ShapeKind.DIAMOND, InkEngine.recognizeGeometricShape(diamondPts)?.kind)

        // 3. Right Triangle
        val rightTriPts = interpolateTestPolyline(
            listOf(
                Offset(120f, 100f),
                Offset(120f, 340f),
                Offset(380f, 340f),
                Offset(120f, 100f)
            ),
            stepsPerEdge = 12
        )
        assertEquals(ShapeKind.RIGHT_TRIANGLE, InkEngine.recognizeGeometricShape(rightTriPts)?.kind)

        // 4. Trapezoid
        val trapPts = interpolateTestPolyline(
            listOf(
                Offset(170f, 120f),
                Offset(330f, 120f),
                Offset(420f, 300f),
                Offset(80f, 300f),
                Offset(170f, 120f)
            ),
            stepsPerEdge = 12
        )
        assertEquals(ShapeKind.TRAPEZOID, InkEngine.recognizeGeometricShape(trapPts)?.kind)

        // 5. Parallelogram
        val paraPts = interpolateTestPolyline(
            listOf(
                Offset(170f, 140f),
                Offset(410f, 140f),
                Offset(330f, 300f),
                Offset(90f, 300f),
                Offset(170f, 140f)
            ),
            stepsPerEdge = 12
        )
        assertEquals(ShapeKind.PARALLELOGRAM, InkEngine.recognizeGeometricShape(paraPts)?.kind)

        // 6. Pentagon (5 corners)
        val pentVerts = (0..5).map { i ->
            val a = -kotlin.math.PI / 2 + 2 * kotlin.math.PI * i / 5.0
            Offset(250f + (130f * kotlin.math.cos(a)).toFloat(), 250f + (130f * kotlin.math.sin(a)).toFloat())
        }
        assertEquals(ShapeKind.PENTAGON, InkEngine.recognizeGeometricShape(interpolateTestPolyline(pentVerts, 10))?.kind)

        // 7. Hexagon (6 corners)
        val hexVerts = (0..6).map { i ->
            val a = -kotlin.math.PI / 2 + 2 * kotlin.math.PI * i / 6.0
            Offset(250f + (140f * kotlin.math.cos(a)).toFloat(), 250f + (140f * kotlin.math.sin(a)).toFloat())
        }
        assertEquals(ShapeKind.HEXAGON, InkEngine.recognizeGeometricShape(interpolateTestPolyline(hexVerts, 10))?.kind)
    }

    @Test
    fun shapeStudioPopover_unifiedSideBySidePagerColorReturnAndSavedPresets() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            repo.ensureSeededIfEmpty()
            val doc = repo.createNotebook("Shape Studio Popover Test", PaperTemplate.BLANK)
            docId = doc.id
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
            vm.openPanel(WorkspacePanel.SHAPES_PICKER)
        }

        try {
            composeRule.setContent {
                StyleXTheme {
                    val state = vm.uiState.collectAsStateWithLifecycle().value
                    WorkspacePanelOverlay(
                        state = state,
                        viewModel = vm,
                        onImportFiles = {}
                    )
                }
            }
            composeRule.waitForIdle()

            // Unified side-by-side Shape Studio elements present; old tabs/category chips removed
            composeRule.onNodeWithTag("shape_studio_popover").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_studio_pager").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_studio_pager_dots").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_studio_thickness_slider").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_studio_color_button").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_fill_toggle").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_line_type_solid").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_line_type_dashed").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_line_type_dotted").assertIsDisplayed()

            assertTrue(composeRule.onAllNodesWithTag("shape_mode_basic").fetchSemanticsNodes().isEmpty())
            assertTrue(composeRule.onAllNodesWithTag("shape_mode_advanced").fetchSemanticsNodes().isEmpty())
            assertTrue(composeRule.onAllNodesWithTag("shape_cat_favorites").fetchSemanticsNodes().isEmpty())
            assertTrue(composeRule.onAllNodesWithTag("shape_cat_solids_3d").fetchSemanticsNodes().isEmpty())

            // Color button opens StyleX Color Picker with returnToPanel = SHAPES_PICKER, and closing returns
            composeRule.onNodeWithTag("shape_studio_color_button").performClick()
            composeRule.waitForIdle()
            assertEquals(WorkspacePanel.COLOR_PICKER, vm.uiState.value.activePanel)
            assertEquals(WorkspacePanel.SHAPES_PICKER, vm.uiState.value.colorPickerReturnPanel)
            composeRule.onNodeWithTag("color_picker_dialog").assertIsDisplayed()
            composeRule.onNodeWithTag("color_picker_close_button").performClick()
            composeRule.waitForIdle()
            assertEquals(WorkspacePanel.SHAPES_PICKER, vm.uiState.value.activePanel)
            composeRule.onNodeWithTag("shape_studio_popover").assertIsDisplayed()

            // Save a custom polygon preset and confirm it appears at the front (page 0) of the unified pager
            composeRule.runOnIdle {
                vm.setShapeKind(ShapeKind.CUSTOM_POLYGON)
                vm.setShapePointCount(9)
                vm.applyThicknessToSelectionOrTool(11f)
                vm.saveCurrentShapeAsPreset()
            }
            composeRule.waitForIdle()
            repeat(6) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(40)
            }
            composeRule.waitForIdle()

            assertEquals(11f, vm.uiState.value.activeThickness, 0.01f)
            val preset = vm.uiState.value.settings.savedShapePresets.firstOrNull {
                it.kind == ShapeKind.CUSTOM_POLYGON && it.pointCount == 9
            }
            assertNotNull("Expected 9-sided custom polygon preset to be saved", preset)
            composeRule.onNodeWithTag("saved_shape_preset_${preset!!.id}").assertIsDisplayed()
        } finally {
            runBlocking { repo.deleteNotebook(docId) }
        }
    }

    @Test
    fun selectedShapeOverlay_geometryPopoverLiveEditsExistingShape() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            repo.ensureSeededIfEmpty()
            val doc = repo.createNotebook("Shape Overlay Geometry Test", PaperTemplate.BLANK)
            docId = doc.id
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
            vm.setShapeKind(ShapeKind.CUSTOM_POLYGON)
            vm.setShapePointCount(7)
            vm.commitShape(120f, 220f, 340f, 440f)
        }

        try {
            composeRule.setContent {
                StyleXTheme {
                    val state = vm.uiState.collectAsStateWithLifecycle().value
                    AnnotationCanvas(
                        state = state,
                        viewModel = vm,
                        onRequestTextEdit = { _, _, _ -> },
                        onSnippetCaptured = {}
                    )
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("floating_shape_toolbar").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_bar_geometry_toggle").performScrollTo().assertIsDisplayed().performClick()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("shape_geometry_popover").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_bar_geom_line_dashed").performClick()
            composeRule.waitForIdle()

            val updatedShape = vm.uiState.value.activePage?.shapes?.firstOrNull()
            assertNotNull(updatedShape)
            assertEquals(PenLineType.DASHED, updatedShape?.lineType)
            assertEquals(7, updatedShape?.pointCount)

            composeRule.onNodeWithTag("shape_bar_save_preset").performClick()
            composeRule.waitForIdle()
            repeat(5) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(40)
            }
            assertTrue(
                "Saving preset from Geometry popover must add a saved preset",
                vm.uiState.value.settings.savedShapePresets.any { it.kind == ShapeKind.CUSTOM_POLYGON && it.lineType == PenLineType.DASHED }
            )
        } finally {
            runBlocking { repo.deleteNotebook(docId) }
        }
    }

    @Test
    fun step2ShapeStudio_notewiseHandles3dAxesHeadsAndMoreMenu() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            repo.ensureSeededIfEmpty()
            val doc = repo.createNotebook("Notewise Shape Handles Test", PaperTemplate.BLANK)
            docId = doc.id
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
            // 1. Verify 3D Coordinate Axis default origin (0.333, 0.667) & auto-select
            vm.setShapeKind(ShapeKind.COORDINATE_AXIS_3D)
            vm.commitShape(60f, 100f, 250f, 280f)
        }

        try {
            val axis3d = vm.uiState.value.activePage?.shapes?.firstOrNull()
            assertNotNull(axis3d)
            assertEquals(axis3d!!.id, vm.uiState.value.selectedShapeId)
            assertEquals(0.333f, axis3d.originXRatio, 0.005f)
            assertEquals(0.667f, axis3d.originYRatio, 0.005f)

            // 2. Verify Curvy Arrow handles + Bezier midpoint math
            composeRule.runOnIdle {
                vm.setShapeKind(ShapeKind.CURVY_ARROW)
                vm.commitShape(60f, 140f, 250f, 260f)
            }
            composeRule.setContent {
                StyleXTheme {
                    val state = vm.uiState.collectAsStateWithLifecycle().value
                    AnnotationCanvas(
                        state = state,
                        viewModel = vm,
                        onRequestTextEdit = { _, _, _ -> },
                        onSnippetCaptured = {}
                    )
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("shape_handle_start").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_handle_end").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_handle_curve").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_handle_center").assertIsDisplayed()
            assertTrue(composeRule.onAllNodesWithTag("shape_selected_box").fetchSemanticsNodes().isEmpty())

            val curvy = vm.uiState.value.activePage?.shapes?.lastOrNull()!!
            val desiredMid = Offset(170f, 120f)
            val ctrl = InkEngine.controlFromMidpointOnCurve(
                pStart = Offset(curvy.startX ?: curvy.left, curvy.startY ?: curvy.bottom),
                pEnd = Offset(curvy.endX ?: curvy.right, curvy.endY ?: curvy.top),
                midOnCurve = desiredMid
            )
            composeRule.runOnIdle { vm.updateShapeCurveControl(curvy.id, ctrl.x, ctrl.y) }
            composeRule.waitForIdle()
            val updatedCurvy = vm.uiState.value.activePage?.shapes?.first { it.id == curvy.id }!!
            val computedMid = InkEngine.resolveCurvyMidpointOnCurve(updatedCurvy)
            assertEquals(desiredMid.x, computedMid.x, 1.5f)
            assertEquals(desiredMid.y, computedMid.y, 1.5f)

            // Heads + Swap Heads + Flip + Lock + More Menu Add to Library
            composeRule.runOnIdle {
                vm.setShapeHeads(curvy.id, LineHeadType.DOT, LineHeadType.DOUBLE_ARROW)
            }
            composeRule.waitForIdle()
            var headed = vm.uiState.value.activePage?.shapes?.first { it.id == curvy.id }!!
            assertEquals(LineHeadType.DOT, headed.startHeadType)
            assertEquals(LineHeadType.DOUBLE_ARROW, headed.endHeadType)

            composeRule.runOnIdle { vm.swapShapeHeads(curvy.id) }
            composeRule.waitForIdle()
            headed = vm.uiState.value.activePage?.shapes?.first { it.id == curvy.id }!!
            assertEquals(LineHeadType.DOUBLE_ARROW, headed.startHeadType)
            assertEquals(LineHeadType.DOT, headed.endHeadType)

            // 3. Triangle per-vertex handles + Add/Remove Vertex
            composeRule.runOnIdle {
                vm.setShapeKind(ShapeKind.TRIANGLE)
                vm.commitShape(70f, 120f, 240f, 280f)
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("shape_handle_vertex_0").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_handle_vertex_1").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_handle_vertex_2").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_handle_rotate").assertIsDisplayed()

            val triId = vm.uiState.value.selectedShapeId!!
            composeRule.runOnIdle { vm.addShapePolygonVertex(triId) }
            composeRule.waitForIdle()
            assertEquals(4, vm.uiState.value.activePage?.shapes?.first { it.id == triId }?.customVertices?.size)
            composeRule.onNodeWithTag("shape_handle_vertex_3").assertIsDisplayed()

            // 4. Star depth handle + Star ratio update
            composeRule.runOnIdle {
                vm.setShapeKind(ShapeKind.STAR)
                vm.commitShape(70f, 120f, 250f, 300f)
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("shape_handle_star_depth").assertIsDisplayed()
            val starId = vm.uiState.value.selectedShapeId!!
            composeRule.runOnIdle { vm.updateShapeStarInnerRatio(starId, 0.28f) }
            composeRule.waitForIdle()
            assertEquals(0.28f, vm.uiState.value.activePage?.shapes?.first { it.id == starId }?.starInnerRadiusRatio ?: 0f, 0.01f)

            // 5. Overflow menu -> Add to Library + Layering + Flip + Lock + Copy/Screenshot
            composeRule.onNodeWithTag("shape_bar_more_menu").assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("shape_more_dropdown").assertIsDisplayed()
            composeRule.onNodeWithTag("shape_menu_add_to_library").performClick()
            composeRule.waitForIdle()
            repeat(5) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                Thread.sleep(40)
            }
            assertTrue(
                "Add to Library menu item must save the selected star shape preset",
                vm.uiState.value.settings.savedShapePresets.any { it.kind == ShapeKind.STAR }
            )

            composeRule.runOnIdle {
                vm.flipShapeHorizontal(starId)
                vm.flipShapeVertical(starId)
                vm.sendShapeToBack(starId)
            }
            composeRule.waitForIdle()
            assertEquals(starId, vm.uiState.value.activePage?.shapes?.firstOrNull()?.id)
            assertTrue(vm.uiState.value.activePage?.shapes?.first { it.id == starId }?.flipH == true)

            composeRule.runOnIdle {
                vm.bringShapeToFront(starId)
                vm.toggleLockShape(starId)
                vm.takeShapeScreenshot(starId)
            }
            composeRule.waitForIdle()
            assertEquals(starId, vm.uiState.value.activePage?.shapes?.lastOrNull()?.id)
            assertTrue(vm.uiState.value.activePage?.shapes?.first { it.id == starId }?.locked == true)
            assertNotNull(vm.uiState.value.pendingScreenshotCapture)
            composeRule.runOnIdle {
                vm.dismissScreenshotCapture()
                vm.toggleLockShape(starId)
                vm.cutShape(starId)
            }
            composeRule.waitForIdle()
            assertFalse(vm.uiState.value.activePage?.shapes?.any { it.id == starId } == true)
        } finally {
            runBlocking { repo.deleteNotebook(docId) }
        }
    }

    private class FakeAudioRecorderManager(context: Context) : AudioRecorderManager(context) {
        private var playing = false
        private var positionMs = 0L
        private var durationMs = 30_000L

        override fun startRecording(): Result<String> {
            isRecording = true
            isPaused = false
            return Result.success("/tmp/fake_lecture.m4a")
        }

        override fun pauseRecording(): Boolean {
            if (!isRecording || isPaused) return false
            isPaused = true
            return true
        }

        override fun resumeRecording(): Boolean {
            if (!isRecording || !isPaused) return false
            isPaused = false
            return true
        }

        override fun stopRecording(): String? {
            isRecording = false
            isPaused = false
            return "/tmp/fake_lecture.m4a"
        }

        override fun sampleNormalizedAmplitude(): Float = 0.6f

        override fun playFile(
            filePath: String,
            startPositionMs: Long,
            speed: Float,
            onCompleted: () -> Unit
        ): Result<Unit> {
            playing = true
            positionMs = startPositionMs
            return Result.success(Unit)
        }

        override fun pausePlayback(): Boolean {
            playing = false
            return true
        }

        override fun resumePlayback(): Boolean {
            playing = true
            return true
        }

        override fun seekTo(positionMs: Long): Boolean {
            this.positionMs = positionMs.coerceIn(0L, durationMs)
            return true
        }

        override fun setPlaybackSpeed(speed: Float): Boolean = true
        override fun getCurrentPositionMs(): Long = positionMs
        override fun getDurationMs(): Long = durationMs
        override fun isPlaying(): Boolean = playing
        override fun stopPlayback() {
            playing = false
            positionMs = 0L
        }
    }

    private fun interpolateTestPolyline(vertices: List<Offset>, stepsPerEdge: Int): List<StrokePoint> {
        val out = mutableListOf<StrokePoint>()
        var t = 0L
        for (i in 0 until vertices.lastIndex) {
            val a = vertices[i]
            val b = vertices[i + 1]
            for (s in 0 until stepsPerEdge) {
                val frac = s / stepsPerEdge.toFloat()
                out.add(
                    StrokePoint(
                        x = a.x + (b.x - a.x) * frac,
                        y = a.y + (b.y - a.y) * frac,
                        pressure = 0.6f,
                        tMs = t
                    )
                )
                t += 12L
            }
        }
        out.add(StrokePoint(vertices.last().x, vertices.last().y, 0.6f, tMs = t))
        return out
    }

    @Test
    fun eraserStudio_pixelSplitSweptSplitAreaLassoAndAutoReturn_workCleanly() {
        // 1. InkEngine.splitStrokeByEraser splits stroke cleanly into two segments with interpolated endpoints
        val horizontalStroke = CanvasStroke(
            id = "split_src",
            points = listOf(
                StrokePoint(0f, 100f, pressure = 0.8f, tilt = 5f, tMs = 100L),
                StrokePoint(200f, 100f, pressure = 0.4f, tilt = 9f, tMs = 300L)
            ),
            colorArgb = 0xFF8B5CF6L,
            width = 6f,
            penVariant = PenVariant.FOUNTAIN
        )
        val splitSegs = InkEngine.splitStrokeByEraser(
            cx = 100f,
            cy = 100f,
            prevX = null,
            prevY = null,
            hitRadius = 20f,
            stroke = horizontalStroke
        )
        assertEquals(2, splitSegs.size)
        assertTrue(splitSegs.all { it.id != horizontalStroke.id })
        assertFalse(splitSegs[0].id == splitSegs[1].id)
        assertEquals(100f - (20f + 6f * 0.35f), splitSegs[0].points.last().x, 1.5f)
        assertEquals(100f + (20f + 6f * 0.35f), splitSegs[1].points.first().x, 1.5f)
        assertEquals(PenVariant.FOUNTAIN, splitSegs[0].penVariant)
        assertEquals(0xFF8B5CF6L, splitSegs[1].colorArgb)

        // 2. Swept fast-swipe split across a perpendicular stroke
        val verticalStroke = CanvasStroke(
            id = "vert_src",
            points = listOf(StrokePoint(100f, 0f, 0.7f, tMs = 0L), StrokePoint(100f, 300f, 0.7f, tMs = 100L)),
            colorArgb = 0xFF06B6D4L,
            width = 5f
        )
        val sweptSplit = InkEngine.splitStrokeByEraser(
            cx = 160f,
            cy = 150f,
            prevX = 40f,
            prevY = 150f,
            hitRadius = 15f,
            stroke = verticalStroke
        )
        assertEquals(2, sweptSplit.size)
        assertEquals(135f, sweptSplit[0].points.last().y, 2f)
        assertEquals(165f, sweptSplit[1].points.first().y, 2f)

        // 3. ViewModel filters + Area Lasso single Undo + Auto-Return to Pen
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            repo.ensureSeededIfEmpty()
            val doc = repo.createNotebook("Eraser Test", PaperTemplate.BLANK)
            docId = doc.id
            val ink = CanvasStroke(
                id = "ink_a",
                points = listOf(StrokePoint(60f, 60f), StrokePoint(120f, 60f)),
                colorArgb = 0xFF0F172AL,
                width = 5f,
                isHighlighter = false
            )
            val hl = CanvasStroke(
                id = "hl_a",
                points = listOf(StrokePoint(60f, 60f), StrokePoint(120f, 60f)),
                colorArgb = 0xFFF59E0BL,
                width = 18f,
                isHighlighter = true
            )
            val shape = CanvasShape(
                id = "sh_a",
                kind = ShapeKind.RECTANGLE,
                left = 200f,
                top = 40f,
                right = 280f,
                bottom = 120f,
                colorArgb = 0xFF8B5CF6L,
                strokeWidth = 4f
            )
            repo.saveNotebook(
                doc.copy(
                    pages = listOf(
                        doc.pages.first().copy(
                            strokes = listOf(ink, hl),
                            shapes = listOf(shape)
                        )
                    )
                )
            )
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
            vm.selectTool(ToolType.PEN)
            vm.selectTool(ToolType.ERASER)
            vm.setEraserMode(EraserMode.STROKE)
            vm.setEraseHighlighterOnly(true)
            vm.beginEraseGesture()
            vm.eraseAt(90f, 60f)
            vm.endEraseGesture()

            val afterHlOnly = vm.uiState.value.activePage!!
            assertEquals(1, afterHlOnly.strokes.size)
            assertEquals("ink_a", afterHlOnly.strokes.first().id)

            // Shape protection vs Erase Shapes
            vm.setEraseHighlighterOnly(false)
            vm.setEraseShapes(false)
            vm.eraseAt(240f, 80f)
            assertEquals(1, vm.uiState.value.activePage!!.shapes.size)
            vm.setEraseShapes(true)

            // Area (Circle) lasso erases ink + shape together in ONE undo step
            vm.setEraserMode(EraserMode.CIRCLE)
            val loop = listOf(
                Offset(20f, 20f),
                Offset(320f, 20f),
                Offset(320f, 160f),
                Offset(20f, 160f)
            )
            vm.eraseInsideAreaLasso(loop)
            assertTrue(vm.uiState.value.activePage!!.strokes.isEmpty())
            assertTrue(vm.uiState.value.activePage!!.shapes.isEmpty())

            // Single undo restores both ink_a and sh_a
            vm.undo()
            assertEquals(1, vm.uiState.value.activePage!!.strokes.size)
            assertEquals(1, vm.uiState.value.activePage!!.shapes.size)

            // Auto-return to previous ink tool
            vm.setAutoSwitchBackToPreviousTool(true)
            assertEquals(ToolType.ERASER, vm.uiState.value.activeTool)
            vm.restorePreviousInkToolAfterErase()
            assertEquals(ToolType.PEN, vm.uiState.value.activeTool)

            repo.deleteNotebook(docId)
        }
    }

    @Test
    fun eraserStudioPopover_rendersModesPresetsFiltersAndTwoTapClearPage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            repo.ensureSeededIfEmpty()
            val doc = repo.createNotebook("Eraser UI Test", PaperTemplate.BLANK)
            docId = doc.id
            repo.saveNotebook(
                doc.copy(
                    pages = listOf(
                        doc.pages.first().copy(
                            strokes = listOf(
                                CanvasStroke(
                                    id = "s1",
                                    points = listOf(StrokePoint(40f, 40f), StrokePoint(100f, 40f)),
                                    colorArgb = 0xFF000000L,
                                    width = 4f
                                )
                            )
                        )
                    )
                )
            )
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
        }

        try {
            composeRule.setContent {
                StyleXTheme {
                    val state = vm.uiState.collectAsStateWithLifecycle().value
                    EraserStudioPopover(state = state, viewModel = vm)
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("eraser_studio_popover").assertIsDisplayed()
            composeRule.onNodeWithTag("eraser_mode_stroke").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("eraser_mode_pixel").performScrollTo().assertIsDisplayed().performClick()
            composeRule.onNodeWithTag("eraser_mode_circle").performScrollTo().assertIsDisplayed()
            assertEquals(EraserMode.PIXEL, vm.uiState.value.eraserMode)

            composeRule.onNodeWithTag("eraser_size_slider").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("eraser_preset_14").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("eraser_preset_28").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("eraser_preset_48").performScrollTo().assertIsDisplayed().performClick()
            assertEquals(48f, vm.uiState.value.eraserSize, 0.5f)

            composeRule.onNodeWithTag("eraser_filter_ink_switch").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("eraser_filter_highlighter_switch").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("eraser_filter_shapes_switch").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("eraser_filter_locked_switch").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("eraser_auto_return_switch").performScrollTo().assertIsDisplayed()

            // Two-tap Clear Entire Page confirmation
            composeRule.onNodeWithTag("eraser_clear_page_btn").performScrollTo().assertIsDisplayed().performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Tap again to confirm").assertIsDisplayed()
            assertEquals(1, vm.uiState.value.activePage!!.strokes.size)

            composeRule.onNodeWithTag("eraser_clear_page_btn").performClick()
            composeRule.waitForIdle()
            assertTrue(vm.uiState.value.activePage!!.strokes.isEmpty())

            // Single Undo restores cleared page
            composeRule.runOnIdle { vm.undo() }
            assertEquals(1, vm.uiState.value.activePage!!.strokes.size)
        } finally {
            runBlocking { repo.deleteNotebook(docId) }
        }
    }

    @Test
    fun studyTapeStudio_uiHasNoClutterButtons_andSupportsSnapPatternRevealAndLasso() {
        // 1. InkEngine.snapTapeEndpoint snaps <= 8 deg and preserves 45 deg diagonal
        val horiz = InkEngine.snapTapeEndpoint(Offset(100f, 100f), Offset(300f, 112f))
        assertEquals(100f, horiz.y, 0.1f)
        val vert = InkEngine.snapTapeEndpoint(Offset(100f, 100f), Offset(108f, 300f))
        assertEquals(100f, vert.x, 0.1f)
        val diag = InkEngine.snapTapeEndpoint(Offset(100f, 100f), Offset(220f, 220f))
        assertEquals(220f, diag.x, 0.1f)
        assertEquals(220f, diag.y, 0.1f)

        // 2. Angled strip hit testing
        val angledTape = CanvasTapeItem(
            id = "tp_diag",
            x = 100f,
            y = 100f,
            width = 169.7f,
            height = 36f,
            colorArgb = 0xFF38BDF8L,
            endX = 220f,
            endY = 220f,
            pattern = TapePattern.STRIPES
        )
        assertTrue(InkEngine.doesPointHitTape(angledTape, 160f, 160f))
        assertFalse(InkEngine.doesPointHitTape(angledTape, 260f, 60f))

        // 3. ViewModel creation, reveal, Lasso operations & Studio UI
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            repo.ensureSeededIfEmpty()
            val doc = repo.createNotebook("Tape Studio Test", PaperTemplate.BLANK)
            docId = doc.id
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
            vm.selectTool(ToolType.TAPE)
            vm.setTapeDrawMode(TapeDrawMode.FREE_STRIP)
            vm.setTapePattern(TapePattern.STRIPES)
            vm.setTapeThickness(44f)
            vm.setTapeColor(0xFF8B5CF6L)
            vm.addTapeItem(50f, 100f, 210f, 104f) // snaps to horizontal

            vm.setTapeDrawMode(TapeDrawMode.BOX)
            vm.setTapePattern(TapePattern.GRID)
            vm.addTapeItem(50f, 220f, 210f, 310f)

            val tapes = vm.uiState.value.activePage!!.tapes
            assertEquals(2, tapes.size)
            assertNotNull(tapes[0].endX)
            assertEquals(100f, tapes[0].endY!!, 0.1f)
            assertEquals(TapePattern.STRIPES, tapes[0].pattern)
            assertNull(tapes[1].endX)
            assertEquals(TapePattern.GRID, tapes[1].pattern)

            // Toggle reveal
            assertFalse(tapes[0].isRevealed)
            vm.toggleTapeReveal(tapes[0].id)
            assertTrue(vm.uiState.value.activePage!!.tapes[0].isRevealed)

            // Lasso select, move, lock, unlock, delete tape
            vm.selectTool(ToolType.LASSO)
            vm.selectObjectsWithLasso(
                0,
                listOf(Offset(20f, 60f), Offset(250f, 60f), Offset(250f, 140f), Offset(20f, 140f))
            )
            assertEquals(setOf(tapes[0].id), vm.uiState.value.lassoSelectedTapeIds)
            val prevX = vm.uiState.value.activePage!!.tapes[0].x
            vm.moveLassoSelection(25f, 10f, recordUndo = true)
            assertEquals(prevX + 25f, vm.uiState.value.activePage!!.tapes[0].x, 0.5f)
            vm.deleteSelectedLasso()
            assertEquals(1, vm.uiState.value.activePage!!.tapes.size)
        }

        try {
            var openedColorPicker = false
            composeRule.setContent {
                StyleXTheme {
                    val state = vm.uiState.collectAsStateWithLifecycle().value
                    StyleXTapeStudioPopover(
                        state = state,
                        viewModel = vm,
                        onOpenColorPicker = { openedColorPicker = true }
                    )
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("tape_studio_popover").assertIsDisplayed()
            composeRule.onNodeWithTag("tape_mode_free_strip").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("tape_mode_box").performScrollTo().assertIsDisplayed().performClick()
            assertEquals(TapeDrawMode.BOX, vm.uiState.value.tapeDrawMode)

            TapePattern.entries.forEach { pattern ->
                composeRule.onNodeWithTag("tape_pattern_${pattern.name.lowercase()}").performScrollTo().assertIsDisplayed()
            }
            composeRule.onNodeWithTag("tape_pattern_dots").performClick()
            assertEquals(TapePattern.DOTS, vm.uiState.value.tapePattern)

            composeRule.onNodeWithTag("tape_thickness_slider").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("tape_color_swatch_0").performScrollTo().assertIsDisplayed().performClick()
            composeRule.onNodeWithTag("tape_custom_color_btn").performScrollTo().assertIsDisplayed().performClick()
            assertTrue(openedColorPicker)

            // Verify ZERO clutter controls ("Reveal All", "Hide All", "Mastery Check")
            assertTrue(composeRule.onAllNodesWithText("Reveal All", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
            assertTrue(composeRule.onAllNodesWithText("Hide All", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
            assertTrue(composeRule.onAllNodesWithText("Mastery", substring = true, ignoreCase = true).fetchSemanticsNodes().isEmpty())
        } finally {
            runBlocking { repo.deleteNotebook(docId) }
        }
    }

    @Test
    fun step3_highlighterThreeModes_uiAndStrokeSemantics() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            val doc = repo.createNotebook("Highlighter 3-Mode", PaperTemplate.BLANK)
            docId = doc.id
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
            vm.selectTool(ToolType.HIGHLIGHTER)

            val wavyPts = listOf(
                StrokePoint(20f, 100f, 0.5f, 0f, 0L),
                StrokePoint(70f, 118f, 0.5f, 0f, 15L),
                StrokePoint(130f, 88f, 0.5f, 0f, 30L),
                StrokePoint(200f, 112f, 0.5f, 0f, 45L),
                StrokePoint(280f, 100f, 0.5f, 0f, 60L)
            )

            // 1. ALWAYS_STRAIGHT flattens to 2 endpoints in translucent CanvasStroke (never CanvasShape)
            vm.setHighlighterStraightMode(HighlighterStraightMode.ALWAYS_STRAIGHT)
            vm.commitStroke(wavyPts, isPreModeled = true)
            var pg = vm.uiState.value.activePage!!
            assertEquals(1, pg.strokes.size)
            assertEquals(0, pg.shapes.size)
            assertTrue(pg.strokes[0].isHighlighter)
            assertEquals(2, pg.strokes[0].points.size)
            assertEquals(20f, pg.strokes[0].points[0].x, 0.1f)
            assertEquals(280f, pg.strokes[0].points[1].x, 0.1f)

            // 2. HOLD_TO_DRAW commits straight 2-point stroke when forceStraightLine=true
            vm.setHighlighterStraightMode(HighlighterStraightMode.HOLD_TO_DRAW)
            vm.commitStroke(wavyPts, isPreModeled = true, forceStraightLine = true)
            pg = vm.uiState.value.activePage!!
            assertEquals(2, pg.strokes.size)
            assertEquals(0, pg.shapes.size)
            assertEquals(2, pg.strokes[1].points.size)

            // 3. NEVER preserves multi-point freehand stroke
            vm.setHighlighterStraightMode(HighlighterStraightMode.NEVER)
            vm.commitStroke(wavyPts, isPreModeled = true)
            pg = vm.uiState.value.activePage!!
            assertEquals(3, pg.strokes.size)
            assertEquals(5, pg.strokes[2].points.size)
        }

        try {
            composeRule.setContent {
                StyleXTheme {
                    val state = vm.uiState.collectAsStateWithLifecycle().value
                    HighlighterStudioPopover(state = state, viewModel = vm)
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("highlighter_studio_popover").assertIsDisplayed()
            composeRule.onNodeWithTag("highlighter_mode_hold_to_draw").performScrollTo().assertIsDisplayed().performClick()
            assertEquals(HighlighterStraightMode.HOLD_TO_DRAW, vm.uiState.value.highlighterStraightMode)
            composeRule.onNodeWithTag("highlighter_mode_always_straight").performScrollTo().assertIsDisplayed().performClick()
            assertEquals(HighlighterStraightMode.ALWAYS_STRAIGHT, vm.uiState.value.highlighterStraightMode)
            assertTrue(vm.uiState.value.highlighterStraightLine)
            composeRule.onNodeWithTag("highlighter_mode_never").performScrollTo().assertIsDisplayed().performClick()
            assertEquals(HighlighterStraightMode.NEVER, vm.uiState.value.highlighterStraightMode)
            assertFalse(vm.uiState.value.highlighterStraightLine)

            composeRule.onNodeWithTag("highlighter_tip_square").performScrollTo().assertIsDisplayed().performClick()
            assertEquals(HighlighterTip.SQUARE, vm.uiState.value.highlighterTip)
            composeRule.onNodeWithTag("highlighter_tip_round").performScrollTo().assertIsDisplayed().performClick()
            assertEquals(HighlighterTip.ROUND, vm.uiState.value.highlighterTip)
            composeRule.onNodeWithTag("highlighter_thickness_slider").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("highlighter_opacity_slider").performScrollTo().assertIsDisplayed()
        } finally {
            runBlocking { repo.deleteNotebook(docId) }
        }
    }

    @Test
    fun step3_clipboardVault_pinningSmartInsertAndCleanUi() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            repo.clearClips()
            val doc = repo.createNotebook("Clipboard Vault Test", PaperTemplate.BLANK)
            docId = doc.id
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
            vm.saveClipboardSnippet("First Formula: E = mc^2")
            var poll = 0
            while (vm.uiState.value.clipboardSnippets.isEmpty() && poll < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(30)
                poll++
            }
            kotlinx.coroutines.delay(15)
            vm.saveClipboardSnippet("Second Definition: Entropy")
            poll = 0
            while (vm.uiState.value.clipboardSnippets.size < 2 && poll < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(30)
                poll++
            }
            val firstId = vm.uiState.value.clipboardSnippets.first { it.text.startsWith("First") }.id
            vm.toggleClipboardPin(firstId)
            poll = 0
            while (vm.uiState.value.clipboardSnippets.firstOrNull()?.id != firstId && poll < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(30)
                poll++
            }
            assertEquals(firstId, vm.uiState.value.clipboardSnippets.first().id)
            assertTrue(vm.uiState.value.clipboardSnippets.first().isPinned)

            // Smart non-overlapping placement
            vm.insertClipboardSnippetAtSmartPosition("First Formula: E = mc^2")
            vm.insertClipboardSnippetAtSmartPosition("Second Definition: Entropy")
            val tbs = vm.uiState.value.activePage!!.textBoxes
            assertEquals(2, tbs.size)
            assertTrue(kotlin.math.abs(tbs[1].y - tbs[0].y) >= 80f || kotlin.math.abs(tbs[1].x - tbs[0].x) >= 200f)
        }

        try {
            composeRule.setContent {
                StyleXTheme {
                    val state = vm.uiState.collectAsStateWithLifecycle().value
                    ClipboardStorerPopover(state = state, viewModel = vm)
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("clipboard_vault_popover").assertIsDisplayed()
            composeRule.onNodeWithText("Clipboard Vault").assertIsDisplayed()
            assertTrue(
                "Privacy disclaimer must be removed from Clipboard Vault",
                composeRule.onAllNodesWithText("Explicit capture", substring = true, ignoreCase = true)
                    .fetchSemanticsNodes()
                    .isEmpty()
            )
            composeRule.onNodeWithTag("clipboard_draft_input").assertIsDisplayed()
            composeRule.onNodeWithTag("clipboard_save_btn").assertIsDisplayed()
            composeRule.onNodeWithTag("clipboard_clear_all_btn").assertIsDisplayed().performClick()
            var clearPoll = 0
            while (vm.uiState.value.clipboardSnippets.isNotEmpty() && clearPoll < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                runBlocking { kotlinx.coroutines.delay(30) }
                composeRule.waitForIdle()
                clearPoll++
            }
            assertTrue(vm.uiState.value.clipboardSnippets.isEmpty())
        } finally {
            runBlocking {
                repo.clearClips()
                repo.deleteNotebook(docId)
            }
        }
    }

    @Test
    fun step3_laserPresentationStudio_modesSwatchesSizesAndInkerFade() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            val doc = repo.createNotebook("Laser Studio Test", PaperTemplate.BLANK)
            docId = doc.id
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
        }

        try {
            composeRule.setContent {
                StyleXTheme {
                    val state = vm.uiState.collectAsStateWithLifecycle().value
                    LaserPresentationStudioPopover(state = state, viewModel = vm)
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("laser_studio_popover").assertIsDisplayed()
            composeRule.onNodeWithTag("laser_mode_pointer").assertIsDisplayed()
            composeRule.onNodeWithTag("laser_mode_inker").assertIsDisplayed()

            // Fade duration hidden in Pointer mode
            assertTrue(composeRule.onAllNodesWithTag("laser_fade_slider").fetchSemanticsNodes().isEmpty())

            // Switch to Inker -> Fade Duration appears
            composeRule.onNodeWithTag("laser_mode_inker").performClick()
            composeRule.waitForIdle()
            assertEquals(LaserMode.INKER, vm.uiState.value.laserMode)
            composeRule.onNodeWithTag("laser_fade_slider").performScrollTo().assertIsDisplayed()

            // Select Cyan swatch (#1) and Large size
            composeRule.onNodeWithTag("laser_color_1").performScrollTo().performClick()
            assertEquals(0xFF06B6D4L, vm.uiState.value.laserColorArgb)
            composeRule.onNodeWithTag("laser_size_l").performScrollTo().performClick()
            assertEquals(13f, vm.uiState.value.laserSizePx, 0.1f)
            composeRule.runOnIdle { vm.setLaserFadeDuration(4200L) }
            assertEquals(4200L, vm.uiState.value.laserFadeDurationMs)
        } finally {
            runBlocking { repo.deleteNotebook(docId) }
        }
    }

    @Test
    fun step3_smartLassoPrecision_rotatedShapesZOrderTapesAndFilter() {
        val rotArrow = CanvasShape(
            id = "sh_arrow_rot",
            kind = ShapeKind.ARROW,
            left = 100f,
            top = 100f,
            right = 200f,
            bottom = 100f,
            colorArgb = 0xFFEF4444L,
            startX = 100f,
            startY = 100f,
            endX = 200f,
            endY = 100f,
            rotationDeg = 90f,
            zOrder = 1
        )
        val bgImage = CanvasImageItem(
            id = "img_bg",
            uriString = "/tmp/bg.png",
            x = 50f,
            y = 50f,
            width = 300f,
            height = 300f,
            zOrder = 0
        )
        val fgStroke = CanvasStroke(
            id = "st_fg",
            points = listOf(StrokePoint(220f, 220f), StrokePoint(320f, 220f)),
            colorArgb = 0xFF000000L,
            width = 4f,
            zOrder = 0
        )
        val tape = CanvasTapeItem(
            id = "tp_1",
            x = 60f,
            y = 260f,
            width = 120f,
            height = 28f,
            endX = 180f,
            endY = 260f,
            zOrder = 2
        )
        val page = NotebookPage(
            id = "pg_prec",
            index = 0,
            strokes = listOf(fgStroke),
            shapes = listOf(rotArrow),
            images = listOf(bgImage),
            tapes = listOf(tape)
        )
        val cfg = LassoConfig()

        // Foreground stroke beats background image at equal zOrder = 0
        val strokeHit = InkEngine.hitTestTopObjectForLasso(page, 270f, 225f, cfg, hitRadius = 32f)
        assertTrue(strokeHit is InkEngine.LassoTapHit.Stroke && strokeHit.id == "st_fg")

        // Rotated 90 deg arrow (pivot (150, 100)) spans vertical segment x=150, y=50..150 -> hit at (152, 65)
        val arrowHit = InkEngine.hitTestTopObjectForLasso(page, 152f, 65f, cfg, hitRadius = 24f)
        assertTrue(arrowHit is InkEngine.LassoTapHit.Shape && arrowHit.id == "sh_arrow_rot")

        // Zoom-scaled hitRadius reaches tape within 38px of tape center strip when includeShapes=false
        val tapeHit = InkEngine.hitTestTopObjectForLasso(page, 120f, 292f, cfg, hitRadius = 40f)
        assertTrue(tapeHit is InkEngine.LassoTapHit.Tape && tapeHit.id == "tp_1")

        // Lasso filter Study Tapes toggle in LassoSettingsPopover
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String
        runBlocking {
            val doc = repo.createNotebook("Lasso Filter Test", PaperTemplate.BLANK)
            docId = doc.id
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
        }
        try {
            composeRule.setContent {
                StyleXTheme {
                    val state = vm.uiState.collectAsStateWithLifecycle().value
                    LassoSettingsPopover(state = state, viewModel = vm)
                }
            }
            composeRule.waitForIdle()
            assertTrue(vm.uiState.value.lassoConfig.includeTapes)
            composeRule.onNodeWithTag("lasso_filter_tapes").performScrollTo().assertIsDisplayed().performClick()
            assertFalse(vm.uiState.value.lassoConfig.includeTapes)
        } finally {
            runBlocking { repo.deleteNotebook(docId) }
        }
    }

    @Test
    fun part1_crossPageShapeAndLassoTransfer_preservesSelectionAndRelocatesItems() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            val doc = repo.createNotebook("Cross Page Transfer Test", PaperTemplate.BLANK)
            docId = doc.id
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
        }

        try {
            vm.addPage()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            vm.selectPage(0)
            vm.setShapeKind(ShapeKind.RECTANGLE)
            vm.commitShape(100f, 1100f, 260f, 1240f)
            val shapeId = vm.uiState.value.notebook!!.pages[0].shapes.last().id
            vm.selectShape(shapeId)

            // Dragged down from page 0 (topY=0) onto page 1 (topY=1020) => deltaTopY = -1020f
            vm.transferShapeAcrossPages(
                shapeId = shapeId,
                fromPageIndex = 0,
                toPageIndex = 1,
                deltaTopY = -1020f
            )
            val afterShapeDoc = vm.uiState.value.notebook!!
            assertTrue(afterShapeDoc.pages[0].shapes.none { it.id == shapeId })
            val movedShape = afterShapeDoc.pages[1].shapes.firstOrNull { it.id == shapeId }
            assertNotNull(movedShape)
            assertEquals(80f, movedShape!!.top, 0.01f)
            assertEquals(220f, movedShape.bottom, 0.01f)
            assertEquals(1, vm.uiState.value.activePageIndex)
            assertEquals(shapeId, vm.uiState.value.selectedShapeId)

            // Lasso selection across pages (stroke + freehand tape + textbox)
            vm.selectPage(0)
            vm.selectTool(ToolType.PEN)
            vm.commitStroke(listOf(StrokePoint(80f, 1080f), StrokePoint(180f, 1080f)), isPreModeled = true)
            vm.addFreehandTapeItem(
                listOf(StrokePoint(90f, 1120f), StrokePoint(150f, 1135f), StrokePoint(210f, 1120f)),
                snappedStraight = false
            )
            vm.addOrUpdateTextBox(100f, 1160f, "Transfer Note")

            val lassoPoly = listOf(
                Offset(40f, 1040f),
                Offset(320f, 1040f),
                Offset(320f, 1280f),
                Offset(40f, 1280f)
            )
            vm.selectTool(ToolType.LASSO)
            vm.selectObjectsWithLasso(0, lassoPoly)
            assertTrue(vm.uiState.value.hasLassoSelection)

            vm.transferLassoSelectionAcrossPages(
                fromPageIndex = 0,
                toPageIndex = 1,
                deltaTopY = -1020f
            )
            val afterLassoDoc = vm.uiState.value.notebook!!
            assertEquals(0, afterLassoDoc.pages[0].strokes.size)
            assertEquals(0, afterLassoDoc.pages[0].tapes.size)
            assertEquals(0, afterLassoDoc.pages[0].textBoxes.size)
            assertEquals(1, afterLassoDoc.pages[1].strokes.size)
            assertEquals(1, afterLassoDoc.pages[1].tapes.size)
            assertEquals(1, afterLassoDoc.pages[1].textBoxes.size)
            assertEquals(1, vm.uiState.value.lassoSelectionPageIndex)
            assertEquals(1, vm.uiState.value.activePageIndex)
            assertEquals(60f, afterLassoDoc.pages[1].strokes.first().points.first().y, 0.01f)
            assertEquals(140f, afterLassoDoc.pages[1].textBoxes.first().y, 0.01f)
            assertTrue(afterLassoDoc.pages[1].tapes.first().points.first().y < 200f)
        } finally {
            runBlocking { repo.deleteNotebook(docId) }
        }
    }

    @Test
    fun part1_freehandTapeStrip_capturesCurvesSnapsHitTestsAndMatchesLasso() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            val doc = repo.createNotebook("Freehand Tape Test", PaperTemplate.BLANK)
            docId = doc.id
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
        }

        try {
            vm.selectTool(ToolType.TAPE)
            vm.setTapeDrawMode(TapeDrawMode.FREE_STRIP)
            vm.setTapePattern(TapePattern.STRIPES)
            vm.setTapeThickness(36f)

            // 1. Curved freehand strip
            val curvedPts = listOf(
                StrokePoint(100f, 200f),
                StrokePoint(150f, 240f),
                StrokePoint(210f, 250f),
                StrokePoint(270f, 220f)
            )
            vm.addFreehandTapeItem(curvedPts, snappedStraight = false)
            val curvedTape = vm.uiState.value.notebook!!.pages[0].tapes.last()
            assertTrue(curvedTape.points.size >= 4)
            assertFalse(curvedTape.isRevealed)

            // Hit-testing follows curve path & misses outside the arch
            assertTrue(InkEngine.doesPointHitTape(curvedTape, 210f, 250f))
            assertFalse(InkEngine.doesPointHitTape(curvedTape, 210f, 120f))

            // Lasso intersection checks polyline points
            val rectHit = Rect(140f, 220f, 230f, 270f)
            assertTrue(InkEngine.doesTapeMatchLasso(curvedTape, LassoMode.RECTANGLE, emptyList(), rectHit, fullSelectionOnly = false))
            assertFalse(InkEngine.doesTapeMatchLasso(curvedTape, LassoMode.RECTANGLE, emptyList(), Rect(0f, 0f, 40f, 40f), fullSelectionOnly = false))

            // 2. Hold-to-snap straight strip
            vm.addFreehandTapeItem(listOf(StrokePoint(80f, 400f), StrokePoint(320f, 406f)), snappedStraight = true)
            val snappedTape = vm.uiState.value.notebook!!.pages[0].tapes.last()
            assertEquals(2, snappedTape.points.size)
            assertNotNull(snappedTape.endX)
            assertNotNull(snappedTape.endY)
            assertEquals(400f, snappedTape.endY!!, 1f)

            // 3. Toggle reveal & verify
            vm.toggleTapeReveal(curvedTape.id)
            assertTrue(vm.uiState.value.notebook!!.pages[0].tapes.first { it.id == curvedTape.id }.isRevealed)
        } finally {
            runBlocking { repo.deleteNotebook(docId) }
        }
    }

    @Test
    fun part1_studyClockStudio_focusPresetsStopwatchAndFloatingMiniPill() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            val doc = repo.createNotebook("Study Clock Test", PaperTemplate.BLANK)
            docId = doc.id
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
        }

        try {
            vm.openPanel(WorkspacePanel.TIMER)
            composeRule.setContent {
                StyleXTheme {
                    val state = vm.uiState.collectAsStateWithLifecycle().value
                    androidx.compose.foundation.layout.Column {
                        WorkspacePanelOverlay(state = state, viewModel = vm, onImportFiles = {})
                        if (state.timerRunning) {
                            FloatingStudyClockPill(
                                state = state,
                                onClick = { vm.openPanel(WorkspacePanel.TIMER) }
                            )
                        }
                    }
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("timer_studio_popover").assertIsDisplayed()
            composeRule.onNodeWithTag("timer_mode_countdown").assertIsDisplayed()
            composeRule.onNodeWithTag("timer_mode_stopwatch").assertIsDisplayed()
            composeRule.onNodeWithTag("timer_preset_45m").performClick()
            composeRule.waitForIdle()
            assertEquals(45L * 60L * 1000L, vm.uiState.value.timerRemainingMs)

            // Hidden when paused
            assertTrue(composeRule.onAllNodesWithTag("floating_study_clock_pill").fetchSemanticsNodes().isEmpty())

            // Start countdown -> mini pill appears with 45:00
            composeRule.onNodeWithTag("timer_start_pause_btn").performClick()
            composeRule.waitForIdle()
            assertTrue(vm.uiState.value.timerRunning)
            composeRule.onNodeWithTag("floating_study_clock_pill").assertIsDisplayed()

            // Switch to Stopwatch & Reset
            composeRule.onNodeWithTag("timer_mode_stopwatch").performClick()
            composeRule.waitForIdle()
            assertTrue(vm.uiState.value.isStopwatch)
            assertFalse(vm.uiState.value.timerRunning)
            assertEquals(0L, vm.uiState.value.stopwatchElapsedMs)
        } finally {
            if (vm.uiState.value.timerRunning) vm.toggleStartPauseTimer()
            runBlocking { repo.deleteNotebook(docId) }
        }
    }

    @Test
    fun part1_highlighterAndLaserPalettes_openColorPickerAndApplyLaserColor() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            val doc = repo.createNotebook("Palette Connections Test", PaperTemplate.BLANK)
            docId = doc.id
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
        }

        try {
            // ColorPickerTarget.LASER_COLOR routes color directly to laserColorArgb without touching activeColorArgb
            val originalActiveColor = vm.uiState.value.activeColorArgb
            vm.openColorPicker(target = ColorPickerTarget.LASER_COLOR, returnToPanel = WorkspacePanel.LASER_SETTINGS)
            assertEquals(WorkspacePanel.COLOR_PICKER, vm.uiState.value.activePanel)
            assertEquals(ColorPickerTarget.LASER_COLOR, vm.uiState.value.colorPickerTarget)

            vm.applyPickedColor(0xFF10B981L)
            assertEquals(0xFF10B981L, vm.uiState.value.laserColorArgb)
            assertEquals(originalActiveColor, vm.uiState.value.activeColorArgb)

            // Verify Highlighter Studio Palette button opens WorkspacePanel.COLOR_PICKER
            vm.selectTool(ToolType.HIGHLIGHTER)
            composeRule.setContent {
                StyleXTheme {
                    val state = vm.uiState.collectAsStateWithLifecycle().value
                    androidx.compose.foundation.layout.Column {
                        HighlighterStudioPopover(state = state, viewModel = vm)
                        LaserPresentationStudioPopover(state = state, viewModel = vm)
                    }
                }
            }
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("highlighter_open_palette_btn").performScrollTo().performClick()
            assertEquals(WorkspacePanel.COLOR_PICKER, vm.uiState.value.activePanel)
            assertEquals(ColorPickerTarget.ACTIVE_TOOL, vm.uiState.value.colorPickerTarget)
            assertEquals(WorkspacePanel.HIGHLIGHTER_SETTINGS, vm.uiState.value.colorPickerReturnPanel)

            // Verify Laser Studio + Palette button opens WorkspacePanel.COLOR_PICKER with LASER_COLOR target
            composeRule.onNodeWithTag("laser_open_palette_btn").performScrollTo().performClick()
            assertEquals(WorkspacePanel.COLOR_PICKER, vm.uiState.value.activePanel)
            assertEquals(ColorPickerTarget.LASER_COLOR, vm.uiState.value.colorPickerTarget)
            assertEquals(WorkspacePanel.LASER_SETTINGS, vm.uiState.value.colorPickerReturnPanel)
        } finally {
            runBlocking { repo.deleteNotebook(docId) }
        }
    }

    @Test
    fun part1_audioSyncSeekLeadIn_bookmarkCrossPageAndStopRestores() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = StyleXDatabase.getInstance(context)
        val repo = LocalWorkspaceRepository(db.notebookDao(), db.clipboardDao())
        val prefs = WorkspacePreferences(context)
        val fakeAudio = FakeAudioRecorderManager(context)
        lateinit var vm: AnnotationViewModel
        lateinit var docId: String

        runBlocking {
            val doc = repo.createNotebook("Audio Sync Seek Test", PaperTemplate.BLANK)
            docId = doc.id
            vm = AnnotationViewModel(
                notebookId = doc.id,
                localRepo = repo,
                preferences = prefs,
                cloudRepo = CloudRepository(context),
                aiRepo = AiAssistantRepository(),
                audioManager = fakeAudio
            )
            var attempts = 0
            while (vm.uiState.value.notebook == null && attempts < 40) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                kotlinx.coroutines.delay(40)
                attempts++
            }
        }

        try {
            vm.addPage()
            Shadows.shadowOf(Looper.getMainLooper()).idle()
            val sessionId = "aud_seek_1"
            val targetStroke = CanvasStroke(
                id = "st_seek_1",
                points = listOf(StrokePoint(120f, 200f), StrokePoint(240f, 200f)),
                colorArgb = 0xFF000000L,
                width = 4f,
                recordingSessionId = sessionId,
                audioTimestampMs = 5_000L
            )
            val bookmark = AudioBookmark(
                id = "bm_1",
                label = "Key Theorem",
                timestampMs = 12_000L,
                pageIndex = 1
            )
            val item = AudioRecordingItem(
                id = sessionId,
                filePath = "/tmp/fake_seek.m4a",
                title = "Lecture Sync Clip",
                durationMs = 25_000L,
                createdAtMs = 1_000L,
                bookmarks = listOf(bookmark)
            )
            vm.startAudioPlayback(item)
            vm.togglePlayPausePlayback() // pause playback
            assertFalse(vm.uiState.value.isPlaybackPlaying)

            // Seeking via synced stroke applies -350ms lead-in and auto-resumes playback
            vm.seekToSyncedStroke(targetStroke, pageIndex = 0)
            assertEquals(4_650L, vm.uiState.value.currentPlaybackMs)
            assertTrue(vm.uiState.value.isPlaybackPlaying)
            assertEquals(0, vm.uiState.value.activePageIndex)

            // Seeking via bookmark jumps to bookmark page and timestamp
            vm.seekToAudioBookmark(bookmark)
            assertEquals(12_000L, vm.uiState.value.currentPlaybackMs)
            assertEquals(1, vm.uiState.value.activePageIndex)

            // Stopping playback clears sessionId so ink opacity returns cleanly to 100%
            vm.stopAudioPlayback()
            assertNull(vm.uiState.value.activePlaybackSessionId)
            val (restoredAlpha, _) = InkEngine.computeAudioSyncVisuals(
                targetStroke,
                playbackSessionId = vm.uiState.value.activePlaybackSessionId,
                currentPlaybackMs = 0L
            )
            assertEquals(1.0f, restoredAlpha, 0.001f)
        } finally {
            runBlocking { repo.deleteNotebook(docId) }
        }
    }
}
