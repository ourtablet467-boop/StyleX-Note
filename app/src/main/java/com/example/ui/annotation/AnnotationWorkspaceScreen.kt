package com.example.ui.annotation

import android.app.Activity
import android.os.Build
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CanvasTextBox
import com.example.ui.common.StyleXTemplateStudioDialog
import com.example.ui.common.TemplateStudioMode
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.MidnightNavy
import com.example.ui.theme.SoftViolet

/**
 * Immersive Annotation Workspace:
 * - Hides Android status bar and navigation bar via WindowInsetsControllerCompat
 *   with BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE so native Android gestures work seamlessly.
 * - Positions the single upper StyleX toolbar at the absolute uppermost edge.
 * - Zero artificial top or bottom padding gaps.
 */
@Composable
fun AnnotationWorkspaceScreen(
    viewModel: AnnotationViewModel,
    onExitWorkspace: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current

    var editingTextBox by remember { mutableStateOf<Triple<Float, Float, CanvasTextBox?>?>(null) }
    var textDraft by remember { mutableStateOf("") }
    var pendingPdfUri by remember { mutableStateOf<android.net.Uri?>(null) }
    val panelAnchorsX = remember { mutableStateMapOf<WorkspacePanel, Float>() }
    var toolbarBottomPx by remember { mutableFloatStateOf(0f) }

    // Genuine Android Immersive Sticky Mode
    DisposableEffect(view) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val prevCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && window != null) {
            window.attributes.layoutInDisplayCutoutMode
        } else 0

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && window != null) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())

        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && window != null) {
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = prevCutoutMode
                }
            }
        }
    }

    // Native Back gesture: close screenshot/OCR modals, lasso selection, or open panel first, otherwise save and exit workspace
    BackHandler {
        when {
            state.pendingScreenshotCapture != null -> viewModel.dismissScreenshotCapture()
            state.lassoOcrState.isVisible -> viewModel.dismissLassoOcr()
            state.activePanel != WorkspacePanel.NONE -> viewModel.closePanel()
            state.hasLassoSelection -> viewModel.clearLassoSelection()
            else -> {
                viewModel.saveNow()
                onExitWorkspace()
            }
        }
    }

    // Zero-permission Photo Picker for images (Google Play Policy compliant)
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        uri?.let { viewModel.importImage(context, it) }
    }

    // Unified Storage Access Framework picker for Import Files (PDF / DOC / PPT / EPUB / TXT)
    val filesPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val mime = context.contentResolver.getType(uri)
            val uriLower = uri.toString().lowercase()
            when {
                mime?.contains("pdf", ignoreCase = true) == true || uriLower.endsWith(".pdf") -> {
                    pendingPdfUri = uri
                }
                mime?.startsWith("image/", ignoreCase = true) == true -> {
                    viewModel.importImage(context, uri)
                }
                else -> {
                    viewModel.importDoc(context, uri, mime)
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.White)
            .testTag("annotation_workspace_root")
    ) {
        // 1. Maximum-Area Writing Canvas occupying 100% of screen
        AnnotationCanvas(
            state = state,
            viewModel = viewModel,
            toolbarBottomPx = toolbarBottomPx,
            onRequestTextEdit = { x, y, existing ->
                textDraft = existing?.text ?: ""
                editingTextBox = Triple(x, y, existing)
            },
            onSnippetCaptured = { msg ->
                viewModel.saveClipboardSnippet(msg)
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Canvas click-outside dismiss interceptor offset below top toolbar so toolbar icons respond in 1 tap
        if (!state.isToolbarCollapsed && state.activePanel != WorkspacePanel.NONE && state.activePanel != WorkspacePanel.TEMPLATES_PICKER) {
            val density = LocalDensity.current
            val dismissTopDp = with(density) {
                if (toolbarBottomPx > 0f) toolbarBottomPx.toDp() else 46.dp
            }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(top = dismissTopDp)
                    .testTag("popover_outside_dismiss_layer")
                    .pointerInput(state.activePanel) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.type == PointerEventType.Press) {
                                    event.changes.forEach { it.consume() }
                                    viewModel.closePanel()
                                } else if (event.changes.any { it.pressed }) {
                                    event.changes.forEach { it.consume() }
                                }
                            }
                        }
                    }
            )
        }

        // 3. Single Upper Toolbar positioned at the absolute top edge
        AnimatedVisibility(
            visible = !state.isToolbarCollapsed,
            enter = slideInVertically { -it } + fadeIn(),
            exit = slideOutVertically { -it } + fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            AnnotationToolbar(
                state = state,
                onBack = {
                    viewModel.saveNow()
                    onExitWorkspace()
                },
                onUndo = { viewModel.undo() },
                onRedo = { viewModel.redo() },
                onSelectTool = { viewModel.selectTool(it) },
                onImportImage = {
                    imagePickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onOpenPanel = { viewModel.openPanel(it) },
                onToggleInputMode = { viewModel.toggleInputMode() },
                onSelectColor = { viewModel.selectAndRememberColor(it) },
                onSelectThicknessSlot = { viewModel.selectThicknessPreset(it) },
                onToggleFullscreen = { viewModel.toggleToolbarCollapsed() },
                onSelectToolbarColor = { slot, argb -> viewModel.selectToolbarColor(slot, argb) },
                onToggleFavouriteColor = { viewModel.toggleFavouriteColor(it) },
                onReportAnchor = { panel, centerX -> panelAnchorsX[panel] = centerX },
                onToolbarBottomMeasured = { bottom -> toolbarBottomPx = bottom }
            )
        }

        // 4. Minimal unobtrusive reveal handle when toolbar is collapsed in distraction-free fullscreen
        AnimatedVisibility(
            visible = state.isToolbarCollapsed,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 4.dp)
        ) {
            Surface(
                modifier = Modifier
                    .defaultMinSize(minWidth = 88.dp, minHeight = 32.dp)
                    .testTag("toolbar_reveal_handle")
                    .clickable { viewModel.toggleToolbarCollapsed() },
                shape = RoundedCornerShape(16.dp),
                color = MidnightNavy.copy(alpha = 0.85f),
                border = BorderStroke(1.dp, SoftViolet.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = "Reveal toolbar",
                        tint = SoftViolet,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Tools",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 5. Floating Popover / More Menu dynamically anchored directly beneath its trigger icon
        if (!state.isToolbarCollapsed && state.activePanel != WorkspacePanel.NONE && state.activePanel != WorkspacePanel.TEMPLATES_PICKER) {
            val density = LocalDensity.current
            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val maxWidthPx = with(density) { maxWidth.toPx() }
                val edgeMarginPx = with(density) { 8.dp.toPx() }
                val topOffsetDp = with(density) {
                    if (toolbarBottomPx > 0f) toolbarBottomPx.toDp() + 4.dp else 46.dp
                }
                val estimatedPanelWidthDp = when (state.activePanel) {
                    WorkspacePanel.PEN_SETTINGS,
                    WorkspacePanel.LASSO_SETTINGS -> 280.dp
                    WorkspacePanel.ERASER_SETTINGS -> 285.dp
                    WorkspacePanel.TAPE_SETTINGS -> 275.dp
                    WorkspacePanel.COLOR_PICKER -> 276.dp
                    WorkspacePanel.MORE_MENU -> 304.dp
                    WorkspacePanel.CALCULATOR,
                    WorkspacePanel.TABLE_EDITOR,
                    WorkspacePanel.PREMIUM_UPSELL -> 340.dp
                    WorkspacePanel.VIDEO_BOOKMARKS -> 350.dp
                    WorkspacePanel.TEMPLATES_PICKER,
                    WorkspacePanel.PAGE_MARGINS,
                    WorkspacePanel.SETTINGS,
                    WorkspacePanel.AI_ASSISTANT -> 360.dp
                    else -> 320.dp
                }
                val panelWidthPx = with(density) { estimatedPanelWidthDp.toPx() }
                val anchorPanel = when (state.activePanel) {
                    WorkspacePanel.QUICK_SWITCH,
                    WorkspacePanel.PAGES_MANAGER,
                    WorkspacePanel.TEMPLATES_PICKER,
                    WorkspacePanel.PAGE_MARGINS,
                    WorkspacePanel.SETTINGS,
                    WorkspacePanel.PREMIUM_UPSELL -> WorkspacePanel.MORE_MENU
                    else -> state.activePanel
                }
                val rawCenterX = panelAnchorsX[anchorPanel]
                    ?: panelAnchorsX[WorkspacePanel.MORE_MENU]
                    ?: (maxWidthPx - panelWidthPx / 2f - edgeMarginPx)
                val clampedX = (rawCenterX - panelWidthPx / 2f)
                    .coerceIn(
                        edgeMarginPx,
                        (maxWidthPx - panelWidthPx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
                    )

                WorkspacePanelOverlay(
                    state = state,
                    viewModel = viewModel,
                    onImportFiles = {
                        viewModel.closePanel()
                        filesPickerLauncher.launch(
                            arrayOf(
                                "application/pdf",
                                "application/msword",
                                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                                "application/vnd.ms-powerpoint",
                                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                "application/epub+zip",
                                "text/plain"
                            )
                        )
                    },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(top = topOffsetDp)
                        .offset { IntOffset(clampedX.roundToInt(), 0) }
                )
            }
        }

        // 5b. StyleX Template Studio Centered Modal
        if (!state.isToolbarCollapsed && state.activePanel == WorkspacePanel.TEMPLATES_PICKER) {
            StyleXTemplateStudioDialog(
                mode = TemplateStudioMode.WORKSPACE,
                initialTitle = state.notebook?.title.orEmpty(),
                initialTemplate = state.activePage?.template ?: state.settings.defaultTemplate,
                initialSizePreset = state.activePage?.sizePreset ?: state.settings.defaultPageSize,
                initialIsLandscape = state.activePage?.isLandscape ?: state.settings.defaultPageIsLandscape,
                initialPaperColorArgb = state.activePage?.backgroundColorArgb ?: state.settings.defaultPaperColorArgb,
                initialDensity = state.activePage?.templateDensity ?: state.settings.defaultTemplateDensity,
                initialLineWidth = state.activePage?.templateLineWidth ?: state.settings.defaultTemplateLineWidth,
                savedCustomTemplates = state.settings.customTemplates,
                onDismiss = { viewModel.closePanel() },
                onImportCustomTemplatePdf = { uri -> viewModel.importCustomTemplateFromPdf(context, uri) },
                onImportCustomTemplateImage = { uri -> viewModel.importCustomTemplateFromImage(context, uri) },
                onDeleteCustomTemplate = { viewModel.deleteCustomTemplate(it) },
                onConfirm = { sel ->
                    viewModel.applyTemplateSettings(
                        template = sel.template,
                        sizePreset = sel.sizePreset,
                        isLandscape = sel.isLandscape,
                        backgroundColorArgb = sel.paperColorArgb,
                        density = sel.density,
                        lineWidth = sel.lineWidth,
                        customTemplate = sel.customTemplate,
                        applyToAllPages = sel.applyToAllPages,
                        setAsDefault = sel.setAsDefault
                    )
                }
            )
        }

        // 5c. Sleek Floating Audio Sync Dock (non-blocking; keeps 90%+ of writing canvas clear)
        if (state.isRecordingAudio || state.activePlaybackSessionId != null) {
            val dockDensity = LocalDensity.current
            val dockTopDp = with(dockDensity) {
                if (!state.isToolbarCollapsed) {
                    if (toolbarBottomPx > 0f) toolbarBottomPx.toDp() + 6.dp else 48.dp
                } else {
                    42.dp
                }
            }
            FloatingAudioSyncDock(
                state = state,
                viewModel = viewModel,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = dockTopDp, start = 8.dp, end = 38.dp)
            )
        }

        // 6. Ephemeral Status Notification Banner
        state.statusMessage?.let { msg ->
            LaunchedEffect(msg) {
                kotlinx.coroutines.delay(2400L)
                viewModel.clearStatusMessage()
            }
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 52.dp),
                shape = RoundedCornerShape(14.dp),
                color = MidnightNavy.copy(alpha = 0.92f),
                border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.6f))
            ) {
                Text(
                    text = msg,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }

    // Text Box Input / Edit Dialog
    val editing = editingTextBox
    if (editing != null) {
        AlertDialog(
            onDismissRequest = { editingTextBox = null },
            title = { Text(if (editing.third == null) "Add Text Note" else "Edit Text Note") },
            text = {
                OutlinedTextField(
                    value = textDraft,
                    onValueChange = { textDraft = it },
                    placeholder = { Text("Enter study text or formula...") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.addOrUpdateTextBox(editing.first, editing.second, textDraft, editing.third?.id)
                    editingTextBox = null
                }) {
                    Text("Save")
                }
            },
            dismissButton = {
                Row {
                    if (editing.third != null) {
                        TextButton(onClick = {
                            viewModel.deleteTextBox(editing.third!!.id)
                            editingTextBox = null
                        }) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                    TextButton(onClick = { editingTextBox = null }) {
                        Text("Cancel")
                    }
                }
            }
        )
    }

    // PDF Insertion Position Dialog
    val pdfUri = pendingPdfUri
    if (pdfUri != null) {
        AlertDialog(
            onDismissRequest = { pendingPdfUri = null },
            title = { Text("Insert PDF Pages") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Where should the imported PDF pages be placed?",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    PdfImportPosition.entries.forEach { pos ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    pendingPdfUri = null
                                    viewModel.importPdf(context, pdfUri, pos)
                                }
                                .testTag("pdf_pos_${pos.name.lowercase()}"),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.35f))
                        ) {
                            Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                                Text(pos.label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                Text(pos.subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { pendingPdfUri = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
