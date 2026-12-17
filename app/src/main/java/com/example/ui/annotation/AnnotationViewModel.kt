package com.example.ui.annotation

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.ClipboardClipEntity
import com.example.data.local.LocalWorkspaceRepository
import com.example.data.local.WorkspacePreferences
import com.example.data.local.WorkspaceSettingsState
import com.example.data.model.*
import com.example.data.remote.AiAssistantRepository
import com.example.data.remote.AiAssistantUiState
import com.example.data.remote.AiStudyAction
import com.example.data.remote.CloudRepository
import com.example.ui.theme.PresetColors
import com.example.ui.theme.PresetThicknesses
import com.example.util.AudioRecorderManager
import com.example.util.DocumentImporter
import com.example.util.ScientificCalculator
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

enum class WorkspacePanel {
    NONE,
    PEN_SETTINGS,
    HIGHLIGHTER_SETTINGS,
    ERASER_SETTINGS,
    LASSO_SETTINGS,
    SHAPES_PICKER,
    TEXT_FORMAT,
    VIDEO_BOOKMARKS,
    CLIPBOARD_STORER,
    GEOMETRY_BOX,
    LASER_SETTINGS,
    TIMER,
    AUDIO_RECORDER,
    TABLE_EDITOR,
    AI_ASSISTANT,
    CALCULATOR,
    MORE_MENU,
    QUICK_SWITCH,
    PAGES_MANAGER,
    TEMPLATES_PICKER,
    SETTINGS,
    PREMIUM_UPSELL,
    THICKNESS_CUSTOMIZER,
    COLOR_PICKER,
    PAGE_MARGINS,
    TAPE_SETTINGS
}

enum class PdfImportPosition(val label: String, val subtitle: String) {
    AT_CURRENT("At current page", "Insert right after the page you are viewing"),
    BEFORE_CURRENT("Before current page", "Insert immediately before this page"),
    AT_FIRST("At first page", "Prepend to the beginning of the notebook"),
    AT_LAST("At last page", "Append to the end of the notebook")
}

data class ScreenshotCapturePayload(
    val pageIndex: Int,
    val docLeft: Float,
    val docTop: Float,
    val docRight: Float,
    val docBottom: Float,
    val includeBackground: Boolean = true
)

data class LassoOcrState(
    val isVisible: Boolean = false,
    val uiState: AiAssistantUiState = AiAssistantUiState.Idle,
    val targetPageIndex: Int = 0,
    val targetLeft: Float = 80f,
    val targetTop: Float = 120f
)

typealias ColorPickerTarget = com.example.data.model.ColorPickerTarget

private data class CopiedCanvasBuffer(
    val strokes: List<CanvasStroke> = emptyList(),
    val shapes: List<CanvasShape> = emptyList(),
    val textBoxes: List<CanvasTextBox> = emptyList(),
    val images: List<CanvasImageItem> = emptyList(),
    val tapes: List<CanvasTapeItem> = emptyList()
) {
    val totalCount: Int get() = strokes.size + shapes.size + textBoxes.size + images.size + tapes.size
}

data class AnnotationUiState(
    val notebook: NotebookDocument? = null,
    val recentNotebooks: List<NotebookDocument> = emptyList(),
    val clipboardClips: List<ClipboardClipEntity> = emptyList(),
    val clipboardSnippets: List<ClipboardSnippet> = emptyList(),
    val settings: WorkspaceSettingsState = WorkspaceSettingsState(),
    val activePageIndex: Int = 0,
    val activeTool: ToolType = ToolType.PEN,
    val previousInkTool: ToolType = ToolType.PEN,
    val penVariant: PenVariant = PenVariant.FOUNTAIN,
    val penOpacity: Float = 1f,
    val strokeStabilization: Float = 0.35f,
    val pressureSensitive: Boolean = true,
    val highlighterTip: HighlighterTip = HighlighterTip.ROUND,
    val highlighterOpacity: Float = 0.36f,
    val highlighterStraightMode: HighlighterStraightMode = HighlighterStraightMode.HOLD_TO_DRAW,
    val highlighterStraightLine: Boolean = false,
    val eraserMode: EraserMode = EraserMode.STROKE,
    val eraserSize: Float = 28f,
    val eraseLockedObjects: Boolean = false,
    val eraseInkStrokes: Boolean = true,
    val eraseHighlighterOnly: Boolean = false,
    val eraseShapes: Boolean = true,
    val autoSwitchBackToPreviousTool: Boolean = false,
    val eraserPresetSizes: List<Float> = listOf(14f, 28f, 48f),
    val tapeDrawMode: TapeDrawMode = TapeDrawMode.FREE_STRIP,
    val tapePattern: TapePattern = TapePattern.SOLID,
    val tapeThickness: Float = 34f,
    val tapeColorArgb: Long = 0xFF38BDF8L,
    val lassoMode: LassoMode = LassoMode.FREEHAND,
    val lassoConfig: LassoConfig = LassoConfig(),
    val selectedShapeKind: ShapeKind = ShapeKind.RECTANGLE,
    val shapeFilled: Boolean = false,
    val shapeLineType: PenLineType = PenLineType.SOLID,
    val shapeCornerRadiusRatio: Float = 0f,
    val shapePointCount: Int = 6,
    val shapeOriginXRatio: Float = 0.5f,
    val shapeOriginYRatio: Float = 0.5f,
    val shapeShow3dHiddenEdges: Boolean = true,
    val shapeFillOpacity: Float = 0.22f,
    val shapeStartHeadType: LineHeadType = LineHeadType.NONE,
    val shapeEndHeadType: LineHeadType = LineHeadType.NONE,
    val shapeStarInnerRadiusRatio: Float = 0.42f,
    val shapeKeepAspectRatio: Boolean = false,
    val shapeStudioAdvancedMode: Boolean = false,
    val shapeStudioCategory: ShapeCategory = ShapeCategory.BASIC,
    val laserMode: LaserMode = LaserMode.POINTER,
    val laserColorArgb: Long = 0xFFF43F5EL,
    val laserSizePx: Float = 8f,
    val laserFadeDurationMs: Long = 2400L,
    val inputMode: InputMode = InputMode.FINGER,
    val activeColorArgb: Long = PresetColors.first(),
    val activeToolbarColors: List<Long> = PresetColors,
    val activeToolbarSlot: Int = 0,
    val activeColourCollectionId: String? = null,
    val activeThickness: Float = PresetThicknesses[1],
    val activeThicknessSlot: Int = 1,
    val isToolbarCollapsed: Boolean = false,
    val activePanel: WorkspacePanel = WorkspacePanel.NONE,
    val colorPickerReturnPanel: WorkspacePanel = WorkspacePanel.NONE,
    val colorPickerTarget: ColorPickerTarget = ColorPickerTarget.ACTIVE_TOOL,
    val geometryInstrument: GeometryInstrument = GeometryInstrument.NONE,
    val selectedShapeId: String? = null,
    val selectedTextBoxId: String? = null,
    val selectedImageId: String? = null,
    val selectedVideoId: String? = null,
    val selectedTableId: String? = null,
    val selectedTapeId: String? = null,
    val lassoSelectedStrokeIds: Set<String> = emptySet(),
    val lassoSelectedShapeIds: Set<String> = emptySet(),
    val lassoSelectedTextBoxIds: Set<String> = emptySet(),
    val lassoSelectedImageIds: Set<String> = emptySet(),
    val lassoSelectedTapeIds: Set<String> = emptySet(),
    val lassoSelectionPageIndex: Int? = null,
    val lassoKeepAspectRatio: Boolean = true,
    val hasCopiedCanvasSelection: Boolean = false,
    val pendingScreenshotCapture: ScreenshotCapturePayload? = null,
    val lassoOcrState: LassoOcrState = LassoOcrState(),
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isStopwatch: Boolean = false,
    val timerRunning: Boolean = false,
    val timerPresetMinutes: Int = 25,
    val timerRemainingMs: Long = 25L * 60L * 1000L,
    val stopwatchElapsedMs: Long = 0L,
    val isRecordingAudio: Boolean = false,
    val isRecordingPaused: Boolean = false,
    val activeRecordingSessionId: String? = null,
    val recordingElapsedMs: Long = 0L,
    val activeRecordingBookmarks: List<AudioBookmark> = emptyList(),
    val waveformAmplitudes: List<Float> = emptyList(),
    val playingAudioId: String? = null,
    val activePlaybackSessionId: String? = null,
    val isPlaybackPlaying: Boolean = false,
    val currentPlaybackMs: Long = 0L,
    val playbackDurationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val tapInkToSeekEnabled: Boolean = true,
    val aiState: AiAssistantUiState = AiAssistantUiState.Idle,
    val calcExpression: String = "",
    val calcResult: String = "0",
    val calcDegrees: Boolean = true,
    val calcHistory: List<String> = emptyList(),
    val statusMessage: String? = null,
    val textFontChoice: TextFontChoice = TextFontChoice.SANS,
    val textFontSizeSp: Float = 18f,
    val textBold: Boolean = false,
    val textItalic: Boolean = false,
    val textUnderline: Boolean = false,
    val textStrikethrough: Boolean = false,
    val textAlignment: TextAlignMode = TextAlignMode.LEFT,
    val isViewportLocked: Boolean = false,
    val isQuickPointerActive: Boolean = false,
    val hasHardwarePressureDetected: Boolean = false
) {
    val activePage: NotebookPage?
        get() = notebook?.pages?.getOrNull(activePageIndex)

    val totalLassoSelectedCount: Int
        get() = lassoSelectedStrokeIds.size +
            lassoSelectedShapeIds.size +
            lassoSelectedTextBoxIds.size +
            lassoSelectedImageIds.size +
            lassoSelectedTapeIds.size

    val hasLassoSelection: Boolean
        get() = totalLassoSelectedCount > 0
}

class AnnotationViewModel(
    private val notebookId: String,
    private val localRepo: LocalWorkspaceRepository,
    private val preferences: WorkspacePreferences,
    private val cloudRepo: CloudRepository,
    private val aiRepo: AiAssistantRepository,
    private val audioManager: AudioRecorderManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(AnnotationUiState())
    val uiState: StateFlow<AnnotationUiState> = _uiState.asStateFlow()

    private val undoStacks = mutableMapOf<String, ArrayDeque<NotebookPage>>()
    private val redoStacks = mutableMapOf<String, ArrayDeque<NotebookPage>>()

    private var copiedTextBuffer: String? = null
    private var copiedCanvasBuffer = CopiedCanvasBuffer()
    private var timerJob: Job? = null
    private var recordingJob: Job? = null
    private var playbackJob: Job? = null
    private var saveJob: Job? = null
    private var aiJob: Job? = null
    private var ocrJob: Job? = null
    private var recordingActiveAccumulatedMs: Long = 0L
    private var recordingSegmentStartElapsedMs: Long = 0L

    init {
        loadNotebook(notebookId)
        viewModelScope.launch {
            localRepo.notebooks.collect { list ->
                _uiState.update { it.copy(recentNotebooks = list) }
            }
        }
        viewModelScope.launch {
            localRepo.clipboardClips.collect { clips ->
                val mapped = clips.map {
                    ClipboardSnippet(
                        id = it.id,
                        text = it.text,
                        imageUri = it.imageUri,
                        isPinned = it.isPinned,
                        createdAtMs = it.createdAtMs
                    )
                }
                _uiState.update { it.copy(clipboardClips = clips, clipboardSnippets = mapped) }
            }
        }
        viewModelScope.launch {
            preferences.settingsFlow.collect { prefs ->
                _uiState.update { state ->
                    val palette = prefs.activeToolbarColors.takeIf { it.size == 5 } ?: PresetColors
                    val matchedSlot = palette.indexOf(state.activeColorArgb)
                    state.copy(
                        settings = prefs,
                        pressureSensitive = prefs.pressureSensitivityEnabled,
                        activeToolbarColors = palette,
                        activeColourCollectionId = prefs.activeColourCollectionId,
                        activeToolbarSlot = if (matchedSlot >= 0) matchedSlot else state.activeToolbarSlot.coerceIn(0, 4)
                    )
                }
            }
        }
    }

    fun loadNotebook(id: String) {
        viewModelScope.launch {
            localRepo.ensureSeededIfEmpty()
            val fetched = localRepo.getNotebook(id) ?: localRepo.createNotebook("Quick Study Note", PaperTemplate.BLANK)
            val now = System.currentTimeMillis()
            val doc = fetched.copy(lastOpenedAtMs = now)
            localRepo.saveNotebook(doc)
            val prefs = preferences.settingsFlow.first()
            val variant = _uiState.value.penVariant
            val penCfg = prefs.penConfigs[variant] ?: PenInstrumentConfig.defaultFor(variant)
            _uiState.update {
                it.copy(
                    notebook = doc,
                    activePageIndex = 0,
                    inputMode = prefs.defaultInputMode,
                    activeThickness = penCfg.size,
                    penOpacity = penCfg.opacity,
                    strokeStabilization = penCfg.stabilization,
                    activeColorArgb = penCfg.colorArgb,
                    eraserMode = prefs.eraserMode,
                    eraserSize = prefs.eraserSize,
                    eraseLockedObjects = prefs.eraseLockedObjects,
                    eraseInkStrokes = prefs.eraseInkStrokes,
                    eraseHighlighterOnly = prefs.eraseHighlighterOnly,
                    eraseShapes = prefs.eraseShapes,
                    autoSwitchBackToPreviousTool = prefs.autoSwitchBackToPreviousTool,
                    eraserPresetSizes = prefs.eraserPresetSizes,
                    tapeDrawMode = prefs.tapeDrawMode,
                    tapePattern = prefs.tapePattern,
                    tapeThickness = prefs.tapeThickness,
                    tapeColorArgb = prefs.tapeColorArgb,
                    activePanel = WorkspacePanel.NONE,
                    selectedShapeId = null,
                    selectedTextBoxId = null,
                    selectedImageId = null,
                    selectedTableId = null,
                    lassoSelectedStrokeIds = emptySet(),
                    lassoSelectedShapeIds = emptySet(),
                    lassoSelectedTextBoxIds = emptySet(),
                    lassoSelectedImageIds = emptySet(),
                    lassoSelectedTapeIds = emptySet(),
                    lassoSelectionPageIndex = null,
                    pendingScreenshotCapture = null,
                    lassoOcrState = LassoOcrState()
                )
            }
            refreshUndoRedoFlags()
        }
    }

    fun switchNotebook(id: String) {
        if (_uiState.value.isRecordingAudio) {
            stopAndSaveAudioRecording()
        }
        stopAudioPlayback()
        saveNow()
        loadNotebook(id)
    }

    fun selectTool(tool: ToolType) {
        val current = _uiState.value
        val nextPanel = if (current.activeTool == tool) {
            when (tool) {
                ToolType.PEN -> togglePanel(WorkspacePanel.PEN_SETTINGS)
                ToolType.HIGHLIGHTER -> togglePanel(WorkspacePanel.HIGHLIGHTER_SETTINGS)
                ToolType.ERASER -> togglePanel(WorkspacePanel.ERASER_SETTINGS)
                ToolType.LASSO -> togglePanel(WorkspacePanel.LASSO_SETTINGS)
                ToolType.SHAPES -> togglePanel(WorkspacePanel.SHAPES_PICKER)
                ToolType.TEXT -> togglePanel(WorkspacePanel.TEXT_FORMAT)
                ToolType.LASER -> togglePanel(WorkspacePanel.LASER_SETTINGS)
                ToolType.TAPE -> togglePanel(WorkspacePanel.TAPE_SETTINGS)
            }
        } else {
            if (tool == ToolType.SHAPES) WorkspacePanel.SHAPES_PICKER
            else if (tool == ToolType.TEXT) WorkspacePanel.TEXT_FORMAT
            else WorkspacePanel.NONE
        }
        _uiState.update {
            val clearLasso = tool != ToolType.LASSO
            val nextPreviousInk = if (tool == ToolType.PEN || tool == ToolType.HIGHLIGHTER) tool else it.previousInkTool
            it.copy(
                activeTool = tool,
                previousInkTool = nextPreviousInk,
                activePanel = nextPanel,
                selectedShapeId = null,
                lassoSelectedStrokeIds = if (clearLasso) emptySet() else it.lassoSelectedStrokeIds,
                lassoSelectedShapeIds = if (clearLasso) emptySet() else it.lassoSelectedShapeIds,
                lassoSelectedTextBoxIds = if (clearLasso) emptySet() else it.lassoSelectedTextBoxIds,
                lassoSelectedImageIds = if (clearLasso) emptySet() else it.lassoSelectedImageIds,
                lassoSelectedTapeIds = if (clearLasso) emptySet() else it.lassoSelectedTapeIds,
                lassoSelectionPageIndex = if (clearLasso) null else it.lassoSelectionPageIndex,
                lassoOcrState = if (clearLasso) LassoOcrState() else it.lassoOcrState
            )
        }
    }

    private fun togglePanel(panel: WorkspacePanel): WorkspacePanel {
        return if (_uiState.value.activePanel == panel) WorkspacePanel.NONE else panel
    }

    fun openPanel(panel: WorkspacePanel) {
        _uiState.update {
            it.copy(
                activePanel = if (it.activePanel == panel) WorkspacePanel.NONE else panel,
                colorPickerReturnPanel = WorkspacePanel.NONE,
                colorPickerTarget = ColorPickerTarget.ACTIVE_TOOL
            )
        }
    }

    fun closePanel() {
        _uiState.update {
            it.copy(
                activePanel = WorkspacePanel.NONE,
                colorPickerReturnPanel = WorkspacePanel.NONE,
                colorPickerTarget = ColorPickerTarget.ACTIVE_TOOL
            )
        }
    }

    fun openColorPicker(
        target: ColorPickerTarget = ColorPickerTarget.ACTIVE_TOOL,
        returnToPanel: WorkspacePanel = WorkspacePanel.NONE
    ) {
        _uiState.update {
            it.copy(
                activePanel = WorkspacePanel.COLOR_PICKER,
                colorPickerTarget = target,
                colorPickerReturnPanel = returnToPanel
            )
        }
    }

    fun closeColorPicker() {
        _uiState.update {
            val back = it.colorPickerReturnPanel.takeIf { p -> p != WorkspacePanel.COLOR_PICKER } ?: WorkspacePanel.NONE
            it.copy(
                activePanel = back,
                colorPickerReturnPanel = WorkspacePanel.NONE,
                colorPickerTarget = ColorPickerTarget.ACTIVE_TOOL
            )
        }
    }

    fun applyPickedColor(colorArgb: Long, closeAfterApply: Boolean = false) {
        val current = _uiState.value
        val selId = current.selectedShapeId
        when (current.colorPickerTarget) {
            ColorPickerTarget.SHAPE_BORDER -> {
                if (selId != null) {
                    updateShapeColor(selId, colorArgb)
                } else {
                    selectAndRememberColor(colorArgb)
                }
            }
            ColorPickerTarget.SHAPE_FILL -> {
                if (selId != null) {
                    setShapeFillColor(selId, colorArgb)
                } else {
                    selectAndRememberColor(colorArgb)
                }
            }
            ColorPickerTarget.LASER_COLOR -> {
                _uiState.update { it.copy(laserColorArgb = colorArgb, activeTool = ToolType.LASER) }
                viewModelScope.launch { preferences.addRecentColor(colorArgb) }
            }
            ColorPickerTarget.ACTIVE_TOOL -> {
                selectAndRememberColor(colorArgb)
                if (selId != null && current.colorPickerReturnPanel == WorkspacePanel.SHAPES_PICKER) {
                    updateShapeColor(selId, colorArgb)
                }
            }
        }
        if (closeAfterApply) {
            closeColorPicker()
        }
    }

    fun applyEyedropperSample(colorArgb: Long) {
        applyPickedColor(colorArgb, closeAfterApply = false)
        _uiState.update { it.copy(activePanel = WorkspacePanel.COLOR_PICKER) }
    }

    fun setColor(colorArgb: Long) {
        val current = _uiState.value
        val matchedSlot = current.activeToolbarColors.indexOf(colorArgb)
        if (current.activeTool == ToolType.PEN) {
            val cfg = current.settings.penConfigs[current.penVariant]
                ?: PenInstrumentConfig.defaultFor(current.penVariant)
            updateActivePenConfig(cfg.copy(colorArgb = colorArgb))
            if (matchedSlot >= 0) {
                _uiState.update { it.copy(activeToolbarSlot = matchedSlot) }
            }
        } else if (current.activeTool == ToolType.TAPE) {
            setTapeColor(colorArgb)
            if (matchedSlot >= 0) {
                _uiState.update { it.copy(activeToolbarSlot = matchedSlot) }
            }
        } else {
            _uiState.update {
                it.copy(
                    activeColorArgb = colorArgb,
                    activeToolbarSlot = if (matchedSlot >= 0) matchedSlot else it.activeToolbarSlot
                )
            }
        }
    }

    fun selectToolbarColor(slotIndex: Int, colorArgb: Long) {
        val idx = slotIndex.coerceIn(0, 4)
        _uiState.update { it.copy(activeToolbarSlot = idx) }
        selectAndRememberColor(colorArgb, replaceActiveSlotIfMissing = false)
    }

    fun selectAndRememberColor(colorArgb: Long, replaceActiveSlotIfMissing: Boolean = true) {
        val current = _uiState.value
        val existingIdx = current.activeToolbarColors.indexOf(colorArgb)
        setColor(colorArgb)
        if (existingIdx >= 0) {
            _uiState.update { it.copy(activeToolbarSlot = existingIdx) }
        } else if (replaceActiveSlotIfMissing) {
            val slot = current.activeToolbarSlot.coerceIn(0, 4)
            val updatedPalette = current.activeToolbarColors.toMutableList().apply {
                if (size == 5) set(slot, colorArgb)
            }
            _uiState.update {
                it.copy(
                    activeToolbarColors = updatedPalette,
                    activeToolbarSlot = slot,
                    activeColourCollectionId = null
                )
            }
            viewModelScope.launch { preferences.setActiveToolbarPalette(updatedPalette, null) }
        }
        viewModelScope.launch { preferences.addRecentColor(colorArgb) }
    }

    fun applyColourCollection(collectionId: String, colors: List<Long>, selectedColorArgb: Long) {
        val five = colors.take(5)
        if (five.size < 5) return
        val slot = five.indexOf(selectedColorArgb).let { if (it >= 0) it else 0 }
        val chosenColor = five[slot]
        _uiState.update {
            it.copy(
                activeToolbarColors = five,
                activeToolbarSlot = slot,
                activeColourCollectionId = collectionId,
                activeColorArgb = chosenColor
            )
        }
        setColor(chosenColor)
        viewModelScope.launch {
            preferences.setActiveToolbarPalette(five, collectionId)
            preferences.addRecentColor(chosenColor)
        }
    }

    fun toggleFavouriteColor(colorArgb: Long) {
        _uiState.update { state ->
            val current = state.settings.favouriteColors
            val updated = if (colorArgb in current) current - colorArgb else (listOf(colorArgb) + current).take(12)
            state.copy(settings = state.settings.copy(favouriteColors = updated))
        }
        viewModelScope.launch { preferences.toggleFavouriteColor(colorArgb) }
    }

    fun toggleFavouriteCollection(collectionId: String) {
        _uiState.update { state ->
            val current = state.settings.favouriteCollectionIds
            val updated = if (collectionId in current) current - collectionId else current + collectionId
            state.copy(settings = state.settings.copy(favouriteCollectionIds = updated))
        }
        viewModelScope.launch { preferences.toggleFavouriteCollection(collectionId) }
    }

    fun clearRecentColors() {
        _uiState.update { state ->
            state.copy(settings = state.settings.copy(recentColors = emptyList()))
        }
        viewModelScope.launch { preferences.clearRecentColors() }
    }

    fun setThickness(thickness: Float) {
        _uiState.update { it.copy(activeThickness = thickness) }
    }

    fun selectThicknessPreset(slotIndex: Int) {
        val idx = slotIndex.coerceIn(0, 2)
        val current = _uiState.value
        val width = current.settings.customThicknesses.getOrNull(idx) ?: PresetThicknesses[idx]
        val openCustomizer = current.activeThicknessSlot == idx
        _uiState.update {
            it.copy(
                activeThicknessSlot = idx,
                activeThickness = width,
                activePanel = if (openCustomizer) togglePanel(WorkspacePanel.THICKNESS_CUSTOMIZER) else WorkspacePanel.NONE
            )
        }
    }

    fun customizeThicknessSlot(slotIndex: Int, widthPx: Float) {
        val idx = slotIndex.coerceIn(0, 2)
        val clamped = widthPx.coerceIn(1f, 32f)
        _uiState.update { it.copy(activeThicknessSlot = idx, activeThickness = clamped) }
        viewModelScope.launch { preferences.setCustomThickness(idx, clamped) }
    }

    fun toggleInputMode() {
        _uiState.update {
            val next = if (it.inputMode == InputMode.STYLUS) InputMode.FINGER else InputMode.STYLUS
            it.copy(inputMode = next, statusMessage = "${next.label} input active")
        }
    }

    fun setInputMode(mode: InputMode) {
        _uiState.update { it.copy(inputMode = mode) }
    }

    fun toggleToolbarCollapsed() {
        _uiState.update {
            it.copy(
                isToolbarCollapsed = !it.isToolbarCollapsed,
                activePanel = WorkspacePanel.NONE
            )
        }
    }

    fun toggleViewportLock() {
        _uiState.update {
            val next = !it.isViewportLocked
            it.copy(
                isViewportLocked = next,
                statusMessage = if (next) "Zoom locked (scrolling enabled)" else "Zoom unlocked"
            )
        }
    }

    fun toggleQuickPointer() {
        _uiState.update {
            val next = !it.isQuickPointerActive
            it.copy(
                isQuickPointerActive = next,
                statusMessage = if (next) "Pointer active (tap/drag to point)" else "Pointer off"
            )
        }
    }

    fun reportHardwarePressureDetected(detected: Boolean) {
        if (detected && !_uiState.value.hasHardwarePressureDetected) {
            _uiState.update { it.copy(hasHardwarePressureDetected = true) }
        }
    }

    fun setPenVariant(variant: PenVariant) {
        val current = _uiState.value
        val prefs = current.settings
        val cfg = prefs.penConfigs[variant] ?: PenInstrumentConfig.defaultFor(variant)
        val matchedSlot = current.activeToolbarColors.indexOf(cfg.colorArgb)
        _uiState.update {
            it.copy(
                penVariant = variant,
                activeThickness = cfg.size,
                penOpacity = cfg.opacity,
                strokeStabilization = cfg.stabilization,
                activeColorArgb = cfg.colorArgb,
                activeToolbarSlot = if (matchedSlot >= 0) matchedSlot else it.activeToolbarSlot
            )
        }
    }

    fun updateActivePenConfig(config: PenInstrumentConfig) {
        val variant = _uiState.value.penVariant
        _uiState.update { state ->
            val updatedMap = state.settings.penConfigs.toMutableMap().apply { put(variant, config) }
            val matchedSlot = state.activeToolbarColors.indexOf(config.colorArgb)
            state.copy(
                activeThickness = config.size,
                penOpacity = config.opacity,
                strokeStabilization = config.stabilization,
                activeColorArgb = config.colorArgb,
                activeToolbarSlot = if (matchedSlot >= 0) matchedSlot else state.activeToolbarSlot,
                settings = state.settings.copy(penConfigs = updatedMap)
            )
        }
        viewModelScope.launch { preferences.setPenConfig(variant, config) }
    }

    fun resetActivePenConfig() {
        val variant = _uiState.value.penVariant
        val def = PenInstrumentConfig.defaultFor(variant)
        updateActivePenConfig(def)
        viewModelScope.launch { preferences.resetPenConfig(variant) }
    }

    fun setPenOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.15f, 1f)
        val cfg = _uiState.value.settings.penConfigs[_uiState.value.penVariant]
            ?: PenInstrumentConfig.defaultFor(_uiState.value.penVariant)
        updateActivePenConfig(cfg.copy(opacity = clamped))
    }

    fun setStrokeStabilization(value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        val cfg = _uiState.value.settings.penConfigs[_uiState.value.penVariant]
            ?: PenInstrumentConfig.defaultFor(_uiState.value.penVariant)
        updateActivePenConfig(cfg.copy(stabilization = clamped))
    }

    fun setPressureSensitive(enabled: Boolean) {
        _uiState.update { it.copy(pressureSensitive = enabled) }
        viewModelScope.launch { preferences.setPressureSensitivity(enabled) }
    }

    fun setHighlighterTip(tip: HighlighterTip) {
        _uiState.update { it.copy(highlighterTip = tip) }
    }

    fun setHighlighterOpacity(opacity: Float) {
        _uiState.update { it.copy(highlighterOpacity = opacity.coerceIn(0.15f, 0.75f)) }
    }

    fun setHighlighterStraightMode(mode: HighlighterStraightMode) {
        _uiState.update {
            it.copy(
                highlighterStraightMode = mode,
                highlighterStraightLine = mode == HighlighterStraightMode.ALWAYS_STRAIGHT
            )
        }
    }

    fun setHighlighterStraightLine(enabled: Boolean) {
        _uiState.update {
            it.copy(
                highlighterStraightLine = enabled,
                highlighterStraightMode = if (enabled) HighlighterStraightMode.ALWAYS_STRAIGHT else HighlighterStraightMode.HOLD_TO_DRAW
            )
        }
    }

    fun setEraserMode(mode: EraserMode) {
        _uiState.update { it.copy(eraserMode = mode) }
        viewModelScope.launch { preferences.setEraserMode(mode) }
    }

    fun setEraserSize(size: Float) {
        val clamped = size.coerceIn(10f, 72f)
        _uiState.update { it.copy(eraserSize = clamped) }
        viewModelScope.launch { preferences.setEraserSize(clamped) }
    }

    fun setEraseLockedObjects(enabled: Boolean) {
        _uiState.update { it.copy(eraseLockedObjects = enabled) }
        viewModelScope.launch { preferences.setEraseLockedObjects(enabled) }
    }

    fun setEraseInkStrokes(enabled: Boolean) {
        _uiState.update { it.copy(eraseInkStrokes = enabled) }
        viewModelScope.launch { preferences.setEraseInkStrokes(enabled) }
    }

    fun setEraseHighlighterOnly(enabled: Boolean) {
        _uiState.update { it.copy(eraseHighlighterOnly = enabled) }
        viewModelScope.launch { preferences.setEraseHighlighterOnly(enabled) }
    }

    fun setEraseShapes(enabled: Boolean) {
        _uiState.update { it.copy(eraseShapes = enabled) }
        viewModelScope.launch { preferences.setEraseShapes(enabled) }
    }

    fun setAutoSwitchBackToPreviousTool(enabled: Boolean) {
        _uiState.update { it.copy(autoSwitchBackToPreviousTool = enabled) }
        viewModelScope.launch { preferences.setAutoSwitchBackToPreviousTool(enabled) }
    }

    fun restorePreviousInkToolAfterErase() {
        val s = _uiState.value
        if (s.activeTool == ToolType.ERASER && s.autoSwitchBackToPreviousTool) {
            val target = if (s.previousInkTool == ToolType.HIGHLIGHTER) ToolType.HIGHLIGHTER else ToolType.PEN
            _uiState.update {
                it.copy(
                    activeTool = target,
                    activePanel = WorkspacePanel.NONE
                )
            }
        }
    }

    fun setTapeDrawMode(mode: TapeDrawMode) {
        _uiState.update { it.copy(tapeDrawMode = mode) }
        viewModelScope.launch { preferences.setTapeDrawMode(mode) }
    }

    fun setTapePattern(pattern: TapePattern) {
        _uiState.update { it.copy(tapePattern = pattern) }
        viewModelScope.launch { preferences.setTapePattern(pattern) }
    }

    fun setTapeThickness(thickness: Float) {
        val clamped = thickness.coerceIn(16f, 84f)
        _uiState.update { it.copy(tapeThickness = clamped) }
        viewModelScope.launch { preferences.setTapeThickness(clamped) }
    }

    fun setTapeColor(colorArgb: Long) {
        _uiState.update { it.copy(tapeColorArgb = colorArgb) }
        viewModelScope.launch { preferences.setTapeColorArgb(colorArgb) }
    }

    fun setLassoMode(mode: LassoMode) {
        _uiState.update {
            it.copy(
                lassoMode = mode,
                lassoConfig = it.lassoConfig.copy(mode = mode)
            )
        }
    }

    fun updateLassoConfig(transform: (LassoConfig) -> LassoConfig) {
        _uiState.update { state ->
            val next = transform(state.lassoConfig)
            state.copy(
                lassoMode = next.mode,
                lassoConfig = next
            )
        }
    }

    fun setShapeKind(kind: ShapeKind) {
        _uiState.update { state ->
            val defaultPts = when (kind) {
                ShapeKind.PENTAGON -> 5
                ShapeKind.HEXAGON -> 6
                ShapeKind.HEPTAGON -> 7
                ShapeKind.OCTAGON -> 8
                ShapeKind.DECAGON -> 10
                ShapeKind.STAR -> 5
                ShapeKind.CUSTOM_POLYGON -> state.shapePointCount.coerceIn(3, 72)
                ShapeKind.CUSTOM_STAR -> state.shapePointCount.coerceIn(3, 36)
                else -> state.shapePointCount
            }
            val defaultRadius = when (kind) {
                ShapeKind.ROUND_RECTANGLE -> maxOf(state.shapeCornerRadiusRatio, 0.24f)
                else -> state.shapeCornerRadiusRatio
            }
            val defaultLineType = when (kind) {
                ShapeKind.DASH_LINE -> PenLineType.DASHED
                ShapeKind.DOTTED_LINE -> PenLineType.DOTTED
                else -> state.shapeLineType
            }
            val (ox, oy) = when (kind) {
                ShapeKind.LEFT_HAND_COORDINATE -> 0.16f to 0.84f
                ShapeKind.COORDINATE_AXIS_3D -> 0.333f to 0.667f
                ShapeKind.COORDINATE_AXIS_2D,
                ShapeKind.RECTANGULAR_COORDINATE -> 0.5f to 0.5f
                else -> state.shapeOriginXRatio to state.shapeOriginYRatio
            }
            val (sHead, eHead) = when (kind) {
                ShapeKind.ARROW, ShapeKind.CURVY_ARROW, ShapeKind.ELBOW_CONNECTOR ->
                    LineHeadType.NONE to LineHeadType.ARROW
                ShapeKind.BIDIRECTIONAL_ARROW, ShapeKind.BIDIRECTIONAL_CURVY_ARROW ->
                    LineHeadType.ARROW to LineHeadType.ARROW
                else -> LineHeadType.NONE to LineHeadType.NONE
            }
            state.copy(
                selectedShapeKind = kind,
                activeTool = ToolType.SHAPES,
                shapePointCount = defaultPts,
                shapeCornerRadiusRatio = defaultRadius,
                shapeLineType = defaultLineType,
                shapeOriginXRatio = ox,
                shapeOriginYRatio = oy,
                shapeStartHeadType = sHead,
                shapeEndHeadType = eHead,
                shapeStudioCategory = if (kind.category != ShapeCategory.FAVORITES) kind.category else state.shapeStudioCategory
            )
        }
    }

    fun applyThicknessToSelectionOrTool(thickness: Float) {
        val clamped = thickness.coerceIn(1f, 24f)
        _uiState.update { it.copy(activeThickness = clamped) }
        val selId = _uiState.value.selectedShapeId ?: return
        setShapeStrokeWidth(selId, clamped)
    }

    fun setShapeFilled(filled: Boolean) {
        _uiState.update { it.copy(shapeFilled = filled) }
        val selId = _uiState.value.selectedShapeId ?: return
        updateSelectedShapeGeometry(id = selId, filled = filled)
    }

    fun setShapeStudioMode(advanced: Boolean) {
        _uiState.update { it.copy(shapeStudioAdvancedMode = advanced) }
    }

    fun setShapeStudioCategory(category: ShapeCategory) {
        _uiState.update { it.copy(shapeStudioCategory = category) }
    }

    fun setShapeLineType(lineType: PenLineType) {
        _uiState.update { it.copy(shapeLineType = lineType) }
        val selId = _uiState.value.selectedShapeId ?: return
        updateSelectedShapeGeometry(id = selId, lineType = lineType)
    }

    fun setShapeCornerRadiusRatio(ratio: Float) {
        val clamped = ratio.coerceIn(0f, 1f)
        _uiState.update { it.copy(shapeCornerRadiusRatio = clamped) }
        val selId = _uiState.value.selectedShapeId ?: return
        updateSelectedShapeGeometry(id = selId, cornerRadiusRatio = clamped)
    }

    fun setShapePointCount(count: Int) {
        val clamped = count.coerceIn(3, 72)
        _uiState.update { it.copy(shapePointCount = clamped) }
        val selId = _uiState.value.selectedShapeId ?: return
        updateSelectedShapeGeometry(id = selId, pointCount = clamped)
    }

    fun setShapeOriginRatios(xRatio: Float, yRatio: Float) {
        val cx = xRatio.coerceIn(0.08f, 0.92f)
        val cy = yRatio.coerceIn(0.08f, 0.92f)
        _uiState.update { it.copy(shapeOriginXRatio = cx, shapeOriginYRatio = cy) }
        val selId = _uiState.value.selectedShapeId ?: return
        updateSelectedShapeGeometry(id = selId, originXRatio = cx, originYRatio = cy)
    }

    fun setShapeShow3dHiddenEdges(show: Boolean) {
        _uiState.update { it.copy(shapeShow3dHiddenEdges = show) }
        val selId = _uiState.value.selectedShapeId ?: return
        updateSelectedShapeGeometry(id = selId, show3dHiddenEdges = show)
    }

    fun setShapeFillOpacity(opacity: Float) {
        val clamped = opacity.coerceIn(0.05f, 0.85f)
        _uiState.update { it.copy(shapeFillOpacity = clamped) }
        val selId = _uiState.value.selectedShapeId ?: return
        updateSelectedShapeGeometry(id = selId, fillOpacity = clamped)
    }

    fun updateSelectedShapeGeometry(
        id: String,
        pointCount: Int? = null,
        cornerRadiusRatio: Float? = null,
        lineType: PenLineType? = null,
        originXRatio: Float? = null,
        originYRatio: Float? = null,
        show3dHiddenEdges: Boolean? = null,
        fillOpacity: Float? = null,
        filled: Boolean? = null,
        startHeadType: LineHeadType? = null,
        endHeadType: LineHeadType? = null,
        starInnerRadiusRatio: Float? = null
    ) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage { page ->
            page.copy(
                shapes = page.shapes.map { sh ->
                    if (sh.id == id && !sh.locked) {
                        val nextPointCount = pointCount?.coerceIn(3, 72) ?: sh.pointCount
                        val clearedVerts = if (pointCount != null && pointCount != sh.pointCount) emptyList() else sh.customVertices
                        val nextStartHead = startHeadType ?: InkEngine.resolveStartHead(sh)
                        val nextEndHead = endHeadType ?: InkEngine.resolveEndHead(sh)
                        sh.copy(
                            pointCount = nextPointCount,
                            customVertices = clearedVerts,
                            cornerRadiusRatio = cornerRadiusRatio?.coerceIn(0f, 1f) ?: sh.cornerRadiusRatio,
                            lineType = lineType ?: sh.lineType,
                            originXRatio = originXRatio?.coerceIn(0.08f, 0.92f) ?: sh.originXRatio,
                            originYRatio = originYRatio?.coerceIn(0.08f, 0.92f) ?: sh.originYRatio,
                            show3dHiddenEdges = show3dHiddenEdges ?: sh.show3dHiddenEdges,
                            fillOpacity = fillOpacity?.coerceIn(0.05f, 0.85f) ?: sh.fillOpacity,
                            filled = filled ?: sh.filled,
                            fillColorArgb = if (sh.fillColorArgb != 0L) sh.fillColorArgb else sh.colorArgb,
                            startHeadType = nextStartHead,
                            endHeadType = nextEndHead,
                            startArrowHead = nextStartHead != LineHeadType.NONE,
                            endArrowHead = nextEndHead != LineHeadType.NONE,
                            starInnerRadiusRatio = starInnerRadiusRatio?.coerceIn(0.18f, 0.78f) ?: sh.starInnerRadiusRatio
                        )
                    } else sh
                }
            )
        }
        _uiState.update { st ->
            st.copy(
                shapePointCount = pointCount?.coerceIn(3, 72) ?: st.shapePointCount,
                shapeCornerRadiusRatio = cornerRadiusRatio?.coerceIn(0f, 1f) ?: st.shapeCornerRadiusRatio,
                shapeLineType = lineType ?: st.shapeLineType,
                shapeOriginXRatio = originXRatio?.coerceIn(0.08f, 0.92f) ?: st.shapeOriginXRatio,
                shapeOriginYRatio = originYRatio?.coerceIn(0.08f, 0.92f) ?: st.shapeOriginYRatio,
                shapeShow3dHiddenEdges = show3dHiddenEdges ?: st.shapeShow3dHiddenEdges,
                shapeFillOpacity = fillOpacity?.coerceIn(0.05f, 0.85f) ?: st.shapeFillOpacity,
                shapeFilled = filled ?: st.shapeFilled,
                shapeStartHeadType = startHeadType ?: st.shapeStartHeadType,
                shapeEndHeadType = endHeadType ?: st.shapeEndHeadType,
                shapeStarInnerRadiusRatio = starInnerRadiusRatio?.coerceIn(0.18f, 0.78f) ?: st.shapeStarInnerRadiusRatio
            )
        }
    }

    fun saveCurrentShapeAsPreset(shape: CanvasShape? = null, customName: String? = null) {
        val s = _uiState.value
        val activeSelected = shape ?: s.activePage?.shapes?.firstOrNull { it.id == s.selectedShapeId }
        val kind = activeSelected?.kind ?: s.selectedShapeKind
        val pointCnt = activeSelected?.pointCount ?: s.shapePointCount
        val presetName = customName?.takeIf { it.isNotBlank() } ?: buildString {
            append(kind.label)
            if (kind == ShapeKind.CUSTOM_POLYGON || kind == ShapeKind.CUSTOM_STAR) {
                append(" ($pointCnt)")
            }
        }
        val startHead = activeSelected?.let { InkEngine.resolveStartHead(it) } ?: s.shapeStartHeadType
        val endHead = activeSelected?.let { InkEngine.resolveEndHead(it) } ?: s.shapeEndHeadType
        val preset = SavedShapePreset(
            id = "shp_${UUID.randomUUID().toString().take(8)}",
            name = presetName,
            kind = kind,
            colorArgb = activeSelected?.colorArgb ?: s.activeColorArgb,
            fillColorArgb = activeSelected?.fillColorArgb?.takeIf { (it ushr 24) > 0L } ?: (activeSelected?.colorArgb ?: s.activeColorArgb),
            filled = activeSelected?.filled ?: s.shapeFilled,
            strokeWidth = activeSelected?.strokeWidth ?: s.activeThickness,
            lineType = activeSelected?.lineType ?: s.shapeLineType,
            cornerRadiusRatio = activeSelected?.cornerRadiusRatio ?: s.shapeCornerRadiusRatio,
            pointCount = pointCnt,
            fillOpacity = activeSelected?.fillOpacity ?: s.shapeFillOpacity,
            originXRatio = activeSelected?.originXRatio ?: s.shapeOriginXRatio,
            originYRatio = activeSelected?.originYRatio ?: s.shapeOriginYRatio,
            show3dHiddenEdges = activeSelected?.show3dHiddenEdges ?: s.shapeShow3dHiddenEdges,
            startHeadType = startHead,
            endHeadType = endHead,
            starInnerRadiusRatio = activeSelected?.starInnerRadiusRatio ?: s.shapeStarInnerRadiusRatio
        )
        _uiState.update { state ->
            val updated = (listOf(preset) + state.settings.savedShapePresets.filterNot { it.id == preset.id }).take(24)
            state.copy(
                settings = state.settings.copy(savedShapePresets = updated),
                statusMessage = "Added '${preset.name}' to Shape Library"
            )
        }
        viewModelScope.launch { preferences.addSavedShapePreset(preset) }
    }

    fun applySavedShapePreset(preset: SavedShapePreset) {
        selectAndRememberColor(preset.colorArgb, replaceActiveSlotIfMissing = false)
        _uiState.update {
            it.copy(
                activeTool = ToolType.SHAPES,
                selectedShapeKind = preset.kind,
                shapeFilled = preset.filled,
                activeThickness = preset.strokeWidth,
                shapeLineType = preset.lineType,
                shapeCornerRadiusRatio = preset.cornerRadiusRatio,
                shapePointCount = preset.pointCount,
                shapeFillOpacity = preset.fillOpacity,
                shapeOriginXRatio = preset.originXRatio,
                shapeOriginYRatio = preset.originYRatio,
                shapeShow3dHiddenEdges = preset.show3dHiddenEdges,
                shapeStartHeadType = preset.startHeadType,
                shapeEndHeadType = preset.endHeadType,
                shapeStarInnerRadiusRatio = preset.starInnerRadiusRatio
            )
        }
    }

    fun deleteSavedShapePreset(id: String) {
        _uiState.update { state ->
            state.copy(
                settings = state.settings.copy(
                    savedShapePresets = state.settings.savedShapePresets.filterNot { it.id == id }
                )
            )
        }
        viewModelScope.launch { preferences.removeSavedShapePreset(id) }
    }

    fun setLaserMode(mode: LaserMode) {
        _uiState.update { it.copy(laserMode = mode, activeTool = ToolType.LASER) }
    }

    fun setLaserColor(colorArgb: Long) {
        _uiState.update { it.copy(laserColorArgb = colorArgb, activeTool = ToolType.LASER) }
    }

    fun setLaserSize(sizePx: Float) {
        _uiState.update { it.copy(laserSizePx = sizePx.coerceIn(4f, 16f), activeTool = ToolType.LASER) }
    }

    fun setLaserFadeDuration(durationMs: Long) {
        _uiState.update { it.copy(laserFadeDurationMs = durationMs.coerceIn(1500L, 5000L), activeTool = ToolType.LASER) }
    }

    fun setGeometryInstrument(instrument: GeometryInstrument) {
        _uiState.update {
            it.copy(
                geometryInstrument = if (it.geometryInstrument == instrument) GeometryInstrument.NONE else instrument,
                activePanel = WorkspacePanel.NONE
            )
        }
    }

    // --- Editable Canvas Operations with Undo/Redo ---

    private fun updateActivePage(recordUndo: Boolean = true, transform: (NotebookPage) -> NotebookPage) {
        val state = _uiState.value
        val doc = state.notebook ?: return
        val page = doc.pages.getOrNull(state.activePageIndex) ?: return
        val updatedPage = transform(page)
        if (updatedPage == page) return

        if (recordUndo) {
            val stack = undoStacks.getOrPut(page.id) { ArrayDeque() }
            if (stack.size >= 50) stack.removeFirst()
            stack.addLast(page)
            redoStacks[page.id]?.clear()
        }

        val updatedPages = doc.pages.toMutableList().apply {
            set(state.activePageIndex, updatedPage)
        }
        val updatedDoc = doc.copy(pages = updatedPages, updatedAtMs = System.currentTimeMillis())
        _uiState.update { it.copy(notebook = updatedDoc) }
        refreshUndoRedoFlags()
        scheduleSave()
    }

    fun commitStroke(
        rawPoints: List<StrokePoint>,
        isPreModeled: Boolean = false,
        forceStraightLine: Boolean = false
    ) {
        val s = _uiState.value
        if (s.isToolbarCollapsed || rawPoints.isEmpty()) return
        val straightenHighlighter = s.activeTool == ToolType.HIGHLIGHTER &&
            rawPoints.size >= 2 &&
            (forceStraightLine || s.highlighterStraightLine || s.highlighterStraightMode == HighlighterStraightMode.ALWAYS_STRAIGHT)
        val points = if (straightenHighlighter) {
            listOf(rawPoints.first(), rawPoints.last())
        } else if (isPreModeled) {
            rawPoints
        } else if (s.strokeStabilization > 0.05f && rawPoints.size >= 3) {
            InkEngine.smoothStrokeAdaptive(rawPoints, s.strokeStabilization)
        } else {
            rawPoints
        }

        val isHighlighter = s.activeTool == ToolType.HIGHLIGHTER
        val penCfg = s.settings.penConfigs[s.penVariant] ?: PenInstrumentConfig.defaultFor(s.penVariant)
        val syncRecordingId = if (s.isRecordingAudio && !s.isRecordingPaused) s.activeRecordingSessionId else null
        val syncTimestampMs = if (syncRecordingId != null) computeCurrentRecordingElapsedMs() else null
        val stroke = CanvasStroke(
            id = "st_${UUID.randomUUID().toString().take(10)}",
            points = points,
            colorArgb = s.activeColorArgb,
            width = if (isHighlighter) s.activeThickness * 3.2f else s.activeThickness,
            opacity = if (isHighlighter) s.highlighterOpacity else s.penOpacity,
            isHighlighter = isHighlighter,
            highlighterTip = s.highlighterTip,
            penVariant = s.penVariant,
            nibAngleDeg = if (s.penVariant == PenVariant.CALLIGRAPHY) 40f else penCfg.nibAngleDeg,
            strokeContrast = penCfg.strokeContrast,
            inkDensity = if (s.penVariant == PenVariant.PENCIL) penCfg.pencilHardness.darkness else penCfg.inkDensity,
            textureIntensity = if (s.penVariant == PenVariant.PENCIL) penCfg.pencilHardness.textureIntensity else penCfg.textureIntensity,
            softness = if (s.penVariant == PenVariant.PENCIL) penCfg.pencilHardness.softness else penCfg.softness,
            velocityResponse = penCfg.velocityResponse,
            pressureResponse = if (s.pressureSensitive) penCfg.pressureResponse else 0f,
            lineType = penCfg.lineType,
            pencilHardness = penCfg.pencilHardness,
            recordingSessionId = syncRecordingId,
            audioTimestampMs = syncTimestampMs
        )
        updateActivePage { page -> page.copy(strokes = page.strokes + stroke) }
    }

    fun addTapeStrip(x: Float, y: Float, width: Float) {
        if (_uiState.value.isToolbarCollapsed) return
        val s = _uiState.value
        val w = width.coerceAtLeast(60f)
        val h = s.tapeThickness.coerceIn(16f, 84f)
        val tape = CanvasTapeItem(
            id = "tp_${UUID.randomUUID().toString().take(8)}",
            x = x,
            y = y - h * 0.5f,
            width = w,
            height = h,
            colorArgb = s.tapeColorArgb,
            pattern = s.tapePattern
        )
        updateActivePage { it.copy(tapes = it.tapes + tape) }
    }

    fun addFreehandTapeItem(rawPoints: List<StrokePoint>, snappedStraight: Boolean = false) {
        val s = _uiState.value
        if (s.isToolbarCollapsed || rawPoints.size < 2) return
        val h = s.tapeThickness.coerceIn(16f, 84f)
        val tape = if (snappedStraight) {
            val p0 = rawPoints.first()
            val p1 = rawPoints.last()
            val snapped = InkEngine.snapTapeEndpoint(Offset(p0.x, p0.y), Offset(p1.x, p1.y))
            val dist = kotlin.math.hypot(snapped.x - p0.x, snapped.y - p0.y)
            val rx = if (dist < 24f) p0.x + 110f else snapped.x
            val ry = if (dist < 24f) p0.y else snapped.y
            val resolvedW = kotlin.math.hypot(rx - p0.x, ry - p0.y).coerceAtLeast(60f)
            CanvasTapeItem(
                id = "tp_${UUID.randomUUID().toString().take(8)}",
                x = p0.x,
                y = p0.y,
                width = resolvedW,
                height = h,
                colorArgb = s.tapeColorArgb,
                endX = rx,
                endY = ry,
                pattern = s.tapePattern,
                points = listOf(
                    p0,
                    p1.copy(x = rx, y = ry)
                )
            )
        } else {
            val smoothed = InkEngine.interpolateCatmullRom(
                InkEngine.smoothStrokeAdaptive(rawPoints, 0.35f),
                maxStepPx = 2.5f
            )
            val minX = smoothed.minOf { it.x }
            val minY = smoothed.minOf { it.y }
            val maxX = smoothed.maxOf { it.x }
            val maxY = smoothed.maxOf { it.y }
            CanvasTapeItem(
                id = "tp_${UUID.randomUUID().toString().take(8)}",
                x = minX,
                y = minY,
                width = (maxX - minX).coerceAtLeast(h),
                height = h,
                colorArgb = s.tapeColorArgb,
                endX = null,
                endY = null,
                pattern = s.tapePattern,
                points = smoothed
            )
        }
        updateActivePage { it.copy(tapes = it.tapes + tape) }
    }

    fun addTapeItem(startX: Float, startY: Float, endX: Float, endY: Float) {
        val s = _uiState.value
        if (s.isToolbarCollapsed) return
        val h = s.tapeThickness.coerceIn(16f, 84f)
        val tape = if (s.tapeDrawMode == TapeDrawMode.FREE_STRIP) {
            val snapped = InkEngine.snapTapeEndpoint(Offset(startX, startY), Offset(endX, endY))
            val dist = kotlin.math.hypot(snapped.x - startX, snapped.y - startY)
            val resolvedEndX = if (dist < 24f) startX + 110f else snapped.x
            val resolvedEndY = if (dist < 24f) startY else snapped.y
            val resolvedW = kotlin.math.hypot(resolvedEndX - startX, resolvedEndY - startY).coerceAtLeast(60f)
            CanvasTapeItem(
                id = "tp_${UUID.randomUUID().toString().take(8)}",
                x = startX,
                y = startY,
                width = resolvedW,
                height = h,
                colorArgb = s.tapeColorArgb,
                endX = resolvedEndX,
                endY = resolvedEndY,
                pattern = s.tapePattern
            )
        } else {
            val left = minOf(startX, endX)
            val top = minOf(startY, endY)
            val boxW = kotlin.math.abs(endX - startX).coerceAtLeast(80f)
            val boxH = kotlin.math.abs(endY - startY).coerceAtLeast(h.coerceAtLeast(36f))
            CanvasTapeItem(
                id = "tp_${UUID.randomUUID().toString().take(8)}",
                x = left,
                y = top,
                width = boxW,
                height = boxH,
                colorArgb = s.tapeColorArgb,
                endX = null,
                endY = null,
                pattern = s.tapePattern
            )
        }
        updateActivePage { it.copy(tapes = it.tapes + tape) }
    }

    fun toggleTapeReveal(tapeId: String) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage { page ->
            page.copy(tapes = page.tapes.map { if (it.id == tapeId) it.copy(isRevealed = !it.isRevealed) else it })
        }
    }

    private var inEraseGesture: Boolean = false
    private var eraseGestureRecorded: Boolean = false

    fun beginEraseGesture() {
        inEraseGesture = true
        eraseGestureRecorded = false
    }

    fun endEraseGesture() {
        inEraseGesture = false
        eraseGestureRecorded = false
    }

    private fun isStrokeEligibleForEraser(stroke: CanvasStroke, state: AnnotationUiState): Boolean {
        if (stroke.locked && !state.eraseLockedObjects) return false
        return if (state.eraseHighlighterOnly) {
            stroke.isHighlighter
        } else {
            state.eraseInkStrokes
        }
    }

    fun clearActivePage() {
        val s = _uiState.value
        if (s.isToolbarCollapsed) return
        updateActivePage(recordUndo = true) { page ->
            page.copy(
                strokes = emptyList(),
                shapes = emptyList(),
                textBoxes = emptyList(),
                images = emptyList(),
                tables = emptyList(),
                tapes = emptyList(),
                videos = emptyList()
            )
        }
        _uiState.update {
            it.copy(
                selectedShapeId = null,
                selectedTextBoxId = null,
                selectedImageId = null,
                selectedVideoId = null,
                selectedTableId = null,
                selectedTapeId = null,
                lassoSelectedStrokeIds = emptySet(),
                lassoSelectedShapeIds = emptySet(),
                lassoSelectedTextBoxIds = emptySet(),
                lassoSelectedImageIds = emptySet(),
                lassoSelectedTapeIds = emptySet(),
                lassoSelectionPageIndex = null,
                activePanel = WorkspacePanel.NONE,
                statusMessage = "Page cleared"
            )
        }
    }

    fun eraseAt(x: Float, y: Float, prevX: Float? = null, prevY: Float? = null) {
        val s = _uiState.value
        if (s.isToolbarCollapsed) return
        val hitRadius = (s.eraserSize * 0.5f).coerceAtLeast(5f)
        val page = s.activePage ?: return
        val allowLocked = s.eraseLockedObjects
        val canTargetShapes = !s.eraseHighlighterOnly && s.eraseShapes
        val canTargetTapes = !s.eraseHighlighterOnly

        val hitShapeIds = if (canTargetShapes) {
            page.shapes.filter { sh ->
                (!sh.locked || allowLocked) &&
                    InkEngine.doesShapeHitEraser(x, y, prevX, prevY, hitRadius, sh)
            }.map { it.id }.toSet()
        } else emptySet()

        val hitTapeIds = if (canTargetTapes) {
            page.tapes.filter { tp ->
                (!tp.locked || allowLocked) &&
                    InkEngine.doesTapeHitEraser(x, y, prevX, prevY, hitRadius, tp)
            }.map { it.id }.toSet()
        } else emptySet()

        if (s.eraserMode == EraserMode.PIXEL) {
            var strokesChanged = false
            val nextStrokes = buildList {
                for (stroke in page.strokes) {
                    if (!isStrokeEligibleForEraser(stroke, s)) {
                        add(stroke)
                    } else {
                        val split = InkEngine.splitStrokeByEraser(
                            cx = x,
                            cy = y,
                            prevX = prevX,
                            prevY = prevY,
                            hitRadius = hitRadius,
                            stroke = stroke
                        )
                        if (split.size != 1 || split.firstOrNull() !== stroke) {
                            strokesChanged = true
                        }
                        addAll(split)
                    }
                }
            }
            if (!strokesChanged && hitShapeIds.isEmpty() && hitTapeIds.isEmpty()) return
            val shouldRecordUndo = !inEraseGesture || !eraseGestureRecorded
            if (inEraseGesture && shouldRecordUndo) {
                eraseGestureRecorded = true
            }
            updateActivePage(recordUndo = shouldRecordUndo) { p ->
                p.copy(
                    strokes = nextStrokes,
                    shapes = p.shapes.filterNot { it.id in hitShapeIds },
                    tapes = p.tapes.filterNot { it.id in hitTapeIds }
                )
            }
            return
        }

        val hitStrokeIds = page.strokes.filter { stroke ->
            isStrokeEligibleForEraser(stroke, s) &&
                InkEngine.doesEraserHitStroke(
                    cx = x,
                    cy = y,
                    prevX = prevX,
                    prevY = prevY,
                    hitRadius = hitRadius,
                    stroke = stroke
                )
        }.map { it.id }.toSet()

        if (hitStrokeIds.isEmpty() && hitShapeIds.isEmpty() && hitTapeIds.isEmpty()) return

        val shouldRecordUndo = !inEraseGesture || !eraseGestureRecorded
        if (inEraseGesture && shouldRecordUndo) {
            eraseGestureRecorded = true
        }

        updateActivePage(recordUndo = shouldRecordUndo) { p ->
            p.copy(
                strokes = p.strokes.filterNot { it.id in hitStrokeIds },
                shapes = p.shapes.filterNot { it.id in hitShapeIds },
                tapes = p.tapes.filterNot { it.id in hitTapeIds }
            )
        }
    }

    fun eraseInsideAreaLasso(polygon: List<Offset>) {
        val s = _uiState.value
        if (s.isToolbarCollapsed || polygon.size < 2) return
        val page = s.activePage ?: return
        val allowLocked = s.eraseLockedObjects
        val canTargetShapes = !s.eraseHighlighterOnly && s.eraseShapes
        val canTargetTapes = !s.eraseHighlighterOnly

        val minX = polygon.minOf { it.x }
        val maxX = polygon.maxOf { it.x }
        val minY = polygon.minOf { it.y }
        val maxY = polygon.maxOf { it.y }
        val rectBounds = Rect(minX, minY, maxX, maxY)
        val matchMode = if (polygon.size >= 3) LassoMode.FREEHAND else LassoMode.RECTANGLE

        val hitStrokeIds = page.strokes.filter { stroke ->
            isStrokeEligibleForEraser(stroke, s) &&
                InkEngine.doesStrokeMatchLasso(stroke, matchMode, polygon, rectBounds, fullSelectionOnly = false)
        }.map { it.id }.toSet()

        val hitShapeIds = if (canTargetShapes) {
            page.shapes.filter { sh ->
                (!sh.locked || allowLocked) &&
                    InkEngine.doesRectMatchLasso(InkEngine.shapeBoundingRect(sh), matchMode, polygon, rectBounds, fullSelectionOnly = false)
            }.map { it.id }.toSet()
        } else emptySet()

        val hitTapeIds = if (canTargetTapes) {
            page.tapes.filter { tp ->
                (!tp.locked || allowLocked) &&
                    InkEngine.doesTapeMatchLasso(tp, matchMode, polygon, rectBounds, fullSelectionOnly = false)
            }.map { it.id }.toSet()
        } else emptySet()

        if (hitStrokeIds.isEmpty() && hitShapeIds.isEmpty() && hitTapeIds.isEmpty()) return

        updateActivePage(recordUndo = true) { p ->
            p.copy(
                strokes = p.strokes.filterNot { it.id in hitStrokeIds },
                shapes = p.shapes.filterNot { it.id in hitShapeIds },
                tapes = p.tapes.filterNot { it.id in hitTapeIds }
            )
        }
    }

    fun commitShape(left: Float, top: Float, right: Float, bottom: Float) {
        val s = _uiState.value
        if (s.isToolbarCollapsed) return
        val l = minOf(left, right)
        val r = maxOf(left, right).coerceAtLeast(l + 24f)
        val t = minOf(top, bottom)
        val b = maxOf(top, bottom).coerceAtLeast(t + 24f)
        val isDirected = s.selectedShapeKind.usesEndpoints
        val resolvedLineType = when (s.selectedShapeKind) {
            ShapeKind.DASH_LINE -> PenLineType.DASHED
            ShapeKind.DOTTED_LINE -> PenLineType.DOTTED
            else -> s.shapeLineType
        }
        val resolvedCornerRadius = when (s.selectedShapeKind) {
            ShapeKind.ROUND_RECTANGLE -> maxOf(s.shapeCornerRadiusRatio, 0.24f)
            else -> s.shapeCornerRadiusRatio
        }
        val resolvedPointCount = when (s.selectedShapeKind) {
            ShapeKind.PENTAGON -> 5
            ShapeKind.HEXAGON -> 6
            ShapeKind.HEPTAGON -> 7
            ShapeKind.OCTAGON -> 8
            ShapeKind.DECAGON -> 10
            ShapeKind.STAR -> 5
            else -> s.shapePointCount
        }
        val resolvedOx = if (s.selectedShapeKind == ShapeKind.COORDINATE_AXIS_3D) 0.333f else s.shapeOriginXRatio
        val resolvedOy = if (s.selectedShapeKind == ShapeKind.COORDINATE_AXIS_3D) 0.667f else s.shapeOriginYRatio
        val resolvedStartHead = if (s.selectedShapeKind.supportsLineHeads) s.shapeStartHeadType else LineHeadType.NONE
        val resolvedEndHead = if (s.selectedShapeKind.supportsLineHeads) s.shapeEndHeadType else LineHeadType.NONE
        val shape = CanvasShape(
            id = "sh_${UUID.randomUUID().toString().take(8)}",
            kind = s.selectedShapeKind,
            left = l,
            top = t,
            right = if (s.selectedShapeKind == ShapeKind.SQUARE || s.selectedShapeKind == ShapeKind.CIRCLE) l + maxOf(r - l, b - t) else r,
            bottom = if (s.selectedShapeKind == ShapeKind.SQUARE || s.selectedShapeKind == ShapeKind.CIRCLE) t + maxOf(r - l, b - t) else b,
            colorArgb = s.activeColorArgb,
            fillColorArgb = s.activeColorArgb,
            strokeWidth = s.activeThickness,
            filled = s.shapeFilled,
            startX = if (isDirected) left else null,
            startY = if (isDirected) top else null,
            endX = if (isDirected) right else null,
            endY = if (isDirected) bottom else null,
            lineType = resolvedLineType,
            cornerRadiusRatio = resolvedCornerRadius,
            pointCount = resolvedPointCount,
            originXRatio = resolvedOx,
            originYRatio = resolvedOy,
            show3dHiddenEdges = s.shapeShow3dHiddenEdges,
            startArrowHead = resolvedStartHead != LineHeadType.NONE,
            endArrowHead = resolvedEndHead != LineHeadType.NONE,
            fillOpacity = s.shapeFillOpacity,
            startHeadType = resolvedStartHead,
            endHeadType = resolvedEndHead,
            starInnerRadiusRatio = s.shapeStarInnerRadiusRatio
        )
        updateActivePage { it.copy(shapes = it.shapes + shape) }
        _uiState.update { it.copy(selectedShapeId = shape.id) }
    }

    fun snapStrokeToShape(recognized: InkEngine.RecognizedShapeResult) {
        val s = _uiState.value
        if (s.isToolbarCollapsed) return
        val pts = when (recognized.kind) {
            ShapeKind.PENTAGON -> 5
            ShapeKind.HEXAGON -> 6
            ShapeKind.STAR -> 5
            else -> s.shapePointCount
        }
        val endHead = if (recognized.kind == ShapeKind.ARROW || recognized.kind == ShapeKind.CURVY_ARROW) LineHeadType.ARROW else LineHeadType.NONE
        val startHead = if (recognized.kind == ShapeKind.BIDIRECTIONAL_ARROW || recognized.kind == ShapeKind.BIDIRECTIONAL_CURVY_ARROW) LineHeadType.ARROW else LineHeadType.NONE
        val shape = CanvasShape(
            id = "sh_${UUID.randomUUID().toString().take(8)}",
            kind = recognized.kind,
            left = recognized.left,
            top = recognized.top,
            right = recognized.right.coerceAtLeast(recognized.left + 20f),
            bottom = recognized.bottom.coerceAtLeast(recognized.top + 20f),
            colorArgb = s.activeColorArgb,
            fillColorArgb = s.activeColorArgb,
            strokeWidth = s.activeThickness.coerceAtLeast(2.5f),
            filled = false,
            startX = recognized.startX,
            startY = recognized.startY,
            endX = recognized.endX,
            endY = recognized.endY,
            lineType = s.shapeLineType,
            cornerRadiusRatio = s.shapeCornerRadiusRatio,
            pointCount = pts,
            originXRatio = if (recognized.kind == ShapeKind.COORDINATE_AXIS_3D) 0.333f else s.shapeOriginXRatio,
            originYRatio = if (recognized.kind == ShapeKind.COORDINATE_AXIS_3D) 0.667f else s.shapeOriginYRatio,
            show3dHiddenEdges = s.shapeShow3dHiddenEdges,
            startArrowHead = startHead != LineHeadType.NONE,
            endArrowHead = endHead != LineHeadType.NONE,
            fillOpacity = s.shapeFillOpacity,
            startHeadType = startHead,
            endHeadType = endHead,
            starInnerRadiusRatio = s.shapeStarInnerRadiusRatio
        )
        updateActivePage { it.copy(shapes = it.shapes + shape) }
        _uiState.update { it.copy(selectedShapeId = shape.id) }
    }

    fun selectShape(shapeId: String?) {
        _uiState.update { it.copy(selectedShapeId = shapeId) }
    }

    fun recordShapeUndoCheckpoint() {
        val state = _uiState.value
        val page = state.activePage ?: return
        val stack = undoStacks.getOrPut(page.id) { ArrayDeque() }
        if (stack.size >= 50) stack.removeFirst()
        stack.addLast(page)
        redoStacks[page.id]?.clear()
        refreshUndoRedoFlags()
    }

    fun moveOrResizeShape(
        id: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        startX: Float? = null,
        startY: Float? = null,
        endX: Float? = null,
        endY: Float? = null,
        recordUndo: Boolean = false,
        curveControlX: Float? = null,
        curveControlY: Float? = null
    ) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage(recordUndo = recordUndo) { page ->
            page.copy(
                shapes = page.shapes.map { sh ->
                    if (sh.id == id && !sh.locked) {
                        val nl = minOf(left, right)
                        val nt = minOf(top, bottom)
                        val nr = maxOf(left, right)
                        val nb = maxOf(top, bottom)
                        val oldW = (sh.right - sh.left).coerceAtLeast(1f)
                        val oldH = (sh.bottom - sh.top).coerceAtLeast(1f)
                        val newW = (nr - nl).coerceAtLeast(1f)
                        val newH = (nb - nt).coerceAtLeast(1f)
                        val scaledVerts = if (sh.customVertices.size >= 3) {
                            sh.customVertices.map { v ->
                                val rx = (v.x - sh.left) / oldW
                                val ry = (v.y - sh.top) / oldH
                                v.copy(x = nl + rx * newW, y = nt + ry * newH)
                            }
                        } else sh.customVertices
                        sh.copy(
                            left = nl,
                            top = nt,
                            right = nr,
                            bottom = nb,
                            startX = startX ?: sh.startX,
                            startY = startY ?: sh.startY,
                            endX = endX ?: sh.endX,
                            endY = endY ?: sh.endY,
                            curveControlX = curveControlX ?: sh.curveControlX,
                            curveControlY = curveControlY ?: sh.curveControlY,
                            customVertices = scaledVerts
                        )
                    } else sh
                }
            )
        }
    }

    fun transferShapeAcrossPages(
        shapeId: String,
        fromPageIndex: Int,
        toPageIndex: Int,
        deltaTopY: Float
    ) {
        val state = _uiState.value
        if (state.isToolbarCollapsed || fromPageIndex == toPageIndex) return
        val doc = state.notebook ?: return
        if (fromPageIndex !in doc.pages.indices || toPageIndex !in doc.pages.indices) return
        val fromPage = doc.pages[fromPageIndex]
        val toPage = doc.pages[toPageIndex]
        val shape = fromPage.shapes.firstOrNull { it.id == shapeId } ?: return
        if (shape.locked) return

        val shiftedShape = shape.copy(
            top = shape.top + deltaTopY,
            bottom = shape.bottom + deltaTopY,
            startY = shape.startY?.plus(deltaTopY),
            endY = shape.endY?.plus(deltaTopY),
            curveControlY = shape.curveControlY?.plus(deltaTopY),
            customVertices = shape.customVertices.map { v -> v.copy(y = v.y + deltaTopY) }
        )

        val updatedPages = doc.pages.toMutableList().apply {
            set(fromPageIndex, fromPage.copy(shapes = fromPage.shapes.filterNot { it.id == shapeId }))
            set(toPageIndex, toPage.copy(shapes = toPage.shapes + shiftedShape))
        }
        val updatedDoc = doc.copy(pages = updatedPages, updatedAtMs = System.currentTimeMillis())
        _uiState.update {
            it.copy(
                notebook = updatedDoc,
                activePageIndex = toPageIndex,
                selectedShapeId = shiftedShape.id
            )
        }
        refreshUndoRedoFlags()
        scheduleSave()
    }

    fun updateShapeRotation(id: String, rotationDeg: Float, recordUndo: Boolean = false) {
        if (_uiState.value.isToolbarCollapsed) return
        val normalized = ((rotationDeg % 360f) + 360f) % 360f
        updateActivePage(recordUndo = recordUndo) { page ->
            page.copy(
                shapes = page.shapes.map { sh ->
                    if (sh.id == id && !sh.locked) sh.copy(rotationDeg = normalized) else sh
                }
            )
        }
    }

    fun updateShapeCurveControl(id: String, ctrlX: Float, ctrlY: Float, recordUndo: Boolean = false) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage(recordUndo = recordUndo) { page ->
            page.copy(
                shapes = page.shapes.map { sh ->
                    if (sh.id == id && !sh.locked) {
                        val sx = sh.startX ?: sh.left
                        val sy = sh.startY ?: sh.bottom
                        val ex = sh.endX ?: sh.right
                        val ey = sh.endY ?: sh.top
                        val minX = minOf(sx, ex, ctrlX)
                        val maxX = maxOf(sx, ex, ctrlX)
                        val minY = minOf(sy, ey, ctrlY)
                        val maxY = maxOf(sy, ey, ctrlY)
                        sh.copy(
                            left = minX,
                            top = minY,
                            right = maxX.coerceAtLeast(minX + 12f),
                            bottom = maxY.coerceAtLeast(minY + 12f),
                            curveControlX = ctrlX,
                            curveControlY = ctrlY
                        )
                    } else sh
                }
            )
        }
    }

    fun updateShapeStarInnerRatio(id: String, ratio: Float, recordUndo: Boolean = false) {
        val clamped = ratio.coerceIn(0.18f, 0.78f)
        updateSelectedShapeGeometry(id = id, starInnerRadiusRatio = clamped)
    }

    fun updateShapePolygonVertex(
        id: String,
        vertexIndex: Int,
        newLocalX: Float,
        newLocalY: Float,
        recordUndo: Boolean = false
    ) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage(recordUndo = recordUndo) { page ->
            page.copy(
                shapes = page.shapes.map { sh ->
                    if (sh.id == id && !sh.locked) {
                        val base = InkEngine.resolvePolygonVertices(sh).toMutableList()
                        if (vertexIndex in base.indices) {
                            base[vertexIndex] = Offset(newLocalX, newLocalY)
                            val minX = base.minOf { it.x }
                            val minY = base.minOf { it.y }
                            val maxX = base.maxOf { it.x }.coerceAtLeast(minX + 8f)
                            val maxY = base.maxOf { it.y }.coerceAtLeast(minY + 8f)
                            sh.copy(
                                left = minX,
                                top = minY,
                                right = maxX,
                                bottom = maxY,
                                customVertices = base.map { StrokePoint(it.x, it.y) },
                                pointCount = base.size
                            )
                        } else sh
                    } else sh
                }
            )
        }
    }

    fun addShapePolygonVertex(id: String) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage(recordUndo = true) { page ->
            page.copy(
                shapes = page.shapes.map { sh ->
                    if (sh.id == id && !sh.locked && sh.kind.supportsVertexHandles) {
                        val verts = InkEngine.resolvePolygonVertices(sh).toMutableList()
                        if (verts.size >= 36) return@map sh
                        var bestIdx = 0
                        var bestDist = -1f
                        for (i in verts.indices) {
                            val a = verts[i]
                            val b = verts[(i + 1) % verts.size]
                            val d = kotlin.math.hypot(b.x - a.x, b.y - a.y)
                            if (d > bestDist) {
                                bestDist = d
                                bestIdx = i
                            }
                        }
                        val a = verts[bestIdx]
                        val b = verts[(bestIdx + 1) % verts.size]
                        val mid = Offset((a.x + b.x) * 0.5f, (a.y + b.y) * 0.5f)
                        verts.add(bestIdx + 1, mid)
                        sh.copy(
                            kind = ShapeKind.CUSTOM_POLYGON,
                            pointCount = verts.size,
                            customVertices = verts.map { StrokePoint(it.x, it.y) }
                        )
                    } else sh
                }
            )
        }
    }

    fun removeShapePolygonVertex(id: String) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage(recordUndo = true) { page ->
            page.copy(
                shapes = page.shapes.map { sh ->
                    if (sh.id == id && !sh.locked && sh.kind.supportsVertexHandles) {
                        val verts = InkEngine.resolvePolygonVertices(sh).toMutableList()
                        if (verts.size <= 3) return@map sh
                        verts.removeAt(verts.lastIndex)
                        val minX = verts.minOf { it.x }
                        val minY = verts.minOf { it.y }
                        val maxX = verts.maxOf { it.x }.coerceAtLeast(minX + 8f)
                        val maxY = verts.maxOf { it.y }.coerceAtLeast(minY + 8f)
                        sh.copy(
                            kind = ShapeKind.CUSTOM_POLYGON,
                            left = minX,
                            top = minY,
                            right = maxX,
                            bottom = maxY,
                            pointCount = verts.size,
                            customVertices = verts.map { StrokePoint(it.x, it.y) }
                        )
                    } else sh
                }
            )
        }
    }

    fun setShapeHeads(id: String?, startHead: LineHeadType, endHead: LineHeadType) {
        _uiState.update { it.copy(shapeStartHeadType = startHead, shapeEndHeadType = endHead) }
        val targetId = id ?: _uiState.value.selectedShapeId ?: return
        updateSelectedShapeGeometry(
            id = targetId,
            startHeadType = startHead,
            endHeadType = endHead
        )
    }

    fun swapShapeHeads(id: String?) {
        val targetId = id ?: _uiState.value.selectedShapeId
        val sh = targetId?.let { tid -> _uiState.value.activePage?.shapes?.firstOrNull { it.id == tid } }
        if (sh != null) {
            val sH = InkEngine.resolveStartHead(sh)
            val eH = InkEngine.resolveEndHead(sh)
            setShapeHeads(sh.id, eH, sH)
        } else {
            val st = _uiState.value
            setShapeHeads(null, st.shapeEndHeadType, st.shapeStartHeadType)
        }
    }

    fun updateShapeColor(id: String, colorArgb: Long) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage { page ->
            page.copy(shapes = page.shapes.map { sh ->
                if (sh.id == id && !sh.locked) {
                    val keepCustomFill = sh.filled && sh.fillColorArgb != 0L && sh.fillColorArgb != sh.colorArgb
                    sh.copy(
                        colorArgb = colorArgb,
                        fillColorArgb = if (keepCustomFill) sh.fillColorArgb else colorArgb
                    )
                } else sh
            })
        }
        selectAndRememberColor(colorArgb, replaceActiveSlotIfMissing = false)
    }

    fun setShapeFillColor(id: String, fillColorArgb: Long) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage { page ->
            page.copy(shapes = page.shapes.map { sh ->
                if (sh.id == id && !sh.locked) sh.copy(fillColorArgb = fillColorArgb, filled = true) else sh
            })
        }
        _uiState.update { it.copy(shapeFilled = true) }
        viewModelScope.launch { preferences.addRecentColor(fillColorArgb) }
    }

    fun toggleShapeFilled(id: String) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage { page ->
            page.copy(shapes = page.shapes.map { sh ->
                if (sh.id == id && !sh.locked) {
                    sh.copy(
                        filled = !sh.filled,
                        fillColorArgb = if (sh.fillColorArgb != 0L) sh.fillColorArgb else sh.colorArgb
                    )
                } else sh
            })
        }
    }

    fun setShapeStrokeWidth(id: String, strokeWidth: Float) {
        if (_uiState.value.isToolbarCollapsed) return
        val w = strokeWidth.coerceIn(1f, 24f)
        updateActivePage { page ->
            page.copy(shapes = page.shapes.map { sh ->
                if (sh.id == id && !sh.locked) sh.copy(strokeWidth = w) else sh
            })
        }
    }

    fun toggleLockShape(id: String) {
        if (_uiState.value.isToolbarCollapsed) return
        var nowLocked = false
        updateActivePage { page ->
            page.copy(shapes = page.shapes.map { sh ->
                if (sh.id == id) {
                    nowLocked = !sh.locked
                    sh.copy(locked = nowLocked)
                } else sh
            })
        }
        _uiState.update {
            it.copy(statusMessage = if (nowLocked) "Shape locked" else "Shape unlocked")
        }
    }

    fun flipShapeHorizontal(id: String) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage { page ->
            page.copy(shapes = page.shapes.map { sh ->
                if (sh.id == id && !sh.locked) {
                    val rect = InkEngine.shapeBoundingRect(sh)
                    val cx = rect.center.x
                    when {
                        sh.kind.usesEndpoints -> sh.copy(
                            startX = (sh.startX ?: rect.left).let { 2f * cx - it },
                            endX = (sh.endX ?: rect.right).let { 2f * cx - it },
                            curveControlX = sh.curveControlX?.let { 2f * cx - it },
                            rotationDeg = (-sh.rotationDeg) % 360f
                        )
                        sh.customVertices.size >= 3 -> sh.copy(
                            customVertices = sh.customVertices.map { v -> v.copy(x = 2f * cx - v.x) },
                            rotationDeg = (-sh.rotationDeg) % 360f
                        )
                        else -> sh.copy(flipH = !sh.flipH)
                    }
                } else sh
            })
        }
    }

    fun flipShapeVertical(id: String) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage { page ->
            page.copy(shapes = page.shapes.map { sh ->
                if (sh.id == id && !sh.locked) {
                    val rect = InkEngine.shapeBoundingRect(sh)
                    val cy = rect.center.y
                    when {
                        sh.kind.usesEndpoints -> sh.copy(
                            startY = (sh.startY ?: rect.bottom).let { 2f * cy - it },
                            endY = (sh.endY ?: rect.top).let { 2f * cy - it },
                            curveControlY = sh.curveControlY?.let { 2f * cy - it },
                            rotationDeg = (-sh.rotationDeg) % 360f
                        )
                        sh.customVertices.size >= 3 -> sh.copy(
                            customVertices = sh.customVertices.map { v -> v.copy(y = 2f * cy - v.y) },
                            rotationDeg = (-sh.rotationDeg) % 360f
                        )
                        else -> sh.copy(flipV = !sh.flipV)
                    }
                } else sh
            })
        }
    }

    fun bringShapeToFront(id: String) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage { page ->
            val maxZ = (
                page.strokes.map { it.zOrder } +
                    page.shapes.map { it.zOrder } +
                    page.textBoxes.map { it.zOrder } +
                    page.images.map { it.zOrder } +
                    page.tapes.map { it.zOrder }
                ).maxOrNull() ?: 0
            val nextZ = maxZ + 1
            val target = page.shapes.firstOrNull { it.id == id } ?: return@updateActivePage page
            page.copy(
                shapes = page.shapes.filterNot { it.id == id } + target.copy(zOrder = nextZ)
            )
        }
        _uiState.update { it.copy(statusMessage = "Brought shape to front") }
    }

    fun sendShapeToBack(id: String) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage { page ->
            val minZ = (
                page.strokes.map { it.zOrder } +
                    page.shapes.map { it.zOrder } +
                    page.textBoxes.map { it.zOrder } +
                    page.images.map { it.zOrder } +
                    page.tapes.map { it.zOrder }
                ).minOrNull() ?: 0
            val nextZ = minZ - 1
            val target = page.shapes.firstOrNull { it.id == id } ?: return@updateActivePage page
            page.copy(
                shapes = listOf(target.copy(zOrder = nextZ)) + page.shapes.filterNot { it.id == id }
            )
        }
        _uiState.update { it.copy(statusMessage = "Sent shape to back") }
    }

    fun toggleShapeKeepAspectRatio() {
        _uiState.update { it.copy(shapeKeepAspectRatio = !it.shapeKeepAspectRatio) }
    }

    fun copyShape(id: String) {
        val sh = _uiState.value.activePage?.shapes?.firstOrNull { it.id == id } ?: return
        copiedCanvasBuffer = CopiedCanvasBuffer(shapes = listOf(sh))
        _uiState.update {
            it.copy(
                hasCopiedCanvasSelection = true,
                statusMessage = "Copied ${sh.kind.label}"
            )
        }
    }

    fun cutShape(id: String) {
        copyShape(id)
        deleteShape(id)
    }

    fun takeShapeScreenshot(id: String) {
        val s = _uiState.value
        val pageIdx = s.activePageIndex
        val sh = s.activePage?.shapes?.firstOrNull { it.id == id } ?: return
        val r = InkEngine.shapeBoundingRect(sh)
        val pad = 18f
        openScreenshotCapture(
            pageIndex = pageIdx,
            left = (r.left - pad).coerceAtLeast(0f),
            top = (r.top - pad).coerceAtLeast(0f),
            right = r.right + pad,
            bottom = r.bottom + pad
        )
    }

    fun duplicateShape(id: String) {
        if (_uiState.value.isToolbarCollapsed) return
        val source = _uiState.value.activePage?.shapes?.firstOrNull { it.id == id } ?: return
        val offset = 28f
        val copy = source.copy(
            id = "sh_${UUID.randomUUID().toString().take(8)}",
            left = source.left + offset,
            top = source.top + offset,
            right = source.right + offset,
            bottom = source.bottom + offset,
            startX = source.startX?.plus(offset),
            startY = source.startY?.plus(offset),
            endX = source.endX?.plus(offset),
            endY = source.endY?.plus(offset),
            curveControlX = source.curveControlX?.plus(offset),
            curveControlY = source.curveControlY?.plus(offset),
            customVertices = source.customVertices.map { it.copy(x = it.x + offset, y = it.y + offset) },
            locked = false
        )
        updateActivePage { it.copy(shapes = it.shapes + copy) }
        _uiState.update { it.copy(selectedShapeId = copy.id) }
    }

    fun deleteShape(id: String) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage { page ->
            page.copy(shapes = page.shapes.filterNot { it.id == id })
        }
        _uiState.update { state ->
            if (state.selectedShapeId == id) state.copy(selectedShapeId = null) else state
        }
    }

    fun addOrUpdateTextBox(x: Float, y: Float, text: String, existingId: String? = null) {
        val s = _uiState.value
        if (s.isToolbarCollapsed || text.isBlank()) return
        updateActivePage { page ->
            if (existingId != null) {
                page.copy(
                    textBoxes = page.textBoxes.map {
                        if (it.id == existingId) it.copy(
                            text = text,
                            fontSizeSp = s.textFontSizeSp,
                            colorArgb = s.activeColorArgb,
                            fontChoice = s.textFontChoice,
                            bold = s.textBold,
                            italic = s.textItalic,
                            underline = s.textUnderline,
                            strikethrough = s.textStrikethrough,
                            alignment = s.textAlignment
                        ) else it
                    }
                )
            } else {
                val tb = CanvasTextBox(
                    id = "tb_${UUID.randomUUID().toString().take(8)}",
                    x = x,
                    y = y,
                    text = text,
                    fontSizeSp = s.textFontSizeSp,
                    colorArgb = s.activeColorArgb,
                    fontChoice = s.textFontChoice,
                    bold = s.textBold,
                    italic = s.textItalic,
                    underline = s.textUnderline,
                    strikethrough = s.textStrikethrough,
                    alignment = s.textAlignment
                )
                page.copy(textBoxes = page.textBoxes + tb)
            }
        }
    }

    fun updateTextFormatting(
        fontChoice: TextFontChoice = _uiState.value.textFontChoice,
        sizeSp: Float = _uiState.value.textFontSizeSp,
        bold: Boolean = _uiState.value.textBold,
        italic: Boolean = _uiState.value.textItalic,
        underline: Boolean = _uiState.value.textUnderline,
        strikethrough: Boolean = _uiState.value.textStrikethrough,
        alignment: TextAlignMode = _uiState.value.textAlignment
    ) {
        _uiState.update {
            it.copy(
                textFontChoice = fontChoice,
                textFontSizeSp = sizeSp.coerceIn(11f, 44f),
                textBold = bold,
                textItalic = italic,
                textUnderline = underline,
                textStrikethrough = strikethrough,
                textAlignment = alignment
            )
        }
    }

    fun insertTable(rows: Int = 3, cols: Int = 3) {
        val rCount = rows.coerceIn(1, 8)
        val cCount = cols.coerceIn(1, 6)
        val cells = List(rCount) { r ->
            List(cCount) { c -> if (r == 0) "Col ${c + 1}" else "" }
        }
        val table = CanvasTableItem(
            id = "tbl_${UUID.randomUUID().toString().take(8)}",
            x = 120f,
            y = 180f,
            colWidths = List(cCount) { 125f },
            rowHeights = List(rCount) { 48f },
            cells = cells
        )
        updateActivePage { it.copy(tables = it.tables + table) }
        _uiState.update { it.copy(selectedTableId = table.id, activePanel = WorkspacePanel.TABLE_EDITOR) }
    }

    fun updateTableCell(tableId: String, row: Int, col: Int, value: String) {
        updateActivePage { page ->
            page.copy(
                tables = page.tables.map { tbl ->
                    if (tbl.id != tableId) tbl
                    else {
                        val updatedCells = tbl.cells.mapIndexed { rIdx, rList ->
                            if (rIdx != row) rList
                            else rList.mapIndexed { cIdx, old -> if (cIdx == col) value else old }
                        }
                        tbl.copy(cells = updatedCells)
                    }
                }
            )
        }
    }

    fun addTableRow(tableId: String) {
        updateActivePage { page ->
            page.copy(tables = page.tables.map { tbl ->
                if (tbl.id != tableId || tbl.cells.size >= 10) tbl
                else tbl.copy(
                    rowHeights = tbl.rowHeights + 48f,
                    cells = tbl.cells + listOf(List(tbl.colWidths.size) { "" })
                )
            })
        }
    }

    fun addTableColumn(tableId: String) {
        updateActivePage { page ->
            page.copy(tables = page.tables.map { tbl ->
                if (tbl.id != tableId || tbl.colWidths.size >= 7) tbl
                else tbl.copy(
                    colWidths = tbl.colWidths + 120f,
                    cells = tbl.cells.map { it + "" }
                )
            })
        }
    }

    fun removeTableRow(tableId: String) {
        updateActivePage { page ->
            page.copy(tables = page.tables.map { tbl ->
                if (tbl.id != tableId || tbl.cells.size <= 1) tbl
                else tbl.copy(
                    rowHeights = tbl.rowHeights.dropLast(1),
                    cells = tbl.cells.dropLast(1)
                )
            })
        }
    }

    fun removeTableColumn(tableId: String) {
        updateActivePage { page ->
            page.copy(tables = page.tables.map { tbl ->
                if (tbl.id != tableId || tbl.colWidths.size <= 1) tbl
                else tbl.copy(
                    colWidths = tbl.colWidths.dropLast(1),
                    cells = tbl.cells.map { it.dropLast(1) }
                )
            })
        }
    }

    fun toggleTableBorders(tableId: String) {
        updateActivePage { page ->
            page.copy(tables = page.tables.map { tbl ->
                if (tbl.id == tableId) tbl.copy(hasBorders = !tbl.hasBorders) else tbl
            })
        }
    }

    fun moveTable(tableId: String, dx: Float, dy: Float) {
        if (_uiState.value.isToolbarCollapsed) return
        val unbounded = _uiState.value.notebook?.isInfiniteCanvas == true
        updateActivePage(recordUndo = false) { page ->
            page.copy(tables = page.tables.map { tbl ->
                if (tbl.id == tableId) {
                    val nx = if (unbounded) tbl.x + dx else (tbl.x + dx).coerceAtLeast(16f)
                    val ny = if (unbounded) tbl.y + dy else (tbl.y + dy).coerceAtLeast(16f)
                    tbl.copy(x = nx, y = ny)
                } else tbl
            })
        }
    }

    fun selectTable(tableId: String?) {
        if (_uiState.value.isToolbarCollapsed) return
        _uiState.update {
            it.copy(
                selectedTableId = tableId,
                activePanel = if (tableId != null) WorkspacePanel.TABLE_EDITOR else it.activePanel
            )
        }
    }

    fun moveTextBox(id: String, dx: Float, dy: Float) {
        if (_uiState.value.isToolbarCollapsed) return
        val unbounded = _uiState.value.notebook?.isInfiniteCanvas == true
        updateActivePage(recordUndo = false) { page ->
            page.copy(textBoxes = page.textBoxes.map { tb ->
                if (tb.id == id) {
                    val nx = if (unbounded) tb.x + dx else (tb.x + dx).coerceAtLeast(16f)
                    val ny = if (unbounded) tb.y + dy else (tb.y + dy).coerceAtLeast(16f)
                    tb.copy(x = nx, y = ny)
                } else tb
            })
        }
    }

    fun deleteTextBox(id: String) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage { page -> page.copy(textBoxes = page.textBoxes.filterNot { it.id == id }) }
    }

    // --- Smart Lasso Selection, Multi-Object Transform, Screenshot & OCR Operations ---

    fun clearLassoSelection() {
        _uiState.update {
            it.copy(
                lassoSelectedStrokeIds = emptySet(),
                lassoSelectedShapeIds = emptySet(),
                lassoSelectedTextBoxIds = emptySet(),
                lassoSelectedImageIds = emptySet(),
                lassoSelectedTapeIds = emptySet(),
                lassoSelectionPageIndex = null,
                lassoOcrState = LassoOcrState()
            )
        }
    }

    private fun expandGroupedSelection(
        page: NotebookPage,
        config: LassoConfig,
        initialStrokes: Set<String>,
        initialShapes: Set<String>,
        initialTextBoxes: Set<String>,
        initialImages: Set<String>,
        initialTapes: Set<String> = emptySet()
    ): Array<Set<String>> {
        val groupIds = buildSet {
            page.strokes.filter { it.id in initialStrokes }.mapNotNullTo(this) { it.groupId }
            page.shapes.filter { it.id in initialShapes }.mapNotNullTo(this) { it.groupId }
            page.textBoxes.filter { it.id in initialTextBoxes }.mapNotNullTo(this) { it.groupId }
            page.images.filter { it.id in initialImages }.mapNotNullTo(this) { it.groupId }
            page.tapes.filter { it.id in initialTapes }.mapNotNullTo(this) { it.groupId }
        }
        if (groupIds.isEmpty()) {
            return arrayOf(initialStrokes, initialShapes, initialTextBoxes, initialImages, initialTapes)
        }
        val allowLocked = config.selectLockedObjects
        val sIds = initialStrokes.toMutableSet().apply {
            if (config.includeHandwriting) {
                page.strokes.filter { it.groupId in groupIds && (!it.locked || allowLocked) }.mapTo(this) { it.id }
            }
        }
        val shIds = initialShapes.toMutableSet().apply {
            if (config.includeShapes) {
                page.shapes.filter { it.groupId in groupIds && (!it.locked || allowLocked) }.mapTo(this) { it.id }
            }
        }
        val tbIds = initialTextBoxes.toMutableSet().apply {
            if (config.includeText) {
                page.textBoxes.filter { it.groupId in groupIds && (!it.locked || allowLocked) }.mapTo(this) { it.id }
            }
        }
        val imgIds = initialImages.toMutableSet().apply {
            if (config.includeImages) {
                page.images.filter { it.groupId in groupIds && (!it.locked || allowLocked) }.mapTo(this) { it.id }
            }
        }
        val tpIds = initialTapes.toMutableSet().apply {
            if (config.includeTapes) {
                page.tapes.filter { it.groupId in groupIds && (!it.locked || allowLocked) }.mapTo(this) { it.id }
            }
        }
        return arrayOf(sIds, shIds, tbIds, imgIds, tpIds)
    }

    fun selectStrokesInBounds(left: Float, top: Float, right: Float, bottom: Float) {
        if (_uiState.value.isToolbarCollapsed) return
        val minX = minOf(left, right)
        val maxX = maxOf(left, right)
        val minY = minOf(top, bottom)
        val maxY = maxOf(top, bottom)
        val rectPts = listOf(
            Offset(minX, minY),
            Offset(maxX, minY),
            Offset(maxX, maxY),
            Offset(minX, maxY)
        )
        selectObjectsWithLasso(
            pageIndex = _uiState.value.activePageIndex,
            lassoPoints = rectPts,
            overrideMode = LassoMode.RECTANGLE
        )
    }

    fun selectObjectsWithLasso(
        pageIndex: Int,
        lassoPoints: List<Offset>,
        overrideMode: LassoMode? = null
    ) {
        val state = _uiState.value
        if (state.isToolbarCollapsed || lassoPoints.size < 2) return
        val doc = state.notebook ?: return
        val page = doc.pages.getOrNull(pageIndex) ?: return
        val cfg = state.lassoConfig
        val mode = overrideMode ?: cfg.mode

        val minX = lassoPoints.minOf { it.x }
        val maxX = lassoPoints.maxOf { it.x }
        val minY = lassoPoints.minOf { it.y }
        val maxY = lassoPoints.maxOf { it.y }
        val rectBounds = Rect(minX, minY, maxX, maxY)

        if (mode == LassoMode.SCREENSHOT) {
            if (rectBounds.width >= 16f && rectBounds.height >= 16f) {
                openScreenshotCapture(pageIndex, minX, minY, maxX, maxY)
            }
            return
        }

        val allowLocked = cfg.selectLockedObjects
        val fullOnly = cfg.fullSelectionOnly

        val matchedStrokes = if (cfg.includeHandwriting) {
            page.strokes.filter { st ->
                (!st.locked || allowLocked) &&
                    InkEngine.doesStrokeMatchLasso(st, mode, lassoPoints, rectBounds, fullOnly)
            }.map { it.id }.toSet()
        } else emptySet()

        val matchedShapes = if (cfg.includeShapes) {
            page.shapes.filter { sh ->
                (!sh.locked || allowLocked) &&
                    InkEngine.doesRectMatchLasso(InkEngine.shapeBoundingRect(sh), mode, lassoPoints, rectBounds, fullOnly)
            }.map { it.id }.toSet()
        } else emptySet()

        val matchedTextBoxes = if (cfg.includeText) {
            page.textBoxes.filter { tb ->
                (!tb.locked || allowLocked) &&
                    InkEngine.doesRectMatchLasso(InkEngine.textBoxBoundingRect(tb), mode, lassoPoints, rectBounds, fullOnly)
            }.map { it.id }.toSet()
        } else emptySet()

        val matchedImages = if (cfg.includeImages) {
            page.images.filter { img ->
                (!img.locked || allowLocked) &&
                    InkEngine.doesRectMatchLasso(InkEngine.imageBoundingRect(img), mode, lassoPoints, rectBounds, fullOnly)
            }.map { it.id }.toSet()
        } else emptySet()

        val matchedTapes = if (cfg.includeTapes) {
            page.tapes.filter { tp ->
                (!tp.locked || allowLocked) &&
                    InkEngine.doesTapeMatchLasso(tp, mode, lassoPoints, rectBounds, fullOnly)
            }.map { it.id }.toSet()
        } else emptySet()

        val expanded = expandGroupedSelection(
            page, cfg, matchedStrokes, matchedShapes, matchedTextBoxes, matchedImages, matchedTapes
        )
        val hasAny = expanded.any { it.isNotEmpty() }

        _uiState.update {
            it.copy(
                activePageIndex = pageIndex,
                selectedShapeId = null,
                selectedImageId = null,
                lassoSelectedStrokeIds = expanded[0],
                lassoSelectedShapeIds = expanded[1],
                lassoSelectedTextBoxIds = expanded[2],
                lassoSelectedImageIds = expanded[3],
                lassoSelectedTapeIds = expanded[4],
                lassoSelectionPageIndex = if (hasAny) pageIndex else null
            )
        }
    }

    fun selectSingleObjectWithLasso(pageIndex: Int, x: Float, y: Float, hitRadius: Float = 24f): Boolean {
        val state = _uiState.value
        if (state.isToolbarCollapsed) return false
        val page = state.notebook?.pages?.getOrNull(pageIndex) ?: return false
        val cfg = state.lassoConfig
        val hit = InkEngine.hitTestTopObjectForLasso(page, x, y, cfg, hitRadius)
        if (hit == null) {
            clearLassoSelection()
            return false
        }
        val s0 = if (hit is InkEngine.LassoTapHit.Stroke) setOf(hit.id) else emptySet()
        val sh0 = if (hit is InkEngine.LassoTapHit.Shape) setOf(hit.id) else emptySet()
        val tb0 = if (hit is InkEngine.LassoTapHit.TextBox) setOf(hit.id) else emptySet()
        val img0 = if (hit is InkEngine.LassoTapHit.Image) setOf(hit.id) else emptySet()
        val tp0 = if (hit is InkEngine.LassoTapHit.Tape) setOf(hit.id) else emptySet()
        val expanded = expandGroupedSelection(page, cfg, s0, sh0, tb0, img0, tp0)
        _uiState.update {
            it.copy(
                activePageIndex = pageIndex,
                selectedShapeId = null,
                selectedImageId = null,
                lassoSelectedStrokeIds = expanded[0],
                lassoSelectedShapeIds = expanded[1],
                lassoSelectedTextBoxIds = expanded[2],
                lassoSelectedImageIds = expanded[3],
                lassoSelectedTapeIds = expanded[4],
                lassoSelectionPageIndex = pageIndex
            )
        }
        return true
    }

    fun computeLassoSelectionDocBounds(): Rect? {
        val state = _uiState.value
        val pIdx = state.lassoSelectionPageIndex ?: state.activePageIndex
        val page = state.notebook?.pages?.getOrNull(pIdx) ?: return null
        val rects = mutableListOf<Rect>()
        page.strokes.filter { it.id in state.lassoSelectedStrokeIds }.forEach { rects.add(InkEngine.strokeBoundingRect(it)) }
        page.shapes.filter { it.id in state.lassoSelectedShapeIds }.forEach { rects.add(InkEngine.shapeBoundingRect(it)) }
        page.textBoxes.filter { it.id in state.lassoSelectedTextBoxIds }.forEach { rects.add(InkEngine.textBoxBoundingRect(it)) }
        page.images.filter { it.id in state.lassoSelectedImageIds }.forEach { rects.add(InkEngine.imageBoundingRect(it)) }
        page.tapes.filter { it.id in state.lassoSelectedTapeIds }.forEach { rects.add(InkEngine.tapeBoundingRect(it)) }
        if (rects.isEmpty()) return null
        return Rect(
            left = rects.minOf { it.left },
            top = rects.minOf { it.top },
            right = rects.maxOf { it.right },
            bottom = rects.maxOf { it.bottom }
        )
    }

    fun areAllSelectedLassoItemsLocked(): Boolean {
        val state = _uiState.value
        val pIdx = state.lassoSelectionPageIndex ?: state.activePageIndex
        val page = state.notebook?.pages?.getOrNull(pIdx) ?: return false
        val itemsLocked = buildList {
            page.strokes.filter { it.id in state.lassoSelectedStrokeIds }.forEach { add(it.locked) }
            page.shapes.filter { it.id in state.lassoSelectedShapeIds }.forEach { add(it.locked) }
            page.textBoxes.filter { it.id in state.lassoSelectedTextBoxIds }.forEach { add(it.locked) }
            page.images.filter { it.id in state.lassoSelectedImageIds }.forEach { add(it.locked) }
            page.tapes.filter { it.id in state.lassoSelectedTapeIds }.forEach { add(it.locked) }
        }
        return itemsLocked.isNotEmpty() && itemsLocked.all { it }
    }

    fun areAnySelectedLassoItemsGrouped(): Boolean {
        val state = _uiState.value
        val pIdx = state.lassoSelectionPageIndex ?: state.activePageIndex
        val page = state.notebook?.pages?.getOrNull(pIdx) ?: return false
        return page.strokes.any { it.id in state.lassoSelectedStrokeIds && it.groupId != null } ||
            page.shapes.any { it.id in state.lassoSelectedShapeIds && it.groupId != null } ||
            page.textBoxes.any { it.id in state.lassoSelectedTextBoxIds && it.groupId != null } ||
            page.images.any { it.id in state.lassoSelectedImageIds && it.groupId != null } ||
            page.tapes.any { it.id in state.lassoSelectedTapeIds && it.groupId != null }
    }

    fun openScreenshotCapture(pageIndex: Int, left: Float, top: Float, right: Float, bottom: Float) {
        val minL = minOf(left, right)
        val minT = minOf(top, bottom)
        val maxR = maxOf(left, right).coerceAtLeast(minL + 24f)
        val maxB = maxOf(top, bottom).coerceAtLeast(minT + 24f)
        _uiState.update {
            it.copy(
                activePanel = WorkspacePanel.NONE,
                pendingScreenshotCapture = ScreenshotCapturePayload(
                    pageIndex = pageIndex,
                    docLeft = minL,
                    docTop = minT,
                    docRight = maxR,
                    docBottom = maxB,
                    includeBackground = true
                )
            )
        }
    }

    fun triggerScreenshotFromLassoMenu() {
        val state = _uiState.value
        val bounds = computeLassoSelectionDocBounds()
        if (bounds != null && state.hasLassoSelection) {
            val pad = 16f
            openScreenshotCapture(
                pageIndex = state.lassoSelectionPageIndex ?: state.activePageIndex,
                left = (bounds.left - pad).coerceAtLeast(0f),
                top = (bounds.top - pad).coerceAtLeast(0f),
                right = bounds.right + pad,
                bottom = bounds.bottom + pad
            )
        } else {
            _uiState.update {
                it.copy(
                    activeTool = ToolType.LASSO,
                    lassoMode = LassoMode.SCREENSHOT,
                    lassoConfig = it.lassoConfig.copy(mode = LassoMode.SCREENSHOT),
                    activePanel = WorkspacePanel.NONE,
                    statusMessage = "Drag across any region to capture a screenshot"
                )
            }
        }
    }

    fun toggleScreenshotIncludeBackground() {
        _uiState.update { state ->
            val current = state.pendingScreenshotCapture ?: return@update state
            state.copy(
                pendingScreenshotCapture = current.copy(includeBackground = !current.includeBackground)
            )
        }
    }

    fun dismissScreenshotCapture() {
        _uiState.update { it.copy(pendingScreenshotCapture = null) }
    }

    fun recordLassoUndoCheckpoint() {
        recordShapeUndoCheckpoint()
    }

    fun moveSelectedLassoStrokes(dx: Float, dy: Float) {
        moveLassoSelection(dx, dy, recordUndo = true)
    }

    fun moveLassoSelection(dx: Float, dy: Float, recordUndo: Boolean = false) {
        val s = _uiState.value
        if (s.isToolbarCollapsed || !s.hasLassoSelection) return
        val targetIdx = s.lassoSelectionPageIndex ?: s.activePageIndex
        updatePageAtIndex(targetIdx, recordUndo = recordUndo) { page ->
            page.copy(
                strokes = page.strokes.map { st ->
                    if (st.id in s.lassoSelectedStrokeIds && !st.locked) {
                        st.copy(points = st.points.map { it.copy(x = it.x + dx, y = it.y + dy) })
                    } else st
                },
                shapes = page.shapes.map { sh ->
                    if (sh.id in s.lassoSelectedShapeIds && !sh.locked) {
                        sh.copy(
                            left = sh.left + dx,
                            top = sh.top + dy,
                            right = sh.right + dx,
                            bottom = sh.bottom + dy,
                            startX = sh.startX?.plus(dx),
                            startY = sh.startY?.plus(dy),
                            endX = sh.endX?.plus(dx),
                            endY = sh.endY?.plus(dy),
                            curveControlX = sh.curveControlX?.plus(dx),
                            curveControlY = sh.curveControlY?.plus(dy),
                            customVertices = sh.customVertices.map { v -> v.copy(x = v.x + dx, y = v.y + dy) }
                        )
                    } else sh
                },
                textBoxes = page.textBoxes.map { tb ->
                    if (tb.id in s.lassoSelectedTextBoxIds && !tb.locked) {
                        tb.copy(x = tb.x + dx, y = tb.y + dy)
                    } else tb
                },
                images = page.images.map { img ->
                    if (img.id in s.lassoSelectedImageIds && !img.locked) {
                        img.copy(x = img.x + dx, y = img.y + dy)
                    } else img
                },
                tapes = page.tapes.map { tp ->
                    if (tp.id in s.lassoSelectedTapeIds && !tp.locked) {
                        tp.copy(
                            x = tp.x + dx,
                            y = tp.y + dy,
                            endX = tp.endX?.plus(dx),
                            endY = tp.endY?.plus(dy),
                            points = tp.points.map { it.copy(x = it.x + dx, y = it.y + dy) }
                        )
                    } else tp
                }
            )
        }
    }

    fun transferLassoSelectionAcrossPages(
        fromPageIndex: Int,
        toPageIndex: Int,
        deltaTopY: Float
    ) {
        val s = _uiState.value
        if (s.isToolbarCollapsed || !s.hasLassoSelection || fromPageIndex == toPageIndex) return
        val doc = s.notebook ?: return
        if (fromPageIndex !in doc.pages.indices || toPageIndex !in doc.pages.indices) return
        val fromPage = doc.pages[fromPageIndex]
        val toPage = doc.pages[toPageIndex]

        val movingStrokes = fromPage.strokes
            .filter { it.id in s.lassoSelectedStrokeIds && !it.locked }
            .map { st -> st.copy(points = st.points.map { it.copy(y = it.y + deltaTopY) }) }
        val movingShapes = fromPage.shapes
            .filter { it.id in s.lassoSelectedShapeIds && !it.locked }
            .map { sh ->
                sh.copy(
                    top = sh.top + deltaTopY,
                    bottom = sh.bottom + deltaTopY,
                    startY = sh.startY?.plus(deltaTopY),
                    endY = sh.endY?.plus(deltaTopY),
                    curveControlY = sh.curveControlY?.plus(deltaTopY),
                    customVertices = sh.customVertices.map { v -> v.copy(y = v.y + deltaTopY) }
                )
            }
        val movingTextBoxes = fromPage.textBoxes
            .filter { it.id in s.lassoSelectedTextBoxIds && !it.locked }
            .map { tb -> tb.copy(y = tb.y + deltaTopY) }
        val movingImages = fromPage.images
            .filter { it.id in s.lassoSelectedImageIds && !it.locked }
            .map { img -> img.copy(y = img.y + deltaTopY) }
        val movingTapes = fromPage.tapes
            .filter { it.id in s.lassoSelectedTapeIds && !it.locked }
            .map { tp ->
                tp.copy(
                    y = tp.y + deltaTopY,
                    endY = tp.endY?.plus(deltaTopY),
                    points = tp.points.map { it.copy(y = it.y + deltaTopY) }
                )
            }

        if (movingStrokes.isEmpty() && movingShapes.isEmpty() && movingTextBoxes.isEmpty() &&
            movingImages.isEmpty() && movingTapes.isEmpty()
        ) return

        val movedStrokeIds = movingStrokes.map { it.id }.toSet()
        val movedShapeIds = movingShapes.map { it.id }.toSet()
        val movedTextIds = movingTextBoxes.map { it.id }.toSet()
        val movedImageIds = movingImages.map { it.id }.toSet()
        val movedTapeIds = movingTapes.map { it.id }.toSet()

        val updatedFromPage = fromPage.copy(
            strokes = fromPage.strokes.filterNot { it.id in movedStrokeIds },
            shapes = fromPage.shapes.filterNot { it.id in movedShapeIds },
            textBoxes = fromPage.textBoxes.filterNot { it.id in movedTextIds },
            images = fromPage.images.filterNot { it.id in movedImageIds },
            tapes = fromPage.tapes.filterNot { it.id in movedTapeIds }
        )
        val updatedToPage = toPage.copy(
            strokes = toPage.strokes + movingStrokes,
            shapes = toPage.shapes + movingShapes,
            textBoxes = toPage.textBoxes + movingTextBoxes,
            images = toPage.images + movingImages,
            tapes = toPage.tapes + movingTapes
        )
        val updatedPages = doc.pages.toMutableList().apply {
            set(fromPageIndex, updatedFromPage)
            set(toPageIndex, updatedToPage)
        }
        val updatedDoc = doc.copy(pages = updatedPages, updatedAtMs = System.currentTimeMillis())
        _uiState.update {
            it.copy(
                notebook = updatedDoc,
                activePageIndex = toPageIndex,
                lassoSelectionPageIndex = toPageIndex,
                lassoSelectedStrokeIds = movedStrokeIds,
                lassoSelectedShapeIds = movedShapeIds,
                lassoSelectedTextBoxIds = movedTextIds,
                lassoSelectedImageIds = movedImageIds,
                lassoSelectedTapeIds = movedTapeIds
            )
        }
        refreshUndoRedoFlags()
        scheduleSave()
    }

    fun resizeLassoSelection(origBounds: Rect, newBounds: Rect, recordUndo: Boolean = false) {
        val s = _uiState.value
        if (s.isToolbarCollapsed || !s.hasLassoSelection) return
        val ow = origBounds.width.coerceAtLeast(12f)
        val oh = origBounds.height.coerceAtLeast(12f)
        val nw = newBounds.width.coerceAtLeast(24f)
        val nh = newBounds.height.coerceAtLeast(24f)
        val sx = nw / ow
        val sy = nh / oh
        val scaleAvg = (sx + sy) * 0.5f

        fun mapX(x: Float): Float = newBounds.left + (x - origBounds.left) * sx
        fun mapY(y: Float): Float = newBounds.top + (y - origBounds.top) * sy

        val targetIdx = s.lassoSelectionPageIndex ?: s.activePageIndex
        updatePageAtIndex(targetIdx, recordUndo = recordUndo) { page ->
            page.copy(
                strokes = page.strokes.map { st ->
                    if (st.id in s.lassoSelectedStrokeIds && !st.locked) {
                        st.copy(points = st.points.map { it.copy(x = mapX(it.x), y = mapY(it.y)) })
                    } else st
                },
                shapes = page.shapes.map { sh ->
                    if (sh.id in s.lassoSelectedShapeIds && !sh.locked) {
                        val nl = mapX(sh.left)
                        val nt = mapY(sh.top)
                        val nr = mapX(sh.right)
                        val nb = mapY(sh.bottom)
                        sh.copy(
                            left = minOf(nl, nr),
                            top = minOf(nt, nb),
                            right = maxOf(nl, nr),
                            bottom = maxOf(nt, nb),
                            startX = sh.startX?.let { mapX(it) },
                            startY = sh.startY?.let { mapY(it) },
                            endX = sh.endX?.let { mapX(it) },
                            endY = sh.endY?.let { mapY(it) },
                            curveControlX = sh.curveControlX?.let { mapX(it) },
                            curveControlY = sh.curveControlY?.let { mapY(it) },
                            customVertices = sh.customVertices.map { v -> v.copy(x = mapX(v.x), y = mapY(v.y)) }
                        )
                    } else sh
                },
                textBoxes = page.textBoxes.map { tb ->
                    if (tb.id in s.lassoSelectedTextBoxIds && !tb.locked) {
                        tb.copy(
                            x = mapX(tb.x),
                            y = mapY(tb.y),
                            width = (tb.width * sx).coerceIn(90f, 900f),
                            fontSizeSp = (tb.fontSizeSp * scaleAvg).coerceIn(10f, 64f)
                        )
                    } else tb
                },
                images = page.images.map { img ->
                    if (img.id in s.lassoSelectedImageIds && !img.locked) {
                        img.copy(
                            x = mapX(img.x),
                            y = mapY(img.y),
                            width = (img.width * sx).coerceIn(48f, 1800f),
                            height = (img.height * sy).coerceIn(48f, 1800f)
                        )
                    } else img
                },
                tapes = page.tapes.map { tp ->
                    if (tp.id in s.lassoSelectedTapeIds && !tp.locked) {
                        val nx = mapX(tp.x)
                        val ny = mapY(tp.y)
                        val nex = tp.endX?.let { mapX(it) }
                        val ney = tp.endY?.let { mapY(it) }
                        val mappedPts = tp.points.map { it.copy(x = mapX(it.x), y = mapY(it.y)) }
                        val nextW = if (nex != null && ney != null) {
                            kotlin.math.hypot(nex - nx, ney - ny).coerceAtLeast(36f)
                        } else {
                            (tp.width * sx).coerceIn(40f, 1800f)
                        }
                        val nextH = if (nex != null && ney != null || tp.points.size >= 2) {
                            (tp.height * scaleAvg).coerceIn(14f, 120f)
                        } else {
                            (tp.height * sy).coerceIn(24f, 1200f)
                        }
                        tp.copy(
                            x = nx,
                            y = ny,
                            endX = nex,
                            endY = ney,
                            width = nextW,
                            height = nextH,
                            points = mappedPts
                        )
                    } else tp
                }
            )
        }
    }

    fun rotateLassoSelection(deltaDeg: Float, pivot: Offset, recordUndo: Boolean = false) {
        val s = _uiState.value
        if (s.isToolbarCollapsed || !s.hasLassoSelection || kotlin.math.abs(deltaDeg) < 0.01f) return
        val rad = deltaDeg * (PI / 180.0)
        val c = cos(rad).toFloat()
        val sn = sin(rad).toFloat()

        fun rotPoint(x: Float, y: Float): Offset {
            val dx = x - pivot.x
            val dy = y - pivot.y
            return Offset(pivot.x + dx * c - dy * sn, pivot.y + dx * sn + dy * c)
        }

        val targetIdx = s.lassoSelectionPageIndex ?: s.activePageIndex
        updatePageAtIndex(targetIdx, recordUndo = recordUndo) { page ->
            page.copy(
                strokes = page.strokes.map { st ->
                    if (st.id in s.lassoSelectedStrokeIds && !st.locked) {
                        st.copy(points = st.points.map { p ->
                            val rp = rotPoint(p.x, p.y)
                            p.copy(x = rp.x, y = rp.y)
                        })
                    } else st
                },
                shapes = page.shapes.map { sh ->
                    if (sh.id in s.lassoSelectedShapeIds && !sh.locked) {
                        val center = Offset((sh.left + sh.right) * 0.5f, (sh.top + sh.bottom) * 0.5f)
                        val rc = rotPoint(center.x, center.y)
                        val d = rc - center
                        val rs = if (sh.startX != null && sh.startY != null) rotPoint(sh.startX, sh.startY) else null
                        val re = if (sh.endX != null && sh.endY != null) rotPoint(sh.endX, sh.endY) else null
                        sh.copy(
                            left = sh.left + d.x,
                            top = sh.top + d.y,
                            right = sh.right + d.x,
                            bottom = sh.bottom + d.y,
                            rotationDeg = (sh.rotationDeg + deltaDeg) % 360f,
                            startX = rs?.x ?: sh.startX,
                            startY = rs?.y ?: sh.startY,
                            endX = re?.x ?: sh.endX,
                            endY = re?.y ?: sh.endY
                        )
                    } else sh
                },
                textBoxes = page.textBoxes.map { tb ->
                    if (tb.id in s.lassoSelectedTextBoxIds && !tb.locked) {
                        val r = InkEngine.textBoxBoundingRect(tb)
                        val rc = rotPoint(r.center.x, r.center.y)
                        val d = rc - r.center
                        tb.copy(
                            x = tb.x + d.x,
                            y = tb.y + d.y,
                            rotationDeg = (tb.rotationDeg + deltaDeg) % 360f
                        )
                    } else tb
                },
                images = page.images.map { img ->
                    if (img.id in s.lassoSelectedImageIds && !img.locked) {
                        val center = Offset(img.x + img.width * 0.5f, img.y + img.height * 0.5f)
                        val rc = rotPoint(center.x, center.y)
                        val d = rc - center
                        img.copy(
                            x = img.x + d.x,
                            y = img.y + d.y,
                            rotationDeg = (img.rotationDeg + deltaDeg) % 360f
                        )
                    } else img
                },
                tapes = page.tapes.map { tp ->
                    if (tp.id in s.lassoSelectedTapeIds && !tp.locked) {
                        val rotPts = tp.points.map { p ->
                            val rp = rotPoint(p.x, p.y)
                            p.copy(x = rp.x, y = rp.y)
                        }
                        if (tp.endX != null && tp.endY != null) {
                            val rs = rotPoint(tp.x, tp.y)
                            val re = rotPoint(tp.endX, tp.endY)
                            tp.copy(x = rs.x, y = rs.y, endX = re.x, endY = re.y, points = rotPts)
                        } else if (rotPts.size >= 2) {
                            tp.copy(
                                x = rotPts.minOf { it.x },
                                y = rotPts.minOf { it.y },
                                points = rotPts
                            )
                        } else {
                            val center = Offset(tp.x + tp.width * 0.5f, tp.y + tp.height * 0.5f)
                            val rc = rotPoint(center.x, center.y)
                            val d = rc - center
                            tp.copy(x = tp.x + d.x, y = tp.y + d.y)
                        }
                    } else tp
                }
            )
        }
    }

    fun updateSelectedLassoAppearance(
        colorArgb: Long? = null,
        opacity: Float? = null,
        strokeWidth: Float? = null,
        recordUndo: Boolean = true
    ) {
        val s = _uiState.value
        if (s.isToolbarCollapsed || !s.hasLassoSelection) return
        val targetIdx = s.lassoSelectionPageIndex ?: s.activePageIndex
        updatePageAtIndex(targetIdx, recordUndo = recordUndo) { page ->
            page.copy(
                strokes = page.strokes.map { st ->
                    if (st.id in s.lassoSelectedStrokeIds && !st.locked) {
                        st.copy(
                            colorArgb = colorArgb ?: st.colorArgb,
                            opacity = opacity?.coerceIn(0.1f, 1f) ?: st.opacity,
                            width = strokeWidth?.coerceIn(1.5f, 36f) ?: st.width
                        )
                    } else st
                },
                shapes = page.shapes.map { sh ->
                    if (sh.id in s.lassoSelectedShapeIds && !sh.locked) {
                        sh.copy(
                            colorArgb = colorArgb ?: sh.colorArgb,
                            fillColorArgb = colorArgb ?: sh.fillColorArgb,
                            opacity = opacity?.coerceIn(0.1f, 1f) ?: sh.opacity,
                            strokeWidth = strokeWidth?.coerceIn(1.5f, 24f) ?: sh.strokeWidth
                        )
                    } else sh
                },
                textBoxes = page.textBoxes.map { tb ->
                    if (tb.id in s.lassoSelectedTextBoxIds && !tb.locked) {
                        tb.copy(
                            colorArgb = colorArgb ?: tb.colorArgb,
                            opacity = opacity?.coerceIn(0.15f, 1f) ?: tb.opacity
                        )
                    } else tb
                },
                tapes = page.tapes.map { tp ->
                    if (tp.id in s.lassoSelectedTapeIds && !tp.locked) {
                        tp.copy(colorArgb = colorArgb ?: tp.colorArgb)
                    } else tp
                }
            )
        }
    }

    fun duplicateSelectedLasso() {
        val s = _uiState.value
        if (s.isToolbarCollapsed || !s.hasLassoSelection) return
        val targetIdx = s.lassoSelectionPageIndex ?: s.activePageIndex
        val page = s.notebook?.pages?.getOrNull(targetIdx) ?: return
        val offset = 28f
        val groupRemap = mutableMapOf<String, String>()
        fun remapGroup(gid: String?): String? = gid?.let {
            groupRemap.getOrPut(it) { "grp_${UUID.randomUUID().toString().take(8)}" }
        }

        val clonedStrokes = page.strokes.filter { it.id in s.lassoSelectedStrokeIds }.map { st ->
            st.copy(
                id = "st_${UUID.randomUUID().toString().take(10)}",
                points = st.points.map { it.copy(x = it.x + offset, y = it.y + offset) },
                locked = false,
                groupId = remapGroup(st.groupId)
            )
        }
        val clonedShapes = page.shapes.filter { it.id in s.lassoSelectedShapeIds }.map { sh ->
            sh.copy(
                id = "sh_${UUID.randomUUID().toString().take(8)}",
                left = sh.left + offset,
                top = sh.top + offset,
                right = sh.right + offset,
                bottom = sh.bottom + offset,
                startX = sh.startX?.plus(offset),
                startY = sh.startY?.plus(offset),
                endX = sh.endX?.plus(offset),
                endY = sh.endY?.plus(offset),
                locked = false,
                groupId = remapGroup(sh.groupId)
            )
        }
        val clonedTextBoxes = page.textBoxes.filter { it.id in s.lassoSelectedTextBoxIds }.map { tb ->
            tb.copy(
                id = "tb_${UUID.randomUUID().toString().take(8)}",
                x = tb.x + offset,
                y = tb.y + offset,
                locked = false,
                groupId = remapGroup(tb.groupId)
            )
        }
        val clonedImages = page.images.filter { it.id in s.lassoSelectedImageIds }.map { img ->
            img.copy(
                id = "img_${UUID.randomUUID().toString().take(8)}",
                x = img.x + offset,
                y = img.y + offset,
                locked = false,
                groupId = remapGroup(img.groupId)
            )
        }
        val clonedTapes = page.tapes.filter { it.id in s.lassoSelectedTapeIds }.map { tp ->
            tp.copy(
                id = "tp_${UUID.randomUUID().toString().take(8)}",
                x = tp.x + offset,
                y = tp.y + offset,
                endX = tp.endX?.plus(offset),
                endY = tp.endY?.plus(offset),
                points = tp.points.map { it.copy(x = it.x + offset, y = it.y + offset) },
                locked = false,
                groupId = remapGroup(tp.groupId)
            )
        }

        updatePageAtIndex(targetIdx) { p ->
            p.copy(
                strokes = p.strokes + clonedStrokes,
                shapes = p.shapes + clonedShapes,
                textBoxes = p.textBoxes + clonedTextBoxes,
                images = p.images + clonedImages,
                tapes = p.tapes + clonedTapes
            )
        }
        _uiState.update {
            it.copy(
                lassoSelectedStrokeIds = clonedStrokes.map { st -> st.id }.toSet(),
                lassoSelectedShapeIds = clonedShapes.map { sh -> sh.id }.toSet(),
                lassoSelectedTextBoxIds = clonedTextBoxes.map { tb -> tb.id }.toSet(),
                lassoSelectedImageIds = clonedImages.map { img -> img.id }.toSet(),
                lassoSelectedTapeIds = clonedTapes.map { tp -> tp.id }.toSet(),
                lassoSelectionPageIndex = targetIdx,
                statusMessage = "Duplicated ${clonedStrokes.size + clonedShapes.size + clonedTextBoxes.size + clonedImages.size + clonedTapes.size} item(s)"
            )
        }
    }

    fun toggleLockSelectedLasso(explicitLock: Boolean? = null) {
        val s = _uiState.value
        if (s.isToolbarCollapsed || !s.hasLassoSelection) return
        val targetLocked = explicitLock ?: !areAllSelectedLassoItemsLocked()
        val targetIdx = s.lassoSelectionPageIndex ?: s.activePageIndex
        updatePageAtIndex(targetIdx) { page ->
            page.copy(
                strokes = page.strokes.map { if (it.id in s.lassoSelectedStrokeIds) it.copy(locked = targetLocked) else it },
                shapes = page.shapes.map { if (it.id in s.lassoSelectedShapeIds) it.copy(locked = targetLocked) else it },
                textBoxes = page.textBoxes.map { if (it.id in s.lassoSelectedTextBoxIds) it.copy(locked = targetLocked) else it },
                images = page.images.map { if (it.id in s.lassoSelectedImageIds) it.copy(locked = targetLocked) else it },
                tapes = page.tapes.map { if (it.id in s.lassoSelectedTapeIds) it.copy(locked = targetLocked) else it }
            )
        }
        _uiState.update {
            it.copy(statusMessage = if (targetLocked) "Selection locked" else "Selection unlocked")
        }
    }

    fun flipSelectedLassoHorizontal() {
        val s = _uiState.value
        val bounds = computeLassoSelectionDocBounds() ?: return
        val cx = bounds.center.x
        val targetIdx = s.lassoSelectionPageIndex ?: s.activePageIndex
        updatePageAtIndex(targetIdx) { page ->
            page.copy(
                strokes = page.strokes.map { st ->
                    if (st.id in s.lassoSelectedStrokeIds && !st.locked) {
                        st.copy(points = st.points.map { it.copy(x = 2f * cx - it.x) })
                    } else st
                },
                shapes = page.shapes.map { sh ->
                    if (sh.id in s.lassoSelectedShapeIds && !sh.locked) {
                        val nl = 2f * cx - sh.right
                        val nr = 2f * cx - sh.left
                        sh.copy(
                            left = minOf(nl, nr),
                            right = maxOf(nl, nr),
                            startX = sh.startX?.let { 2f * cx - it },
                            endX = sh.endX?.let { 2f * cx - it },
                            rotationDeg = (-sh.rotationDeg) % 360f
                        )
                    } else sh
                },
                textBoxes = page.textBoxes.map { tb ->
                    if (tb.id in s.lassoSelectedTextBoxIds && !tb.locked) {
                        val r = InkEngine.textBoxBoundingRect(tb)
                        val newCx = 2f * cx - r.center.x
                        tb.copy(x = newCx - r.width * 0.5f, rotationDeg = (-tb.rotationDeg) % 360f)
                    } else tb
                },
                images = page.images.map { img ->
                    if (img.id in s.lassoSelectedImageIds && !img.locked) {
                        val newCx = 2f * cx - (img.x + img.width * 0.5f)
                        img.copy(
                            x = newCx - img.width * 0.5f,
                            flipH = !img.flipH,
                            rotationDeg = (-img.rotationDeg) % 360f
                        )
                    } else img
                },
                tapes = page.tapes.map { tp ->
                    if (tp.id in s.lassoSelectedTapeIds && !tp.locked) {
                        val flippedPts = tp.points.map { it.copy(x = 2f * cx - it.x) }
                        if (tp.endX != null) {
                            tp.copy(x = 2f * cx - tp.x, endX = 2f * cx - tp.endX, points = flippedPts)
                        } else if (flippedPts.size >= 2) {
                            tp.copy(x = flippedPts.minOf { it.x }, points = flippedPts)
                        } else {
                            tp.copy(x = 2f * cx - (tp.x + tp.width))
                        }
                    } else tp
                }
            )
        }
    }

    fun flipSelectedLassoVertical() {
        val s = _uiState.value
        val bounds = computeLassoSelectionDocBounds() ?: return
        val cy = bounds.center.y
        val targetIdx = s.lassoSelectionPageIndex ?: s.activePageIndex
        updatePageAtIndex(targetIdx) { page ->
            page.copy(
                strokes = page.strokes.map { st ->
                    if (st.id in s.lassoSelectedStrokeIds && !st.locked) {
                        st.copy(points = st.points.map { it.copy(y = 2f * cy - it.y) })
                    } else st
                },
                shapes = page.shapes.map { sh ->
                    if (sh.id in s.lassoSelectedShapeIds && !sh.locked) {
                        val nt = 2f * cy - sh.bottom
                        val nb = 2f * cy - sh.top
                        sh.copy(
                            top = minOf(nt, nb),
                            bottom = maxOf(nt, nb),
                            startY = sh.startY?.let { 2f * cy - it },
                            endY = sh.endY?.let { 2f * cy - it },
                            rotationDeg = (-sh.rotationDeg) % 360f
                        )
                    } else sh
                },
                textBoxes = page.textBoxes.map { tb ->
                    if (tb.id in s.lassoSelectedTextBoxIds && !tb.locked) {
                        val r = InkEngine.textBoxBoundingRect(tb)
                        val newCy = 2f * cy - r.center.y
                        tb.copy(y = newCy - r.height * 0.5f, rotationDeg = (-tb.rotationDeg) % 360f)
                    } else tb
                },
                images = page.images.map { img ->
                    if (img.id in s.lassoSelectedImageIds && !img.locked) {
                        val newCy = 2f * cy - (img.y + img.height * 0.5f)
                        img.copy(
                            y = newCy - img.height * 0.5f,
                            flipV = !img.flipV,
                            rotationDeg = (-img.rotationDeg) % 360f
                        )
                    } else img
                },
                tapes = page.tapes.map { tp ->
                    if (tp.id in s.lassoSelectedTapeIds && !tp.locked) {
                        val flippedPts = tp.points.map { it.copy(y = 2f * cy - it.y) }
                        if (tp.endY != null) {
                            tp.copy(y = 2f * cy - tp.y, endY = 2f * cy - tp.endY, points = flippedPts)
                        } else if (flippedPts.size >= 2) {
                            tp.copy(y = flippedPts.minOf { it.y }, points = flippedPts)
                        } else {
                            tp.copy(y = 2f * cy - (tp.y + tp.height))
                        }
                    } else tp
                }
            )
        }
    }

    fun bringSelectedLassoToFront() {
        val s = _uiState.value
        if (!s.hasLassoSelection) return
        val targetIdx = s.lassoSelectionPageIndex ?: s.activePageIndex
        updatePageAtIndex(targetIdx) { page ->
            val maxZ = (
                page.strokes.map { it.zOrder } +
                    page.shapes.map { it.zOrder } +
                    page.textBoxes.map { it.zOrder } +
                    page.images.map { it.zOrder } +
                    page.tapes.map { it.zOrder }
                ).maxOrNull() ?: 0
            val nextZ = maxZ + 1
            page.copy(
                strokes = page.strokes.filterNot { it.id in s.lassoSelectedStrokeIds } +
                    page.strokes.filter { it.id in s.lassoSelectedStrokeIds }.map { it.copy(zOrder = nextZ) },
                shapes = page.shapes.filterNot { it.id in s.lassoSelectedShapeIds } +
                    page.shapes.filter { it.id in s.lassoSelectedShapeIds }.map { it.copy(zOrder = nextZ) },
                textBoxes = page.textBoxes.filterNot { it.id in s.lassoSelectedTextBoxIds } +
                    page.textBoxes.filter { it.id in s.lassoSelectedTextBoxIds }.map { it.copy(zOrder = nextZ) },
                images = page.images.filterNot { it.id in s.lassoSelectedImageIds } +
                    page.images.filter { it.id in s.lassoSelectedImageIds }.map { it.copy(zOrder = nextZ) },
                tapes = page.tapes.filterNot { it.id in s.lassoSelectedTapeIds } +
                    page.tapes.filter { it.id in s.lassoSelectedTapeIds }.map { it.copy(zOrder = nextZ) }
            )
        }
        _uiState.update { it.copy(statusMessage = "Brought selection to front") }
    }

    fun sendSelectedLassoToBack() {
        val s = _uiState.value
        if (!s.hasLassoSelection) return
        val targetIdx = s.lassoSelectionPageIndex ?: s.activePageIndex
        updatePageAtIndex(targetIdx) { page ->
            val minZ = (
                page.strokes.map { it.zOrder } +
                    page.shapes.map { it.zOrder } +
                    page.textBoxes.map { it.zOrder } +
                    page.images.map { it.zOrder } +
                    page.tapes.map { it.zOrder }
                ).minOrNull() ?: 0
            val nextZ = minZ - 1
            page.copy(
                strokes = page.strokes.filter { it.id in s.lassoSelectedStrokeIds }.map { it.copy(zOrder = nextZ) } +
                    page.strokes.filterNot { it.id in s.lassoSelectedStrokeIds },
                shapes = page.shapes.filter { it.id in s.lassoSelectedShapeIds }.map { it.copy(zOrder = nextZ) } +
                    page.shapes.filterNot { it.id in s.lassoSelectedShapeIds },
                textBoxes = page.textBoxes.filter { it.id in s.lassoSelectedTextBoxIds }.map { it.copy(zOrder = nextZ) } +
                    page.textBoxes.filterNot { it.id in s.lassoSelectedTextBoxIds },
                images = page.images.filter { it.id in s.lassoSelectedImageIds }.map { it.copy(zOrder = nextZ) } +
                    page.images.filterNot { it.id in s.lassoSelectedImageIds },
                tapes = page.tapes.filter { it.id in s.lassoSelectedTapeIds }.map { it.copy(zOrder = nextZ) } +
                    page.tapes.filterNot { it.id in s.lassoSelectedTapeIds }
            )
        }
        _uiState.update { it.copy(statusMessage = "Sent selection to back") }
    }

    fun toggleLassoKeepAspectRatio() {
        _uiState.update { it.copy(lassoKeepAspectRatio = !it.lassoKeepAspectRatio) }
    }

    fun groupSelectedLasso() {
        val s = _uiState.value
        if (s.totalLassoSelectedCount < 2) return
        val gid = "grp_${UUID.randomUUID().toString().take(8)}"
        val targetIdx = s.lassoSelectionPageIndex ?: s.activePageIndex
        updatePageAtIndex(targetIdx) { page ->
            page.copy(
                strokes = page.strokes.map { if (it.id in s.lassoSelectedStrokeIds) it.copy(groupId = gid) else it },
                shapes = page.shapes.map { if (it.id in s.lassoSelectedShapeIds) it.copy(groupId = gid) else it },
                textBoxes = page.textBoxes.map { if (it.id in s.lassoSelectedTextBoxIds) it.copy(groupId = gid) else it },
                images = page.images.map { if (it.id in s.lassoSelectedImageIds) it.copy(groupId = gid) else it },
                tapes = page.tapes.map { if (it.id in s.lassoSelectedTapeIds) it.copy(groupId = gid) else it }
            )
        }
        _uiState.update { it.copy(statusMessage = "Objects grouped") }
    }

    fun ungroupSelectedLasso() {
        val s = _uiState.value
        if (!s.hasLassoSelection) return
        val targetIdx = s.lassoSelectionPageIndex ?: s.activePageIndex
        updatePageAtIndex(targetIdx) { page ->
            page.copy(
                strokes = page.strokes.map { if (it.id in s.lassoSelectedStrokeIds) it.copy(groupId = null) else it },
                shapes = page.shapes.map { if (it.id in s.lassoSelectedShapeIds) it.copy(groupId = null) else it },
                textBoxes = page.textBoxes.map { if (it.id in s.lassoSelectedTextBoxIds) it.copy(groupId = null) else it },
                images = page.images.map { if (it.id in s.lassoSelectedImageIds) it.copy(groupId = null) else it },
                tapes = page.tapes.map { if (it.id in s.lassoSelectedTapeIds) it.copy(groupId = null) else it }
            )
        }
        _uiState.update { it.copy(statusMessage = "Objects ungrouped") }
    }

    fun copySelectedLasso() {
        val s = _uiState.value
        val targetIdx = s.lassoSelectionPageIndex ?: s.activePageIndex
        val page = s.notebook?.pages?.getOrNull(targetIdx) ?: return
        val buffer = CopiedCanvasBuffer(
            strokes = page.strokes.filter { it.id in s.lassoSelectedStrokeIds },
            shapes = page.shapes.filter { it.id in s.lassoSelectedShapeIds },
            textBoxes = page.textBoxes.filter { it.id in s.lassoSelectedTextBoxIds },
            images = page.images.filter { it.id in s.lassoSelectedImageIds },
            tapes = page.tapes.filter { it.id in s.lassoSelectedTapeIds }
        )
        copiedCanvasBuffer = buffer
        _uiState.update {
            it.copy(
                hasCopiedCanvasSelection = buffer.totalCount > 0,
                statusMessage = "Copied ${buffer.totalCount} item(s)"
            )
        }
    }

    fun cutSelectedLasso() {
        copySelectedLasso()
        deleteSelectedLasso()
    }

    fun pasteCopiedStrokes() {
        pasteCopiedSelection()
    }

    fun pasteCopiedSelection() {
        if (copiedCanvasBuffer.totalCount == 0) return
        val offset = 28f
        val groupRemap = mutableMapOf<String, String>()
        fun remapGroup(gid: String?): String? = gid?.let {
            groupRemap.getOrPut(it) { "grp_${UUID.randomUUID().toString().take(8)}" }
        }
        val clonedStrokes = copiedCanvasBuffer.strokes.map { st ->
            st.copy(
                id = "st_${UUID.randomUUID().toString().take(10)}",
                points = st.points.map { it.copy(x = it.x + offset, y = it.y + offset) },
                locked = false,
                groupId = remapGroup(st.groupId)
            )
        }
        val clonedShapes = copiedCanvasBuffer.shapes.map { sh ->
            sh.copy(
                id = "sh_${UUID.randomUUID().toString().take(8)}",
                left = sh.left + offset,
                top = sh.top + offset,
                right = sh.right + offset,
                bottom = sh.bottom + offset,
                startX = sh.startX?.plus(offset),
                startY = sh.startY?.plus(offset),
                endX = sh.endX?.plus(offset),
                endY = sh.endY?.plus(offset),
                locked = false,
                groupId = remapGroup(sh.groupId)
            )
        }
        val clonedTextBoxes = copiedCanvasBuffer.textBoxes.map { tb ->
            tb.copy(
                id = "tb_${UUID.randomUUID().toString().take(8)}",
                x = tb.x + offset,
                y = tb.y + offset,
                locked = false,
                groupId = remapGroup(tb.groupId)
            )
        }
        val clonedImages = copiedCanvasBuffer.images.map { img ->
            img.copy(
                id = "img_${UUID.randomUUID().toString().take(8)}",
                x = img.x + offset,
                y = img.y + offset,
                locked = false,
                groupId = remapGroup(img.groupId)
            )
        }
        val clonedTapes = copiedCanvasBuffer.tapes.map { tp ->
            tp.copy(
                id = "tp_${UUID.randomUUID().toString().take(8)}",
                x = tp.x + offset,
                y = tp.y + offset,
                endX = tp.endX?.plus(offset),
                endY = tp.endY?.plus(offset),
                points = tp.points.map { it.copy(x = it.x + offset, y = it.y + offset) },
                locked = false,
                groupId = remapGroup(tp.groupId)
            )
        }
        val activeIdx = _uiState.value.activePageIndex
        updatePageAtIndex(activeIdx) { page ->
            page.copy(
                strokes = page.strokes + clonedStrokes,
                shapes = page.shapes + clonedShapes,
                textBoxes = page.textBoxes + clonedTextBoxes,
                images = page.images + clonedImages,
                tapes = page.tapes + clonedTapes
            )
        }
        _uiState.update {
            it.copy(
                activeTool = ToolType.LASSO,
                lassoSelectedStrokeIds = clonedStrokes.map { st -> st.id }.toSet(),
                lassoSelectedShapeIds = clonedShapes.map { sh -> sh.id }.toSet(),
                lassoSelectedTextBoxIds = clonedTextBoxes.map { tb -> tb.id }.toSet(),
                lassoSelectedImageIds = clonedImages.map { img -> img.id }.toSet(),
                lassoSelectedTapeIds = clonedTapes.map { tp -> tp.id }.toSet(),
                lassoSelectionPageIndex = activeIdx,
                statusMessage = "Pasted ${copiedCanvasBuffer.totalCount} item(s)"
            )
        }
    }

    fun deleteSelectedLasso() {
        val s = _uiState.value
        if (!s.hasLassoSelection) return
        val targetIdx = s.lassoSelectionPageIndex ?: s.activePageIndex
        updatePageAtIndex(targetIdx) { page ->
            page.copy(
                strokes = page.strokes.filterNot { it.id in s.lassoSelectedStrokeIds },
                shapes = page.shapes.filterNot { it.id in s.lassoSelectedShapeIds },
                textBoxes = page.textBoxes.filterNot { it.id in s.lassoSelectedTextBoxIds },
                images = page.images.filterNot { it.id in s.lassoSelectedImageIds },
                tapes = page.tapes.filterNot { it.id in s.lassoSelectedTapeIds }
            )
        }
        clearLassoSelection()
    }

    fun startLassoOcr(regionBitmap: Bitmap?) {
        val s = _uiState.value
        val bounds = computeLassoSelectionDocBounds()
        val pIdx = s.lassoSelectionPageIndex ?: s.activePageIndex
        val tLeft = bounds?.left ?: 80f
        val tTop = bounds?.top ?: 120f

        if (!s.settings.aiExternalDataConsentGranted) {
            _uiState.update {
                it.copy(
                    lassoOcrState = LassoOcrState(
                        isVisible = true,
                        uiState = AiAssistantUiState.Error("Consent required to send handwriting snapshot to Gemini AI."),
                        targetPageIndex = pIdx,
                        targetLeft = tLeft,
                        targetTop = tTop
                    )
                )
            }
            return
        }
        if (regionBitmap == null) {
            _uiState.update {
                it.copy(
                    lassoOcrState = LassoOcrState(
                        isVisible = true,
                        uiState = AiAssistantUiState.Error("Select handwritten strokes before converting to text."),
                        targetPageIndex = pIdx,
                        targetLeft = tLeft,
                        targetTop = tTop
                    )
                )
            }
            return
        }
        ocrJob?.cancel()
        _uiState.update {
            it.copy(
                lassoOcrState = LassoOcrState(
                    isVisible = true,
                    uiState = AiAssistantUiState.Loading,
                    targetPageIndex = pIdx,
                    targetLeft = tLeft,
                    targetTop = tTop
                )
            )
        }
        ocrJob = viewModelScope.launch {
            aiRepo.recognizeHandwritingOcr(regionBitmap).collect { aiRes ->
                _uiState.update { curr ->
                    curr.copy(
                        lassoOcrState = curr.lassoOcrState.copy(
                            isVisible = true,
                            uiState = aiRes
                        )
                    )
                }
            }
        }
    }

    fun dismissLassoOcr() {
        ocrJob?.cancel()
        _uiState.update { it.copy(lassoOcrState = LassoOcrState()) }
    }

    fun replaceSelectionWithText(recognizedText: String) {
        val clean = recognizedText.trim()
        if (clean.isEmpty()) return
        val s = _uiState.value
        val ocr = s.lassoOcrState
        val targetIdx = s.lassoSelectionPageIndex ?: ocr.targetPageIndex
        val bounds = computeLassoSelectionDocBounds()
        val x = bounds?.left ?: ocr.targetLeft
        val y = bounds?.top ?: ocr.targetTop
        val tb = CanvasTextBox(
            id = "tb_${UUID.randomUUID().toString().take(8)}",
            x = x,
            y = y,
            width = (bounds?.width ?: 340f).coerceIn(220f, 520f),
            text = clean,
            fontSizeSp = s.textFontSizeSp,
            colorArgb = s.activeColorArgb,
            fontChoice = s.textFontChoice
        )
        updatePageAtIndex(targetIdx) { page ->
            page.copy(
                strokes = page.strokes.filterNot { it.id in s.lassoSelectedStrokeIds },
                textBoxes = page.textBoxes + tb
            )
        }
        _uiState.update {
            it.copy(
                lassoSelectedStrokeIds = emptySet(),
                lassoSelectedShapeIds = emptySet(),
                lassoSelectedTextBoxIds = setOf(tb.id),
                lassoSelectedImageIds = emptySet(),
                lassoSelectionPageIndex = targetIdx,
                lassoOcrState = LassoOcrState(),
                statusMessage = "Replaced handwriting with text"
            )
        }
    }

    fun convertSelectionToText(recognizedText: String) {
        val clean = recognizedText.trim()
        if (clean.isEmpty()) return
        val s = _uiState.value
        val ocr = s.lassoOcrState
        val targetIdx = s.lassoSelectionPageIndex ?: ocr.targetPageIndex
        val bounds = computeLassoSelectionDocBounds()
        val x = bounds?.left ?: ocr.targetLeft
        val y = (bounds?.bottom ?: ocr.targetTop) + 18f
        val tb = CanvasTextBox(
            id = "tb_${UUID.randomUUID().toString().take(8)}",
            x = x,
            y = y,
            width = (bounds?.width ?: 340f).coerceIn(220f, 520f),
            text = clean,
            fontSizeSp = s.textFontSizeSp,
            colorArgb = s.activeColorArgb,
            fontChoice = s.textFontChoice
        )
        updatePageAtIndex(targetIdx) { page ->
            page.copy(textBoxes = page.textBoxes + tb)
        }
        _uiState.update {
            it.copy(
                lassoSelectedTextBoxIds = it.lassoSelectedTextBoxIds + tb.id,
                lassoSelectionPageIndex = targetIdx,
                lassoOcrState = LassoOcrState(),
                statusMessage = "Added converted text box"
            )
        }
    }

    private fun updatePageAtIndex(
        pageIndex: Int,
        recordUndo: Boolean = true,
        transform: (NotebookPage) -> NotebookPage
    ) {
        val state = _uiState.value
        val doc = state.notebook ?: return
        val page = doc.pages.getOrNull(pageIndex) ?: return
        val updatedPage = transform(page)
        if (updatedPage == page) return

        if (recordUndo) {
            val stack = undoStacks.getOrPut(page.id) { ArrayDeque() }
            if (stack.size >= 50) stack.removeFirst()
            stack.addLast(page)
            redoStacks[page.id]?.clear()
        }

        val updatedPages = doc.pages.toMutableList().apply {
            set(pageIndex, updatedPage)
        }
        val updatedDoc = doc.copy(pages = updatedPages, updatedAtMs = System.currentTimeMillis())
        _uiState.update { it.copy(notebook = updatedDoc) }
        refreshUndoRedoFlags()
        scheduleSave()
    }

    // --- Media & Imports ---

    fun importImage(context: Context, uri: Uri) {
        viewModelScope.launch {
            DocumentImporter.copyImageToInternalStorage(context, uri)
                .onSuccess { path ->
                    val img = CanvasImageItem(
                        id = "img_${UUID.randomUUID().toString().take(8)}",
                        uriString = path,
                        x = 120f,
                        y = 180f,
                        width = 340f,
                        height = 260f
                    )
                    updateActivePage { it.copy(images = it.images + img) }
                    _uiState.update { it.copy(selectedImageId = img.id, statusMessage = "Image added to canvas") }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = err.localizedMessage ?: "Failed to import image") }
                }
        }
    }

    fun moveOrResizeImage(
        id: String,
        dx: Float = 0f,
        dy: Float = 0f,
        scaleFactor: Float = 1f,
        widthDelta: Float = 0f,
        heightDelta: Float = 0f,
        rotateDelta: Float = 0f
    ) {
        if (_uiState.value.isToolbarCollapsed) return
        val unbounded = _uiState.value.notebook?.isInfiniteCanvas == true
        updateActivePage(recordUndo = false) { page ->
            page.copy(images = page.images.map { img ->
                if (img.id != id) img
                else {
                    val nextW = ((img.width * scaleFactor) + widthDelta).coerceIn(80f, 1800f)
                    val nextH = ((img.height * scaleFactor) + heightDelta).coerceIn(80f, 1800f)
                    img.copy(
                        x = if (unbounded) img.x + dx else (img.x + dx).coerceAtLeast(0f),
                        y = if (unbounded) img.y + dy else (img.y + dy).coerceAtLeast(0f),
                        width = nextW,
                        height = nextH,
                        rotationDeg = (img.rotationDeg + rotateDelta) % 360f
                    )
                }
            })
        }
    }

    fun selectImage(id: String?) {
        if (_uiState.value.isToolbarCollapsed) return
        _uiState.update { it.copy(selectedImageId = id) }
    }

    fun deleteImage(id: String) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage { page -> page.copy(images = page.images.filterNot { it.id == id }) }
        _uiState.update { it.copy(selectedImageId = null) }
    }

    fun insertVideoToCanvas(title: String, sourceUri: String, startSec: Int, endSec: Int?) {
        val cleanEnd = endSec?.takeIf { it > startSec }
        val item = CanvasVideoItem(
            id = "vid_${UUID.randomUUID().toString().take(8)}",
            title = title.ifBlank { "Lecture Video Clip" },
            sourceUri = sourceUri.ifBlank { "local://lecture" },
            startSeconds = startSec.coerceAtLeast(0),
            endSeconds = cleanEnd,
            x = 100f,
            y = 180f,
            width = 360f,
            height = 220f
        )
        updateActivePage { it.copy(videos = it.videos + item) }
        _uiState.update { it.copy(selectedVideoId = item.id, activePanel = WorkspacePanel.NONE, statusMessage = "Video card pinned to page") }
    }

    fun moveOrResizeVideo(
        id: String,
        dx: Float = 0f,
        dy: Float = 0f,
        widthDelta: Float = 0f,
        heightDelta: Float = 0f
    ) {
        if (_uiState.value.isToolbarCollapsed) return
        val unbounded = _uiState.value.notebook?.isInfiniteCanvas == true
        updateActivePage(recordUndo = false) { page ->
            page.copy(videos = page.videos.map { vid ->
                if (vid.id != id) vid
                else vid.copy(
                    x = if (unbounded) vid.x + dx else (vid.x + dx).coerceAtLeast(0f),
                    y = if (unbounded) vid.y + dy else (vid.y + dy).coerceAtLeast(0f),
                    width = (vid.width + widthDelta).coerceIn(180f, 1400f),
                    height = (vid.height + heightDelta).coerceIn(120f, 1000f)
                )
            })
        }
    }

    fun selectVideo(id: String?) {
        if (_uiState.value.isToolbarCollapsed) return
        _uiState.update { it.copy(selectedVideoId = id) }
    }

    fun deleteVideoItem(id: String) {
        if (_uiState.value.isToolbarCollapsed) return
        updateActivePage { page -> page.copy(videos = page.videos.filterNot { it.id == id }) }
        _uiState.update { it.copy(selectedVideoId = null) }
    }

    fun importPdf(context: Context, uri: Uri, position: PdfImportPosition = PdfImportPosition.AT_LAST) {
        viewModelScope.launch {
            _uiState.update { it.copy(statusMessage = "Importing PDF pages...") }
            DocumentImporter.importPdfProgressive(context, uri)
                .onSuccess { progressive ->
                    val state = _uiState.value
                    val doc = state.notebook ?: return@onSuccess
                    val insertIndex = when (position) {
                        PdfImportPosition.AT_FIRST -> 0
                        PdfImportPosition.BEFORE_CURRENT -> state.activePageIndex.coerceIn(0, doc.pages.size)
                        PdfImportPosition.AT_CURRENT -> (state.activePageIndex + 1).coerceIn(0, doc.pages.size)
                        PdfImportPosition.AT_LAST -> doc.pages.size
                    }
                    val newPages = progressive.pageMetas.mapIndexed { idx, meta ->
                        NotebookPage(
                            id = "pg_${UUID.randomUUID().toString().take(8)}",
                            index = insertIndex + idx,
                            template = PaperTemplate.BLANK,
                            backgroundImagePath = meta.targetPath,
                            sourcePdfPath = progressive.localPdfPath,
                            pdfPageIndex = meta.pdfPageIndex,
                            aspectRatioOverride = meta.aspectRatio
                        )
                    }
                    val mergedPages = doc.pages.toMutableList().apply {
                        addAll(insertIndex, newPages)
                    }.mapIndexed { idx, p -> p.copy(index = idx) }
                    val updated = doc.copy(
                        pages = mergedPages,
                        pageAspectRatio = mergedPages.firstOrNull()?.let { it.aspectRatioOverride ?: it.sizePreset.aspectRatio }
                            ?: doc.pageAspectRatio,
                        updatedAtMs = System.currentTimeMillis()
                    )
                    _uiState.update {
                        it.copy(
                            notebook = updated,
                            activePageIndex = insertIndex,
                            activePanel = WorkspacePanel.NONE,
                            statusMessage = "Imported ${progressive.pageMetas.size} PDF page(s) (${position.label})"
                        )
                    }
                    refreshUndoRedoFlags()
                    saveNow()
                    viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
                        DocumentImporter.renderRemainingPdfPages(progressive)
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = err.localizedMessage ?: "PDF import failed") }
                }
        }
    }

    fun importDoc(context: Context, uri: Uri, mimeType: String?) {
        viewModelScope.launch {
            DocumentImporter.importDocText(context, uri, mimeType)
                .onSuccess { extractedText ->
                    addOrUpdateTextBox(90f, 140f, extractedText.take(2500))
                    _uiState.update {
                        it.copy(
                            activePanel = WorkspacePanel.NONE,
                            statusMessage = "Imported document text onto page"
                        )
                    }
                }
                .onFailure { err ->
                    _uiState.update { it.copy(statusMessage = err.localizedMessage ?: "Document import failed") }
                }
        }
    }

    // --- Video Bookmarks ---

    fun addVideoBookmark(title: String, source: String, timestampSec: Int, note: String, endTimestampSec: Int? = null) {
        val doc = _uiState.value.notebook ?: return
        val start = timestampSec.coerceAtLeast(0)
        val end = endTimestampSec?.takeIf { it > start }
        val bm = VideoBookmark(
            id = "vb_${UUID.randomUUID().toString().take(8)}",
            title = title.ifBlank { "Lecture Bookmark" },
            videoSource = source.ifBlank { "Local Lecture Video" },
            timestampSeconds = start,
            endTimestampSeconds = end,
            note = note
        )
        val updated = doc.copy(videoBookmarks = doc.videoBookmarks + bm, updatedAtMs = System.currentTimeMillis())
        _uiState.update { it.copy(notebook = updated) }
        scheduleSave()
    }

    fun deleteVideoBookmark(id: String) {
        val doc = _uiState.value.notebook ?: return
        val updated = doc.copy(videoBookmarks = doc.videoBookmarks.filterNot { it.id == id })
        _uiState.update { it.copy(notebook = updated) }
        scheduleSave()
    }

    // --- Clipboard Vault ---

    fun saveClipboardSnippet(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            localRepo.addClip(clean)
            _uiState.update { it.copy(statusMessage = "Saved to Clipboard Vault") }
        }
    }

    fun toggleClipboardPin(id: String) {
        viewModelScope.launch {
            localRepo.toggleClipPinned(id)
        }
    }

    fun insertClipboardSnippetAtSmartPosition(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || _uiState.value.isToolbarCollapsed) return
        val page = _uiState.value.activePage ?: return
        var candX = 80f
        var candY = 120f
        val boxW = 240f
        val boxH = 78f
        val occupiedRects = page.textBoxes.map { InkEngine.textBoxBoundingRect(it) } +
            page.shapes.map { InkEngine.shapeBoundingRect(it) }
        var attempts = 0
        while (attempts < 28) {
            val overlaps = occupiedRects.any { r ->
                candX < r.right + 14f &&
                    (candX + boxW) > r.left - 14f &&
                    candY < r.bottom + 14f &&
                    (candY + boxH) > r.top - 14f
            }
            if (!overlaps) break
            candY += 96f
            if (candY > 820f) {
                candY = 120f
                candX += 240f
            }
            attempts++
        }
        addOrUpdateTextBox(candX, candY, clean)
        _uiState.update {
            it.copy(
                activePanel = WorkspacePanel.NONE,
                statusMessage = "Inserted note onto page"
            )
        }
    }

    fun deleteClipboardItem(id: String) {
        viewModelScope.launch { localRepo.deleteClip(id) }
    }

    fun clearClipboardHistory() {
        viewModelScope.launch { localRepo.clearClips() }
    }

    // --- Undo / Redo ---

    fun undo() {
        val doc = _uiState.value.notebook ?: return
        val page = doc.pages.getOrNull(_uiState.value.activePageIndex) ?: return
        val uStack = undoStacks[page.id] ?: return
        if (uStack.isEmpty()) return
        val previous = uStack.removeLast()
        redoStacks.getOrPut(page.id) { ArrayDeque() }.addLast(page)
        val updatedPages = doc.pages.toMutableList().apply { set(_uiState.value.activePageIndex, previous) }
        _uiState.update { it.copy(notebook = doc.copy(pages = updatedPages, updatedAtMs = System.currentTimeMillis())) }
        refreshUndoRedoFlags()
        scheduleSave()
    }

    fun redo() {
        val doc = _uiState.value.notebook ?: return
        val page = doc.pages.getOrNull(_uiState.value.activePageIndex) ?: return
        val rStack = redoStacks[page.id] ?: return
        if (rStack.isEmpty()) return
        val next = rStack.removeLast()
        undoStacks.getOrPut(page.id) { ArrayDeque() }.addLast(page)
        val updatedPages = doc.pages.toMutableList().apply { set(_uiState.value.activePageIndex, next) }
        _uiState.update { it.copy(notebook = doc.copy(pages = updatedPages, updatedAtMs = System.currentTimeMillis())) }
        refreshUndoRedoFlags()
        scheduleSave()
    }

    private fun refreshUndoRedoFlags() {
        val page = _uiState.value.activePage
        val canU = page != null && (undoStacks[page.id]?.isNotEmpty() == true)
        val canR = page != null && (redoStacks[page.id]?.isNotEmpty() == true)
        _uiState.update { it.copy(canUndo = canU, canRedo = canR) }
    }

    // --- Page & Template Management ---

    fun selectPage(index: Int) {
        val doc = _uiState.value.notebook ?: return
        if (index in doc.pages.indices && index != _uiState.value.activePageIndex) {
            _uiState.update {
                val keepLasso = it.lassoSelectionPageIndex == index
                it.copy(
                    activePageIndex = index,
                    lassoSelectedStrokeIds = if (keepLasso) it.lassoSelectedStrokeIds else emptySet(),
                    lassoSelectedShapeIds = if (keepLasso) it.lassoSelectedShapeIds else emptySet(),
                    lassoSelectedTextBoxIds = if (keepLasso) it.lassoSelectedTextBoxIds else emptySet(),
                    lassoSelectedImageIds = if (keepLasso) it.lassoSelectedImageIds else emptySet(),
                    lassoSelectedTapeIds = if (keepLasso) it.lassoSelectedTapeIds else emptySet(),
                    lassoSelectionPageIndex = if (keepLasso) it.lassoSelectionPageIndex else null
                )
            }
            refreshUndoRedoFlags()
        }
    }

    fun syncScrolledPage(index: Int) {
        val doc = _uiState.value.notebook ?: return
        if (index in doc.pages.indices && index != _uiState.value.activePageIndex) {
            _uiState.update {
                val keepLasso = it.lassoSelectionPageIndex == index
                it.copy(
                    activePageIndex = index,
                    lassoSelectedStrokeIds = if (keepLasso) it.lassoSelectedStrokeIds else emptySet(),
                    lassoSelectedShapeIds = if (keepLasso) it.lassoSelectedShapeIds else emptySet(),
                    lassoSelectedTextBoxIds = if (keepLasso) it.lassoSelectedTextBoxIds else emptySet(),
                    lassoSelectedImageIds = if (keepLasso) it.lassoSelectedImageIds else emptySet(),
                    lassoSelectedTapeIds = if (keepLasso) it.lassoSelectedTapeIds else emptySet(),
                    lassoSelectionPageIndex = if (keepLasso) it.lassoSelectionPageIndex else null
                )
            }
            refreshUndoRedoFlags()
        }
    }

    fun jumpToPageNumber(oneBasedPage: Int) {
        val doc = _uiState.value.notebook ?: return
        if (doc.pages.isEmpty()) return
        val targetIndex = (oneBasedPage - 1).coerceIn(0, doc.pages.lastIndex)
        selectPage(targetIndex)
    }

    fun addPage(template: PaperTemplate = PaperTemplate.BLANK) {
        val doc = _uiState.value.notebook ?: return
        val refPage = _uiState.value.activePage
        val newPage = NotebookPage(
            id = "pg_${UUID.randomUUID().toString().take(8)}",
            index = doc.pages.size,
            template = template,
            backgroundColorArgb = refPage?.backgroundColorArgb ?: 0xFFFFFFFFL,
            sizePreset = refPage?.sizePreset ?: PageSizePreset.A4,
            isLandscape = refPage?.isLandscape ?: false,
            marginTopRatio = refPage?.marginTopRatio ?: 0f,
            marginBottomRatio = refPage?.marginBottomRatio ?: 0f,
            marginLeftRatio = refPage?.marginLeftRatio ?: 0f,
            marginRightRatio = refPage?.marginRightRatio ?: 0f,
            marginStyle = refPage?.marginStyle ?: MarginStyle.NONE,
            marginPattern = refPage?.marginPattern ?: MarginPattern.EMPTY,
            marginSpaceDp = refPage?.marginSpaceDp ?: 32.88f,
            templateDensity = refPage?.templateDensity ?: 5,
            templateLineWidth = refPage?.templateLineWidth ?: templateLineWidthFromLevel(5)
        )
        val updated = doc.copy(pages = doc.pages + newPage, updatedAtMs = System.currentTimeMillis())
        _uiState.update { it.copy(notebook = updated, activePageIndex = updated.pages.lastIndex) }
        refreshUndoRedoFlags()
        saveNow()
    }

    fun appendPageFromPull() {
        val doc = _uiState.value.notebook ?: return
        if (doc.isInfiniteCanvas || _uiState.value.isToolbarCollapsed) return
        val refPage = doc.pages.lastOrNull() ?: _uiState.value.activePage
        val newPage = NotebookPage(
            id = "pg_${UUID.randomUUID().toString().take(8)}",
            index = doc.pages.size,
            template = refPage?.template ?: PaperTemplate.BLANK,
            backgroundColorArgb = refPage?.backgroundColorArgb ?: 0xFFFFFFFFL,
            sizePreset = refPage?.sizePreset ?: PageSizePreset.A4,
            isLandscape = refPage?.isLandscape ?: false,
            marginTopRatio = refPage?.marginTopRatio ?: 0f,
            marginBottomRatio = refPage?.marginBottomRatio ?: 0f,
            marginLeftRatio = refPage?.marginLeftRatio ?: 0f,
            marginRightRatio = refPage?.marginRightRatio ?: 0f,
            marginStyle = refPage?.marginStyle ?: MarginStyle.NONE,
            marginPattern = refPage?.marginPattern ?: MarginPattern.EMPTY,
            marginSpaceDp = refPage?.marginSpaceDp ?: 32.88f,
            templateDensity = refPage?.templateDensity ?: 5,
            templateLineWidth = refPage?.templateLineWidth ?: templateLineWidthFromLevel(5)
        )
        val updated = doc.copy(pages = doc.pages + newPage, updatedAtMs = System.currentTimeMillis())
        _uiState.update {
            it.copy(
                notebook = updated,
                activePageIndex = updated.pages.lastIndex,
                statusMessage = "Added page ${updated.pages.size}"
            )
        }
        refreshUndoRedoFlags()
        saveNow()
    }

    fun duplicatePage(index: Int) {
        val doc = _uiState.value.notebook ?: return
        val target = doc.pages.getOrNull(index) ?: return
        val copy = target.copy(
            id = "pg_${UUID.randomUUID().toString().take(8)}",
            index = index + 1
        )
        val list = doc.pages.toMutableList().apply { add(index + 1, copy) }
            .mapIndexed { idx, p -> p.copy(index = idx) }
        _uiState.update {
            it.copy(
                notebook = doc.copy(pages = list, updatedAtMs = System.currentTimeMillis()),
                activePageIndex = index + 1
            )
        }
        refreshUndoRedoFlags()
        saveNow()
    }

    fun deletePage(index: Int) {
        val doc = _uiState.value.notebook ?: return
        if (doc.pages.size <= 1) return
        val list = doc.pages.toMutableList().apply { removeAt(index) }
            .mapIndexed { idx, p -> p.copy(index = idx) }
        val nextIndex = index.coerceAtMost(list.lastIndex)
        _uiState.update {
            it.copy(
                notebook = doc.copy(pages = list, updatedAtMs = System.currentTimeMillis()),
                activePageIndex = nextIndex
            )
        }
        refreshUndoRedoFlags()
        saveNow()
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        val doc = _uiState.value.notebook ?: return
        if (fromIndex !in doc.pages.indices || toIndex !in doc.pages.indices || fromIndex == toIndex) return
        val list = doc.pages.toMutableList()
        val item = list.removeAt(fromIndex)
        list.add(toIndex, item)
        val reindexed = list.mapIndexed { idx, p -> p.copy(index = idx) }
        _uiState.update {
            it.copy(
                notebook = doc.copy(pages = reindexed, updatedAtMs = System.currentTimeMillis()),
                activePageIndex = toIndex
            )
        }
        saveNow()
    }

    fun setPageTemplate(template: PaperTemplate) {
        updateActivePage { it.copy(template = template) }
        _uiState.update { it.copy(activePanel = WorkspacePanel.NONE, statusMessage = "${template.label} template applied") }
    }

    fun applyTemplateSettings(
        template: PaperTemplate,
        sizePreset: PageSizePreset,
        isLandscape: Boolean = false,
        backgroundColorArgb: Long,
        density: Int,
        lineWidth: Float,
        customTemplate: CustomTemplateEntry? = null,
        applyToAllPages: Boolean,
        setAsDefault: Boolean
    ) {
        val clampedDensity = density.coerceIn(1, 10)
        val clampedLineW = lineWidth.coerceIn(0.4f, 3.0f)
        val effectiveTemplate = if (customTemplate != null) PaperTemplate.BLANK else template

        fun applyToPage(p: NotebookPage): NotebookPage = p.copy(
            template = effectiveTemplate,
            sizePreset = sizePreset,
            isLandscape = isLandscape,
            backgroundColorArgb = backgroundColorArgb,
            templateDensity = clampedDensity,
            templateLineWidth = clampedLineW,
            backgroundImagePath = customTemplate?.previewImagePath ?: p.backgroundImagePath.takeIf { customTemplate == null && p.sourcePdfPath != null },
            sourcePdfPath = customTemplate?.sourcePdfPath ?: if (customTemplate == null) p.sourcePdfPath else null,
            pdfPageIndex = customTemplate?.pdfPageIndex ?: if (customTemplate == null) p.pdfPageIndex else -1,
            aspectRatioOverride = customTemplate?.aspectRatio ?: if (customTemplate == null && p.sourcePdfPath != null) p.aspectRatioOverride else null
        )

        val doc = _uiState.value.notebook
        if (doc != null) {
            if (applyToAllPages) {
                val updatedPages = doc.pages.map { applyToPage(it) }
                val firstRatio = updatedPages.firstOrNull()?.let {
                    it.aspectRatioOverride ?: it.sizePreset.effectiveAspectRatio(it.isLandscape)
                } ?: doc.pageAspectRatio
                _uiState.update {
                    it.copy(
                        notebook = doc.copy(
                            pages = updatedPages,
                            pageAspectRatio = firstRatio,
                            updatedAtMs = System.currentTimeMillis()
                        ),
                        activePanel = WorkspacePanel.NONE,
                        statusMessage = if (customTemplate != null) "Custom template applied to all pages" else "Template applied to all pages"
                    )
                }
                saveNow()
            } else {
                val activeIdx = _uiState.value.activePageIndex
                updateActivePage { p -> applyToPage(p) }
                if (activeIdx == 0) {
                    val refreshed = _uiState.value.notebook
                    val first = refreshed?.pages?.firstOrNull()
                    if (refreshed != null && first != null) {
                        val firstRatio = first.aspectRatioOverride ?: first.sizePreset.effectiveAspectRatio(first.isLandscape)
                        _uiState.update {
                            it.copy(notebook = refreshed.copy(pageAspectRatio = firstRatio))
                        }
                        saveNow()
                    }
                }
                _uiState.update {
                    it.copy(
                        activePanel = WorkspacePanel.NONE,
                        statusMessage = if (customTemplate != null) "Custom template applied" else "${effectiveTemplate.label} template updated"
                    )
                }
            }
        } else {
            _uiState.update { it.copy(activePanel = WorkspacePanel.NONE) }
        }
        if (setAsDefault) {
            viewModelScope.launch {
                preferences.setDefaultTemplateBundle(
                    template = effectiveTemplate,
                    sizePreset = sizePreset,
                    isLandscape = isLandscape,
                    paperColorArgb = backgroundColorArgb,
                    density = clampedDensity,
                    lineWidth = clampedLineW,
                    customTemplatePath = customTemplate?.previewImagePath
                )
            }
        }
    }

    suspend fun importCustomTemplateFromPdf(context: Context, uri: Uri): CustomTemplateEntry? {
        val originalName = DocumentImporter.resolveDisplayName(context, uri) ?: "Custom PDF Template"
        val res = DocumentImporter.importPdfProgressive(context, uri)
        return res.fold(
            onSuccess = { progressive ->
                val first = progressive.pageMetas.firstOrNull() ?: return@fold null
                val entry = CustomTemplateEntry(
                    id = "ct_${UUID.randomUUID().toString().take(8)}",
                    name = originalName,
                    previewImagePath = first.targetPath,
                    sourcePdfPath = progressive.localPdfPath,
                    pdfPageIndex = first.pdfPageIndex,
                    aspectRatio = first.aspectRatio
                )
                preferences.addCustomTemplate(entry)
                _uiState.update { it.copy(statusMessage = "Imported custom PDF template \"$originalName\"") }
                entry
            },
            onFailure = { err ->
                _uiState.update { it.copy(statusMessage = err.localizedMessage ?: "Failed to import custom PDF template") }
                null
            }
        )
    }

    suspend fun importCustomTemplateFromImage(context: Context, uri: Uri): CustomTemplateEntry? {
        val originalName = DocumentImporter.resolveDisplayName(context, uri) ?: "Custom Image Template"
        val res = DocumentImporter.copyImageToInternalStorage(context, uri)
        return res.fold(
            onSuccess = { path ->
                val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(path, opts)
                val ratio = if (opts.outWidth > 0 && opts.outHeight > 0) {
                    (opts.outWidth.toFloat() / opts.outHeight.toFloat()).coerceIn(0.45f, 2.0f)
                } else {
                    PageSizePreset.A4.aspectRatio
                }
                val entry = CustomTemplateEntry(
                    id = "ct_${UUID.randomUUID().toString().take(8)}",
                    name = originalName,
                    previewImagePath = path,
                    aspectRatio = ratio
                )
                preferences.addCustomTemplate(entry)
                _uiState.update { it.copy(statusMessage = "Imported custom image template \"$originalName\"") }
                entry
            },
            onFailure = { err ->
                _uiState.update { it.copy(statusMessage = err.localizedMessage ?: "Failed to import custom image") }
                null
            }
        )
    }

    fun deleteCustomTemplate(id: String) {
        viewModelScope.launch { preferences.removeCustomTemplate(id) }
    }

    fun applyPageMargins(
        sizePreset: PageSizePreset,
        backgroundColorArgb: Long,
        topRatio: Float,
        bottomRatio: Float,
        leftRatio: Float,
        rightRatio: Float,
        marginStyle: MarginStyle = _uiState.value.activePage?.marginStyle ?: MarginStyle.NONE,
        marginPattern: MarginPattern = _uiState.value.activePage?.marginPattern ?: MarginPattern.EMPTY,
        marginSpaceDp: Float = _uiState.value.activePage?.marginSpaceDp ?: 32.88f,
        applyToAllPages: Boolean
    ) {
        val t = topRatio.coerceIn(0f, 0.2f)
        val b = bottomRatio.coerceIn(0f, 0.2f)
        val l = leftRatio.coerceIn(0f, 0.2f)
        val r = rightRatio.coerceIn(0f, 0.2f)
        val spaceDp = marginSpaceDp.coerceIn(8f, 64f)
        if (applyToAllPages) {
            val doc = _uiState.value.notebook ?: return
            val updatedPages = doc.pages.map { p ->
                p.copy(
                    sizePreset = sizePreset,
                    backgroundColorArgb = backgroundColorArgb,
                    marginTopRatio = t,
                    marginBottomRatio = b,
                    marginLeftRatio = l,
                    marginRightRatio = r,
                    marginStyle = marginStyle,
                    marginPattern = marginPattern,
                    marginSpaceDp = spaceDp
                )
            }
            _uiState.update {
                it.copy(
                    notebook = doc.copy(pages = updatedPages, updatedAtMs = System.currentTimeMillis()),
                    activePanel = WorkspacePanel.NONE,
                    statusMessage = "Margins applied to all pages"
                )
            }
            saveNow()
        } else {
            updateActivePage { p ->
                p.copy(
                    sizePreset = sizePreset,
                    backgroundColorArgb = backgroundColorArgb,
                    marginTopRatio = t,
                    marginBottomRatio = b,
                    marginLeftRatio = l,
                    marginRightRatio = r,
                    marginStyle = marginStyle,
                    marginPattern = marginPattern,
                    marginSpaceDp = spaceDp
                )
            }
            _uiState.update {
                it.copy(
                    activePanel = WorkspacePanel.NONE,
                    statusMessage = "Page margins updated"
                )
            }
        }
    }

    fun renameNotebook(newTitle: String) {
        val doc = _uiState.value.notebook ?: return
        val clean = newTitle.trim().take(120)
        if (clean.isEmpty()) return
        _uiState.update { it.copy(notebook = doc.copy(title = clean, updatedAtMs = System.currentTimeMillis())) }
        saveNow()
    }

    // --- Timer & Stopwatch ---

    fun setTimerMode(isStopwatch: Boolean) {
        pauseTimer()
        _uiState.update { it.copy(isStopwatch = isStopwatch) }
    }

    fun setTimerPresetMinutes(minutes: Int) {
        pauseTimer()
        val ms = minutes.coerceIn(1, 180) * 60_000L
        _uiState.update { it.copy(isStopwatch = false, timerPresetMinutes = minutes, timerRemainingMs = ms) }
    }

    fun toggleStartPauseTimer() {
        if (_uiState.value.timerRunning) pauseTimer() else startTimer()
    }

    private fun startTimer() {
        timerJob?.cancel()
        _uiState.update { it.copy(timerRunning = true) }
        timerJob = viewModelScope.launch {
            while (_uiState.value.timerRunning) {
                delay(1000L)
                val s = _uiState.value
                if (!s.timerRunning) break
                if (s.isStopwatch) {
                    _uiState.update { it.copy(stopwatchElapsedMs = it.stopwatchElapsedMs + 1000L) }
                } else {
                    val next = (s.timerRemainingMs - 1000L).coerceAtLeast(0L)
                    _uiState.update {
                        it.copy(
                            timerRemainingMs = next,
                            timerRunning = next > 0L,
                            statusMessage = if (next == 0L) "Study timer finished!" else it.statusMessage
                        )
                    }
                }
            }
        }
    }

    private fun pauseTimer() {
        timerJob?.cancel()
        _uiState.update { it.copy(timerRunning = false) }
    }

    fun resetTimer() {
        pauseTimer()
        _uiState.update {
            it.copy(
                timerRemainingMs = it.timerPresetMinutes * 60_000L,
                stopwatchElapsedMs = 0L
            )
        }
    }

    // --- Real Audio Recorder & Audio-to-Ink Sync Playback ---

    private fun computeCurrentRecordingElapsedMs(): Long {
        val s = _uiState.value
        if (!s.isRecordingAudio) return 0L
        if (s.isRecordingPaused) return recordingActiveAccumulatedMs
        val delta = (SystemClock.elapsedRealtime() - recordingSegmentStartElapsedMs).coerceAtLeast(0L)
        return recordingActiveAccumulatedMs + delta
    }

    fun startAudioRecording() {
        stopAudioPlayback()
        val sessionId = "aud_${UUID.randomUUID().toString().take(8)}"
        audioManager.startRecording()
            .onSuccess {
                recordingActiveAccumulatedMs = 0L
                recordingSegmentStartElapsedMs = SystemClock.elapsedRealtime()
                _uiState.update {
                    it.copy(
                        isRecordingAudio = true,
                        isRecordingPaused = false,
                        activeRecordingSessionId = sessionId,
                        recordingElapsedMs = 0L,
                        activeRecordingBookmarks = emptyList(),
                        waveformAmplitudes = emptyList(),
                        activePanel = WorkspacePanel.NONE
                    )
                }
                startRecordingTicker()
            }
            .onFailure { err ->
                _uiState.update { it.copy(statusMessage = err.localizedMessage ?: "Audio recording failed") }
            }
    }

    fun addRecordingBookmark(label: String = "") {
        val s = _uiState.value
        if (!s.isRecordingAudio) return
        val bm = AudioBookmark(
            id = "bm_${UUID.randomUUID().toString().take(6)}",
            label = label.ifBlank { "Marker ${s.activeRecordingBookmarks.size + 1}" },
            timestampMs = computeCurrentRecordingElapsedMs(),
            pageIndex = s.activePageIndex
        )
        _uiState.update {
            it.copy(
                activeRecordingBookmarks = it.activeRecordingBookmarks + bm,
                statusMessage = "Bookmark pinned at ${formatAudioMs(bm.timestampMs)}"
            )
        }
    }

    fun togglePauseResumeAudio() {
        val s = _uiState.value
        if (!s.isRecordingAudio) return
        if (s.isRecordingPaused) {
            if (audioManager.resumeRecording()) {
                recordingSegmentStartElapsedMs = SystemClock.elapsedRealtime()
                _uiState.update { it.copy(isRecordingPaused = false) }
            }
        } else {
            if (audioManager.pauseRecording()) {
                val segDelta = (SystemClock.elapsedRealtime() - recordingSegmentStartElapsedMs).coerceAtLeast(0L)
                recordingActiveAccumulatedMs += segDelta
                _uiState.update {
                    it.copy(
                        isRecordingPaused = true,
                        recordingElapsedMs = recordingActiveAccumulatedMs
                    )
                }
            }
        }
    }

    fun stopAndSaveAudioRecording() {
        val s = _uiState.value
        val sessionId = s.activeRecordingSessionId ?: "aud_${UUID.randomUUID().toString().take(8)}"
        val duration = computeCurrentRecordingElapsedMs().coerceAtLeast(100L)
        recordingJob?.cancel()
        val bookmarks = s.activeRecordingBookmarks
        val path = audioManager.stopRecording()
        recordingActiveAccumulatedMs = 0L
        recordingSegmentStartElapsedMs = 0L
        _uiState.update {
            it.copy(
                isRecordingAudio = false,
                isRecordingPaused = false,
                activeRecordingSessionId = null,
                recordingElapsedMs = 0L,
                activeRecordingBookmarks = emptyList()
            )
        }
        if (path != null) {
            val doc = _uiState.value.notebook ?: return
            val item = AudioRecordingItem(
                id = sessionId,
                filePath = path,
                title = "Lecture Audio #${doc.audioRecordings.size + 1}",
                durationMs = duration,
                createdAtMs = System.currentTimeMillis(),
                bookmarks = bookmarks
            )
            _uiState.update {
                it.copy(
                    notebook = doc.copy(audioRecordings = doc.audioRecordings + item),
                    statusMessage = "Saved lecture audio (${formatAudioMs(duration)})"
                )
            }
            saveNow()
        }
    }

    fun toggleAudioPlayback(item: AudioRecordingItem) {
        if (_uiState.value.activePlaybackSessionId == item.id) {
            stopAudioPlayback()
        } else {
            startAudioPlayback(item)
        }
    }

    fun startAudioPlayback(item: AudioRecordingItem, initialSeekMs: Long = 0L) {
        if (_uiState.value.isRecordingAudio) return
        playbackJob?.cancel()
        val speed = _uiState.value.playbackSpeed
        val fallbackDur = item.durationMs.coerceAtLeast(1L)
        val clampedSeek = initialSeekMs.coerceIn(0L, fallbackDur)
        audioManager.playFile(
            filePath = item.filePath,
            startPositionMs = clampedSeek,
            speed = speed,
            onCompleted = {
                playbackJob?.cancel()
                _uiState.update { st ->
                    if (st.activePlaybackSessionId == item.id) {
                        st.copy(
                            isPlaybackPlaying = false,
                            currentPlaybackMs = st.playbackDurationMs
                        )
                    } else st
                }
            }
        ).onSuccess {
            val resolvedDur = audioManager.getDurationMs().takeIf { it > 0L } ?: fallbackDur
            _uiState.update {
                it.copy(
                    playingAudioId = item.id,
                    activePlaybackSessionId = item.id,
                    isPlaybackPlaying = true,
                    currentPlaybackMs = clampedSeek.coerceIn(0L, resolvedDur),
                    playbackDurationMs = resolvedDur,
                    activePanel = WorkspacePanel.NONE
                )
            }
            startPlaybackTicker()
        }.onFailure { err ->
            _uiState.update { it.copy(statusMessage = err.localizedMessage ?: "Playback failed") }
        }
    }

    fun togglePlayPausePlayback() {
        val s = _uiState.value
        val sessionId = s.activePlaybackSessionId ?: return
        val item = s.notebook?.audioRecordings?.firstOrNull { it.id == sessionId }
        if (s.isPlaybackPlaying) {
            audioManager.pausePlayback()
            playbackJob?.cancel()
            _uiState.update { it.copy(isPlaybackPlaying = false) }
        } else {
            val resumeAt = if (s.playbackDurationMs > 0L && s.currentPlaybackMs >= s.playbackDurationMs - 40L) {
                0L
            } else {
                s.currentPlaybackMs
            }
            if (resumeAt == 0L) {
                audioManager.seekTo(0L)
            }
            val resumed = audioManager.resumePlayback()
            if (resumed) {
                _uiState.update {
                    it.copy(
                        isPlaybackPlaying = true,
                        currentPlaybackMs = resumeAt
                    )
                }
                startPlaybackTicker()
            } else if (item != null) {
                startAudioPlayback(item, initialSeekMs = resumeAt)
            }
        }
    }

    fun seekAudioPlayback(positionMs: Long) {
        val s = _uiState.value
        if (s.activePlaybackSessionId == null) return
        val dur = s.playbackDurationMs.coerceAtLeast(1L)
        val clamped = positionMs.coerceIn(0L, dur)
        audioManager.seekTo(clamped)
        _uiState.update { it.copy(currentPlaybackMs = clamped) }
    }

    fun skipAudioPlayback(deltaMs: Long) {
        val s = _uiState.value
        if (s.activePlaybackSessionId == null) return
        seekAudioPlayback(s.currentPlaybackMs + deltaMs)
    }

    fun cyclePlaybackSpeed() {
        val speeds = listOf(1.0f, 1.25f, 1.5f, 2.0f)
        val current = _uiState.value.playbackSpeed
        val idx = speeds.indexOfFirst { kotlin.math.abs(it - current) < 0.05f }
        val next = speeds[(idx + 1) % speeds.size]
        audioManager.setPlaybackSpeed(next)
        _uiState.update { it.copy(playbackSpeed = next) }
    }

    fun toggleTapInkToSeek() {
        _uiState.update { it.copy(tapInkToSeekEnabled = !it.tapInkToSeekEnabled) }
    }

    fun seekToSyncedStroke(stroke: CanvasStroke, pageIndex: Int? = null) {
        val s = _uiState.value
        val sessionId = s.activePlaybackSessionId ?: return
        if (stroke.recordingSessionId != sessionId) return
        val dur = s.playbackDurationMs.coerceAtLeast(1L)
        val targetMs = ((stroke.audioTimestampMs ?: 0L) - 350L).coerceAtLeast(0L).coerceIn(0L, dur)
        if (pageIndex != null && pageIndex != s.activePageIndex && pageIndex in 0..(s.notebook?.pages?.lastIndex ?: -1)) {
            _uiState.update { it.copy(activePageIndex = pageIndex) }
        }
        seekAudioPlayback(targetMs)
        if (!_uiState.value.isPlaybackPlaying) {
            val item = _uiState.value.notebook?.audioRecordings?.firstOrNull { it.id == sessionId }
            val resumed = audioManager.resumePlayback()
            if (resumed) {
                _uiState.update { it.copy(isPlaybackPlaying = true, currentPlaybackMs = targetMs) }
                startPlaybackTicker()
            } else if (item != null) {
                startAudioPlayback(item, initialSeekMs = targetMs)
            } else {
                _uiState.update { it.copy(isPlaybackPlaying = true, currentPlaybackMs = targetMs) }
                startPlaybackTicker()
            }
        }
    }

    fun seekToAudioBookmark(bookmark: AudioBookmark) {
        val s = _uiState.value
        if (s.activePlaybackSessionId == null) return
        if (bookmark.pageIndex != s.activePageIndex && bookmark.pageIndex in 0..(s.notebook?.pages?.lastIndex ?: -1)) {
            _uiState.update { it.copy(activePageIndex = bookmark.pageIndex) }
        }
        seekAudioPlayback(bookmark.timestampMs)
    }

    fun stopAudioPlayback() {
        playbackJob?.cancel()
        audioManager.stopPlayback()
        _uiState.update {
            it.copy(
                playingAudioId = null,
                activePlaybackSessionId = null,
                isPlaybackPlaying = false,
                currentPlaybackMs = 0L,
                playbackDurationMs = 0L
            )
        }
    }

    fun deleteAudioRecording(item: AudioRecordingItem) {
        if (_uiState.value.activePlaybackSessionId == item.id) {
            stopAudioPlayback()
        }
        val doc = _uiState.value.notebook ?: return
        _uiState.update {
            it.copy(notebook = doc.copy(audioRecordings = doc.audioRecordings.filterNot { rec -> rec.id == item.id }))
        }
        saveNow()
    }

    private fun startRecordingTicker() {
        recordingJob?.cancel()
        recordingJob = viewModelScope.launch {
            var tick = 0
            while (_uiState.value.isRecordingAudio) {
                delay(33L)
                val s = _uiState.value
                if (!s.isRecordingPaused) {
                    tick++
                    val elapsed = computeCurrentRecordingElapsedMs()
                    val newWaves = if (tick % 4 == 0) {
                        val amp = audioManager.sampleNormalizedAmplitude()
                        (s.waveformAmplitudes + amp).takeLast(32)
                    } else {
                        s.waveformAmplitudes
                    }
                    _uiState.update {
                        it.copy(
                            recordingElapsedMs = elapsed,
                            waveformAmplitudes = newWaves
                        )
                    }
                }
            }
        }
    }

    private fun startPlaybackTicker() {
        playbackJob?.cancel()
        playbackJob = viewModelScope.launch {
            while (_uiState.value.activePlaybackSessionId != null && _uiState.value.isPlaybackPlaying) {
                delay(33L)
                val s = _uiState.value
                if (s.activePlaybackSessionId == null || !s.isPlaybackPlaying) break
                val dur = s.playbackDurationMs.coerceAtLeast(1L)
                val nextPos = if (audioManager.isPlaying()) {
                    audioManager.getCurrentPositionMs().coerceIn(0L, dur)
                } else {
                    (s.currentPlaybackMs + kotlin.math.round(33L * s.playbackSpeed).toLong()).coerceIn(0L, dur)
                }
                val finished = nextPos >= dur && !audioManager.isPlaying()
                _uiState.update {
                    it.copy(
                        currentPlaybackMs = nextPos,
                        isPlaybackPlaying = if (finished) false else it.isPlaybackPlaying
                    )
                }
                if (finished) break
            }
        }
    }

    private fun formatAudioMs(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        return String.format(java.util.Locale.US, "%02d:%02d", totalSec / 60L, totalSec % 60L)
    }

    // --- Scientific Calculator ---

    fun appendCalculatorToken(token: String) {
        _uiState.update { it.copy(calcExpression = it.calcExpression + token) }
    }

    fun backspaceCalculator() {
        _uiState.update {
            it.copy(calcExpression = if (it.calcExpression.isNotEmpty()) it.calcExpression.dropLast(1) else "")
        }
    }

    fun clearCalculator() {
        _uiState.update { it.copy(calcExpression = "", calcResult = "0") }
    }

    fun toggleCalculatorDegRad() {
        _uiState.update { it.copy(calcDegrees = !it.calcDegrees) }
    }

    fun evaluateCalculator() {
        val expr = _uiState.value.calcExpression
        if (expr.isBlank()) return
        ScientificCalculator.evaluate(expr, _uiState.value.calcDegrees)
            .onSuccess { value ->
                val formatted = ScientificCalculator.formatResult(value)
                _uiState.update {
                    it.copy(
                        calcResult = formatted,
                        calcHistory = (listOf("$expr = $formatted") + it.calcHistory).take(12)
                    )
                }
            }
            .onFailure { err ->
                _uiState.update { it.copy(calcResult = err.message ?: "Error") }
            }
    }

    // --- Firebase AI Logic Study Assistant ---

    fun grantAiConsent(granted: Boolean) {
        viewModelScope.launch { preferences.setAiConsentGranted(granted) }
    }

    fun runAiStudyAction(action: AiStudyAction, customQuestion: String = "", snapshot: Bitmap? = null) {
        if (!_uiState.value.settings.aiExternalDataConsentGranted) {
            _uiState.update {
                it.copy(aiState = AiAssistantUiState.Error("Please confirm external AI data transmission consent above first."))
            }
            return
        }
        val page = _uiState.value.activePage
        val noteText = buildString {
            page?.textBoxes?.forEach { appendLine(it.text) }
            page?.tables?.forEach { tbl ->
                tbl.cells.forEach { row -> appendLine(row.joinToString(" | ")) }
            }
        }.trim()

        aiJob?.cancel()
        aiJob = viewModelScope.launch {
            aiRepo.streamStudyAssistance(action, noteText, snapshot, customQuestion).collect { state ->
                _uiState.update { it.copy(aiState = state) }
            }
        }
    }

    // --- Settings & Monetization ---

    fun setDefaultInputMode(mode: InputMode) {
        viewModelScope.launch { preferences.setDefaultInputMode(mode) }
    }

    fun setDefaultTemplate(template: PaperTemplate) {
        viewModelScope.launch { preferences.setDefaultTemplate(template) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { preferences.setThemeMode(mode) }
    }

    fun setAutoHideToolbar(enabled: Boolean) {
        viewModelScope.launch { preferences.setAutoHideToolbar(enabled) }
    }

    fun setPalmRejection(enabled: Boolean) {
        viewModelScope.launch { preferences.setPalmRejection(enabled) }
    }

    fun setTwoFingerTapAction(action: GestureAction) {
        viewModelScope.launch { preferences.setTwoFingerTapAction(action) }
    }

    fun setThreeFingerTapAction(action: GestureAction) {
        viewModelScope.launch { preferences.setThreeFingerTapAction(action) }
    }

    fun setDoubleTapAction(action: GestureAction) {
        viewModelScope.launch { preferences.setDoubleTapAction(action) }
    }

    fun setStylusDoubleClickAction(action: StylusButtonAction) {
        viewModelScope.launch { preferences.setStylusDoubleClickAction(action) }
    }

    fun setStylusHoldAction(action: StylusButtonAction) {
        viewModelScope.launch { preferences.setStylusHoldAction(action) }
    }

    fun setStylusPrimaryClickAction(action: StylusButtonAction) {
        viewModelScope.launch { preferences.setStylusPrimaryClickAction(action) }
    }

    fun setStylusSqueezeAction(action: StylusButtonAction) {
        viewModelScope.launch { preferences.setStylusSqueezeAction(action) }
    }

    fun executeGestureAction(action: GestureAction, onZoomReset: () -> Unit = {}) {
        when (action) {
            GestureAction.NONE -> Unit
            GestureAction.UNDO -> undo()
            GestureAction.REDO -> redo()
            GestureAction.ZOOM_RESET -> onZoomReset()
            GestureAction.TOGGLE_TOOLBAR -> toggleToolbarCollapsed()
        }
    }

    fun grantRewardedPass() {
        viewModelScope.launch {
            preferences.grantRewarded24hPass()
            _uiState.update { it.copy(statusMessage = "24-hour study pass unlocked") }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    // --- Persistence ---

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(450L)
            persistNow()
        }
    }

    fun saveNow() {
        saveJob?.cancel()
        viewModelScope.launch { persistNow() }
    }

    private suspend fun persistNow() {
        val doc = _uiState.value.notebook ?: return
        localRepo.saveNotebook(doc)
        if (Firebase.auth.currentUser != null) {
            val json = localRepo.serializeDocument(doc)
            cloudRepo.syncNotebook(
                notebookId = doc.id,
                title = doc.title,
                templateType = doc.pages.firstOrNull()?.template?.name ?: "BLANK",
                pageCount = doc.pages.size,
                contentJson = json,
                isShared = doc.isShared
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        timerJob?.cancel()
        recordingJob?.cancel()
        playbackJob?.cancel()
        aiJob?.cancel()
        ocrJob?.cancel()
        audioManager.releaseAll()
    }
}
