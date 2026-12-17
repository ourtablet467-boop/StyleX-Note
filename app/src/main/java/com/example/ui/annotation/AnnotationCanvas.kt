package com.example.ui.annotation

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import com.example.ui.common.drawInfinitePaperTemplatePattern
import com.example.ui.common.drawPaperTemplatePattern
import com.example.ui.common.isPaperColorDark
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.*
import com.example.ui.theme.*
import com.example.util.DocumentImporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.*

private data class PageLayoutInfo(
    val index: Int,
    val page: NotebookPage,
    val topY: Float,
    val width: Float,
    val height: Float
)

/**
 * Maximum-area digital ink writing surface supporting:
 * - Continuous vertical multi-page PDF & notebook scrolling + truly infinite canvas tiling
 * - Stylus vs Finger separation with palm/single-finger rejection in Stylus mode
 * - Pressure & tilt capture, quadratic Bezier stroke interpolation
 * - Two-finger pan & supersmooth focal pinch zoom (25% – 1300%)
 * - Configured 2-finger / 3-finger / double-tap gestures
 * - Density-accurate resizable images, pinned video clip cards, text boxes, tables, shapes, and tapes
 * - Bottom-left auto-hiding HUD (typeable page jump, keyboard zoom, lock, fullscreen pointer) + right-edge scroll slider
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun AnnotationCanvas(
    state: AnnotationUiState,
    viewModel: AnnotationViewModel,
    onRequestTextEdit: (x: Float, y: Float, existing: CanvasTextBox?) -> Unit,
    onLassoMoveStart: () -> Unit = {},
    onSnippetCaptured: (String) -> Unit,
    modifier: Modifier = Modifier,
    toolbarBottomPx: Float = 0f
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val coroutineScope = rememberCoroutineScope()
    val currentState by rememberUpdatedState(state)
    val doc = state.notebook
    val pages = doc?.pages.orEmpty()
    val page = state.activePage
    val isInfiniteCanvas = doc?.isInfiniteCanvas == true

    // Key zoom/pan on notebook id so continuous scrolling keeps user's zoom intact across pages
    var scale by remember(doc?.id) { mutableFloatStateOf(1f) }
    var panOffset by remember(doc?.id) { mutableStateOf(Offset.Zero) }
    var canvasSize by remember { mutableStateOf(IntSize.Zero) }

    val bitmapCache = remember(doc?.id) { mutableStateMapOf<String, ImageBitmap>() }
    val pageWidthPx = (canvasSize.width.toFloat().takeIf { it > 0f } ?: 1080f)
    val pageGapPx = 20f
    val pageLayouts = remember(pages, pageWidthPx, isInfiniteCanvas, canvasSize.height, bitmapCache.size) {
        if (isInfiniteCanvas) {
            listOfNotNull(
                page?.let {
                    PageLayoutInfo(
                        index = state.activePageIndex.coerceAtLeast(0),
                        page = it,
                        topY = 0f,
                        width = pageWidthPx,
                        height = (canvasSize.height.toFloat().takeIf { h -> h > 0f } ?: 1600f)
                    )
                }
            )
        } else {
            var yCursor = 0f
            pages.mapIndexed { idx, p ->
                val bmpRatio = p.backgroundImagePath?.let { path ->
                    bitmapCache[path]?.let { it.width.toFloat() / it.height.toFloat().coerceAtLeast(1f) }
                }
                val ratio = (p.aspectRatioOverride ?: bmpRatio ?: p.sizePreset.effectiveAspectRatio(p.isLandscape))
                    .coerceIn(0.35f, 3.0f)
                val h = (pageWidthPx / ratio).coerceAtLeast(240f)
                val info = PageLayoutInfo(index = idx, page = p, topY = yCursor, width = pageWidthPx, height = h)
                yCursor += h + pageGapPx
                info
            }
        }
    }
    val totalDocHeight = remember(pageLayouts) {
        pageLayouts.lastOrNull()?.let { it.topY + it.height } ?: 1400f
    }

    // Track whether an activePageIndex update came from user panning (do not snap scroll back) vs explicit jump
    var suppressAutoScroll by remember { mutableStateOf(false) }

    // Auto-hiding bottom-left HUD & right-edge scroll slider state
    var hudVisible by remember { mutableStateOf(true) }
    var hudActivityTick by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isEditingPage by remember { mutableStateOf(false) }
    var isEditingZoom by remember { mutableStateOf(false) }
    var isDraggingScrollSlider by remember { mutableStateOf(false) }
    var pageInputDraft by remember(state.activePageIndex) { mutableStateOf("${state.activePageIndex + 1}") }
    var zoomInputDraft by remember { mutableStateOf("100") }

    // Active transient drawing states in page-local coordinates + offset of the page being drawn on
    val strokeModeler = remember(doc?.id) { SpringDamperStrokeModeler() }
    val activeStrokePoints = remember { mutableStateListOf<StrokePoint>() }
    var predictedTipPoints by remember { mutableStateOf<List<StrokePoint>>(emptyList()) }
    var activeStrokePageTopY by remember { mutableFloatStateOf(0f) }
    var activeShapeStart by remember { mutableStateOf<Offset?>(null) }
    var activeShapeEnd by remember { mutableStateOf<Offset?>(null) }
    var activeTapeStart by remember { mutableStateOf<Offset?>(null) }
    var activeTapeEnd by remember { mutableStateOf<Offset?>(null) }
    val activeTapePoints = remember { mutableStateListOf<StrokePoint>() }
    var activeLassoPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var activeLassoStart by remember { mutableStateOf<Offset?>(null) }
    var activeLassoCurrent by remember { mutableStateOf<Offset?>(null) }
    var activeEraserCursorPos by remember { mutableStateOf<Offset?>(null) }
    var activeEraserLassoPoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var eyedropperScreenPos by remember { mutableStateOf<Offset?>(null) }
    var eyedropperSampledColor by remember { mutableLongStateOf(state.activeColorArgb) }
    var tappedSyncedStrokeId by remember { mutableStateOf<String?>(null) }
    var tappedSyncedStrokeTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(tappedSyncedStrokeTick) {
        if (tappedSyncedStrokeId != null) {
            delay(450L)
            tappedSyncedStrokeId = null
        }
    }

    // Transient laser pointer & fading inker (never saved permanently)
    var laserDot by remember { mutableStateOf<Offset?>(null) }
    val laserTrail = remember { mutableStateListOf<Pair<Offset, Long>>() }

    // Geometry instrument overlay transform
    var geoCenter by remember { mutableStateOf(Offset(420f, 380f)) }
    var geoAngleDeg by remember { mutableFloatStateOf(0f) }
    var compassRadius by remember { mutableFloatStateOf(130f) }

    var overscrollPullPx by remember(doc?.id) { mutableFloatStateOf(0f) }

    // Asynchronous nearby-page bitmap cache with on-demand PDF page rendering for unlimited PDFs
    LaunchedEffect(state.activePageIndex, pages) {
        val windowRange = (state.activePageIndex - 2).coerceAtLeast(0)..(state.activePageIndex + 2).coerceAtMost(pages.lastIndex.coerceAtLeast(0))
        val targetPages = windowRange.mapNotNull { idx -> pages.getOrNull(idx) }
        val targetPaths = targetPages.mapNotNull { it.backgroundImagePath }.distinct()
        targetPages.forEach { targetPage ->
            val path = targetPage.backgroundImagePath ?: return@forEach
            if (!bitmapCache.containsKey(path)) {
                val bmp = withContext(Dispatchers.IO) {
                    if (!File(path).exists() && targetPage.sourcePdfPath != null && targetPage.pdfPageIndex >= 0) {
                        DocumentImporter.renderPdfPageToFile(
                            pdfPath = targetPage.sourcePdfPath,
                            pageIndex = targetPage.pdfPageIndex,
                            targetPngPath = path
                        )
                    }
                    runCatching {
                        if (File(path).exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
                    }.getOrNull()
                }
                if (bmp != null) {
                    bitmapCache[path] = bmp
                }
            }
        }
        if (bitmapCache.size > 10) {
            val keep = targetPaths.toSet()
            bitmapCache.keys.filterNot { it in keep }.take(bitmapCache.size - 10).forEach { bitmapCache.remove(it) }
        }
    }

    fun clampPanOffset(raw: Offset, currentScale: Float): Offset {
        if (isInfiniteCanvas) return raw
        val viewW = canvasSize.width.toFloat().takeIf { it > 0f } ?: pageWidthPx
        val viewH = canvasSize.height.toFloat().takeIf { it > 0f } ?: 1200f
        val scaledW = pageWidthPx * currentScale
        val clampedX = if (scaledW <= viewW) {
            (viewW - scaledW) / 2f
        } else {
            raw.x.coerceIn(viewW - scaledW, 0f)
        }
        val scaledH = totalDocHeight * currentScale
        val clampedY = if (scaledH <= viewH) {
            0f
        } else {
            raw.y.coerceIn(viewH - scaledH, 0f)
        }
        return Offset(clampedX, clampedY)
    }

    fun computeMinPanY(currentScale: Float): Float {
        if (isInfiniteCanvas) return -Float.MAX_VALUE
        val viewH = canvasSize.height.toFloat().takeIf { it > 0f } ?: 1200f
        val scaledH = totalDocHeight * currentScale
        return if (scaledH <= viewH) 0f else (viewH - scaledH)
    }

    val isViewOnlyMode = state.isToolbarCollapsed
    val pullAddThresholdPx = with(density) { 72.dp.toPx() }
    val pullAddMaxPx = with(density) { 120.dp.toPx() }

    fun applyPanWithBottomOverscroll(desiredPan: Offset, currentScale: Float, allowBottomPull: Boolean) {
        if (isInfiniteCanvas) {
            overscrollPullPx = 0f
            panOffset = desiredPan
            return
        }
        val viewW = canvasSize.width.toFloat().takeIf { it > 0f } ?: pageWidthPx
        val scaledW = pageWidthPx * currentScale
        val clampedX = if (scaledW <= viewW) {
            (viewW - scaledW) / 2f
        } else {
            desiredPan.x.coerceIn(viewW - scaledW, 0f)
        }
        val minY = computeMinPanY(currentScale)
        if (allowBottomPull && !isViewOnlyMode && desiredPan.y < minY) {
            val pull = (minY - desiredPan.y).coerceIn(0f, pullAddMaxPx)
            overscrollPullPx = pull
            panOffset = Offset(clampedX, minY - pull * 0.45f)
        } else {
            overscrollPullPx = 0f
            panOffset = clampPanOffset(Offset(clampedX, desiredPan.y), currentScale)
        }
    }

    fun completeOverscrollPullIfNeeded() {
        if (overscrollPullPx >= pullAddThresholdPx && !isInfiniteCanvas && !isViewOnlyMode) {
            overscrollPullPx = 0f
            panOffset = clampPanOffset(panOffset, scale)
            viewModel.appendPageFromPull()
        } else if (overscrollPullPx > 0f) {
            overscrollPullPx = 0f
            panOffset = clampPanOffset(panOffset, scale)
        }
    }

    LaunchedEffect(canvasSize, totalDocHeight, scale, isInfiniteCanvas) {
        if (!isInfiniteCanvas && canvasSize.width > 0 && canvasSize.height > 0 && overscrollPullPx == 0f) {
            panOffset = clampPanOffset(panOffset, scale)
        }
    }

    // Scroll to target page on explicit page change (HUD jump, Pages Manager, PDF import, Add Page)
    LaunchedEffect(state.activePageIndex, isInfiniteCanvas) {
        hudVisible = true
        hudActivityTick = System.currentTimeMillis()
        if (suppressAutoScroll) {
            suppressAutoScroll = false
        } else if (!isInfiniteCanvas && pageLayouts.isNotEmpty()) {
            val target = pageLayouts.getOrNull(state.activePageIndex)
            if (target != null) {
                overscrollPullPx = 0f
                panOffset = clampPanOffset(panOffset.copy(y = -(target.topY * scale)), scale)
            }
        }
    }

    LaunchedEffect(hudActivityTick, isEditingPage, isEditingZoom, isDraggingScrollSlider) {
        if (!isEditingPage && !isEditingZoom && !isDraggingScrollSlider) {
            delay(3500L)
            hudVisible = false
        }
    }

    LaunchedEffect(state.activeTool, laserTrail.size, state.laserFadeDurationMs) {
        while (laserTrail.isNotEmpty()) {
            delay(80L)
            val now = System.currentTimeMillis()
            val fadeDuration = currentState.laserFadeDurationMs.coerceIn(1500L, 5000L)
            laserTrail.removeAll { now - it.second > fadeDuration }
        }
    }

    fun screenToDoc(pt: Offset): Offset {
        return Offset(
            x = (pt.x - panOffset.x) / scale,
            y = (pt.y - panOffset.y) / scale
        )
    }

    fun isDocPosInsideAnyPage(docPos: Offset): Boolean {
        if (isInfiniteCanvas) return true
        return pageLayouts.any { layout ->
            docPos.x in 0f..layout.width && docPos.y in layout.topY..(layout.topY + layout.height)
        }
    }

    fun resolvePageAtDocPos(docPos: Offset): Pair<Int, Offset> {
        if (isInfiniteCanvas || pageLayouts.isEmpty()) {
            return state.activePageIndex.coerceAtLeast(0) to docPos
        }
        val hit = pageLayouts.firstOrNull { docPos.y in it.topY..(it.topY + it.height + pageGapPx) }
            ?: pageLayouts.minByOrNull { abs((it.topY + it.height / 2f) - docPos.y) }
            ?: return state.activePageIndex to docPos
        return hit.index to Offset(docPos.x, docPos.y - hit.topY)
    }

    fun updateActivePageFromScroll() {
        if (isInfiniteCanvas || pageLayouts.size <= 1 || canvasSize.height <= 0) return
        val viewportCenterDocY = ((canvasSize.height / 2f) - panOffset.y) / scale
        val centered = pageLayouts.minByOrNull { abs((it.topY + it.height / 2f) - viewportCenterDocY) } ?: return
        if (centered.index != state.activePageIndex) {
            suppressAutoScroll = true
            viewModel.syncScrolledPage(centered.index)
        }
    }

    fun sampleColorAtDocPos(docPos: Offset): Long {
        val (hitIdx, localPos) = resolvePageAtDocPos(docPos)
        val hitPage = pages.getOrNull(hitIdx) ?: page ?: return 0xFFFFFFFFL

        val hitTape = hitPage.tapes.lastOrNull { tp ->
            InkEngine.doesPointHitTape(tp, localPos.x, localPos.y, extraTolerance = 4f)
        }
        if (hitTape != null && !hitTape.isRevealed) {
            return hitTape.colorArgb
        }

        val hitStroke = hitPage.strokes.lastOrNull { stroke ->
            val r = (stroke.width * 0.5f).coerceAtLeast(6f)
            InkEngine.doesEraserHitStroke(localPos.x, localPos.y, null, null, r, stroke)
        }
        if (hitStroke != null) {
            return hitStroke.colorArgb
        }

        val hitShape = hitPage.shapes.lastOrNull { sh ->
            InkEngine.doesShapeHitEraser(localPos.x, localPos.y, null, null, 6f, sh)
        }
        if (hitShape != null) {
            return if (hitShape.filled && hitShape.fillColorArgb != 0L) hitShape.fillColorArgb else hitShape.colorArgb
        }

        val hitText = hitPage.textBoxes.lastOrNull { tb ->
            val tbH = (tb.fontSizeSp * 3.2f).coerceAtLeast(36f)
            localPos.x in tb.x..(tb.x + tb.width) && localPos.y in tb.y..(tb.y + tbH)
        }
        if (hitText != null) {
            return hitText.colorArgb
        }

        val bgPath = hitPage.backgroundImagePath
        if (bgPath != null) {
            val bmp = bitmapCache[bgPath]
            if (bmp != null) {
                val pageInfo = pageLayouts.getOrNull(hitIdx)
                val pW = pageInfo?.width ?: pageWidthPx
                val pH = pageInfo?.height ?: 1200f
                val normX = (localPos.x / pW).coerceIn(0f, 0.999f)
                val normY = (localPos.y / pH).coerceIn(0f, 0.999f)
                val px = (normX * bmp.width).toInt().coerceIn(0, bmp.width - 1)
                val py = (normY * bmp.height).toInt().coerceIn(0, bmp.height - 1)
                val androidBmp = runCatching { bmp.asAndroidBitmap() }.getOrNull()
                if (androidBmp != null) {
                    val pixel = androidBmp.getPixel(px, py)
                    return pixel.toLong() and 0xFFFFFFFFL
                }
            }
        }

        return hitPage.backgroundColorArgb
    }

    fun sampleLoupeGrid(centerDocPos: Offset): List<List<Long>> {
        val step = (4f / scale).coerceIn(1.5f, 12f)
        return (-3..3).map { dy ->
            (-3..3).map { dx ->
                sampleColorAtDocPos(centerDocPos + Offset(dx * step, dy * step))
            }
        }
    }

    val backdropColor = if (isInfiniteCanvas) {
        Color(page?.backgroundColorArgb ?: 0xFFFFFFFFL)
    } else {
        Color(0xFF1A1E33)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backdropColor)
            .onSizeChanged { canvasSize = it }
            .testTag("annotation_canvas")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(
                    doc?.id,
                pageLayouts.size,
                state.activeTool,
                state.inputMode,
                state.selectedShapeKind,
                state.lassoMode,
                state.lassoConfig,
                state.laserMode,
                state.highlighterStraightMode,
                state.highlighterStraightLine,
                state.tapeDrawMode,
                state.eraserMode,
                state.eraserSize,
                state.pressureSensitive,
                state.isViewportLocked,
                state.isQuickPointerActive,
                state.isToolbarCollapsed,
                state.isEyedropperActive,
                state.settings.palmRejectionEnabled,
                state.settings.singleFingerDoubleTapAction,
                state.settings.twoFingerTapAction,
                state.settings.threeFingerTapAction
            ) {
                val tapSeekSlopPx = with(density) { 14.dp.toPx() }
                awaitPointerEventScope {
                    var isDrawing = false
                    var isErasing = false
                    var isOutsidePagePanning = false
                    var snappedThisStroke = false
                    var highlighterHoldSnapped = false
                    var tapeHoldSnapped = false
                    var activePointerId: PointerId? = null
                    var activeStrokePageTop = 0f
                    var activeStrokeLayoutIdx = 0
                    var prevEraseLocalPos: Offset? = null
                    var dwellAnchorScreenPos = Offset.Zero
                    var dwellJob: Job? = null
                    var strokePressTimeMs = 0L
                    var strokePressScreenPos = Offset.Zero
                    var strokeMaxScreenMove = 0f
                    var previousMultiCentroid: Offset? = null
                    var previousMultiSpan: Float? = null
                    var maxTouchCount = 0
                    var multiDownTimeMs = 0L
                    var multiTotalMove = 0f
                    var lastSingleTapTimeMs = 0L
                    var lastSingleTapPos = Offset.Zero
                    var tapSeekCandidateValid = false
                    var tapSeekPageIdx = 0
                    var tapSeekLocalPos = Offset.Zero
                    var tapSeekStartScreenPos = Offset.Zero
                    var tapSeekStartTimeMs = 0L
                    var tapSeekMaxScreenMove = 0f

                    fun scheduleDwellCheck() {
                        dwellJob?.cancel()
                        dwellJob = coroutineScope.launch {
                            delay(450L)
                            val st = currentState
                            if (!isDrawing || snappedThisStroke) return@launch
                            if (st.activeTool == ToolType.PEN && activeStrokePoints.size >= 6) {
                                val recognized = InkEngine.recognizeGeometricShape(activeStrokePoints.toList())
                                if (recognized != null) {
                                    snappedThisStroke = true
                                    isDrawing = false
                                    activeStrokePoints.clear()
                                    predictedTipPoints = emptyList()
                                    strokeModeler.reset()
                                    if (activeStrokeLayoutIdx != st.activePageIndex) {
                                        suppressAutoScroll = true
                                        viewModel.syncScrolledPage(activeStrokeLayoutIdx)
                                    }
                                    viewModel.snapStrokeToShape(recognized)
                                }
                            } else if (st.activeTool == ToolType.HIGHLIGHTER &&
                                st.highlighterStraightMode == HighlighterStraightMode.HOLD_TO_DRAW &&
                                !highlighterHoldSnapped &&
                                activeStrokePoints.size >= 2
                            ) {
                                val firstPt = activeStrokePoints.first()
                                val lastPt = activeStrokePoints.last()
                                if (hypot(lastPt.x - firstPt.x, lastPt.y - firstPt.y) >= 12f) {
                                    highlighterHoldSnapped = true
                                    activeStrokePoints.clear()
                                    activeStrokePoints.add(firstPt)
                                    activeStrokePoints.add(lastPt)
                                    predictedTipPoints = emptyList()
                                }
                            } else if (st.activeTool == ToolType.TAPE &&
                                st.tapeDrawMode == TapeDrawMode.FREE_STRIP &&
                                !tapeHoldSnapped &&
                                activeTapePoints.size >= 2
                            ) {
                                val firstPt = activeTapePoints.first()
                                val lastPt = activeTapePoints.last()
                                if (hypot(lastPt.x - firstPt.x, lastPt.y - firstPt.y) >= 12f) {
                                    tapeHoldSnapped = true
                                    val snapped = InkEngine.snapTapeEndpoint(
                                        Offset(firstPt.x, firstPt.y),
                                        Offset(lastPt.x, lastPt.y)
                                    )
                                    activeTapePoints.clear()
                                    activeTapePoints.add(firstPt)
                                    activeTapePoints.add(lastPt.copy(x = snapped.x, y = snapped.y))
                                    activeTapeStart = Offset(firstPt.x, firstPt.y)
                                    activeTapeEnd = snapped
                                }
                            }
                        }
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressedChanges = event.changes.filter { it.pressed }

                        // Multi-finger Pan (always enabled, even when zoom is locked),
                        // Supersmooth Pinch Zoom (50%-1300%, locked when isViewportLocked == true),
                        // Bottom Pull-to-Add, and Multi-Tap Gestures
                        if (pressedChanges.size >= 2) {
                            dwellJob?.cancel()
                            dwellJob = null
                            snappedThisStroke = false
                            highlighterHoldSnapped = false
                            tapeHoldSnapped = false
                            isOutsidePagePanning = false
                            tapSeekCandidateValid = false
                            if (maxTouchCount == 0) {
                                multiDownTimeMs = System.currentTimeMillis()
                                multiTotalMove = 0f
                            }
                            maxTouchCount = maxOf(maxTouchCount, pressedChanges.size)
                            isDrawing = false
                            if (isErasing) {
                                viewModel.endEraseGesture()
                            }
                            isErasing = false
                            prevEraseLocalPos = null
                            activeEraserCursorPos = null
                            activeEraserLassoPoints = emptyList()
                            eyedropperScreenPos = null
                            activePointerId = null
                            activeStrokePoints.clear()
                            predictedTipPoints = emptyList()
                            strokeModeler.reset()
                            activeShapeStart = null
                            activeShapeEnd = null
                            activeTapeStart = null
                            activeTapeEnd = null
                            activeTapePoints.clear()
                            activeLassoPoints = emptyList()
                            activeLassoStart = null
                            activeLassoCurrent = null

                            val p1 = pressedChanges[0].position
                            val p2 = pressedChanges[1].position
                            val centroid = (p1 + p2) / 2f
                            val span = (p1 - p2).getDistance().coerceAtLeast(10f)

                            if (previousMultiCentroid != null && previousMultiSpan != null) {
                                val moveDist = (centroid - previousMultiCentroid).getDistance()
                                multiTotalMove += moveDist
                                hudVisible = true
                                hudActivityTick = System.currentTimeMillis()

                                val oldScale = scale
                                val newScale = if (state.isViewportLocked) {
                                    oldScale
                                } else {
                                    val zoomDelta = span / previousMultiSpan
                                    (oldScale * zoomDelta).coerceIn(0.5f, 13.0f)
                                }
                                val actualFactor = if (oldScale > 0f) newScale / oldScale else 1f
                                val panDelta = centroid - previousMultiCentroid
                                val minY = computeMinPanY(newScale)
                                val basePan = if (overscrollPullPx > 0f) {
                                    panOffset.copy(y = minY - overscrollPullPx)
                                } else {
                                    panOffset
                                }
                                val desiredPan = centroid - (centroid - basePan) * actualFactor + panDelta
                                applyPanWithBottomOverscroll(desiredPan, newScale, allowBottomPull = true)
                                scale = newScale
                                updateActivePageFromScroll()
                            }
                            previousMultiCentroid = centroid
                            previousMultiSpan = span
                            pressedChanges.forEach { it.consume() }
                            continue
                        } else {
                            if (maxTouchCount >= 2 && pressedChanges.isEmpty()) {
                                val elapsed = System.currentTimeMillis() - multiDownTimeMs
                                if (elapsed < 340L && multiTotalMove < 24f && !isViewOnlyMode) {
                                    val action = if (maxTouchCount >= 3) {
                                        state.settings.threeFingerTapAction
                                    } else {
                                        state.settings.twoFingerTapAction
                                    }
                                    viewModel.executeGestureAction(action) {
                                        scale = 1f
                                        overscrollPullPx = 0f
                                        panOffset = clampPanOffset(Offset.Zero, 1f)
                                    }
                                }
                                completeOverscrollPullIfNeeded()
                                maxTouchCount = 0
                            }
                            previousMultiCentroid = null
                            previousMultiSpan = null
                        }

                        val change = if (activePointerId != null) {
                            event.changes.firstOrNull { it.id == activePointerId } ?: event.changes.firstOrNull()
                        } else {
                            event.changes.firstOrNull()
                        } ?: continue
                        if (change.isConsumed && !isDrawing && !isErasing && !isOutsidePagePanning) continue
                        // Reject hover/non-pressed moves when not ending a stroke
                        if (event.type == PointerEventType.Move && !change.pressed) continue
                        val pointerType = change.type
                        val isStylusOrEraser = pointerType == PointerType.Stylus || pointerType == PointerType.Eraser
                        val docPos = screenToDoc(change.position)

                        // Interactive Pixel-Magnifier Eyedropper Loupe
                        if (state.isEyedropperActive) {
                            when {
                                event.type == PointerEventType.Press || (event.type == PointerEventType.Move && change.pressed) -> {
                                    eyedropperScreenPos = change.position
                                    eyedropperSampledColor = sampleColorAtDocPos(docPos)
                                    change.consume()
                                }
                                event.type == PointerEventType.Release || !change.pressed -> {
                                    val sampled = sampleColorAtDocPos(docPos)
                                    EyedropperController.isActive = false
                                    viewModel.applyEyedropperSample(sampled)
                                    eyedropperScreenPos = null
                                    change.consume()
                                }
                            }
                            continue
                        }

                        // Quick Fullscreen Pointer / View-Mode Laser (ONLY annotation tool active in View/Fullscreen mode)
                        if (state.isQuickPointerActive || (isViewOnlyMode && state.activeTool == ToolType.LASER)) {
                            when {
                                event.type == PointerEventType.Press || (event.type == PointerEventType.Move && change.pressed) -> {
                                    laserDot = docPos
                                    if (!state.isQuickPointerActive && state.laserMode == LaserMode.INKER) {
                                        laserTrail.add(docPos to System.currentTimeMillis())
                                    }
                                    change.consume()
                                }
                                event.type == PointerEventType.Release || !change.pressed -> {
                                    laserDot = null
                                    change.consume()
                                }
                            }
                            continue
                        }

                        // Strict View / Fullscreen Mode: block ALL editing/ink tools except pan, laser pointer, & Tap-Ink-to-Seek
                        // (Scrolling/panning remains active even when Zoom Lock is enabled)
                        if (isViewOnlyMode) {
                            when {
                                event.type == PointerEventType.Press && change.pressed -> {
                                    hudVisible = true
                                    hudActivityTick = System.currentTimeMillis()
                                    if (isDocPosInsideAnyPage(docPos)) {
                                        val (hitIdx, localPos) = resolvePageAtDocPos(docPos)
                                        tapSeekCandidateValid = true
                                        tapSeekPageIdx = hitIdx
                                        tapSeekLocalPos = localPos
                                        tapSeekStartScreenPos = change.position
                                        tapSeekStartTimeMs = System.currentTimeMillis()
                                        tapSeekMaxScreenMove = 0f
                                    } else {
                                        tapSeekCandidateValid = false
                                    }
                                    change.consume()
                                }
                                event.type == PointerEventType.Move && change.pressed -> {
                                    tapSeekMaxScreenMove = maxOf(
                                        tapSeekMaxScreenMove,
                                        (change.position - tapSeekStartScreenPos).getDistance()
                                    )
                                    val delta = change.position - change.previousPosition
                                    if (delta.getDistance() > 0.5f) {
                                        panOffset = clampPanOffset(panOffset + delta, scale)
                                        updateActivePageFromScroll()
                                    }
                                    hudVisible = true
                                    hudActivityTick = System.currentTimeMillis()
                                    change.consume()
                                }
                                event.type == PointerEventType.Release || !change.pressed -> {
                                    val st = currentState
                                    val sessionId = st.activePlaybackSessionId
                                    val tapDuration = System.currentTimeMillis() - tapSeekStartTimeMs
                                    if (tapSeekCandidateValid && sessionId != null && st.tapInkToSeekEnabled &&
                                        tapSeekMaxScreenMove < tapSeekSlopPx && tapDuration < 320L
                                    ) {
                                        val hitPage = pages.getOrNull(tapSeekPageIdx)
                                        val hitRadius = (32f / scale).coerceIn(18f, 56f)
                                        val synced = hitPage?.let {
                                            InkEngine.hitTestSyncedStroke(it, tapSeekLocalPos.x, tapSeekLocalPos.y, sessionId, hitRadius)
                                        }
                                        if (synced != null) {
                                            tappedSyncedStrokeId = synced.id
                                            tappedSyncedStrokeTick = System.currentTimeMillis()
                                            viewModel.seekToSyncedStroke(synced, tapSeekPageIdx)
                                        }
                                    }
                                    tapSeekCandidateValid = false
                                    change.consume()
                                }
                            }
                            continue
                        }

                        // Palm Rejection & Stylus Mode separation
                        val palmRejected = state.settings.palmRejectionEnabled &&
                            state.inputMode == InputMode.STYLUS &&
                            !isStylusOrEraser
                        val canDrawWithPointer = when {
                            isStylusOrEraser -> true
                            palmRejected -> false
                            state.inputMode == InputMode.FINGER -> true
                            else -> false
                        }

                        if (event.type == PointerEventType.Press && change.pressed) {
                            // Dismiss active popover without leaving accidental ink dots
                            if (currentState.activePanel != WorkspacePanel.NONE) {
                                activeStrokePoints.clear()
                                predictedTipPoints = emptyList()
                                strokeModeler.reset()
                                dwellJob?.cancel()
                                snappedThisStroke = false
                                highlighterHoldSnapped = false
                                tapeHoldSnapped = false
                                activeTapePoints.clear()
                                activeTapeStart = null
                                activeTapeEnd = null
                                isDrawing = false
                                isErasing = false
                                activeEraserCursorPos = null
                                activeEraserLassoPoints = emptyList()
                                isOutsidePagePanning = false
                                activePointerId = null
                                viewModel.closePanel()
                                change.consume()
                                continue
                            }
                            // Tapping empty canvas outside selected shape clears selection without leaving ink
                            if (currentState.selectedShapeId != null) {
                                activeStrokePoints.clear()
                                predictedTipPoints = emptyList()
                                strokeModeler.reset()
                                dwellJob?.cancel()
                                snappedThisStroke = false
                                highlighterHoldSnapped = false
                                tapeHoldSnapped = false
                                activeTapePoints.clear()
                                activeTapeStart = null
                                activeTapeEnd = null
                                isDrawing = false
                                isErasing = false
                                activeEraserCursorPos = null
                                activeEraserLassoPoints = emptyList()
                                isOutsidePagePanning = false
                                activePointerId = null
                                viewModel.selectShape(null)
                                change.consume()
                                continue
                            }
                            // Tapping canvas while a non-Lasso tool is active clears lasso selection without accidental ink
                            if (currentState.hasLassoSelection && currentState.activeTool != ToolType.LASSO) {
                                activeStrokePoints.clear()
                                predictedTipPoints = emptyList()
                                strokeModeler.reset()
                                dwellJob?.cancel()
                                snappedThisStroke = false
                                highlighterHoldSnapped = false
                                tapeHoldSnapped = false
                                activeTapePoints.clear()
                                activeTapeStart = null
                                activeTapeEnd = null
                                isDrawing = false
                                isErasing = false
                                activeEraserCursorPos = null
                                activeEraserLassoPoints = emptyList()
                                isOutsidePagePanning = false
                                activePointerId = null
                                viewModel.clearLassoSelection()
                                change.consume()
                                continue
                            }

                            // Outside-page area ALWAYS pans/scrolls for BOTH Finger and Stylus (except Screenshot marquee)
                            val allowOutsideScreenshot = currentState.activeTool == ToolType.LASSO &&
                                currentState.lassoConfig.mode == LassoMode.SCREENSHOT &&
                                canDrawWithPointer &&
                                pageLayouts.isNotEmpty()
                            if (!isDocPosInsideAnyPage(docPos) && !allowOutsideScreenshot) {
                                if (currentState.hasLassoSelection) {
                                    viewModel.clearLassoSelection()
                                }
                                isOutsidePagePanning = true
                                isDrawing = false
                                isErasing = false
                                highlighterHoldSnapped = false
                                tapeHoldSnapped = false
                                activeTapePoints.clear()
                                activePointerId = change.id
                                hudVisible = true
                                hudActivityTick = System.currentTimeMillis()
                                change.consume()
                                continue
                            }

                            isOutsidePagePanning = false
                            activeStrokePoints.clear()
                            predictedTipPoints = emptyList()
                            activeTapePoints.clear()
                            dwellJob?.cancel()
                            snappedThisStroke = false
                            highlighterHoldSnapped = false
                            tapeHoldSnapped = false
                            activePointerId = change.id
                            strokePressTimeMs = System.currentTimeMillis()
                            strokePressScreenPos = change.position
                            strokeMaxScreenMove = 0f
                            dwellAnchorScreenPos = change.position

                            // Single-finger double-tap configured gesture detection (when scrolling/touching)
                            if (!isStylusOrEraser) {
                                val now = System.currentTimeMillis()
                                val dist = (change.position - lastSingleTapPos).getDistance()
                                if (now - lastSingleTapTimeMs < 280L && dist < 42f && state.settings.singleFingerDoubleTapAction != GestureAction.NONE) {
                                    viewModel.executeGestureAction(state.settings.singleFingerDoubleTapAction) {
                                        scale = 1f
                                        overscrollPullPx = 0f
                                        panOffset = clampPanOffset(Offset.Zero, 1f)
                                    }
                                    lastSingleTapTimeMs = 0L
                                } else {
                                    lastSingleTapTimeMs = now
                                    lastSingleTapPos = change.position
                                }
                            }

                            val (hitIdx, localPos) = resolvePageAtDocPos(docPos)
                            val hitPage = pages.getOrNull(hitIdx) ?: page
                            val hitPageTop = pageLayouts.getOrNull(hitIdx)?.topY ?: 0f

                            if (hitIdx != state.activePageIndex) {
                                suppressAutoScroll = true
                                viewModel.syncScrolledPage(hitIdx)
                            }

                            // Check if tapping a tape strip to reveal/hide
                            val hitTape = hitPage?.tapes?.lastOrNull { tp ->
                                InkEngine.doesPointHitTape(tp, localPos.x, localPos.y, extraTolerance = 8f)
                            }
                            if (hitTape != null && state.activeTool != ToolType.ERASER && state.activeTool != ToolType.TAPE) {
                                viewModel.toggleTapeReveal(hitTape.id)
                                change.consume()
                                continue
                            }

                            if (pointerType == PointerType.Eraser || (state.activeTool == ToolType.ERASER && canDrawWithPointer)) {
                                tapSeekCandidateValid = false
                                isErasing = true
                                activeStrokePageTop = hitPageTop
                                activeStrokePageTopY = hitPageTop
                                prevEraseLocalPos = localPos
                                if (state.eraserMode == EraserMode.CIRCLE && pointerType != PointerType.Eraser) {
                                    activeEraserCursorPos = null
                                    activeEraserLassoPoints = listOf(localPos)
                                } else {
                                    activeEraserLassoPoints = emptyList()
                                    activeEraserCursorPos = localPos
                                    viewModel.beginEraseGesture()
                                    viewModel.eraseAt(localPos.x, localPos.y, prevX = null, prevY = null)
                                }
                                change.consume()
                                continue
                            }

                            tapSeekCandidateValid = true
                            tapSeekPageIdx = hitIdx
                            tapSeekLocalPos = localPos
                            tapSeekStartScreenPos = change.position
                            tapSeekStartTimeMs = System.currentTimeMillis()
                            tapSeekMaxScreenMove = 0f

                            if (!canDrawWithPointer) {
                                // In Stylus Mode with Palm Rejection, single-finger drag pans/scrolls smoothly (tap may still seek)
                                change.consume()
                                continue
                            }

                            activeStrokePageTop = hitPageTop
                            activeStrokePageTopY = hitPageTop
                            activeStrokeLayoutIdx = hitIdx
                            when (state.activeTool) {
                                ToolType.PEN, ToolType.HIGHLIGHTER -> {
                                    isDrawing = true
                                    activeStrokePoints.clear()
                                    predictedTipPoints = emptyList()
                                    if (isStylusOrEraser && change.pressure > 0f && abs(change.pressure - 1.0f) > 0.02f && abs(change.pressure - 0.5f) > 0.02f) {
                                        viewModel.reportHardwarePressureDetected(true)
                                    }
                                    val pressure = if (currentState.pressureSensitive) change.pressure.coerceIn(0.15f, 1.0f) else 0.55f
                                    strokeModeler.updateStabilization(currentState.strokeStabilization)
                                    strokeModeler.onStrokeDown(localPos.x, localPos.y, pressure, change.uptimeMillis)
                                    activeStrokePoints.addAll(strokeModeler.currentPoints())
                                    scheduleDwellCheck()
                                }
                                ToolType.TAPE -> {
                                    isDrawing = true
                                    tapeHoldSnapped = false
                                    activeTapeStart = localPos
                                    activeTapeEnd = localPos
                                    if (currentState.tapeDrawMode == TapeDrawMode.FREE_STRIP) {
                                        activeTapePoints.clear()
                                        activeTapePoints.add(
                                            StrokePoint(
                                                x = localPos.x,
                                                y = localPos.y,
                                                pressure = 0.6f,
                                                tilt = 0f,
                                                tMs = change.uptimeMillis
                                            )
                                        )
                                        scheduleDwellCheck()
                                    }
                                }
                                ToolType.SHAPES -> {
                                    isDrawing = true
                                    activeShapeStart = localPos
                                    activeShapeEnd = localPos
                                }
                                ToolType.LASSO -> {
                                    isDrawing = true
                                    activeLassoPoints = listOf(localPos)
                                    activeLassoStart = localPos
                                    activeLassoCurrent = localPos
                                }
                                ToolType.TEXT -> {
                                    val st = currentState
                                    val sessionId = st.activePlaybackSessionId
                                    val hitSynced = if (sessionId != null && st.tapInkToSeekEnabled && hitPage != null) {
                                        InkEngine.hitTestSyncedStroke(
                                            page = hitPage,
                                            x = localPos.x,
                                            y = localPos.y,
                                            sessionId = sessionId,
                                            hitRadius = (32f / scale).coerceIn(18f, 56f)
                                        )
                                    } else null
                                    if (hitSynced != null) {
                                        isDrawing = true
                                    } else {
                                        tapSeekCandidateValid = false
                                        onRequestTextEdit(localPos.x, localPos.y, null)
                                    }
                                }
                                ToolType.LASER -> {
                                    isDrawing = true
                                    laserDot = docPos
                                    if (state.laserMode == LaserMode.INKER) {
                                        laserTrail.add(docPos to System.currentTimeMillis())
                                    }
                                }
                                ToolType.ERASER -> Unit
                            }
                            change.consume()
                        } else if (event.type == PointerEventType.Move && change.pressed) {
                            if (tapSeekCandidateValid) {
                                tapSeekMaxScreenMove = maxOf(
                                    tapSeekMaxScreenMove,
                                    (change.position - tapSeekStartScreenPos).getDistance()
                                )
                            }
                            if (snappedThisStroke) {
                                change.consume()
                                continue
                            }
                            if (isOutsidePagePanning || (!canDrawWithPointer && !isErasing)) {
                                val delta = change.position - change.previousPosition
                                if (delta.getDistance() > 0.5f) {
                                    val minY = computeMinPanY(scale)
                                    val baseY = if (overscrollPullPx > 0f) minY - overscrollPullPx else panOffset.y
                                    applyPanWithBottomOverscroll(
                                        desiredPan = Offset(panOffset.x + delta.x, baseY + delta.y),
                                        currentScale = scale,
                                        allowBottomPull = true
                                    )
                                    hudVisible = true
                                    hudActivityTick = System.currentTimeMillis()
                                    updateActivePageFromScroll()
                                }
                                change.consume()
                                continue
                            }

                            val localPos = Offset(docPos.x, docPos.y - activeStrokePageTop)
                            if (isErasing) {
                                if (state.eraserMode == EraserMode.CIRCLE && pointerType != PointerType.Eraser) {
                                    activeEraserLassoPoints = activeEraserLassoPoints + localPos
                                } else {
                                    val histList = change.historical
                                    var prevPt = prevEraseLocalPos
                                    for (hIdx in histList.indices) {
                                        val histDoc = screenToDoc(histList[hIdx].position)
                                        val histLocal = Offset(histDoc.x, histDoc.y - activeStrokePageTop)
                                        viewModel.eraseAt(
                                            x = histLocal.x,
                                            y = histLocal.y,
                                            prevX = prevPt?.x,
                                            prevY = prevPt?.y
                                        )
                                        prevPt = histLocal
                                    }
                                    viewModel.eraseAt(
                                        x = localPos.x,
                                        y = localPos.y,
                                        prevX = prevPt?.x,
                                        prevY = prevPt?.y
                                    )
                                    prevEraseLocalPos = localPos
                                    activeEraserCursorPos = localPos
                                }
                                change.consume()
                                continue
                            }

                            if (isDrawing) {
                                strokeMaxScreenMove = maxOf(strokeMaxScreenMove, (change.position - strokePressScreenPos).getDistance())
                                when (state.activeTool) {
                                    ToolType.PEN, ToolType.HIGHLIGHTER -> {
                                        val pressure = if (currentState.pressureSensitive) change.pressure.coerceIn(0.15f, 1.0f) else 0.55f
                                        if (currentState.activeTool == ToolType.HIGHLIGHTER && highlighterHoldSnapped && activeStrokePoints.size >= 2) {
                                            activeStrokePoints[1] = StrokePoint(
                                                x = localPos.x,
                                                y = localPos.y,
                                                pressure = pressure,
                                                tilt = 0f,
                                                tMs = change.uptimeMillis
                                            )
                                            predictedTipPoints = emptyList()
                                        } else {
                                            if ((change.position - dwellAnchorScreenPos).getDistance() >= 10f) {
                                                dwellAnchorScreenPos = change.position
                                                scheduleDwellCheck()
                                            }
                                            if (isStylusOrEraser && change.pressure > 0f && abs(change.pressure - 1.0f) > 0.02f && abs(change.pressure - 0.5f) > 0.02f) {
                                                viewModel.reportHardwarePressureDetected(true)
                                            }
                                            val stab = currentState.strokeStabilization
                                            val histList = change.historical
                                            for (hIdx in histList.indices) {
                                                val hist = histList[hIdx]
                                                val histDoc = screenToDoc(hist.position)
                                                val histLocal = Offset(histDoc.x, histDoc.y - activeStrokePageTop)
                                                strokeModeler.onStrokeMove(
                                                    x = histLocal.x,
                                                    y = histLocal.y,
                                                    pressure = pressure,
                                                    timeMs = hist.uptimeMillis,
                                                    stabilization = stab
                                                )
                                            }
                                            strokeModeler.onStrokeMove(
                                                x = localPos.x,
                                                y = localPos.y,
                                                pressure = pressure,
                                                timeMs = change.uptimeMillis,
                                                stabilization = stab
                                            )
                                            val modeled = strokeModeler.currentPoints()
                                            val prevCount = activeStrokePoints.size
                                            if (modeled.size > prevCount) {
                                                for (mIdx in prevCount until modeled.size) {
                                                    activeStrokePoints.add(modeled[mIdx])
                                                }
                                            }
                                            val straightHighlighter = currentState.activeTool == ToolType.HIGHLIGHTER &&
                                                (currentState.highlighterStraightLine || currentState.highlighterStraightMode == HighlighterStraightMode.ALWAYS_STRAIGHT)
                                            predictedTipPoints = if (straightHighlighter) {
                                                emptyList()
                                            } else {
                                                strokeModeler.predictNextPoints(horizonMs = 14f)
                                            }
                                        }
                                    }
                                    ToolType.TAPE -> {
                                        if (currentState.tapeDrawMode == TapeDrawMode.FREE_STRIP) {
                                            if (tapeHoldSnapped && activeTapePoints.size >= 2) {
                                                val firstPt = activeTapePoints.first()
                                                val snapped = InkEngine.snapTapeEndpoint(
                                                    Offset(firstPt.x, firstPt.y),
                                                    localPos
                                                )
                                                activeTapePoints[1] = StrokePoint(
                                                    x = snapped.x,
                                                    y = snapped.y,
                                                    pressure = 0.6f,
                                                    tilt = 0f,
                                                    tMs = change.uptimeMillis
                                                )
                                                activeTapeEnd = snapped
                                            } else {
                                                if ((change.position - dwellAnchorScreenPos).getDistance() >= 10f) {
                                                    dwellAnchorScreenPos = change.position
                                                    scheduleDwellCheck()
                                                }
                                                val histList = change.historical
                                                for (hIdx in histList.indices) {
                                                    val hist = histList[hIdx]
                                                    val histDoc = screenToDoc(hist.position)
                                                    val histLocal = Offset(histDoc.x, histDoc.y - activeStrokePageTop)
                                                    activeTapePoints.add(
                                                        StrokePoint(
                                                            x = histLocal.x,
                                                            y = histLocal.y,
                                                            pressure = 0.6f,
                                                            tilt = 0f,
                                                            tMs = hist.uptimeMillis
                                                        )
                                                    )
                                                }
                                                activeTapePoints.add(
                                                    StrokePoint(
                                                        x = localPos.x,
                                                        y = localPos.y,
                                                        pressure = 0.6f,
                                                        tilt = 0f,
                                                        tMs = change.uptimeMillis
                                                    )
                                                )
                                                activeTapeEnd = localPos
                                            }
                                        } else {
                                            activeTapeEnd = localPos
                                        }
                                    }
                                    ToolType.SHAPES -> activeShapeEnd = localPos
                                    ToolType.LASSO -> {
                                        activeLassoPoints = activeLassoPoints + localPos
                                        activeLassoCurrent = localPos
                                    }
                                    ToolType.LASER -> {
                                        laserDot = docPos
                                        if (state.laserMode == LaserMode.INKER) {
                                            laserTrail.add(docPos to System.currentTimeMillis())
                                        }
                                    }
                                    else -> Unit
                                }
                                change.consume()
                            }
                        } else if (event.type == PointerEventType.Release || !change.pressed) {
                            dwellJob?.cancel()
                            dwellJob = null
                            if (isOutsidePagePanning) {
                                isOutsidePagePanning = false
                                activePointerId = null
                                completeOverscrollPullIfNeeded()
                                change.consume()
                                continue
                            }
                            if (snappedThisStroke) {
                                snappedThisStroke = false
                                isDrawing = false
                                activePointerId = null
                                activeStrokePoints.clear()
                                predictedTipPoints = emptyList()
                                strokeModeler.reset()
                                change.consume()
                                continue
                            }
                            if (isErasing) {
                                if (activeEraserLassoPoints.isNotEmpty()) {
                                    val poly = activeEraserLassoPoints
                                    activeEraserLassoPoints = emptyList()
                                    viewModel.eraseInsideAreaLasso(poly)
                                } else {
                                    viewModel.endEraseGesture()
                                }
                                activeEraserCursorPos = null
                                prevEraseLocalPos = null
                                isErasing = false
                                activePointerId = null
                                if (pointerType != PointerType.Eraser) {
                                    viewModel.restorePreviousInkToolAfterErase()
                                }
                                change.consume()
                                continue
                            }
                            if (!canDrawWithPointer) {
                                val st = currentState
                                val sessionId = st.activePlaybackSessionId
                                val tapDuration = System.currentTimeMillis() - tapSeekStartTimeMs
                                if (tapSeekCandidateValid && sessionId != null && st.tapInkToSeekEnabled &&
                                    tapSeekMaxScreenMove < tapSeekSlopPx && tapDuration < 320L
                                ) {
                                    val hitPage = pages.getOrNull(tapSeekPageIdx)
                                    val hitRadius = (32f / scale).coerceIn(18f, 56f)
                                    val synced = hitPage?.let {
                                        InkEngine.hitTestSyncedStroke(it, tapSeekLocalPos.x, tapSeekLocalPos.y, sessionId, hitRadius)
                                    }
                                    if (synced != null) {
                                        tappedSyncedStrokeId = synced.id
                                        tappedSyncedStrokeTick = System.currentTimeMillis()
                                        viewModel.seekToSyncedStroke(synced, tapSeekPageIdx)
                                    }
                                }
                                tapSeekCandidateValid = false
                                activePointerId = null
                                if (overscrollPullPx > 0f) {
                                    completeOverscrollPullIfNeeded()
                                }
                                change.consume()
                                continue
                            }
                            if (isDrawing) {
                                isDrawing = false
                                activePointerId = null
                                val tapDurationMs = System.currentTimeMillis() - strokePressTimeMs
                                val isTapHit = strokeMaxScreenMove < 10f && tapDurationMs < 280L
                                val st = currentState
                                val sessionId = st.activePlaybackSessionId
                                if (tapSeekCandidateValid && sessionId != null && st.tapInkToSeekEnabled &&
                                    tapSeekMaxScreenMove < tapSeekSlopPx && (System.currentTimeMillis() - tapSeekStartTimeMs) < 320L
                                ) {
                                    val hitPage = pages.getOrNull(tapSeekPageIdx)
                                    val hitRadius = (32f / scale).coerceIn(18f, 56f)
                                    val synced = hitPage?.let {
                                        InkEngine.hitTestSyncedStroke(it, tapSeekLocalPos.x, tapSeekLocalPos.y, sessionId, hitRadius)
                                    }
                                    if (synced != null) {
                                        tapSeekCandidateValid = false
                                        activeStrokePoints.clear()
                                        predictedTipPoints = emptyList()
                                        strokeModeler.reset()
                                        activeShapeStart = null
                                        activeShapeEnd = null
                                        activeTapeStart = null
                                        activeTapeEnd = null
                                        activeTapePoints.clear()
                                        tapeHoldSnapped = false
                                        activeLassoPoints = emptyList()
                                        activeLassoStart = null
                                        activeLassoCurrent = null
                                        tappedSyncedStrokeId = synced.id
                                        tappedSyncedStrokeTick = System.currentTimeMillis()
                                        viewModel.seekToSyncedStroke(synced, tapSeekPageIdx)
                                        change.consume()
                                        continue
                                    }
                                }
                                tapSeekCandidateValid = false
                                when (state.activeTool) {
                                    ToolType.PEN, ToolType.HIGHLIGHTER -> {
                                        val firstPt = activeStrokePoints.firstOrNull()
                                        val hitExistingShape = if (isTapHit && firstPt != null) {
                                            pages.getOrNull(activeStrokeLayoutIdx)?.shapes?.lastOrNull { sh ->
                                                isPointNearShapeSelection(Offset(firstPt.x, firstPt.y), sh)
                                            }
                                        } else null
                                        predictedTipPoints = emptyList()
                                        if (hitExistingShape != null) {
                                            activeStrokePoints.clear()
                                            highlighterHoldSnapped = false
                                            strokeModeler.reset()
                                            viewModel.selectShape(hitExistingShape.id)
                                        } else if (currentState.activeTool == ToolType.HIGHLIGHTER &&
                                            highlighterHoldSnapped &&
                                            activeStrokePoints.size >= 2
                                        ) {
                                            val straightPts = listOf(activeStrokePoints.first(), activeStrokePoints.last())
                                            activeStrokePoints.clear()
                                            highlighterHoldSnapped = false
                                            strokeModeler.reset()
                                            viewModel.commitStroke(straightPts, isPreModeled = true, forceStraightLine = true)
                                        } else {
                                            highlighterHoldSnapped = false
                                            val releasePressure = if (currentState.pressureSensitive) change.pressure.coerceIn(0.15f, 1.0f) else 0.55f
                                            val localRelease = Offset(docPos.x, docPos.y - activeStrokePageTop)
                                            val finalModeled = strokeModeler.onStrokeUp(
                                                localRelease.x,
                                                localRelease.y,
                                                releasePressure,
                                                change.uptimeMillis
                                            )
                                            activeStrokePoints.clear()
                                            viewModel.commitStroke(finalModeled, isPreModeled = true)
                                        }
                                    }
                                    ToolType.TAPE -> {
                                        val st = activeTapeStart
                                        val en = activeTapeEnd
                                        if (currentState.tapeDrawMode == TapeDrawMode.FREE_STRIP && activeTapePoints.size >= 2) {
                                            val ptsSnapshot = activeTapePoints.toList()
                                            val wasSnapped = tapeHoldSnapped
                                            activeTapePoints.clear()
                                            tapeHoldSnapped = false
                                            activeTapeStart = null
                                            activeTapeEnd = null
                                            viewModel.addFreehandTapeItem(ptsSnapshot, snappedStraight = wasSnapped)
                                        } else {
                                            if (st != null && en != null) {
                                                viewModel.addTapeItem(st.x, st.y, en.x, en.y)
                                            }
                                            activeTapePoints.clear()
                                            tapeHoldSnapped = false
                                            activeTapeStart = null
                                            activeTapeEnd = null
                                        }
                                    }
                                    ToolType.SHAPES -> {
                                        val st = activeShapeStart
                                        val en = activeShapeEnd
                                        if (st != null && en != null) {
                                            if (isTapHit) {
                                                val hitExistingShape = pages.getOrNull(activeStrokeLayoutIdx)?.shapes?.lastOrNull { sh ->
                                                    isPointNearShapeSelection(st, sh)
                                                }
                                                if (hitExistingShape != null) {
                                                    viewModel.selectShape(hitExistingShape.id)
                                                } else {
                                                    viewModel.commitShape(st.x, st.y, en.x, en.y)
                                                }
                                            } else {
                                                viewModel.commitShape(st.x, st.y, en.x, en.y)
                                            }
                                        }
                                        activeShapeStart = null
                                        activeShapeEnd = null
                                    }
                                    ToolType.LASSO -> {
                                        val lassoCfg = currentState.lassoConfig
                                        val lStart = activeLassoStart
                                        val lEnd = activeLassoCurrent
                                        val ptsSnapshot = activeLassoPoints
                                        activeLassoPoints = emptyList()
                                        activeLassoStart = null
                                        activeLassoCurrent = null
                                        when {
                                            lassoCfg.mode == LassoMode.SCREENSHOT -> {
                                                if (lStart != null && lEnd != null &&
                                                    (abs(lEnd.x - lStart.x) >= 14f || abs(lEnd.y - lStart.y) >= 14f)
                                                ) {
                                                    viewModel.openScreenshotCapture(
                                                        pageIndex = activeStrokeLayoutIdx,
                                                        left = minOf(lStart.x, lEnd.x),
                                                        top = minOf(lStart.y, lEnd.y),
                                                        right = maxOf(lStart.x, lEnd.x),
                                                        bottom = maxOf(lStart.y, lEnd.y)
                                                    )
                                                }
                                            }
                                            isTapHit && lStart != null -> {
                                                val zoomScaledHitRadius = (28f / scale).coerceIn(18f, 48f)
                                                viewModel.selectSingleObjectWithLasso(
                                                    pageIndex = activeStrokeLayoutIdx,
                                                    x = lStart.x,
                                                    y = lStart.y,
                                                    hitRadius = zoomScaledHitRadius
                                                )
                                            }
                                            lassoCfg.mode == LassoMode.RECTANGLE && lStart != null && lEnd != null -> {
                                                val rL = minOf(lStart.x, lEnd.x)
                                                val rT = minOf(lStart.y, lEnd.y)
                                                val rR = maxOf(lStart.x, lEnd.x)
                                                val rB = maxOf(lStart.y, lEnd.y)
                                                val rectPoly = listOf(
                                                    Offset(rL, rT),
                                                    Offset(rR, rT),
                                                    Offset(rR, rB),
                                                    Offset(rL, rB)
                                                )
                                                viewModel.selectObjectsWithLasso(activeStrokeLayoutIdx, rectPoly)
                                            }
                                            ptsSnapshot.size >= 2 -> {
                                                viewModel.selectObjectsWithLasso(activeStrokeLayoutIdx, ptsSnapshot)
                                            }
                                            else -> viewModel.clearLassoSelection()
                                        }
                                    }
                                    ToolType.LASER -> {
                                        laserDot = null
                                    }
                                    else -> Unit
                                }
                                change.consume()
                            }
                        }
                    }
                }
            }
    ) {
        // Transformed Document Content Layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    translationX = panOffset.x
                    translationY = panOffset.y
                    transformOrigin = TransformOrigin(0f, 0f)
                }
        ) {
            // 1. Vector Paper Templates + Multi-Page PDF Sheets + Committed Strokes + Shapes + Tape + Active Preview
            Canvas(modifier = Modifier.fillMaxSize()) {
                val visLeft = (-panOffset.x / scale)
                val visTop = (-panOffset.y / scale)
                val visRight = ((size.width - panOffset.x) / scale).coerceAtLeast(visLeft + 400f)
                val visBottom = ((size.height - panOffset.y) / scale).coerceAtLeast(visTop + 400f)

                if (isInfiniteCanvas && page != null) {
                    drawRect(
                        color = Color(page.backgroundColorArgb),
                        topLeft = Offset(visLeft, visTop),
                        size = Size(visRight - visLeft, visBottom - visTop)
                    )
                    drawInfinitePaperTemplatePattern(
                        template = page.template,
                        left = visLeft,
                        top = visTop,
                        right = visRight,
                        bottom = visBottom,
                        density = page.templateDensity,
                        lineWidth = page.templateLineWidth,
                        backgroundColorArgb = page.backgroundColorArgb
                    )
                    page.shapes.forEach { InkEngine.drawCanvasShape(this, it) }
                    page.strokes.filter { it.isHighlighter }.forEach { st ->
                        InkEngine.drawStyledCanvasStroke(
                            drawScope = this,
                            stroke = st,
                            isSelected = st.id in state.lassoSelectedStrokeIds,
                            playbackSessionId = state.activePlaybackSessionId,
                            currentPlaybackMs = state.currentPlaybackMs
                        )
                        if (st.id == tappedSyncedStrokeId) {
                            drawSyncedStrokeSeekGlow(st)
                        }
                    }
                    page.strokes.filterNot { it.isHighlighter }.forEach { st ->
                        InkEngine.drawStyledCanvasStroke(
                            drawScope = this,
                            stroke = st,
                            isSelected = st.id in state.lassoSelectedStrokeIds,
                            playbackSessionId = state.activePlaybackSessionId,
                            currentPlaybackMs = state.currentPlaybackMs
                        )
                        if (st.id == tappedSyncedStrokeId) {
                            drawSyncedStrokeSeekGlow(st)
                        }
                    }
                    page.tapes.forEach { drawTapeItem(it, isSelected = it.id in state.lassoSelectedTapeIds) }
                } else {
                    pageLayouts.forEach { layout ->
                        if (layout.topY + layout.height >= visTop - 400f && layout.topY <= visBottom + 400f) {
                            val p = layout.page
                            withTransform({
                                translate(left = 0f, top = layout.topY)
                            }) {
                                clipRect(left = 0f, top = 0f, right = layout.width, bottom = layout.height) {
                                    drawRect(
                                        color = Color(p.backgroundColorArgb),
                                        topLeft = Offset.Zero,
                                        size = Size(layout.width, layout.height)
                                    )

                                    val isDarkPaper = isPaperColorDark(p.backgroundColorArgb)
                                    val marginGeometry = computePageMarginGeometry(layout.width, layout.height, p)
                                    if (p.marginStyle != MarginStyle.NONE) {
                                        drawExpandedPageMarginZones(
                                            geometry = marginGeometry,
                                            pattern = p.marginPattern,
                                            density = p.templateDensity,
                                            lineWidth = p.templateLineWidth,
                                            isDarkPaper = isDarkPaper
                                        )
                                    }

                                    val cRect = marginGeometry.contentRect
                                    val bmp = p.backgroundImagePath?.let { bitmapCache[it] }
                                    if (bmp != null) {
                                        drawImage(
                                            image = bmp,
                                            dstOffset = IntOffset(cRect.left.roundToInt(), cRect.top.roundToInt()),
                                            dstSize = IntSize(
                                                cRect.width.roundToInt().coerceAtLeast(16),
                                                cRect.height.roundToInt().coerceAtLeast(16)
                                            )
                                        )
                                    }

                                    val mLeft = maxOf(cRect.left, layout.width * p.marginLeftRatio)
                                    val mTop = maxOf(cRect.top, layout.height * p.marginTopRatio)
                                    val mRight = minOf(cRect.right, layout.width * (1f - p.marginRightRatio))
                                        .coerceAtLeast(mLeft + 24f)
                                    val mBottom = minOf(cRect.bottom, layout.height * (1f - p.marginBottomRatio))
                                        .coerceAtLeast(mTop + 24f)

                                    clipRect(left = cRect.left, top = cRect.top, right = cRect.right, bottom = cRect.bottom) {
                                        drawPaperTemplatePattern(
                                            template = p.template,
                                            backgroundColorArgb = p.backgroundColorArgb,
                                            marginLeft = mLeft,
                                            marginTop = mTop,
                                            marginRight = mRight,
                                            marginBottom = mBottom,
                                            density = p.templateDensity,
                                            lineWidth = p.templateLineWidth,
                                            isThumbnail = false
                                        )
                                    }

                                    if (p.marginStyle != MarginStyle.NONE) {
                                        drawExpandedPageMarginDividers(
                                            geometry = marginGeometry,
                                            style = p.marginStyle,
                                            lineWidth = p.templateLineWidth,
                                            isDarkPaper = isDarkPaper
                                        )
                                    }

                                    if (p.marginLeftRatio > 0f || p.marginRightRatio > 0f || p.marginTopRatio > 0f || p.marginBottomRatio > 0f) {
                                        drawRect(
                                            color = IndigoBorder.copy(alpha = 0.25f),
                                            topLeft = Offset(mLeft, mTop),
                                            size = Size((mRight - mLeft).coerceAtLeast(10f), (mBottom - mTop).coerceAtLeast(10f)),
                                            style = Stroke(
                                                width = 1.4f,
                                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                                            )
                                        )
                                    }

                                    val isCurrent = layout.index == (state.lassoSelectionPageIndex ?: state.activePageIndex)
                                    p.shapes.forEach { InkEngine.drawCanvasShape(this, it) }
                                    p.strokes.filter { it.isHighlighter }.forEach { st ->
                                        InkEngine.drawStyledCanvasStroke(
                                            drawScope = this,
                                            stroke = st,
                                            isSelected = isCurrent && st.id in state.lassoSelectedStrokeIds,
                                            playbackSessionId = state.activePlaybackSessionId,
                                            currentPlaybackMs = state.currentPlaybackMs
                                        )
                                        if (st.id == tappedSyncedStrokeId) {
                                            drawSyncedStrokeSeekGlow(st)
                                        }
                                    }
                                    p.strokes.filterNot { it.isHighlighter }.forEach { st ->
                                        InkEngine.drawStyledCanvasStroke(
                                            drawScope = this,
                                            stroke = st,
                                            isSelected = isCurrent && st.id in state.lassoSelectedStrokeIds,
                                            playbackSessionId = state.activePlaybackSessionId,
                                            currentPlaybackMs = state.currentPlaybackMs
                                        )
                                        if (st.id == tappedSyncedStrokeId) {
                                            drawSyncedStrokeSeekGlow(st)
                                        }
                                    }
                                    p.tapes.forEach { drawTapeItem(it, isSelected = isCurrent && it.id in state.lassoSelectedTapeIds) }
                                }

                                // Crisp page sheet border
                                drawRect(
                                    color = if (layout.index == state.activePageIndex) VioletGlow.copy(alpha = 0.35f) else Color(0xFF475569).copy(alpha = 0.35f),
                                    topLeft = Offset.Zero,
                                    size = Size(layout.width, layout.height),
                                    style = Stroke(width = 2f)
                                )
                            }
                        }
                    }
                }

                // Draw active in-progress stroke / tape / shape / lasso in page-translated frame
                withTransform({
                    translate(left = 0f, top = activeStrokePageTopY)
                }) {
                    if (activeStrokePoints.isNotEmpty()) {
                        val activeCfg = state.settings.penConfigs[state.penVariant]
                            ?: PenInstrumentConfig.defaultFor(state.penVariant)
                        val previewStraightHighlighter = state.activeTool == ToolType.HIGHLIGHTER &&
                            activeStrokePoints.size >= 2 &&
                            (state.highlighterStraightLine ||
                                state.highlighterStraightMode == HighlighterStraightMode.ALWAYS_STRAIGHT ||
                                (state.highlighterStraightMode == HighlighterStraightMode.HOLD_TO_DRAW && activeStrokePoints.size == 2))
                        val livePreviewPts = if (previewStraightHighlighter) {
                            listOf(activeStrokePoints.first(), activeStrokePoints.last())
                        } else if (predictedTipPoints.isNotEmpty()) {
                            activeStrokePoints.toList() + predictedTipPoints
                        } else {
                            activeStrokePoints.toList()
                        }
                        val previewStroke = CanvasStroke(
                            id = "preview",
                            points = livePreviewPts,
                            colorArgb = state.activeColorArgb,
                            width = if (state.activeTool == ToolType.HIGHLIGHTER) state.activeThickness * 3.2f else state.activeThickness,
                            opacity = if (state.activeTool == ToolType.HIGHLIGHTER) state.highlighterOpacity else state.penOpacity,
                            isHighlighter = state.activeTool == ToolType.HIGHLIGHTER,
                            highlighterTip = state.highlighterTip,
                            penVariant = state.penVariant,
                            nibAngleDeg = activeCfg.nibAngleDeg,
                            strokeContrast = activeCfg.strokeContrast,
                            inkDensity = if (state.penVariant == PenVariant.PENCIL) activeCfg.pencilHardness.darkness else activeCfg.inkDensity,
                            textureIntensity = if (state.penVariant == PenVariant.PENCIL) activeCfg.pencilHardness.textureIntensity else activeCfg.textureIntensity,
                            softness = if (state.penVariant == PenVariant.PENCIL) activeCfg.pencilHardness.softness else activeCfg.softness,
                            velocityResponse = activeCfg.velocityResponse,
                            pressureResponse = if (state.pressureSensitive) activeCfg.pressureResponse else 0f,
                            lineType = activeCfg.lineType,
                            pencilHardness = activeCfg.pencilHardness
                        )
                        InkEngine.drawStyledCanvasStroke(this, previewStroke, isSelected = false)
                    }

                    val h = state.tapeThickness.coerceIn(16f, 84f)
                    if (state.tapeDrawMode == TapeDrawMode.FREE_STRIP && activeTapePoints.size >= 2) {
                        val ptsSnapshot = activeTapePoints.toList()
                        val previewTape = if (ptsSnapshot.size == 2) {
                            val p0 = ptsSnapshot.first()
                            val p1 = ptsSnapshot.last()
                            val dist = hypot(p1.x - p0.x, p1.y - p0.y)
                            val rx = if (dist < 24f) p0.x + 110f else p1.x
                            val ry = if (dist < 24f) p0.y else p1.y
                            CanvasTapeItem(
                                id = "preview_tape",
                                x = p0.x,
                                y = p0.y,
                                width = hypot(rx - p0.x, ry - p0.y).coerceAtLeast(60f),
                                height = h,
                                colorArgb = state.tapeColorArgb,
                                endX = rx,
                                endY = ry,
                                pattern = state.tapePattern,
                                points = listOf(p0, p1.copy(x = rx, y = ry))
                            )
                        } else {
                            val minX = ptsSnapshot.minOf { it.x }
                            val minY = ptsSnapshot.minOf { it.y }
                            val maxX = ptsSnapshot.maxOf { it.x }
                            val maxY = ptsSnapshot.maxOf { it.y }
                            CanvasTapeItem(
                                id = "preview_tape",
                                x = minX,
                                y = minY,
                                width = (maxX - minX).coerceAtLeast(h),
                                height = h,
                                colorArgb = state.tapeColorArgb,
                                endX = null,
                                endY = null,
                                pattern = state.tapePattern,
                                points = ptsSnapshot
                            )
                        }
                        drawTapeItem(previewTape, isSelected = false)
                    } else {
                        val tStart = activeTapeStart
                        val tEnd = activeTapeEnd
                        if (tStart != null && tEnd != null) {
                            val previewTape = if (state.tapeDrawMode == TapeDrawMode.FREE_STRIP) {
                                val snapped = InkEngine.snapTapeEndpoint(tStart, tEnd)
                                val dist = hypot(snapped.x - tStart.x, snapped.y - tStart.y)
                                val rx = if (dist < 24f) tStart.x + 110f else snapped.x
                                val ry = if (dist < 24f) tStart.y else snapped.y
                                CanvasTapeItem(
                                    id = "preview_tape",
                                    x = tStart.x,
                                    y = tStart.y,
                                    width = hypot(rx - tStart.x, ry - tStart.y).coerceAtLeast(60f),
                                    height = h,
                                    colorArgb = state.tapeColorArgb,
                                    endX = rx,
                                    endY = ry,
                                    pattern = state.tapePattern
                                )
                            } else {
                                CanvasTapeItem(
                                    id = "preview_tape",
                                    x = minOf(tStart.x, tEnd.x),
                                    y = minOf(tStart.y, tEnd.y),
                                    width = abs(tEnd.x - tStart.x).coerceAtLeast(80f),
                                    height = abs(tEnd.y - tStart.y).coerceAtLeast(h.coerceAtLeast(36f)),
                                    colorArgb = state.tapeColorArgb,
                                    endX = null,
                                    endY = null,
                                    pattern = state.tapePattern
                                )
                            }
                            drawTapeItem(previewTape, isSelected = false)
                        }
                    }

                    val sStart = activeShapeStart
                    val sEnd = activeShapeEnd
                    if (sStart != null && sEnd != null) {
                        val previewKind = state.selectedShapeKind
                        val previewPointCount = when (previewKind) {
                            ShapeKind.PENTAGON -> 5
                            ShapeKind.HEXAGON -> 6
                            ShapeKind.HEPTAGON -> 7
                            ShapeKind.OCTAGON -> 8
                            ShapeKind.DECAGON -> 10
                            ShapeKind.STAR -> 5
                            else -> state.shapePointCount
                        }
                        val previewShape = CanvasShape(
                            id = "preview_shape",
                            kind = previewKind,
                            left = minOf(sStart.x, sEnd.x),
                            top = minOf(sStart.y, sEnd.y),
                            right = maxOf(sStart.x, sEnd.x),
                            bottom = maxOf(sStart.y, sEnd.y),
                            colorArgb = state.activeColorArgb,
                            fillColorArgb = state.activeColorArgb,
                            strokeWidth = state.activeThickness,
                            filled = state.shapeFilled,
                            startX = if (previewKind.usesEndpoints) sStart.x else null,
                            startY = if (previewKind.usesEndpoints) sStart.y else null,
                            endX = if (previewKind.usesEndpoints) sEnd.x else null,
                            endY = if (previewKind.usesEndpoints) sEnd.y else null,
                            lineType = when (previewKind) {
                                ShapeKind.DASH_LINE -> PenLineType.DASHED
                                ShapeKind.DOTTED_LINE -> PenLineType.DOTTED
                                else -> state.shapeLineType
                            },
                            cornerRadiusRatio = if (previewKind == ShapeKind.ROUND_RECTANGLE) maxOf(state.shapeCornerRadiusRatio, 0.24f) else state.shapeCornerRadiusRatio,
                            pointCount = previewPointCount,
                            originXRatio = if (previewKind == ShapeKind.COORDINATE_AXIS_3D) 0.333f else state.shapeOriginXRatio,
                            originYRatio = if (previewKind == ShapeKind.COORDINATE_AXIS_3D) 0.667f else state.shapeOriginYRatio,
                            show3dHiddenEdges = state.shapeShow3dHiddenEdges,
                            startArrowHead = state.shapeStartHeadType != LineHeadType.NONE,
                            endArrowHead = state.shapeEndHeadType != LineHeadType.NONE,
                            fillOpacity = state.shapeFillOpacity,
                            startHeadType = if (previewKind.supportsLineHeads) state.shapeStartHeadType else LineHeadType.NONE,
                            endHeadType = if (previewKind.supportsLineHeads) state.shapeEndHeadType else LineHeadType.NONE,
                            starInnerRadiusRatio = state.shapeStarInnerRadiusRatio
                        )
                        InkEngine.drawCanvasShape(this, previewShape)
                    }

                    val lStart = activeLassoStart
                    val lCurr = activeLassoCurrent
                    val lassoMode = state.lassoConfig.mode
                    if (lStart != null && lCurr != null && lassoMode == LassoMode.SCREENSHOT) {
                        val rL = minOf(lStart.x, lCurr.x)
                        val rT = minOf(lStart.y, lCurr.y)
                        val rR = maxOf(lStart.x, lCurr.x)
                        val rB = maxOf(lStart.y, lCurr.y)
                        val rW = (rR - rL).coerceAtLeast(2f)
                        val rH = (rB - rT).coerceAtLeast(2f)
                        drawRect(
                            color = CyanSpark.copy(alpha = 0.14f),
                            topLeft = Offset(rL, rT),
                            size = Size(rW, rH)
                        )
                        drawRect(
                            color = CyanSpark,
                            topLeft = Offset(rL, rT),
                            size = Size(rW, rH),
                            style = Stroke(
                                width = 2.6f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                            )
                        )
                        val brk = minOf(18f, minOf(rW, rH) * 0.35f)
                        val corners = listOf(
                            Offset(rL, rT) to Pair(Offset(rL + brk, rT), Offset(rL, rT + brk)),
                            Offset(rR, rT) to Pair(Offset(rR - brk, rT), Offset(rR, rT + brk)),
                            Offset(rL, rB) to Pair(Offset(rL + brk, rB), Offset(rL, rB - brk)),
                            Offset(rR, rB) to Pair(Offset(rR - brk, rB), Offset(rR, rB - brk))
                        )
                        corners.forEach { (pt, arms) ->
                            drawLine(Color.White, pt, arms.first, strokeWidth = 3.5f, cap = StrokeCap.Round)
                            drawLine(Color.White, pt, arms.second, strokeWidth = 3.5f, cap = StrokeCap.Round)
                        }
                    } else if (lStart != null && lCurr != null && lassoMode == LassoMode.RECTANGLE) {
                        val rL = minOf(lStart.x, lCurr.x)
                        val rT = minOf(lStart.y, lCurr.y)
                        val rW = (maxOf(lStart.x, lCurr.x) - rL).coerceAtLeast(2f)
                        val rH = (maxOf(lStart.y, lCurr.y) - rT).coerceAtLeast(2f)
                        drawRect(
                            color = ElectricViolet.copy(alpha = 0.10f),
                            topLeft = Offset(rL, rT),
                            size = Size(rW, rH)
                        )
                        drawRect(
                            color = ElectricViolet,
                            topLeft = Offset(rL, rT),
                            size = Size(rW, rH),
                            style = Stroke(
                                width = 2.8f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                            )
                        )
                    } else if (activeLassoPoints.size >= 2) {
                        val path = Path().apply {
                            moveTo(activeLassoPoints.first().x, activeLassoPoints.first().y)
                            activeLassoPoints.drop(1).forEach { lineTo(it.x, it.y) }
                        }
                        val closedPreview = Path().apply {
                            addPath(path)
                            close()
                        }
                        drawPath(
                            path = closedPreview,
                            color = ElectricViolet.copy(alpha = 0.08f)
                        )
                        drawPath(
                            path = path,
                            color = ElectricViolet,
                            style = Stroke(
                                width = 3f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f), 0f)
                            )
                        )
                    }

                    if (activeEraserLassoPoints.size >= 2) {
                        val eraserPath = Path().apply {
                            moveTo(activeEraserLassoPoints.first().x, activeEraserLassoPoints.first().y)
                            activeEraserLassoPoints.drop(1).forEach { lineTo(it.x, it.y) }
                        }
                        val closedEraser = Path().apply {
                            addPath(eraserPath)
                            close()
                        }
                        drawPath(
                            path = closedEraser,
                            color = RosePdf.copy(alpha = 0.12f)
                        )
                        drawPath(
                            path = closedEraser,
                            color = RosePdf,
                            style = Stroke(
                                width = 3.2f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f), 0f)
                            )
                        )
                    }

                    activeEraserCursorPos?.let { cursor ->
                        val radius = (state.eraserSize * 0.5f).coerceAtLeast(5f)
                        drawCircle(
                            color = RosePdf.copy(alpha = 0.14f),
                            radius = radius,
                            center = cursor
                        )
                        drawCircle(
                            color = RosePdf,
                            radius = radius,
                            center = cursor,
                            style = Stroke(width = 2.4f)
                        )
                    }
                }

                // Temporary laser pointer & trail (already in doc coords)
                val laserColor = Color(state.laserColorArgb)
                val laserSize = state.laserSizePx.coerceIn(4f, 16f)
                val laserFadeMs = state.laserFadeDurationMs.coerceIn(1500L, 5000L).toFloat()
                if (laserTrail.size >= 2) {
                    val now = System.currentTimeMillis()
                    for (i in 1 until laserTrail.size) {
                        val (p0, _) = laserTrail[i - 1]
                        val (p1, ts) = laserTrail[i]
                        val age = ((now - ts) / laserFadeMs).coerceIn(0f, 1f)
                        val alpha = 1f - age
                        drawLine(
                            color = laserColor.copy(alpha = alpha * 0.28f),
                            start = p0,
                            end = p1,
                            strokeWidth = laserSize * 1.9f * (1f - age * 0.35f),
                            cap = StrokeCap.Round
                        )
                        drawLine(
                            color = laserColor.copy(alpha = alpha),
                            start = p0,
                            end = p1,
                            strokeWidth = laserSize * (1f - age * 0.45f),
                            cap = StrokeCap.Round
                        )
                    }
                }
                laserDot?.let { dot ->
                    drawCircle(color = laserColor.copy(alpha = 0.20f), radius = laserSize * 2.8f, center = dot)
                    drawCircle(color = laserColor.copy(alpha = 0.45f), radius = laserSize * 1.65f, center = dot)
                    drawCircle(color = laserColor, radius = laserSize, center = dot)
                    drawCircle(color = Color.White.copy(alpha = 0.85f), radius = laserSize * 0.42f, center = dot)
                }
            }

            // 2. Density-Consistent Editable Images Layer across pages (with corner drag-resize)
            pageLayouts.forEach { layout ->
                layout.page.images.forEach { img ->
                    val isDirectSelected = state.selectedImageId == img.id && layout.index == state.activePageIndex
                    val isLassoSelected = img.id in state.lassoSelectedImageIds &&
                        layout.index == (state.lassoSelectionPageIndex ?: state.activePageIndex)
                    val isSelected = isDirectSelected || isLassoSelected
                    val objectDirectEdit = !isViewOnlyMode && state.activeTool != ToolType.LASSO
                    val widthDp = with(density) { img.width.toDp() }
                    val heightDp = with(density) { img.height.toDp() }
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(img.x.roundToInt(), (layout.topY + img.y).roundToInt()) }
                            .size(width = widthDp, height = heightDp)
                            .rotate(img.rotationDeg)
                            .border(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = when {
                                    isLassoSelected -> CyanSpark
                                    isDirectSelected -> ElectricViolet
                                    else -> Color.Transparent
                                },
                                shape = RoundedCornerShape(8.dp)
                            )
                            .then(
                                if (objectDirectEdit) {
                                    Modifier
                                        .pointerInput(img.id, layout.index, objectDirectEdit) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    if (layout.index != state.activePageIndex) {
                                                        suppressAutoScroll = true
                                                        viewModel.syncScrolledPage(layout.index)
                                                    }
                                                    viewModel.selectImage(img.id)
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    viewModel.moveOrResizeImage(img.id, dx = dragAmount.x, dy = dragAmount.y)
                                                }
                                            )
                                        }
                                        .clickable {
                                            if (layout.index != state.activePageIndex) {
                                                suppressAutoScroll = true
                                                viewModel.syncScrolledPage(layout.index)
                                            }
                                            viewModel.selectImage(img.id)
                                        }
                                } else {
                                    Modifier
                                }
                            )
                    ) {
                        AsyncImage(
                            model = File(img.uriString),
                            contentDescription = "Inserted image",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = if (img.flipH) -1f else 1f
                                    scaleY = if (img.flipV) -1f else 1f
                                }
                                .clip(RoundedCornerShape(8.dp))
                        )
                        if (!isViewOnlyMode) {
                            Row(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .background(MidnightNavy.copy(alpha = 0.78f), RoundedCornerShape(10.dp))
                                    .padding(2.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                IconButton(
                                    onClick = { viewModel.moveOrResizeImage(img.id, scaleFactor = 1.15f) },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(Icons.Rounded.ZoomIn, contentDescription = "Enlarge image", tint = Color.White, modifier = Modifier.size(15.dp))
                                }
                                IconButton(
                                    onClick = { viewModel.moveOrResizeImage(img.id, rotateDelta = 15f) },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate image", tint = Color.White, modifier = Modifier.size(15.dp))
                                }
                                IconButton(
                                    onClick = { viewModel.deleteImage(img.id) },
                                    modifier = Modifier.size(26.dp)
                                ) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Delete image", tint = RosePdf, modifier = Modifier.size(15.dp))
                                }
                            }
                            // Interactive bottom-right corner drag resize handle
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomEnd)
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(ElectricViolet)
                                    .border(1.5.dp, Color.White, CircleShape)
                                    .testTag("image_resize_handle_${img.id}")
                                    .pointerInput(img.id) {
                                        detectDragGestures { change, dragAmount ->
                                            change.consume()
                                            viewModel.moveOrResizeImage(
                                                img.id,
                                                widthDelta = dragAmount.x,
                                                heightDelta = dragAmount.y
                                            )
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.OpenInFull,
                                    contentDescription = "Resize image",
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 3. Pinned Resizable Video Cards Layer
            pageLayouts.forEach { layout ->
                layout.page.videos.forEach { vid ->
                    val isSelected = state.selectedVideoId == vid.id && layout.index == state.activePageIndex
                    val widthDp = with(density) { vid.width.toDp() }
                    val heightDp = with(density) { vid.height.toDp() }
                    val startLabel = String.format(Locale.US, "%02d:%02d", vid.startSeconds / 60, vid.startSeconds % 60)
                    val endLabel = vid.endSeconds?.let { String.format(Locale.US, " – %02d:%02d", it / 60, it % 60) }.orEmpty()

                    Surface(
                        modifier = Modifier
                            .offset { IntOffset(vid.x.roundToInt(), (layout.topY + vid.y).roundToInt()) }
                            .size(width = widthDp, height = heightDp)
                            .testTag("canvas_video_${vid.id}")
                            .pointerInput(vid.id, layout.index, isViewOnlyMode) {
                                if (!isViewOnlyMode) {
                                    detectDragGestures(
                                        onDragStart = {
                                            if (layout.index != state.activePageIndex) {
                                                suppressAutoScroll = true
                                                viewModel.syncScrolledPage(layout.index)
                                            }
                                            viewModel.selectVideo(vid.id)
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            viewModel.moveOrResizeVideo(vid.id, dx = dragAmount.x, dy = dragAmount.y)
                                        }
                                    )
                                }
                            }
                            .clickable(enabled = !isViewOnlyMode) {
                                if (layout.index != state.activePageIndex) {
                                    suppressAutoScroll = true
                                    viewModel.syncScrolledPage(layout.index)
                                }
                                viewModel.selectVideo(vid.id)
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = MidnightNavy,
                        shadowElevation = 6.dp,
                        border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) CyanSpark else VioletGlow.copy(alpha = 0.55f))
                    ) {
                        Box(modifier = Modifier.fillMaxSize().padding(10.dp)) {
                            Column(
                                modifier = Modifier.fillMaxSize(),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = CyanSpark, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = vid.title,
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!isViewOnlyMode) {
                                        IconButton(
                                            onClick = { viewModel.deleteVideoItem(vid.id) },
                                            modifier = Modifier.size(24.dp)
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = "Remove video card", tint = RosePdf, modifier = Modifier.size(14.dp))
                                        }
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = DeepIndigo,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (vid.sourceUri.startsWith("http") || vid.sourceUri.startsWith("content://") || vid.sourceUri.startsWith("file://")) {
                                                runCatching {
                                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(vid.sourceUri)).apply {
                                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                    }
                                                    context.startActivity(intent)
                                                }
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Rounded.PlayCircle, contentDescription = "Open video clip", tint = CyanSpark, modifier = Modifier.size(24.dp))
                                        Spacer(Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Clip $startLabel$endLabel",
                                                color = CyanSpark,
                                                fontFamily = JetBrainsMonoFamily,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                text = vid.sourceUri,
                                                color = Color.White.copy(alpha = 0.65f),
                                                fontSize = 10.sp,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            if (!isViewOnlyMode) {
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .size(20.dp)
                                        .clip(CircleShape)
                                        .background(ElectricViolet)
                                        .border(1.dp, Color.White, CircleShape)
                                        .testTag("video_resize_handle_${vid.id}")
                                        .pointerInput(vid.id) {
                                            detectDragGestures { change, dragAmount ->
                                                change.consume()
                                                viewModel.moveOrResizeVideo(
                                                    vid.id,
                                                    widthDelta = dragAmount.x,
                                                    heightDelta = dragAmount.y
                                                )
                                            }
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(Icons.Rounded.OpenInFull, contentDescription = "Resize video", tint = Color.White, modifier = Modifier.size(11.dp))
                                }
                            }
                        }
                    }
                }
            }

            // 4. Editable Text Boxes Layer across pages
            pageLayouts.forEach { layout ->
                layout.page.textBoxes.forEach { tb ->
                    val textFamily = when (tb.fontChoice) {
                        TextFontChoice.SANS -> PlusJakartaSansFamily
                        TextFontChoice.SERIF -> FontFamily.Serif
                        TextFontChoice.MONO -> JetBrainsMonoFamily
                    }
                    val textDeco = when {
                        tb.underline && tb.strikethrough -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                        tb.underline -> TextDecoration.Underline
                        tb.strikethrough -> TextDecoration.LineThrough
                        else -> TextDecoration.None
                    }
                    val textAlign = when (tb.alignment) {
                        TextAlignMode.LEFT -> TextAlign.Start
                        TextAlignMode.CENTER -> TextAlign.Center
                        TextAlignMode.RIGHT -> TextAlign.End
                    }
                    val objectDirectEdit = !isViewOnlyMode && state.activeTool != ToolType.LASSO
                    val isLassoSelected = tb.id in state.lassoSelectedTextBoxIds &&
                        layout.index == (state.lassoSelectionPageIndex ?: state.activePageIndex)
                    Surface(
                        modifier = Modifier
                            .offset { IntOffset(tb.x.roundToInt(), (layout.topY + tb.y).roundToInt()) }
                            .widthIn(min = 120.dp, max = 340.dp)
                            .graphicsLayer {
                                alpha = tb.opacity.coerceIn(0.15f, 1f)
                                rotationZ = tb.rotationDeg
                            }
                            .then(
                                if (objectDirectEdit) {
                                    Modifier
                                        .pointerInput(tb.id, layout.index, objectDirectEdit) {
                                            detectDragGestures(
                                                onDragStart = {
                                                    if (layout.index != state.activePageIndex) {
                                                        suppressAutoScroll = true
                                                        viewModel.syncScrolledPage(layout.index)
                                                    }
                                                },
                                                onDrag = { change, dragAmount ->
                                                    change.consume()
                                                    viewModel.moveTextBox(tb.id, dragAmount.x, dragAmount.y)
                                                }
                                            )
                                        }
                                        .clickable {
                                            if (layout.index != state.activePageIndex) {
                                                suppressAutoScroll = true
                                                viewModel.syncScrolledPage(layout.index)
                                            }
                                            onRequestTextEdit(tb.x, tb.y, tb)
                                        }
                                } else {
                                    Modifier
                                }
                            ),
                        shape = RoundedCornerShape(8.dp),
                        color = Color.White.copy(alpha = 0.85f),
                        border = BorderStroke(
                            width = if (isLassoSelected) 1.5.dp else 1.dp,
                            color = if (isLassoSelected) CyanSpark else IndigoBorder.copy(alpha = 0.25f)
                        )
                    ) {
                        Text(
                            text = tb.text,
                            color = Color(tb.colorArgb),
                            fontSize = tb.fontSizeSp.sp,
                            fontFamily = textFamily,
                            fontWeight = if (tb.bold) FontWeight.Bold else FontWeight.Normal,
                            fontStyle = if (tb.italic) FontStyle.Italic else FontStyle.Normal,
                            textDecoration = textDeco,
                            textAlign = textAlign,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // 5. Editable Tables Layer across pages
            pageLayouts.forEach { layout ->
                layout.page.tables.forEach { table ->
                    Surface(
                        modifier = Modifier
                            .offset { IntOffset(table.x.roundToInt(), (layout.topY + table.y).roundToInt()) }
                            .pointerInput(table.id, layout.index, isViewOnlyMode) {
                                if (!isViewOnlyMode) {
                                    detectDragGestures(
                                        onDragStart = {
                                            if (layout.index != state.activePageIndex) {
                                                suppressAutoScroll = true
                                                viewModel.syncScrolledPage(layout.index)
                                            }
                                        },
                                        onDrag = { change, dragAmount ->
                                            change.consume()
                                            viewModel.moveTable(table.id, dragAmount.x, dragAmount.y)
                                        }
                                    )
                                }
                            }
                            .clickable(enabled = !isViewOnlyMode) {
                                if (layout.index != state.activePageIndex) {
                                    suppressAutoScroll = true
                                    viewModel.syncScrolledPage(layout.index)
                                }
                                viewModel.selectTable(table.id)
                            },
                        shape = RoundedCornerShape(8.dp),
                        color = Color(table.cellBgArgb),
                        shadowElevation = 2.dp,
                        border = BorderStroke(
                            width = if (state.selectedTableId == table.id) 2.dp else 1.dp,
                            color = if (state.selectedTableId == table.id) ElectricViolet else Color(0xFF94A3B8)
                        )
                    ) {
                        Column {
                            table.cells.forEachIndexed { rIdx, row ->
                                Row {
                                    row.forEachIndexed { _, cellText ->
                                        Box(
                                            modifier = Modifier
                                                .width(92.dp)
                                                .height(38.dp)
                                                .then(
                                                    if (table.hasBorders) Modifier.border(0.6.dp, Color(0xFFCBD5E1))
                                                    else Modifier
                                                )
                                                .background(if (rIdx == 0) ElectricViolet.copy(alpha = 0.10f) else Color.Transparent)
                                                .padding(horizontal = 6.dp, vertical = 4.dp),
                                            contentAlignment = Alignment.CenterStart
                                        ) {
                                            Text(
                                                text = cellText.ifEmpty { "—" },
                                                color = if (cellText.isEmpty()) Color(0xFF94A3B8) else MidnightNavy,
                                                fontSize = 12.sp,
                                                fontWeight = if (rIdx == 0) FontWeight.SemiBold else FontWeight.Normal,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        }

        // 6. Interactive Geometry Box Instrument Overlay (hidden in View/Fullscreen mode)
        if (state.geometryInstrument != GeometryInstrument.NONE && !isViewOnlyMode) {
            GeometryInstrumentOverlay(
                instrument = state.geometryInstrument,
                center = geoCenter,
                angleDeg = geoAngleDeg,
                compassRadius = compassRadius,
                onMove = { delta -> geoCenter += delta },
                onRotate = { deltaDeg -> geoAngleDeg = (geoAngleDeg + deltaDeg) % 360f },
                onRadiusChange = { r -> compassRadius = r.coerceIn(50f, 320f) },
                onStampCompassCircle = {
                    val docCenter = screenToDoc(geoCenter)
                    val (hitIdx, localCenter) = resolvePageAtDocPos(docCenter)
                    if (hitIdx != state.activePageIndex) {
                        suppressAutoScroll = true
                        viewModel.syncScrolledPage(hitIdx)
                    }
                    val rDoc = compassRadius / scale
                    viewModel.setShapeKind(ShapeKind.CIRCLE)
                    viewModel.commitShape(
                        localCenter.x - rDoc,
                        localCenter.y - rDoc,
                        localCenter.x + rDoc,
                        localCenter.y + rDoc
                    )
                },
                onStampRulerLine = {
                    val rad = Math.toRadians(geoAngleDeg.toDouble())
                    val dx = (cos(rad) * 180f).toFloat()
                    val dy = (sin(rad) * 180f).toFloat()
                    val (hitIdx, p1) = resolvePageAtDocPos(screenToDoc(geoCenter - Offset(dx, dy)))
                    val (_, p2) = resolvePageAtDocPos(screenToDoc(geoCenter + Offset(dx, dy)))
                    if (hitIdx != state.activePageIndex) {
                        suppressAutoScroll = true
                        viewModel.syncScrolledPage(hitIdx)
                    }
                    viewModel.commitStroke(
                        listOf(StrokePoint(p1.x, p1.y, 0.7f), StrokePoint(p2.x, p2.y, 0.7f))
                    )
                },
                onClose = { viewModel.setGeometryInstrument(GeometryInstrument.NONE) }
            )
        }

        // 7. Right-Edge Floating Scroll Capsule Slider (transparent track + HUD-synced auto-hide + drag guide line)
        if (!isInfiniteCanvas && pages.size > 1 && canvasSize.height > 0) {
            val maxScrollPx = (totalDocHeight * scale - canvasSize.height).coerceAtLeast(1f)
            val scrollFraction = (-panOffset.y / maxScrollPx).coerceIn(0f, 1f)
            val topTrackDp = with(density) { (toolbarBottomPx + 8f).toDp() }
                .coerceAtLeast(if (state.isToolbarCollapsed) 42.dp else 54.dp)
            var sliderTrackHeightPx by remember { mutableFloatStateOf(1f) }
            val thumbHeightDp = 44.dp
            val thumbHeightPx = with(density) { thumbHeightDp.toPx() }
            val usableTrackPx = (sliderTrackHeightPx - thumbHeightPx).coerceAtLeast(1f)
            val thumbOffsetPx = (usableTrackPx * scrollFraction).roundToInt()

            AnimatedVisibility(
                visible = hudVisible || isEditingPage || isEditingZoom || isDraggingScrollSlider,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .fillMaxHeight()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .navigationBarsPadding()
                        .padding(top = topTrackDp, bottom = 14.dp, end = 4.dp)
                        .width(28.dp)
                        .background(Color.Transparent)
                        .onSizeChanged { sliderTrackHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                        .testTag("canvas_vertical_page_slider")
                        .pointerInput(totalDocHeight, scale, canvasSize.height, sliderTrackHeightPx) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    isDraggingScrollSlider = true
                                    hudVisible = true
                                    hudActivityTick = System.currentTimeMillis()
                                },
                                onDragEnd = {
                                    isDraggingScrollSlider = false
                                    hudActivityTick = System.currentTimeMillis()
                                },
                                onDragCancel = {
                                    isDraggingScrollSlider = false
                                    hudActivityTick = System.currentTimeMillis()
                                },
                                onVerticalDrag = { change, _ ->
                                    change.consume()
                                    val trackPx = (size.height - thumbHeightPx).coerceAtLeast(1f)
                                    val frac = ((change.position.y - thumbHeightPx / 2f) / trackPx).coerceIn(0f, 1f)
                                    overscrollPullPx = 0f
                                    panOffset = clampPanOffset(panOffset.copy(y = -(frac * maxScrollPx)), scale)
                                    updateActivePageFromScroll()
                                    hudVisible = true
                                    hudActivityTick = System.currentTimeMillis()
                                }
                            )
                        },
                    contentAlignment = Alignment.TopCenter
                ) {
                    // Subtle 2.dp vertical guide line visible strictly while dragging
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isDraggingScrollSlider,
                        enter = fadeIn(),
                        exit = fadeOut(),
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(1.dp))
                                .background(Color(0xFF8B5CF6).copy(alpha = 0.25f))
                                .testTag("canvas_vertical_page_slider_guide")
                        )
                    }

                    // Compact Floating Capsule Thumb (no translucent rectangular backdrop)
                    Box(
                        modifier = Modifier
                            .offset { IntOffset(0, thumbOffsetPx) }
                            .width(20.dp)
                            .height(thumbHeightDp)
                            .shadow(4.dp, RoundedCornerShape(10.dp))
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF141829))
                            .border(1.dp, Color(0xFF8B5CF6).copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                            .testTag("canvas_vertical_page_slider_thumb"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy((-3).dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowUp,
                                contentDescription = "Scroll up",
                                tint = Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Scroll down",
                                tint = Color.White,
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    }
                }
            }
        }

        // 7b. Bottom Pull-Up-to-Add-Page Floating Pill Indicator
        if (!isInfiniteCanvas && !isViewOnlyMode && overscrollPullPx > 12f) {
            val readyToAdd = overscrollPullPx >= pullAddThresholdPx
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp)
                    .shadow(8.dp, RoundedCornerShape(50))
                    .testTag("pull_to_add_page_indicator"),
                shape = RoundedCornerShape(50),
                color = if (readyToAdd) ElectricViolet else Color(0xFF141829).copy(alpha = 0.92f),
                border = BorderStroke(1.dp, if (readyToAdd) CyanSpark else VioletGlow.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = if (readyToAdd) Color.White else CyanSpark,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = if (readyToAdd) "Release to add page" else "Pull up to add page",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 7c. Selected Shape Interactive Handles & Notewise-Parity Contextual Floating Bar (above scroll track)
        if (!isViewOnlyMode && state.selectedShapeId != null && canvasSize.width > 0) {
            val selectedLayout = pageLayouts.firstOrNull { layout ->
                layout.page.shapes.any { it.id == state.selectedShapeId }
            } ?: pageLayouts.getOrNull(state.activePageIndex)
            val selectedShape = selectedLayout?.page?.shapes?.firstOrNull { it.id == state.selectedShapeId }
            if (selectedShape != null && selectedLayout != null) {
                SelectedShapeInteractionOverlay(
                    shape = selectedShape,
                    pageTopY = selectedLayout.topY,
                    scale = scale,
                    panOffset = panOffset,
                    canvasSize = canvasSize,
                    keepAspectRatio = state.shapeKeepAspectRatio,
                    onEnsurePageActive = {
                        if (selectedLayout.index != state.activePageIndex) {
                            suppressAutoScroll = true
                            viewModel.syncScrolledPage(selectedLayout.index)
                        }
                    },
                    onRecordUndo = { viewModel.recordShapeUndoCheckpoint() },
                    onMoveOrResize = { l, t, r, b, sx, sy, ex, ey ->
                        viewModel.moveOrResizeShape(selectedShape.id, l, t, r, b, sx, sy, ex, ey, recordUndo = false)
                    },
                    onDragEndCommit = {
                        if (!isInfiniteCanvas && pageLayouts.size > 1) {
                            val currentSh = pageLayouts.getOrNull(selectedLayout.index)
                                ?.page?.shapes?.firstOrNull { it.id == selectedShape.id }
                                ?: selectedShape
                            val b = InkEngine.shapeBoundingRect(currentSh)
                            val centerDocY = selectedLayout.topY + (b.top + b.bottom) * 0.5f
                            val targetLayout = pageLayouts.firstOrNull { layout ->
                                centerDocY in (layout.topY - pageGapPx * 0.5f)..(layout.topY + layout.height + pageGapPx * 0.5f)
                            } ?: if (centerDocY < pageLayouts.first().topY) pageLayouts.first() else pageLayouts.last()
                            if (targetLayout.index != selectedLayout.index) {
                                suppressAutoScroll = true
                                viewModel.transferShapeAcrossPages(
                                    shapeId = currentSh.id,
                                    fromPageIndex = selectedLayout.index,
                                    toPageIndex = targetLayout.index,
                                    deltaTopY = selectedLayout.topY - targetLayout.topY
                                )
                            }
                        }
                    },
                    onUpdateRotation = { deg ->
                        viewModel.updateShapeRotation(selectedShape.id, deg, recordUndo = false)
                    },
                    onUpdateCurveControl = { cx, cy ->
                        viewModel.updateShapeCurveControl(selectedShape.id, cx, cy, recordUndo = false)
                    },
                    onUpdateStarInnerRatio = { ratio ->
                        viewModel.updateShapeStarInnerRatio(selectedShape.id, ratio, recordUndo = false)
                    },
                    onUpdatePolygonVertex = { vIdx, lx, ly ->
                        viewModel.updateShapePolygonVertex(selectedShape.id, vIdx, lx, ly, recordUndo = false)
                    },
                    onAddPolygonVertex = { viewModel.addShapePolygonVertex(selectedShape.id) },
                    onRemovePolygonVertex = { viewModel.removeShapePolygonVertex(selectedShape.id) },
                    onOpenBorderColorPicker = {
                        viewModel.openColorPicker(
                            target = ColorPickerTarget.SHAPE_BORDER,
                            returnToPanel = WorkspacePanel.NONE
                        )
                    },
                    onOpenFillColorPicker = {
                        viewModel.openColorPicker(
                            target = ColorPickerTarget.SHAPE_FILL,
                            returnToPanel = WorkspacePanel.NONE
                        )
                    },
                    onToggleFill = { viewModel.toggleShapeFilled(selectedShape.id) },
                    onSetThickness = { viewModel.setShapeStrokeWidth(selectedShape.id, it) },
                    onSetHeads = { sHead, eHead -> viewModel.setShapeHeads(selectedShape.id, sHead, eHead) },
                    onSwapHeads = { viewModel.swapShapeHeads(selectedShape.id) },
                    onToggleLock = { viewModel.toggleLockShape(selectedShape.id) },
                    onFlipHorizontal = { viewModel.flipShapeHorizontal(selectedShape.id) },
                    onFlipVertical = { viewModel.flipShapeVertical(selectedShape.id) },
                    onBringToFront = { viewModel.bringShapeToFront(selectedShape.id) },
                    onSendToBack = { viewModel.sendShapeToBack(selectedShape.id) },
                    onToggleKeepAspectRatio = { viewModel.toggleShapeKeepAspectRatio() },
                    onCopy = { viewModel.copyShape(selectedShape.id) },
                    onCut = { viewModel.cutShape(selectedShape.id) },
                    onTakeScreenshot = { viewModel.takeShapeScreenshot(selectedShape.id) },
                    onUpdateGeometry = { pts, cornerR, lineType, ox, oy, hidden3d, fillOp ->
                        viewModel.updateSelectedShapeGeometry(
                            id = selectedShape.id,
                            pointCount = pts,
                            cornerRadiusRatio = cornerR,
                            lineType = lineType,
                            originXRatio = ox,
                            originYRatio = oy,
                            show3dHiddenEdges = hidden3d,
                            fillOpacity = fillOp
                        )
                    },
                    onSavePreset = { viewModel.saveCurrentShapeAsPreset(selectedShape) },
                    onDuplicate = { viewModel.duplicateShape(selectedShape.id) },
                    onDelete = { viewModel.deleteShape(selectedShape.id) }
                )
            }
        }

        // 8. Notewise-Class Multi-Object Smart Lasso Selection Box, Handles & Floating Capsule Action Toolbar
        if (!isViewOnlyMode && state.hasLassoSelection && canvasSize.width > 0) {
            val targetIdx = state.lassoSelectionPageIndex ?: state.activePageIndex
            val selLayout = pageLayouts.getOrNull(targetIdx)
            val docBounds = viewModel.computeLassoSelectionDocBounds()
            if (selLayout != null && docBounds != null) {
                SmartLassoSelectionOverlay(
                    state = state,
                    docBounds = docBounds,
                    pageTopY = selLayout.topY,
                    scale = scale,
                    panOffset = panOffset,
                    canvasSize = canvasSize,
                    isSelectionLocked = viewModel.areAllSelectedLassoItemsLocked(),
                    isSelectionGrouped = viewModel.areAnySelectedLassoItemsGrouped(),
                    onRecordUndo = { viewModel.recordLassoUndoCheckpoint() },
                    onMoveSelection = { dx, dy -> viewModel.moveLassoSelection(dx, dy, recordUndo = false) },
                    onMoveEnd = {
                        if (!isInfiniteCanvas && pageLayouts.size > 1) {
                            val b = viewModel.computeLassoSelectionDocBounds()
                            if (b != null) {
                                val centerDocY = selLayout.topY + (b.top + b.bottom) * 0.5f
                                val targetLayout = pageLayouts.firstOrNull { layout ->
                                    centerDocY in (layout.topY - pageGapPx * 0.5f)..(layout.topY + layout.height + pageGapPx * 0.5f)
                                } ?: if (centerDocY < pageLayouts.first().topY) pageLayouts.first() else pageLayouts.last()
                                if (targetLayout.index != selLayout.index) {
                                    suppressAutoScroll = true
                                    viewModel.transferLassoSelectionAcrossPages(
                                        fromPageIndex = selLayout.index,
                                        toPageIndex = targetLayout.index,
                                        deltaTopY = selLayout.topY - targetLayout.topY
                                    )
                                }
                            }
                        }
                    },
                    onResizeSelection = { origB, newB -> viewModel.resizeLassoSelection(origB, newB, recordUndo = false) },
                    onRotateSelection = { deltaDeg, pivot -> viewModel.rotateLassoSelection(deltaDeg, pivot, recordUndo = false) },
                    onUpdateColor = { viewModel.updateSelectedLassoAppearance(colorArgb = it) },
                    onUpdateOpacity = { viewModel.updateSelectedLassoAppearance(opacity = it, recordUndo = false) },
                    onUpdateStrokeWidth = { viewModel.updateSelectedLassoAppearance(strokeWidth = it, recordUndo = false) },
                    onDuplicate = { viewModel.duplicateSelectedLasso() },
                    onToTextOcr = {
                        val pad = 16f
                        val ocrRegion = Rect(
                            left = (docBounds.left - pad).coerceAtLeast(0f),
                            top = (docBounds.top - pad).coerceAtLeast(0f),
                            right = docBounds.right + pad,
                            bottom = docBounds.bottom + pad
                        )
                        val bmp = renderPageRegionToBitmap(
                            layout = selLayout,
                            regionDoc = ocrRegion,
                            includeBackground = false,
                            ocrBackdrop = true,
                            bitmapCache = bitmapCache,
                            density = density,
                            selectedOnlyIds = Triple(
                                state.lassoSelectedStrokeIds,
                                state.lassoSelectedShapeIds,
                                state.lassoSelectedTextBoxIds
                            )
                        )
                        viewModel.startLassoOcr(bmp)
                    },
                    onToggleLock = { viewModel.toggleLockSelectedLasso() },
                    onDelete = { viewModel.deleteSelectedLasso() },
                    onFlipHorizontal = { viewModel.flipSelectedLassoHorizontal() },
                    onFlipVertical = { viewModel.flipSelectedLassoVertical() },
                    onBringToFront = { viewModel.bringSelectedLassoToFront() },
                    onSendToBack = { viewModel.sendSelectedLassoToBack() },
                    onToggleKeepAspectRatio = { viewModel.toggleLassoKeepAspectRatio() },
                    onCopy = { viewModel.copySelectedLasso() },
                    onCut = { viewModel.cutSelectedLasso() },
                    onToggleGroup = {
                        if (viewModel.areAnySelectedLassoItemsGrouped()) {
                            viewModel.ungroupSelectedLasso()
                        } else {
                            viewModel.groupSelectedLasso()
                        }
                    },
                    onTakeScreenshot = { viewModel.triggerScreenshotFromLassoMenu() }
                )
            }
        }

        // 8b. Marquee & Smart Lasso Screenshot Preview Dialog
        state.pendingScreenshotCapture?.let { capture ->
            val capLayout = pageLayouts.getOrNull(capture.pageIndex)
            val previewBmp = remember(
                capture,
                capLayout?.page,
                bitmapCache.size
            ) {
                capLayout?.let { layout ->
                    renderPageRegionToBitmap(
                        layout = layout,
                        regionDoc = Rect(capture.docLeft, capture.docTop, capture.docRight, capture.docBottom),
                        includeBackground = capture.includeBackground,
                        ocrBackdrop = false,
                        bitmapCache = bitmapCache,
                        density = density
                    )
                }
            }
            LassoScreenshotPreviewDialog(
                capture = capture,
                previewBitmap = previewBmp,
                onToggleIncludeBackground = { viewModel.toggleScreenshotIncludeBackground() },
                onDismiss = { viewModel.dismissScreenshotCapture() },
                onStatusMessage = { onSnippetCaptured(it) }
            )
        }

        // 8c. Handwriting-to-Text (OCR) Dialog
        if (state.lassoOcrState.isVisible) {
            LassoOcrDialog(
                state = state,
                viewModel = viewModel,
                onRetryOcr = {
                    val idx = state.lassoSelectionPageIndex ?: state.lassoOcrState.targetPageIndex
                    val layout = pageLayouts.getOrNull(idx)
                    val bounds = viewModel.computeLassoSelectionDocBounds()
                    if (layout != null && bounds != null) {
                        val pad = 16f
                        val bmp = renderPageRegionToBitmap(
                            layout = layout,
                            regionDoc = Rect(
                                left = (bounds.left - pad).coerceAtLeast(0f),
                                top = (bounds.top - pad).coerceAtLeast(0f),
                                right = bounds.right + pad,
                                bottom = bounds.bottom + pad
                            ),
                            includeBackground = false,
                            ocrBackdrop = true,
                            bitmapCache = bitmapCache,
                            density = density,
                            selectedOnlyIds = Triple(
                                state.lassoSelectedStrokeIds,
                                state.lassoSelectedShapeIds,
                                state.lassoSelectedTextBoxIds
                            )
                        )
                        viewModel.startLassoOcr(bmp)
                    } else {
                        viewModel.startLassoOcr(null)
                    }
                }
            )
        }

        // 9. Bottom-Left Compact Dark Capsule HUD (keyboard-aware via imePadding):
        //    Stacked Page Jump (typeable) | Zoom % (typeable 50%-1300%, no +/-) | Pointer (fullscreen) | Zoom Lock
        if (page != null && doc != null) {
            AnimatedVisibility(
                visible = hudVisible || isEditingPage || isEditingZoom || isDraggingScrollSlider,
                enter = fadeIn() + slideInVertically { it / 2 },
                exit = fadeOut() + slideOutVertically { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(start = 10.dp, bottom = 10.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .shadow(10.dp, RoundedCornerShape(50), ambientColor = ElectricViolet, spotColor = ElectricViolet)
                        .testTag("bottom_left_hud_box"),
                    shape = RoundedCornerShape(50),
                    color = Color(0xFF141829).copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, VioletGlow.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 1. Stacked Page Number + Keyboard Jump
                        if (isEditingPage) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .background(DeepIndigo, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                BasicTextField(
                                    value = pageInputDraft,
                                    onValueChange = { raw ->
                                        pageInputDraft = raw.filter { ch -> ch.isDigit() }.take(3)
                                    },
                                    singleLine = true,
                                    cursorBrush = SolidColor(CyanSpark),
                                    textStyle = TextStyle(
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    ),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Go
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            suppressAutoScroll = false
                                            pageInputDraft.toIntOrNull()?.let { viewModel.jumpToPageNumber(it) }
                                            isEditingPage = false
                                            hudActivityTick = System.currentTimeMillis()
                                        },
                                        onDone = {
                                            suppressAutoScroll = false
                                            pageInputDraft.toIntOrNull()?.let { viewModel.jumpToPageNumber(it) }
                                            isEditingPage = false
                                            hudActivityTick = System.currentTimeMillis()
                                        }
                                    ),
                                    modifier = Modifier
                                        .width(28.dp)
                                        .testTag("hud_page_input")
                                )
                                Text(
                                    text = "/${doc.pages.size}",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Jump to page",
                                    tint = EmeraldAccent,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .testTag("hud_page_apply")
                                        .clickable {
                                            suppressAutoScroll = false
                                            pageInputDraft.toIntOrNull()?.let { viewModel.jumpToPageNumber(it) }
                                            isEditingPage = false
                                            hudActivityTick = System.currentTimeMillis()
                                        }
                                )
                            }
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .semantics {
                                        contentDescription = "Page ${state.activePageIndex + 1} of ${doc.pages.size}"
                                    }
                                    .testTag("hud_page_chip")
                                    .clickable {
                                        pageInputDraft = "${state.activePageIndex + 1}"
                                        isEditingZoom = false
                                        isEditingPage = true
                                        hudVisible = true
                                    }
                                    .padding(horizontal = 5.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = "${state.activePageIndex + 1}",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${doc.pages.size}",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 9.sp,
                                    lineHeight = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(16.dp)
                                .background(Color.White.copy(alpha = 0.16f))
                        )

                        // 2. Zoom Amount + Keyboard-Type Zoom (50%-1300%, No + / - buttons)
                        if (isEditingZoom) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                modifier = Modifier
                                    .background(DeepIndigo, RoundedCornerShape(10.dp))
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            ) {
                                BasicTextField(
                                    value = zoomInputDraft,
                                    onValueChange = { raw ->
                                        zoomInputDraft = raw.filter { ch -> ch.isDigit() }.take(4)
                                    },
                                    singleLine = true,
                                    cursorBrush = SolidColor(CyanSpark),
                                    textStyle = TextStyle(
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        textAlign = TextAlign.Center
                                    ),
                                    keyboardOptions = KeyboardOptions(
                                        keyboardType = KeyboardType.Number,
                                        imeAction = ImeAction.Go
                                    ),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            zoomInputDraft.toIntOrNull()?.let { pct ->
                                                val newScale = (pct / 100f).coerceIn(0.5f, 13.0f)
                                                scale = newScale
                                                panOffset = clampPanOffset(
                                                    if (pct == 100) panOffset.copy(x = 0f) else panOffset,
                                                    newScale
                                                )
                                            }
                                            isEditingZoom = false
                                            hudActivityTick = System.currentTimeMillis()
                                        },
                                        onDone = {
                                            zoomInputDraft.toIntOrNull()?.let { pct ->
                                                val newScale = (pct / 100f).coerceIn(0.5f, 13.0f)
                                                scale = newScale
                                                panOffset = clampPanOffset(
                                                    if (pct == 100) panOffset.copy(x = 0f) else panOffset,
                                                    newScale
                                                )
                                            }
                                            isEditingZoom = false
                                            hudActivityTick = System.currentTimeMillis()
                                        }
                                    ),
                                    modifier = Modifier
                                        .width(38.dp)
                                        .testTag("hud_zoom_input")
                                )
                                Text("%", color = CyanSpark, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Apply zoom percentage",
                                    tint = EmeraldAccent,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .testTag("hud_zoom_apply")
                                        .clickable {
                                            zoomInputDraft.toIntOrNull()?.let { pct ->
                                                val newScale = (pct / 100f).coerceIn(0.5f, 13.0f)
                                                scale = newScale
                                                panOffset = clampPanOffset(
                                                    if (pct == 100) panOffset.copy(x = 0f) else panOffset,
                                                    newScale
                                                )
                                            }
                                            isEditingZoom = false
                                            hudActivityTick = System.currentTimeMillis()
                                        }
                                )
                            }
                        } else {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .testTag("hud_zoom_chip")
                                    .clickable {
                                        zoomInputDraft = "${(scale * 100).roundToInt()}"
                                        isEditingPage = false
                                        isEditingZoom = true
                                        hudVisible = true
                                    }
                                    .padding(horizontal = 4.dp, vertical = 4.dp)
                            ) {
                                Text(
                                    text = "${(scale * 100).roundToInt()}%",
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(16.dp)
                                .background(Color.White.copy(alpha = 0.16f))
                        )

                        // 3. Fullscreen Pointer Tool Toggle (works even when upper toolbar is hidden)
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(if (state.isQuickPointerActive) RosePdf.copy(alpha = 0.28f) else Color.Transparent)
                                .testTag("hud_pointer_toggle")
                                .clickable {
                                    viewModel.toggleQuickPointer()
                                    hudActivityTick = System.currentTimeMillis()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AdsClick,
                                contentDescription = "Toggle fullscreen pointer",
                                tint = if (state.isQuickPointerActive) RosePdf else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(15.dp)
                            )
                        }

                        // 4. Zoom-Only Lock Toggle (locks pinch-zoom while keeping scrolling enabled)
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(if (state.isViewportLocked) AmberHighlighter.copy(alpha = 0.24f) else Color.Transparent)
                                .testTag("hud_lock_toggle")
                                .clickable {
                                    viewModel.toggleViewportLock()
                                    hudActivityTick = System.currentTimeMillis()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (state.isViewportLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                                contentDescription = if (state.isViewportLocked) "Unlock zoom" else "Lock zoom",
                                tint = if (state.isViewportLocked) AmberHighlighter else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                }
            }
        }

        // 10. Live Floating Study Clock Mini-Pill (top-right below toolbar / audio dock, clear of scroll slider)
        if (state.timerRunning) {
            val audioDockActive = state.isRecordingAudio || state.activePlaybackSessionId != null
            val clockTopDp = with(density) {
                val baseTop = if (!state.isToolbarCollapsed) {
                    if (toolbarBottomPx > 0f) toolbarBottomPx.toDp() + 8.dp else 48.dp
                } else {
                    42.dp
                }
                baseTop + if (audioDockActive) 54.dp else 0.dp
            }
            FloatingStudyClockPill(
                state = state,
                onClick = { viewModel.openPanel(WorkspacePanel.TIMER) },
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = clockTopDp, end = 38.dp)
            )
        }

        // 11. Interactive Canvas Pixel-Magnifier Eyedropper Loupe (88.dp diameter)
        if (state.isEyedropperActive && eyedropperScreenPos != null) {
            val centerDoc = screenToDoc(eyedropperScreenPos!!)
            val grid = remember(eyedropperScreenPos) { sampleLoupeGrid(centerDoc) }
            EyedropperLoupeOverlay(
                screenPos = eyedropperScreenPos!!,
                sampledColor = eyedropperSampledColor,
                gridColors = grid,
                canvasSize = canvasSize
            )
        }
    }
}

@Composable
fun FloatingStudyClockPill(
    state: AnnotationUiState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "study_clock_pill_pulse")
    val iconAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(750),
            repeatMode = RepeatMode.Reverse
        ),
        label = "study_clock_icon_alpha"
    )
    val displayMs = (if (state.isStopwatch) state.stopwatchElapsedMs else state.timerRemainingMs).coerceAtLeast(0L)
    val totalSec = displayMs / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    val timeText = if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }

    Surface(
        modifier = modifier
            .shadow(10.dp, RoundedCornerShape(50), ambientColor = ElectricViolet, spotColor = CyanSpark)
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = if (state.isStopwatch) "Stopwatch $timeText" else "Focus timer $timeText remaining"
            }
            .testTag("floating_study_clock_pill"),
        shape = RoundedCornerShape(50),
        color = Color(0xFF0F1123).copy(alpha = 0.92f),
        border = BorderStroke(
            width = 1.dp,
            brush = Brush.horizontalGradient(
                listOf(ElectricViolet.copy(alpha = 0.72f), CyanSpark.copy(alpha = 0.78f))
            )
        )
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Icon(
                imageVector = if (state.isStopwatch) Icons.Rounded.Timer else Icons.Rounded.HourglassTop,
                contentDescription = null,
                tint = CyanSpark.copy(alpha = iconAlpha),
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = timeText,
                color = Color.White,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun DrawScope.drawSyncedStrokeSeekGlow(stroke: CanvasStroke) {
    val pts = stroke.points
    if (pts.isEmpty()) return
    val glowColor = CyanSpark.copy(alpha = 0.65f)
    if (pts.size == 1) {
        drawCircle(
            color = glowColor,
            radius = (stroke.width * 1.8f).coerceAtLeast(14f),
            center = Offset(pts[0].x, pts[0].y)
        )
    } else {
        val path = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            for (i in 1 until pts.size) {
                lineTo(pts[i].x, pts[i].y)
            }
        }
        drawPath(
            path = path,
            color = glowColor,
            style = Stroke(
                width = (stroke.width * 2.4f).coerceAtLeast(16f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round
            )
        )
    }
}

@Composable
private fun EyedropperLoupeOverlay(
    screenPos: Offset,
    sampledColor: Long,
    gridColors: List<List<Long>>,
    canvasSize: IntSize
) {
    val loupeSizeDp = 88.dp
    val density = LocalDensity.current
    val loupePx = with(density) { loupeSizeDp.toPx() }
    val offsetUpPx = with(density) { 68.dp.toPx() }

    val rawX = screenPos.x - loupePx / 2f
    val rawY = if (screenPos.y - offsetUpPx - loupePx < 16f) {
        screenPos.y + with(density) { 36.dp.toPx() }
    } else {
        screenPos.y - offsetUpPx - loupePx / 2f
    }

    val clampedX = rawX.coerceIn(12f, (canvasSize.width - loupePx - 12f).coerceAtLeast(12f))
    val clampedY = rawY.coerceIn(12f, (canvasSize.height - loupePx - 40f).coerceAtLeast(12f))

    Box(
        modifier = Modifier
            .offset { IntOffset(clampedX.roundToInt(), clampedY.roundToInt()) }
            .size(loupeSizeDp)
            .shadow(16.dp, CircleShape)
            .clip(CircleShape)
            .background(Color(0xFF0F1123))
            .border(4.dp, Color(sampledColor), CircleShape)
            .testTag("eyedropper_loupe")
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cellW = size.width / 7f
            val cellH = size.height / 7f
            for (r in 0 until 7) {
                for (c in 0 until 7) {
                    val color = gridColors.getOrNull(r)?.getOrNull(c) ?: sampledColor
                    drawRect(
                        color = Color(color),
                        topLeft = Offset(c * cellW, r * cellH),
                        size = Size(cellW, cellH)
                    )
                    drawRect(
                        color = Color.Black.copy(alpha = 0.18f),
                        topLeft = Offset(c * cellW, r * cellH),
                        size = Size(cellW, cellH),
                        style = Stroke(width = 0.75f)
                    )
                }
            }
            // Reticle / target box on center pixel (3, 3)
            val cx = 3 * cellW
            val cy = 3 * cellH
            drawRect(
                color = Color.White,
                topLeft = Offset(cx, cy),
                size = Size(cellW, cellH),
                style = Stroke(width = 2.5f)
            )
            drawRect(
                color = Color.Black.copy(alpha = 0.8f),
                topLeft = Offset(cx - 1f, cy - 1f),
                size = Size(cellW + 2f, cellH + 2f),
                style = Stroke(width = 1f)
            )
        }

        // Mini Color Code Badge
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 3.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(Color(0xFF0F1123).copy(alpha = 0.88f))
                .padding(horizontal = 5.dp, vertical = 1.dp)
        ) {
            Text(
                text = String.format("#%06X", sampledColor and 0xFFFFFFL),
                color = Color.White,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private data class PageMarginGeometry(
    val contentRect: Rect,
    val marginZones: List<Rect>,
    val dividerLines: List<Pair<Offset, Offset>>
)

private fun computePageMarginGeometry(
    width: Float,
    height: Float,
    page: NotebookPage
): PageMarginGeometry {
    if (page.marginStyle == MarginStyle.NONE) {
        return PageMarginGeometry(
            contentRect = Rect(0f, 0f, width, height),
            marginZones = emptyList(),
            dividerLines = emptyList()
        )
    }
    val frac = (page.marginSpaceDp.coerceIn(8f, 64f) / 220f)
    val padX = (width * frac).coerceIn(24f, width * 0.34f)
    val padY = (padX * 0.56f).coerceIn(24f, height * 0.26f)

    return when (page.marginStyle) {
        MarginStyle.NONE -> PageMarginGeometry(Rect(0f, 0f, width, height), emptyList(), emptyList())
        MarginStyle.STANDARD -> {
            val inset = (padX * 0.65f).coerceIn(16f, minOf(width, height) * 0.22f)
            val content = Rect(inset, inset, width - inset, height - inset)
            PageMarginGeometry(
                contentRect = content,
                marginZones = listOf(
                    Rect(0f, 0f, width, inset),
                    Rect(0f, height - inset, width, height),
                    Rect(0f, inset, inset, height - inset),
                    Rect(width - inset, inset, width, height - inset)
                ),
                dividerLines = listOf(
                    Offset(inset, inset) to Offset(width - inset, inset),
                    Offset(width - inset, inset) to Offset(width - inset, height - inset),
                    Offset(width - inset, height - inset) to Offset(inset, height - inset),
                    Offset(inset, height - inset) to Offset(inset, inset)
                )
            )
        }
        MarginStyle.CORNELL_LEFT -> PageMarginGeometry(
            contentRect = Rect(padX, 0f, width, height),
            marginZones = listOf(Rect(0f, 0f, padX, height)),
            dividerLines = listOf(Offset(padX, 0f) to Offset(padX, height))
        )
        MarginStyle.CORNELL_RIGHT -> PageMarginGeometry(
            contentRect = Rect(0f, 0f, width - padX, height),
            marginZones = listOf(Rect(width - padX, 0f, width, height)),
            dividerLines = listOf(Offset(width - padX, 0f) to Offset(width - padX, height))
        )
        MarginStyle.TOKYO_UNIVERSITY_LEFT -> PageMarginGeometry(
            contentRect = Rect(padX, padY, width, height),
            marginZones = listOf(
                Rect(0f, 0f, width, padY),
                Rect(0f, padY, padX, height)
            ),
            dividerLines = listOf(
                Offset(padX, 0f) to Offset(padX, height),
                Offset(0f, padY) to Offset(width, padY)
            )
        )
        MarginStyle.TOKYO_UNIVERSITY_RIGHT -> PageMarginGeometry(
            contentRect = Rect(0f, padY, width - padX, height),
            marginZones = listOf(
                Rect(0f, 0f, width, padY),
                Rect(width - padX, padY, width, height)
            ),
            dividerLines = listOf(
                Offset(width - padX, 0f) to Offset(width - padX, height),
                Offset(0f, padY) to Offset(width, padY)
            )
        )
    }
}

private fun DrawScope.drawExpandedPageMarginZones(
    geometry: PageMarginGeometry,
    pattern: MarginPattern,
    density: Int,
    lineWidth: Float,
    isDarkPaper: Boolean
) {
    val zoneBg = if (isDarkPaper) Color(0xFF162032) else Color(0xFFF8FAFC)
    val lineColor = if (isDarkPaper) Color(0xFF334155) else Color(0xFFDDE3F2)
    val dotColor = if (isDarkPaper) Color(0xFF475569) else Color(0xFFBAC4E2)
    val scaleFactor = (1f + (5 - density) * 0.14f).coerceIn(0.45f, 2.0f)

    geometry.marginZones.forEach { zr ->
        drawRect(color = zoneBg, topLeft = zr.topLeft, size = zr.size)
        if (pattern == MarginPattern.EMPTY) return@forEach
        clipRect(left = zr.left, top = zr.top, right = zr.right, bottom = zr.bottom) {
            when (pattern) {
                MarginPattern.EMPTY -> Unit
                MarginPattern.HORIZONTAL_LINE -> {
                    val step = 44f * scaleFactor
                    var y = zr.top + step
                    while (y < zr.bottom) {
                        drawLine(lineColor, Offset(zr.left, y), Offset(zr.right, y), strokeWidth = lineWidth)
                        y += step
                    }
                }
                MarginPattern.GRID -> {
                    val step = 36f * scaleFactor
                    var x = zr.left + step
                    while (x < zr.right) {
                        drawLine(lineColor, Offset(x, zr.top), Offset(x, zr.bottom), strokeWidth = lineWidth * 0.9f)
                        x += step
                    }
                    var y = zr.top + step
                    while (y < zr.bottom) {
                        drawLine(lineColor, Offset(zr.left, y), Offset(zr.right, y), strokeWidth = lineWidth * 0.9f)
                        y += step
                    }
                }
                MarginPattern.DOTTED -> {
                    val step = 34f * scaleFactor
                    var x = zr.left + step * 0.6f
                    while (x < zr.right) {
                        var y = zr.top + step * 0.6f
                        while (y < zr.bottom) {
                            drawCircle(dotColor, radius = lineWidth * 1.45f, center = Offset(x, y))
                            y += step
                        }
                        x += step
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawExpandedPageMarginDividers(
    geometry: PageMarginGeometry,
    style: MarginStyle,
    lineWidth: Float,
    isDarkPaper: Boolean
) {
    val divColor = when (style) {
        MarginStyle.CORNELL_LEFT, MarginStyle.CORNELL_RIGHT ->
            if (isDarkPaper) Color(0xFFFB7185).copy(alpha = 0.52f) else Color(0xFFE11D48).copy(alpha = 0.42f)
        MarginStyle.TOKYO_UNIVERSITY_LEFT, MarginStyle.TOKYO_UNIVERSITY_RIGHT ->
            if (isDarkPaper) Color(0xFF818CF8).copy(alpha = 0.55f) else Color(0xFF4F46E5).copy(alpha = 0.42f)
        MarginStyle.STANDARD ->
            if (isDarkPaper) Color(0xFF475569) else Color(0xFF94A3B8).copy(alpha = 0.6f)
        MarginStyle.NONE -> return
    }
    geometry.dividerLines.forEach { (start, end) ->
        drawLine(
            color = divColor,
            start = start,
            end = end,
            strokeWidth = (lineWidth * 1.4f).coerceAtLeast(1.6f)
        )
    }
}


private fun isPointNearShapeSelection(pt: Offset, sh: CanvasShape): Boolean {
    return InkEngine.isPointNearShapeSelection(pt, sh)
}

@Composable
private fun DraggableShapeHandle(
    screenCenter: Offset,
    shapeId: String,
    handleKey: String,
    testTagName: String,
    accentColor: Color,
    locked: Boolean,
    isSecondaryNode: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onStart: () -> Unit,
    onDragToScreen: (targetScreenCenter: Offset) -> Unit,
    onEnd: () -> Unit = {}
) {
    val density = LocalDensity.current
    val hitSizeDp = 36.dp
    val hitHalfPx = with(density) { (hitSizeDp / 2).toPx() }
    val visualSizeDp = if (isSecondaryNode) 13.dp else 14.dp
    var boxTopLeft by remember { mutableStateOf(Offset.Zero) }
    var isDragging by remember { mutableStateOf(false) }
    val latestCenter by rememberUpdatedState(screenCenter)
    val latestLocked by rememberUpdatedState(locked)
    val latestOnEnd by rememberUpdatedState(onEnd)

    Box(
        modifier = Modifier
            .offset {
                IntOffset(
                    (screenCenter.x - hitHalfPx).roundToInt(),
                    (screenCenter.y - hitHalfPx).roundToInt()
                )
            }
            .size(hitSizeDp)
            .onGloballyPositioned { coords ->
                boxTopLeft = coords.positionInParent()
            }
            .testTag(testTagName)
            .pointerInput(shapeId, handleKey) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    if (latestLocked) return@awaitEachGesture
                    isDragging = true
                    onStart()
                    val grabOffset = (boxTopLeft + down.position) - latestCenter
                    try {
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                            if (change == null || !change.pressed) {
                                change?.consume()
                                break
                            }
                            if (event.type == PointerEventType.Move) {
                                change.consume()
                                val targetCenter = (boxTopLeft + change.position) - grabOffset
                                onDragToScreen(targetCenter)
                            }
                        }
                    } finally {
                        isDragging = false
                        latestOnEnd()
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        if (isDragging) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.28f))
            )
        }
        val activeScale = if (isDragging) 1.25f else 1f
        Box(
            modifier = Modifier
                .size(visualSizeDp)
                .graphicsLayer {
                    scaleX = activeScale
                    scaleY = activeScale
                }
                .shadow(4.dp, CircleShape)
                .clip(CircleShape)
                .background(if (isSecondaryNode) accentColor else Color.White)
                .border(
                    width = 2.dp,
                    color = if (isSecondaryNode) Color.White else accentColor,
                    shape = CircleShape
                ),
            contentAlignment = Alignment.Center
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSecondaryNode) Color.White else accentColor,
                    modifier = Modifier.size(9.dp)
                )
            }
        }
    }
}

@Composable
private fun SelectedShapeInteractionOverlay(
    shape: CanvasShape,
    pageTopY: Float,
    scale: Float,
    panOffset: Offset,
    canvasSize: IntSize,
    keepAspectRatio: Boolean,
    onEnsurePageActive: () -> Unit,
    onRecordUndo: () -> Unit,
    onMoveOrResize: (
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        startX: Float?,
        startY: Float?,
        endX: Float?,
        endY: Float?
    ) -> Unit,
    onDragEndCommit: () -> Unit = {},
    onUpdateRotation: (Float) -> Unit,
    onUpdateCurveControl: (Float, Float) -> Unit,
    onUpdateStarInnerRatio: (Float) -> Unit,
    onUpdatePolygonVertex: (Int, Float, Float) -> Unit,
    onAddPolygonVertex: () -> Unit,
    onRemovePolygonVertex: () -> Unit,
    onOpenBorderColorPicker: () -> Unit,
    onOpenFillColorPicker: () -> Unit,
    onToggleFill: () -> Unit,
    onSetThickness: (Float) -> Unit,
    onSetHeads: (LineHeadType, LineHeadType) -> Unit,
    onSwapHeads: () -> Unit,
    onToggleLock: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onFlipVertical: () -> Unit,
    onBringToFront: () -> Unit,
    onSendToBack: () -> Unit,
    onToggleKeepAspectRatio: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onTakeScreenshot: () -> Unit,
    onUpdateGeometry: (
        pointCount: Int?,
        cornerRadiusRatio: Float?,
        lineType: PenLineType?,
        originXRatio: Float?,
        originYRatio: Float?,
        show3dHiddenEdges: Boolean?,
        fillOpacity: Float?
    ) -> Unit,
    onSavePreset: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit
) {
    val density = LocalDensity.current
    var showGeometryPopover by remember(shape.id) { mutableStateOf(false) }
    var showMoreMenu by remember(shape.id) { mutableStateOf(false) }

    val startDoc = Offset(shape.startX ?: shape.left, shape.startY ?: shape.top)
    val endDoc = Offset(shape.endX ?: shape.right, shape.endY ?: shape.bottom)
    val docRect = InkEngine.shapeBoundingRect(shape)
    val docCenter = docRect.center

    fun docToScreen(pt: Offset): Offset = Offset(
        x = pt.x * scale + panOffset.x,
        y = (pageTopY + pt.y) * scale + panOffset.y
    )

    fun screenToDoc(pt: Offset): Offset {
        val sc = scale.coerceAtLeast(0.1f)
        return Offset(
            x = (pt.x - panOffset.x) / sc,
            y = ((pt.y - panOffset.y) / sc) - pageTopY
        )
    }

    val tl = docToScreen(Offset(docRect.left, docRect.top))
    val br = docToScreen(Offset(docRect.right, docRect.bottom))
    val sLeft = minOf(tl.x, br.x)
    val sTop = minOf(tl.y, br.y)
    val sRight = maxOf(tl.x, br.x)
    val sBottom = maxOf(tl.y, br.y)
    val sWidthPx = (sRight - sLeft).coerceAtLeast(24f)
    val sHeightPx = (sBottom - sTop).coerceAtLeast(24f)
    val sCenter = Offset((sLeft + sRight) * 0.5f, (sTop + sBottom) * 0.5f)

    val selectionViolet = ElectricViolet
    val selectionCyan = CyanSpark
    val selectionPink = Color(0xFFEC4899)
    val lockTint = if (shape.locked) AmberHighlighter else selectionViolet

    val latestShape by rememberUpdatedState(shape)
    val latestScale by rememberUpdatedState(scale)
    val latestPan by rememberUpdatedState(panOffset)
    val latestPageTopY by rememberUpdatedState(pageTopY)
    val latestKeepAspect by rememberUpdatedState(keepAspectRatio)

    fun latestScreenToDoc(screenPt: Offset): Offset {
        val sc = latestScale.coerceAtLeast(0.1f)
        return Offset(
            x = (screenPt.x - latestPan.x) / sc,
            y = ((screenPt.y - latestPan.y) / sc) - latestPageTopY
        )
    }

    val isEndpointShape = shape.kind.usesEndpoints
    val isPolygonVertexShape = shape.kind.supportsVertexHandles
    val polyVerticesDoc = remember(shape) {
        if (isPolygonVertexShape) InkEngine.resolvePolygonVertices(shape) else emptyList()
    }
    val usePerVertexHandles = isPolygonVertexShape && polyVerticesDoc.size in 3..16

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Interior Drag Zone & Rotated Selection Outline
        if (!isEndpointShape) {
            if (usePerVertexHandles) {
                val screenPoly = polyVerticesDoc.map { docToScreen(InkEngine.transformShapeLocalToDoc(it, shape)) }
                Canvas(modifier = Modifier.fillMaxSize()) {
                    if (screenPoly.size >= 3) {
                        val polyPath = Path().apply {
                            moveTo(screenPoly[0].x, screenPoly[0].y)
                            for (i in 1 until screenPoly.size) lineTo(screenPoly[i].x, screenPoly[i].y)
                            close()
                        }
                        drawPath(
                            path = polyPath,
                            color = lockTint,
                            style = Stroke(
                                width = 1.8.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                            )
                        )
                    }
                }
            }
            var bodyTopLeft by remember { mutableStateOf(Offset.Zero) }
            Box(
                modifier = Modifier
                    .offset { IntOffset(sLeft.roundToInt(), sTop.roundToInt()) }
                    .size(
                        width = with(density) { sWidthPx.toDp() },
                        height = with(density) { sHeightPx.toDp() }
                    )
                    .rotate(shape.rotationDeg)
                    .onGloballyPositioned { bodyTopLeft = it.positionInParent() }
                    .testTag("shape_selected_box")
                    .pointerInput(shape.id) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            val startSh = latestShape
                            if (startSh.locked) return@awaitEachGesture
                            onEnsurePageActive()
                            onRecordUndo()
                            val downOverlay = bodyTopLeft + down.position
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val ch = event.changes.firstOrNull { it.id == down.id } ?: event.changes.firstOrNull()
                                    if (ch == null || !ch.pressed) {
                                        ch?.consume()
                                        break
                                    }
                                    if (event.type == PointerEventType.Move) {
                                        ch.consume()
                                        val sc = latestScale.coerceAtLeast(0.1f)
                                        val curOverlay = bodyTopLeft + ch.position
                                        val dx = (curOverlay.x - downOverlay.x) / sc
                                        val dy = (curOverlay.y - downOverlay.y) / sc
                                        onMoveOrResize(
                                            startSh.left + dx,
                                            startSh.top + dy,
                                            startSh.right + dx,
                                            startSh.bottom + dy,
                                            startSh.startX?.plus(dx),
                                            startSh.startY?.plus(dy),
                                            startSh.endX?.plus(dx),
                                            startSh.endY?.plus(dy)
                                        )
                                    }
                                }
                            } finally {
                                onDragEndCommit()
                            }
                        }
                    }
            ) {
                if (!usePerVertexHandles) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawRect(
                            color = lockTint,
                            topLeft = Offset.Zero,
                            size = size,
                            style = Stroke(
                                width = 1.8.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                            )
                        )
                    }
                }
            }
        }

        // 2. Shape-Specific Interactive Handles (Zero rectangular clutter for Lines/Arrows)
        if (isEndpointShape) {
            val sStart = docToScreen(InkEngine.transformShapeLocalToDoc(startDoc, shape))
            val sEnd = docToScreen(InkEngine.transformShapeLocalToDoc(endDoc, shape))

            var startAnchor by remember { mutableStateOf(shape) }
            DraggableShapeHandle(
                screenCenter = sStart,
                shapeId = shape.id,
                handleKey = "start",
                testTagName = "shape_handle_start",
                accentColor = selectionPink,
                locked = shape.locked,
                onStart = {
                    onEnsurePageActive()
                    onRecordUndo()
                    startAnchor = latestShape
                },
                onDragToScreen = { targetScreen ->
                    val docPt = latestScreenToDoc(targetScreen)
                    val cur = latestShape
                    val localPt = InkEngine.transformShapeDocToLocal(docPt, cur)
                    val ex = startAnchor.endX ?: startAnchor.right
                    val ey = startAnchor.endY ?: startAnchor.top
                    onMoveOrResize(
                        minOf(localPt.x, ex),
                        minOf(localPt.y, ey),
                        maxOf(localPt.x, ex).coerceAtLeast(minOf(localPt.x, ex) + 4f),
                        maxOf(localPt.y, ey).coerceAtLeast(minOf(localPt.y, ey) + 4f),
                        localPt.x,
                        localPt.y,
                        ex,
                        ey
                    )
                },
                onEnd = onDragEndCommit
            )

            DraggableShapeHandle(
                screenCenter = sEnd,
                shapeId = shape.id,
                handleKey = "end",
                testTagName = "shape_handle_end",
                accentColor = selectionPink,
                locked = shape.locked,
                onStart = {
                    onEnsurePageActive()
                    onRecordUndo()
                    startAnchor = latestShape
                },
                onDragToScreen = { targetScreen ->
                    val docPt = latestScreenToDoc(targetScreen)
                    val cur = latestShape
                    val localPt = InkEngine.transformShapeDocToLocal(docPt, cur)
                    val sx = startAnchor.startX ?: startAnchor.left
                    val sy = startAnchor.startY ?: startAnchor.bottom
                    onMoveOrResize(
                        minOf(sx, localPt.x),
                        minOf(sy, localPt.y),
                        maxOf(sx, localPt.x).coerceAtLeast(minOf(sx, localPt.x) + 4f),
                        maxOf(sy, localPt.y).coerceAtLeast(minOf(sy, localPt.y) + 4f),
                        sx,
                        sy,
                        localPt.x,
                        localPt.y
                    )
                },
                onEnd = onDragEndCommit
            )

            // Chord center move grip
            val chordMidScreen = Offset((sStart.x + sEnd.x) * 0.5f, (sStart.y + sEnd.y) * 0.5f)
            val curveMidScreen = if (shape.kind.isCurvyArrow) {
                docToScreen(InkEngine.transformShapeLocalToDoc(InkEngine.resolveCurvyMidpointOnCurve(shape), shape))
            } else null

            val resolvedCenterScreen = if (curveMidScreen != null && (chordMidScreen - curveMidScreen).getDistance() < with(density) { 26.dp.toPx() }) {
                Offset(chordMidScreen.x, chordMidScreen.y + with(density) { 28.dp.toPx() })
            } else {
                chordMidScreen
            }

            var moveBaseScreen by remember { mutableStateOf(resolvedCenterScreen) }
            var moveBaseShape by remember { mutableStateOf(shape) }
            DraggableShapeHandle(
                screenCenter = resolvedCenterScreen,
                shapeId = shape.id,
                handleKey = "center",
                testTagName = "shape_handle_center",
                accentColor = selectionViolet,
                locked = shape.locked,
                isSecondaryNode = true,
                icon = Icons.Rounded.OpenWith,
                onStart = {
                    onEnsurePageActive()
                    onRecordUndo()
                    moveBaseScreen = resolvedCenterScreen
                    moveBaseShape = latestShape
                },
                onDragToScreen = { targetScreen ->
                    val deltaDoc = latestScreenToDoc(targetScreen) - latestScreenToDoc(moveBaseScreen)
                    val sh0 = moveBaseShape
                    onMoveOrResize(
                        sh0.left + deltaDoc.x,
                        sh0.top + deltaDoc.y,
                        sh0.right + deltaDoc.x,
                        sh0.bottom + deltaDoc.y,
                        sh0.startX?.plus(deltaDoc.x),
                        sh0.startY?.plus(deltaDoc.y),
                        sh0.endX?.plus(deltaDoc.x),
                        sh0.endY?.plus(deltaDoc.y)
                    )
                },
                onEnd = onDragEndCommit
            )

            if (curveMidScreen != null) {
                DraggableShapeHandle(
                    screenCenter = curveMidScreen,
                    shapeId = shape.id,
                    handleKey = "curve",
                    testTagName = "shape_handle_curve",
                    accentColor = selectionCyan,
                    locked = shape.locked,
                    isSecondaryNode = true,
                    onStart = {
                        onEnsurePageActive()
                        onRecordUndo()
                    },
                    onDragToScreen = { targetScreen ->
                        val docPt = latestScreenToDoc(targetScreen)
                        val cur = latestShape
                        val localM = InkEngine.transformShapeDocToLocal(docPt, cur)
                        val curStart = Offset(cur.startX ?: cur.left, cur.startY ?: cur.bottom)
                        val curEnd = Offset(cur.endX ?: cur.right, cur.endY ?: cur.top)
                        val newCtrl = InkEngine.controlFromMidpointOnCurve(curStart, curEnd, localM)
                        onUpdateCurveControl(newCtrl.x, newCtrl.y)
                    }
                )
            }
        } else {
            // Non-endpoint shapes: Rotation handle at top center
            val rotStemPx = with(density) { 28.dp.toPx() }
            val topMidDoc = InkEngine.transformShapeLocalToDoc(Offset(docRect.center.x, docRect.top), shape)
            val rotHandleDoc = InkEngine.rotatePoint(
                Offset(docRect.center.x, docRect.top - rotStemPx / scale.coerceAtLeast(0.1f)),
                docCenter,
                shape.rotationDeg
            )
            val topMidScreen = docToScreen(topMidDoc)
            val rotHandleScreen = docToScreen(rotHandleDoc)

            Canvas(modifier = Modifier.fillMaxSize()) {
                drawLine(
                    color = selectionViolet.copy(alpha = 0.72f),
                    start = topMidScreen,
                    end = rotHandleScreen,
                    strokeWidth = 1.6.dp.toPx()
                )
            }

            DraggableShapeHandle(
                screenCenter = rotHandleScreen,
                shapeId = shape.id,
                handleKey = "rotate",
                testTagName = "shape_handle_rotate",
                accentColor = selectionViolet,
                locked = shape.locked,
                isSecondaryNode = true,
                icon = Icons.Rounded.RotateRight,
                onStart = {
                    onEnsurePageActive()
                    onRecordUndo()
                },
                onDragToScreen = { targetScreen ->
                    val docPt = latestScreenToDoc(targetScreen)
                    val curRect = InkEngine.shapeBoundingRect(latestShape)
                    val c = curRect.center
                    val deg = (atan2((docPt.y - c.y).toDouble(), (docPt.x - c.x).toDouble()) * 180.0 / PI).toFloat() + 90f
                    onUpdateRotation(deg)
                }
            )

            if (usePerVertexHandles) {
                polyVerticesDoc.forEachIndexed { vIdx, localVertex ->
                    val vScreen = docToScreen(InkEngine.transformShapeLocalToDoc(localVertex, shape))
                    DraggableShapeHandle(
                        screenCenter = vScreen,
                        shapeId = shape.id,
                        handleKey = "v_$vIdx",
                        testTagName = "shape_handle_vertex_$vIdx",
                        accentColor = selectionPink,
                        locked = shape.locked,
                        onStart = {
                            onEnsurePageActive()
                            onRecordUndo()
                        },
                        onDragToScreen = { targetScreen ->
                            val docPt = latestScreenToDoc(targetScreen)
                            val localPt = InkEngine.transformShapeDocToLocal(docPt, latestShape)
                            onUpdatePolygonVertex(vIdx, localPt.x, localPt.y)
                        },
                        onEnd = onDragEndCommit
                    )
                }
            } else {
                // 8 Bounding-Box Resize Handles (mapped through shape rotation)
                val localHandles = listOf(
                    "tl" to Offset(docRect.left, docRect.top),
                    "t" to Offset(docRect.center.x, docRect.top),
                    "tr" to Offset(docRect.right, docRect.top),
                    "r" to Offset(docRect.right, docRect.center.y),
                    "br" to Offset(docRect.right, docRect.bottom),
                    "b" to Offset(docRect.center.x, docRect.bottom),
                    "bl" to Offset(docRect.left, docRect.bottom),
                    "l" to Offset(docRect.left, docRect.center.y)
                )
                localHandles.forEach { (key, localPos) ->
                    val handleScreen = docToScreen(InkEngine.rotatePoint(localPos, docCenter, shape.rotationDeg))
                    var startSnapshot by remember { mutableStateOf(shape) }
                    DraggableShapeHandle(
                        screenCenter = handleScreen,
                        shapeId = shape.id,
                        handleKey = key,
                        testTagName = "shape_handle_$key",
                        accentColor = selectionPink,
                        locked = shape.locked,
                        onStart = {
                            onEnsurePageActive()
                            onRecordUndo()
                            startSnapshot = latestShape
                        },
                        onDragToScreen = { targetScreen ->
                            val docPt = latestScreenToDoc(targetScreen)
                            val s0 = startSnapshot
                            val r0 = InkEngine.shapeBoundingRect(s0)
                            val unrot = InkEngine.rotatePoint(docPt, r0.center, -s0.rotationDeg)
                            val minSize = 24f
                            var nl = r0.left
                            var nt = r0.top
                            var nr = r0.right
                            var nb = r0.bottom
                            if ("l" in key) nl = minOf(unrot.x, nr - minSize)
                            if ("r" in key) nr = maxOf(unrot.x, nl + minSize)
                            if ("t" in key) nt = minOf(unrot.y, nb - minSize)
                            if ("b" in key) nb = maxOf(unrot.y, nt + minSize)

                            val isCorner = key in setOf("tl", "tr", "bl", "br")
                            val forceSquare = s0.kind == ShapeKind.SQUARE || s0.kind == ShapeKind.CIRCLE
                            if (isCorner && (latestKeepAspect || forceSquare)) {
                                val targetAspect = if (forceSquare) 1f else (r0.width / r0.height.coerceAtLeast(1f)).coerceAtLeast(0.1f)
                                val rawW = (nr - nl).coerceAtLeast(minSize)
                                val rawH = (nb - nt).coerceAtLeast(minSize)
                                val adjW = maxOf(rawW, rawH * targetAspect)
                                val adjH = (adjW / targetAspect).coerceAtLeast(minSize)
                                if ("l" in key) nl = nr - adjW else nr = nl + adjW
                                if ("t" in key) nt = nb - adjH else nb = nt + adjH
                            }

                            if (abs(s0.rotationDeg) > 0.05f) {
                                val oldCenter = r0.center
                                val newCenter = Offset((nl + nr) * 0.5f, (nt + nb) * 0.5f)
                                val shiftedCenter = InkEngine.rotatePoint(newCenter, oldCenter, s0.rotationDeg)
                                val corrX = shiftedCenter.x - newCenter.x
                                val corrY = shiftedCenter.y - newCenter.y
                                nl += corrX
                                nr += corrX
                                nt += corrY
                                nb += corrY
                            }
                            onMoveOrResize(nl, nt, nr, nb, null, null, null, null)
                        },
                        onEnd = onDragEndCommit
                    )
                }
            }

            // Inner Corner-Radius ball for Rectangle / Square / Rounded Rect
            if (shape.kind.isRectangleLike && shape.kind != ShapeKind.STADIUM) {
                val minDim = minOf(docRect.width, docRect.height).coerceAtLeast(24f)
                val maxCr = minDim * 0.48f
                val insetDoc = (8f / scale.coerceAtLeast(0.1f)) + maxCr * shape.cornerRadiusRatio.coerceIn(0f, 1f) * 0.65f
                val crLocal = Offset(
                    (docRect.left + insetDoc).coerceAtMost(docRect.center.x),
                    (docRect.top + insetDoc).coerceAtMost(docRect.center.y)
                )
                val crScreen = docToScreen(InkEngine.rotatePoint(crLocal, docCenter, shape.rotationDeg))
                DraggableShapeHandle(
                    screenCenter = crScreen,
                    shapeId = shape.id,
                    handleKey = "corner_radius",
                    testTagName = "shape_handle_corner_radius",
                    accentColor = selectionCyan,
                    locked = shape.locked,
                    isSecondaryNode = true,
                    onStart = {
                        onEnsurePageActive()
                        onRecordUndo()
                    },
                    onDragToScreen = { targetScreen ->
                        val docPt = latestScreenToDoc(targetScreen)
                        val curRect = InkEngine.shapeBoundingRect(latestShape)
                        val localPt = InkEngine.rotatePoint(docPt, curRect.center, -latestShape.rotationDeg)
                        val curMin = minOf(curRect.width, curRect.height).coerceAtLeast(24f)
                        val diagDist = maxOf(0f, minOf(localPt.x - curRect.left, localPt.y - curRect.top) - 6f)
                        val ratio = (diagDist / (curMin * 0.34f)).coerceIn(0f, 1f)
                        onUpdateGeometry(null, ratio, null, null, null, null, null)
                    }
                )
            }

            // Inner Valley Spoke-Depth ball for Stars
            if (shape.kind.isStarShape) {
                val valleyScreen = docToScreen(InkEngine.resolveStarValleyHandle(shape))
                DraggableShapeHandle(
                    screenCenter = valleyScreen,
                    shapeId = shape.id,
                    handleKey = "star_depth",
                    testTagName = "shape_handle_star_depth",
                    accentColor = selectionCyan,
                    locked = shape.locked,
                    isSecondaryNode = true,
                    onStart = {
                        onEnsurePageActive()
                        onRecordUndo()
                    },
                    onDragToScreen = { targetScreen ->
                        val docPt = latestScreenToDoc(targetScreen)
                        val cur = latestShape
                        val localPt = InkEngine.transformShapeDocToLocal(docPt, cur)
                        val curRect = InkEngine.shapeBoundingRect(cur)
                        val rx = (curRect.width * 0.5f).coerceAtLeast(8f)
                        val ry = (curRect.height * 0.5f).coerceAtLeast(8f)
                        val nx = (localPt.x - curRect.center.x) / rx
                        val ny = (localPt.y - curRect.center.y) / ry
                        val ratio = hypot(nx, ny).coerceIn(0.18f, 0.78f)
                        onUpdateStarInnerRatio(ratio)
                    }
                )
            }

            // Draggable Coordinate Origin (X, Y / X, Y, Z) handle
            if (shape.kind.isCoordinateSystem) {
                val originLocal = Offset(
                    docRect.left + docRect.width * shape.originXRatio.coerceIn(0.08f, 0.92f),
                    docRect.top + docRect.height * shape.originYRatio.coerceIn(0.08f, 0.92f)
                )
                val originScreen = docToScreen(InkEngine.transformShapeLocalToDoc(originLocal, shape))
                DraggableShapeHandle(
                    screenCenter = originScreen,
                    shapeId = shape.id,
                    handleKey = "origin",
                    testTagName = "shape_handle_origin",
                    accentColor = selectionCyan,
                    locked = shape.locked,
                    isSecondaryNode = true,
                    onStart = {
                        onEnsurePageActive()
                        onRecordUndo()
                    },
                    onDragToScreen = { targetScreen ->
                        val docPt = latestScreenToDoc(targetScreen)
                        val cur = latestShape
                        val localPt = InkEngine.transformShapeDocToLocal(docPt, cur)
                        val curRect = InkEngine.shapeBoundingRect(cur)
                        val ox = ((localPt.x - curRect.left) / curRect.width.coerceAtLeast(1f)).coerceIn(0.08f, 0.92f)
                        val oy = ((localPt.y - curRect.top) / curRect.height.coerceAtLeast(1f)).coerceIn(0.08f, 0.92f)
                        onUpdateGeometry(null, null, null, ox, oy, null, null)
                    }
                )
            }
        }

        // 3. Notewise-Parity Floating Dark-Glass Shape Action Bar directly above/below shape
        val maxBarWidthDp = with(density) { (canvasSize.width.toDp() - 16.dp).coerceIn(260.dp, 460.dp) }
        val approxBarW = with(density) { maxBarWidthDp.toPx() }
        val pillMarginPx = with(density) { 8.dp.toPx() }
        val toolbarReserveTopPx = with(density) { 58.dp.toPx() }
        val rotHandleOffsetPx = if (!isEndpointShape) with(density) { 36.dp.toPx() } else 0f
        val rawPillX = sCenter.x - (approxBarW * 0.5f)
        val clampedPillX = rawPillX.coerceIn(
            pillMarginPx,
            (canvasSize.width - approxBarW - pillMarginPx).coerceAtLeast(pillMarginPx)
        )
        val barAboveGapPx = with(density) { (if (showGeometryPopover) 210.dp else 56.dp).toPx() } + rotHandleOffsetPx
        val aboveY = sTop - barAboveGapPx
        val pillY = if (aboveY >= toolbarReserveTopPx) {
            aboveY
        } else {
            (sBottom + with(density) { 14.dp.toPx() }).coerceAtMost(
                (canvasSize.height - with(density) { if (showGeometryPopover) 248.dp.toPx() else 66.dp.toPx() })
                    .coerceAtLeast(toolbarReserveTopPx)
            )
        }

        val currentStartHead = InkEngine.resolveStartHead(shape)
        val currentEndHead = InkEngine.resolveEndHead(shape)
        fun nextHead(cur: LineHeadType): LineHeadType {
            val all = LineHeadType.entries
            return all[(all.indexOf(cur) + 1) % all.size]
        }
        fun nextLineType(cur: PenLineType): PenLineType {
            val all = PenLineType.entries
            return all[(all.indexOf(cur) + 1) % all.size]
        }
        fun shortHeadLabel(h: LineHeadType): String = when (h) {
            LineHeadType.NONE -> "None"
            LineHeadType.ARROW -> "Arr"
            LineHeadType.DOUBLE_ARROW -> "2x"
            LineHeadType.DOT -> "Dot"
        }

        Column(
            modifier = Modifier
                .offset { IntOffset(clampedPillX.roundToInt(), pillY.roundToInt()) }
                .widthIn(max = maxBarWidthDp)
                .testTag("floating_shape_toolbar"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(15.dp),
                color = Color(0xFF0F1123).copy(alpha = 0.96f),
                shadowElevation = 12.dp,
                border = BorderStroke(1.dp, VioletGlow.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 2.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                    // Border Color Swatch -> opens full StyleXColorPickerDialog
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color(shape.colorArgb))
                            .border(1.5.dp, Color.White, CircleShape)
                            .testTag("shape_bar_border_color")
                            .clickable(enabled = !shape.locked) { onOpenBorderColorPicker() }
                    )

                    // Fill Color Swatch -> opens full StyleXColorPickerDialog for fill
                    val fillPreviewCol = Color(
                        shape.fillColorArgb.takeIf { (it ushr 24) > 0L } ?: shape.colorArgb
                    ).copy(alpha = if (shape.filled) 1f else 0.25f)
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(fillPreviewCol)
                            .border(1.2.dp, if (shape.filled) selectionCyan else Color.White.copy(alpha = 0.45f), RoundedCornerShape(6.dp))
                            .testTag("shape_bar_fill_color")
                            .clickable(enabled = !shape.locked) { onOpenFillColorPicker() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FormatColorFill,
                            contentDescription = "Fill color",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp)
                        )
                    }

                    // Hollow / Fill toggle
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (shape.filled) ElectricViolet.copy(alpha = 0.30f) else Color.Transparent)
                            .testTag("shape_bar_fill_toggle")
                            .clickable(enabled = !shape.locked) { onToggleFill() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (shape.filled) Icons.Rounded.Layers else Icons.Rounded.CheckBoxOutlineBlank,
                            contentDescription = "Toggle fill",
                            tint = if (shape.filled) selectionCyan else Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    // Border Line Style quick cycle
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = Color(0xFF1A1E3D),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                        modifier = Modifier
                            .testTag("shape_bar_line_type")
                            .clickable(enabled = !shape.locked) {
                                onUpdateGeometry(null, null, nextLineType(shape.lineType), null, null, null, null)
                            }
                    ) {
                        Text(
                            text = shape.lineType.label.take(4),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        )
                    }

                    // Line / Arrow Head controls when applicable
                    if (shape.kind.supportsLineHeads) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = Color(0xFF1A1E3D),
                            border = BorderStroke(1.dp, selectionCyan.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .testTag("shape_bar_start_head")
                                .clickable(enabled = !shape.locked) {
                                    onSetHeads(nextHead(currentStartHead), currentEndHead)
                                }
                        ) {
                            Text(
                                text = "S:${shortHeadLabel(currentStartHead)}",
                                color = Color.White,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .testTag("shape_bar_swap_heads")
                                .clickable(enabled = !shape.locked) { onSwapHeads() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SwapHoriz,
                                contentDescription = "Swap heads",
                                tint = selectionCyan,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            color = Color(0xFF1A1E3D),
                            border = BorderStroke(1.dp, selectionCyan.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .testTag("shape_bar_end_head")
                                .clickable(enabled = !shape.locked) {
                                    onSetHeads(currentStartHead, nextHead(currentEndHead))
                                }
                        ) {
                            Text(
                                text = "E:${shortHeadLabel(currentEndHead)}",
                                color = Color.White,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Vertex +/- for Polygons
                    if (shape.kind.supportsVertexHandles) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF1A1E3D))
                                .testTag("shape_bar_remove_vertex")
                                .clickable(enabled = !shape.locked) { onRemovePolygonVertex() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Remove,
                                contentDescription = "Remove vertex",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(Color(0xFF1A1E3D))
                                .testTag("shape_bar_add_vertex")
                                .clickable(enabled = !shape.locked) { onAddPolygonVertex() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add vertex",
                                tint = selectionCyan,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }

                    // 3D Hidden Dashed toggle for 3D Solids & 3D Axes
                    if (shape.kind.category == ShapeCategory.SOLIDS_3D || shape.kind == ShapeKind.COORDINATE_AXIS_3D) {
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (shape.show3dHiddenEdges) selectionCyan.copy(alpha = 0.22f) else Color.Transparent)
                                .testTag("shape_bar_3d_hidden")
                                .clickable(enabled = !shape.locked) {
                                    onUpdateGeometry(null, null, null, null, null, !shape.show3dHiddenEdges, null)
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (shape.show3dHiddenEdges) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                contentDescription = "Toggle 3D hidden edges",
                                tint = if (shape.show3dHiddenEdges) selectionCyan else Color.White.copy(alpha = 0.65f),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    // Stroke Thickness presets
                    listOf(
                        Triple("thin", 3f, 4.dp),
                        Triple("med", 7f, 7.dp),
                        Triple("bold", 14f, 10.dp)
                    ).forEach { (key, widthPx, dotDp) ->
                        val isSel = abs(shape.strokeWidth - widthPx) < 2.2f
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(if (isSel) ElectricViolet.copy(alpha = 0.35f) else Color.Transparent)
                                .testTag("shape_bar_thick_$key")
                                .clickable(enabled = !shape.locked) { onSetThickness(widthPx) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(dotDp)
                                    .clip(CircleShape)
                                    .background(if (isSel) selectionCyan else Color.White.copy(alpha = 0.85f))
                            )
                        }
                    }

                    // Geometry Tune Popover toggle
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (showGeometryPopover) selectionCyan.copy(alpha = 0.24f) else Color.Transparent)
                            .testTag("shape_bar_geometry_toggle")
                            .clickable {
                                showGeometryPopover = !showGeometryPopover
                                showMoreMenu = false
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Tune,
                            contentDescription = "Shape Geometry",
                            tint = if (showGeometryPopover) selectionCyan else Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    // Live Rotation Angle Badge (tap resets 0 deg)
                    Surface(
                        shape = RoundedCornerShape(7.dp),
                        color = if (abs(shape.rotationDeg) > 0.5f) ElectricViolet.copy(alpha = 0.32f) else Color(0xFF1A1E3D),
                        modifier = Modifier
                            .testTag("shape_bar_rotation_badge")
                            .clickable(enabled = !shape.locked) { onUpdateRotation(0f) }
                    ) {
                        Text(
                            text = "${shape.rotationDeg.roundToInt()}°",
                            color = if (abs(shape.rotationDeg) > 0.5f) selectionCyan else Color.White.copy(alpha = 0.85f),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp)
                        )
                    }

                    Box(modifier = Modifier.width(1.dp).height(16.dp).background(Color.White.copy(alpha = 0.16f)))

                    // Lock / Unlock
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (shape.locked) AmberHighlighter.copy(alpha = 0.25f) else Color.Transparent)
                            .testTag("shape_bar_lock")
                            .clickable { onToggleLock() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (shape.locked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = if (shape.locked) "Unlock shape" else "Lock shape",
                            tint = if (shape.locked) AmberHighlighter else Color.White,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    // Duplicate
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .testTag("shape_bar_duplicate")
                            .clickable { onDuplicate() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Duplicate shape",
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                    }

                    // Delete
                    Box(
                        modifier = Modifier
                            .size(26.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .testTag("shape_bar_delete")
                            .clickable { onDelete() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete shape",
                            tint = RosePdf,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    }

                    Box(modifier = Modifier.width(1.dp).height(18.dp).background(Color.White.copy(alpha = 0.16f)))

                    // Pinned Overflow More Menu (⋮)
                    Box {
                        IconButton(
                            onClick = {
                                showMoreMenu = !showMoreMenu
                                if (showMoreMenu) showGeometryPopover = false
                            },
                            modifier = Modifier
                                .size(32.dp)
                                .testTag("shape_bar_more_menu")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More shape actions",
                                tint = Color.White,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                            containerColor = Color(0xFF0F1123),
                            modifier = Modifier
                                .widthIn(min = 236.dp)
                                .border(1.dp, VioletGlow.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                                .testTag("shape_more_dropdown")
                        ) {
                    // Top Action Strip: Flip H, Flip V, Bring Front, Send Back
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { onFlipHorizontal(); showMoreMenu = false },
                            modifier = Modifier.size(34.dp).testTag("shape_menu_flip_h")
                        ) {
                            Icon(Icons.Rounded.Flip, contentDescription = "Flip Horizontal", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { onFlipVertical(); showMoreMenu = false },
                            modifier = Modifier.size(34.dp).testTag("shape_menu_flip_v")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Flip,
                                contentDescription = "Flip Vertical",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp).rotate(90f)
                            )
                        }
                        IconButton(
                            onClick = { onBringToFront(); showMoreMenu = false },
                            modifier = Modifier.size(34.dp).testTag("shape_menu_bring_front")
                        ) {
                            Icon(Icons.Rounded.FlipToFront, contentDescription = "Bring to Front", tint = selectionCyan, modifier = Modifier.size(18.dp))
                        }
                        IconButton(
                            onClick = { onSendToBack(); showMoreMenu = false },
                            modifier = Modifier.size(34.dp).testTag("shape_menu_send_back")
                        ) {
                            Icon(Icons.Rounded.FlipToBack, contentDescription = "Send to Back", tint = Color.White, modifier = Modifier.size(18.dp))
                        }
                    }
                    HorizontalDivider(color = Color.White.copy(alpha = 0.1f))
                    DropdownMenuItem(
                        text = { Text("Keep Aspect Ratio", color = Color.White, fontSize = 12.5.sp) },
                        leadingIcon = {
                            Icon(Icons.Rounded.AspectRatio, contentDescription = null, tint = selectionCyan, modifier = Modifier.size(17.dp))
                        },
                        trailingIcon = {
                            Checkbox(
                                checked = keepAspectRatio,
                                onCheckedChange = null
                            )
                        },
                        onClick = { onToggleKeepAspectRatio() },
                        modifier = Modifier.testTag("shape_menu_aspect_ratio")
                    )
                    DropdownMenuItem(
                        text = { Text("Add to Library", color = Color.White, fontSize = 12.5.sp) },
                        leadingIcon = {
                            Icon(Icons.Rounded.BookmarkAdd, contentDescription = null, tint = Color(0xFFFBBF24), modifier = Modifier.size(17.dp))
                        },
                        onClick = {
                            onSavePreset()
                            showMoreMenu = false
                        },
                        modifier = Modifier.testTag("shape_menu_add_to_library")
                    )
                    DropdownMenuItem(
                        text = { Text("Copy", color = Color.White, fontSize = 12.5.sp) },
                        leadingIcon = {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        },
                        onClick = {
                            onCopy()
                            showMoreMenu = false
                        },
                        modifier = Modifier.testTag("shape_menu_copy")
                    )
                    DropdownMenuItem(
                        text = { Text("Cut", color = Color.White, fontSize = 12.5.sp) },
                        leadingIcon = {
                            Icon(Icons.Rounded.ContentCut, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        },
                        onClick = {
                            onCut()
                            showMoreMenu = false
                        },
                        modifier = Modifier.testTag("shape_menu_cut")
                    )
                    DropdownMenuItem(
                        text = { Text("Take Screenshot", color = Color.White, fontSize = 12.5.sp) },
                        leadingIcon = {
                            Icon(Icons.Rounded.Screenshot, contentDescription = null, tint = selectionCyan, modifier = Modifier.size(17.dp))
                        },
                        onClick = {
                            onTakeScreenshot()
                            showMoreMenu = false
                        },
                        modifier = Modifier.testTag("shape_menu_screenshot")
                    )
                        }
                    }
                }
            }

            if (showGeometryPopover) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0F1123).copy(alpha = 0.97f),
                    shadowElevation = 12.dp,
                    border = BorderStroke(1.dp, selectionCyan.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .width(280.dp)
                        .testTag("shape_geometry_popover")
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${shape.kind.label} Geometry",
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = ElectricViolet.copy(alpha = 0.3f),
                                modifier = Modifier
                                    .testTag("shape_bar_save_preset")
                                    .clickable { onSavePreset() }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Star,
                                        contentDescription = "Save preset",
                                        tint = selectionCyan,
                                        modifier = Modifier.size(12.dp)
                                    )
                                    Spacer(Modifier.width(3.dp))
                                    Text("Library", color = Color.White, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }

                        // Border Line Style chips
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PenLineType.entries.forEach { lt ->
                                val isSel = shape.lineType == lt
                                Surface(
                                    shape = RoundedCornerShape(7.dp),
                                    color = if (isSel) ElectricViolet.copy(alpha = 0.4f) else Color(0xFF191D38),
                                    border = BorderStroke(1.dp, if (isSel) selectionCyan else Color.White.copy(alpha = 0.1f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("shape_bar_geom_line_${lt.name.lowercase()}")
                                        .clickable(enabled = !shape.locked) {
                                            onUpdateGeometry(null, null, lt, null, null, null, null)
                                        }
                                ) {
                                    Text(
                                        text = lt.label,
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        modifier = Modifier
                                            .padding(vertical = 4.dp)
                                            .wrapContentWidth(Alignment.CenterHorizontally)
                                    )
                                }
                            }
                        }

                        if (shape.kind.supportsCustomPoints || shape.kind == ShapeKind.HEX_RING_BENZENE) {
                            val maxPts = if (shape.kind == ShapeKind.CUSTOM_STAR || shape.kind == ShapeKind.STAR) 36f else 72f
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Sides / Points", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Text("${shape.pointCount}", color = selectionCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Slider(
                                value = shape.pointCount.toFloat().coerceIn(3f, maxPts),
                                onValueChange = { v ->
                                    if (!shape.locked) {
                                        onUpdateGeometry(v.roundToInt().coerceIn(3, maxPts.toInt()), null, null, null, null, null, null)
                                    }
                                },
                                valueRange = 3f..maxPts,
                                modifier = Modifier.testTag("shape_bar_geom_points_slider")
                            )
                        }

                        if (shape.kind.supportsCornerRadius) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Corner Radius", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Text("${(shape.cornerRadiusRatio * 100).roundToInt()}%", color = selectionCyan, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            Slider(
                                value = shape.cornerRadiusRatio,
                                onValueChange = { v ->
                                    if (!shape.locked) onUpdateGeometry(null, v, null, null, null, null, null)
                                },
                                valueRange = 0f..1f,
                                modifier = Modifier.testTag("shape_bar_geom_corner_slider")
                            )
                        }

                        if (shape.kind.isCoordinateSystem) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Origin X", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Text("${(shape.originXRatio * 100).roundToInt()}%", color = selectionCyan, fontSize = 11.sp)
                            }
                            Slider(
                                value = shape.originXRatio,
                                onValueChange = { v ->
                                    if (!shape.locked) onUpdateGeometry(null, null, null, v, null, null, null)
                                },
                                valueRange = 0.08f..0.92f,
                                modifier = Modifier.testTag("shape_bar_geom_origin_x_slider")
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Origin Y", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Text("${(shape.originYRatio * 100).roundToInt()}%", color = selectionCyan, fontSize = 11.sp)
                            }
                            Slider(
                                value = shape.originYRatio,
                                onValueChange = { v ->
                                    if (!shape.locked) onUpdateGeometry(null, null, null, null, v, null, null)
                                },
                                valueRange = 0.08f..0.92f,
                                modifier = Modifier.testTag("shape_bar_geom_origin_y_slider")
                            )
                        }

                        if (shape.kind.category == ShapeCategory.SOLIDS_3D || shape.kind == ShapeKind.COORDINATE_AXIS_3D) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("3D Hidden Edges", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = shape.show3dHiddenEdges,
                                    onCheckedChange = { show ->
                                        if (!shape.locked) onUpdateGeometry(null, null, null, null, null, show, null)
                                    },
                                    modifier = Modifier.testTag("shape_bar_geom_3d_hidden_switch")
                                )
                            }
                        }

                        if (shape.filled) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Fill Opacity", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Text("${(shape.fillOpacity * 100).roundToInt()}%", color = selectionCyan, fontSize = 11.sp)
                            }
                            Slider(
                                value = shape.fillOpacity,
                                onValueChange = { v ->
                                    if (!shape.locked) onUpdateGeometry(null, null, null, null, null, null, v)
                                },
                                valueRange = 0.05f..0.85f,
                                modifier = Modifier.testTag("shape_bar_geom_fill_opacity_slider")
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawTapeItem(tape: CanvasTapeItem, isSelected: Boolean = false) {
    val ex = tape.endX
    val ey = tape.endY
    val baseColor = Color(tape.colorArgb)
    val corner = CornerRadius(6f, 6f)

    val pts = tape.points
    if (pts.size >= 2) {
        val strokePath = Path().apply {
            moveTo(pts[0].x, pts[0].y)
            if (pts.size == 2) {
                lineTo(pts[1].x, pts[1].y)
            } else {
                for (i in 1 until pts.size) {
                    val prev = pts[i - 1]
                    val cur = pts[i]
                    val midX = (prev.x + cur.x) * 0.5f
                    val midY = (prev.y + cur.y) * 0.5f
                    quadraticTo(prev.x, prev.y, midX, midY)
                }
                lineTo(pts.last().x, pts.last().y)
            }
        }
        val ribbonWidth = tape.height.coerceIn(14f, 96f)
        if (tape.isRevealed) {
            drawPath(
                path = strokePath,
                color = baseColor.copy(alpha = 0.18f),
                style = Stroke(
                    width = ribbonWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
        } else {
            val minX = pts.minOf { it.x } - ribbonWidth
            val minY = pts.minOf { it.y } - ribbonWidth
            val maxX = pts.maxOf { it.x } + ribbonWidth
            val maxY = pts.maxOf { it.y } + ribbonWidth
            val layerBounds = Rect(minX, minY, maxX, maxY)
            drawContext.canvas.saveLayer(layerBounds, Paint())
            drawPath(
                path = strokePath,
                color = baseColor,
                style = Stroke(
                    width = ribbonWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )
            when (tape.pattern) {
                TapePattern.SOLID -> Unit
                TapePattern.STRIPES -> {
                    val step = 16f
                    val spanH = (maxY - minY).coerceAtLeast(ribbonWidth)
                    var sx = minX - spanH
                    while (sx < maxX + spanH) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.28f),
                            start = Offset(sx, maxY),
                            end = Offset(sx + spanH, minY),
                            strokeWidth = 4.5f,
                            blendMode = BlendMode.SrcAtop
                        )
                        sx += step
                    }
                }
                TapePattern.DOTS -> {
                    val spacing = 14f
                    var dx = minX + 8f
                    while (dx < maxX - 4f) {
                        var dy = minY + 8f
                        while (dy < maxY - 4f) {
                            drawCircle(
                                color = Color.White.copy(alpha = 0.36f),
                                radius = 2.6f,
                                center = Offset(dx, dy),
                                blendMode = BlendMode.SrcAtop
                            )
                            dy += spacing
                        }
                        dx += spacing
                    }
                }
                TapePattern.GRID -> {
                    val spacing = 14f
                    var gx = minX + spacing
                    while (gx < maxX) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.24f),
                            start = Offset(gx, minY),
                            end = Offset(gx, maxY),
                            strokeWidth = 1.6f,
                            blendMode = BlendMode.SrcAtop
                        )
                        gx += spacing
                    }
                    var gy = minY + spacing
                    while (gy < maxY) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.24f),
                            start = Offset(minX, gy),
                            end = Offset(maxX, gy),
                            strokeWidth = 1.6f,
                            blendMode = BlendMode.SrcAtop
                        )
                        gy += spacing
                    }
                }
            }
            drawContext.canvas.restore()
        }
        if (isSelected) {
            val bounds = InkEngine.tapeBoundingRect(tape)
            drawRoundRect(
                color = ElectricViolet,
                topLeft = Offset(bounds.left - 3f, bounds.top - 3f),
                size = Size(bounds.width + 6f, bounds.height + 6f),
                cornerRadius = CornerRadius(8f, 8f),
                style = Stroke(
                    width = 2.6f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
                )
            )
        }
        return
    }

    fun DrawScope.renderTapeRect(topLeft: Offset, rectSize: Size) {
        if (tape.isRevealed) {
            drawRoundRect(
                color = baseColor.copy(alpha = 0.18f),
                topLeft = topLeft,
                size = rectSize,
                cornerRadius = corner
            )
        } else {
            val clipShapePath = Path().apply {
                addRoundRect(
                    RoundRect(
                        left = topLeft.x,
                        top = topLeft.y,
                        right = topLeft.x + rectSize.width,
                        bottom = topLeft.y + rectSize.height,
                        cornerRadius = corner
                    )
                )
            }
            clipPath(clipShapePath) {
                drawRect(
                    color = baseColor,
                    topLeft = topLeft,
                    size = rectSize
                )
                val l = topLeft.x
                val t = topLeft.y
                val r = l + rectSize.width
                val b = t + rectSize.height
                when (tape.pattern) {
                    TapePattern.SOLID -> {
                        drawLine(
                            color = Color.White.copy(alpha = 0.22f),
                            start = Offset(l, t + 3f),
                            end = Offset(r, t + 3f),
                            strokeWidth = 2f
                        )
                    }
                    TapePattern.STRIPES -> {
                        val step = 16f
                        var sx = l - rectSize.height
                        while (sx < r + rectSize.height) {
                            drawLine(
                                color = Color.White.copy(alpha = 0.28f),
                                start = Offset(sx, b),
                                end = Offset(sx + rectSize.height, t),
                                strokeWidth = 4.5f
                            )
                            sx += step
                        }
                    }
                    TapePattern.DOTS -> {
                        val spacing = 14f
                        var dx = l + 8f
                        while (dx < r - 4f) {
                            var dy = t + 8f
                            while (dy < b - 4f) {
                                drawCircle(
                                    color = Color.White.copy(alpha = 0.36f),
                                    radius = 2.6f,
                                    center = Offset(dx, dy)
                                )
                                dy += spacing
                            }
                            dx += spacing
                        }
                    }
                    TapePattern.GRID -> {
                        val spacing = 14f
                        var gx = l + spacing
                        while (gx < r) {
                            drawLine(
                                color = Color.White.copy(alpha = 0.24f),
                                start = Offset(gx, t),
                                end = Offset(gx, b),
                                strokeWidth = 1.6f
                            )
                            gx += spacing
                        }
                        var gy = t + spacing
                        while (gy < b) {
                            drawLine(
                                color = Color.White.copy(alpha = 0.24f),
                                start = Offset(l, gy),
                                end = Offset(r, gy),
                                strokeWidth = 1.6f
                            )
                            gy += spacing
                        }
                    }
                }
            }
        }
        if (isSelected) {
            drawRoundRect(
                color = ElectricViolet,
                topLeft = topLeft - Offset(3f, 3f),
                size = Size(rectSize.width + 6f, rectSize.height + 6f),
                cornerRadius = CornerRadius(8f, 8f),
                style = Stroke(
                    width = 2.6f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 7f), 0f)
                )
            )
        }
    }

    if (ex != null && ey != null) {
        val dx = ex - tape.x
        val dy = ey - tape.y
        val len = hypot(dx, dy).coerceAtLeast(16f)
        val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        withTransform({
            translate(left = tape.x, top = tape.y)
            rotate(degrees = angleDeg, pivot = Offset.Zero)
        }) {
            renderTapeRect(
                topLeft = Offset(0f, -tape.height * 0.5f),
                rectSize = Size(len, tape.height)
            )
        }
    } else {
        renderTapeRect(
            topLeft = Offset(tape.x, tape.y),
            rectSize = Size(tape.width, tape.height)
        )
    }
}

@Composable
private fun GeometryInstrumentOverlay(
    instrument: GeometryInstrument,
    center: Offset,
    angleDeg: Float,
    compassRadius: Float,
    onMove: (Offset) -> Unit,
    onRotate: (Float) -> Unit,
    onRadiusChange: (Float) -> Unit,
    onStampCompassCircle: () -> Unit,
    onStampRulerLine: () -> Unit,
    onClose: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize()
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(instrument) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        onMove(dragAmount)
                    }
                }
        ) {
            rotate(angleDeg, pivot = center) {
                when (instrument) {
                    GeometryInstrument.RULER -> {
                        val w = 440f
                        val h = 76f
                        val tl = Offset(center.x - w / 2f, center.y - h / 2f)
                        drawRoundRect(
                            color = MidnightNavy.copy(alpha = 0.78f),
                            topLeft = tl,
                            size = Size(w, h),
                            cornerRadius = CornerRadius(10f, 10f)
                        )
                        drawRoundRect(
                            color = CyanSpark,
                            topLeft = tl,
                            size = Size(w, h),
                            cornerRadius = CornerRadius(10f, 10f),
                            style = Stroke(2f)
                        )
                        var x = tl.x + 16f
                        var tick = 0
                        while (x < tl.x + w - 12f) {
                            val len = if (tick % 5 == 0) 24f else 12f
                            drawLine(Color.White, Offset(x, tl.y), Offset(x, tl.y + len), strokeWidth = 2f)
                            x += 16f
                            tick++
                        }
                    }
                    GeometryInstrument.PROTRACTOR -> {
                        val r = 170f
                        drawArc(
                            color = DeepIndigo.copy(alpha = 0.78f),
                            startAngle = 180f,
                            sweepAngle = 180f,
                            useCenter = true,
                            topLeft = Offset(center.x - r, center.y - r),
                            size = Size(r * 2, r * 2)
                        )
                        drawArc(
                            color = SoftViolet,
                            startAngle = 180f,
                            sweepAngle = 180f,
                            useCenter = true,
                            topLeft = Offset(center.x - r, center.y - r),
                            size = Size(r * 2, r * 2),
                            style = Stroke(2.5f)
                        )
                        for (deg in 0..180 step 15) {
                            val rad = Math.toRadians((180 + deg).toDouble())
                            val pOut = Offset(center.x + (r * cos(rad)).toFloat(), center.y + (r * sin(rad)).toFloat())
                            val pIn = Offset(center.x + ((r - 18f) * cos(rad)).toFloat(), center.y + ((r - 18f) * sin(rad)).toFloat())
                            drawLine(Color.White, pIn, pOut, strokeWidth = 2f)
                        }
                    }
                    GeometryInstrument.COMPASS -> {
                        drawCircle(
                            color = ElectricViolet.copy(alpha = 0.14f),
                            radius = compassRadius,
                            center = center
                        )
                        drawCircle(
                            color = ElectricViolet,
                            radius = compassRadius,
                            center = center,
                            style = Stroke(2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                        )
                        drawCircle(color = AmberHighlighter, radius = 9f, center = center)
                        drawLine(CyanSpark, center, Offset(center.x + compassRadius, center.y), strokeWidth = 3f)
                    }
                    GeometryInstrument.SET_SQUARE -> {
                        val path = Path().apply {
                            moveTo(center.x - 140f, center.y + 100f)
                            lineTo(center.x + 140f, center.y + 100f)
                            lineTo(center.x - 140f, center.y - 160f)
                            close()
                        }
                        drawPath(path, MidnightNavy.copy(alpha = 0.72f))
                        drawPath(path, CyanSpark, style = Stroke(2.5f))
                    }
                    GeometryInstrument.NONE -> Unit
                }
            }
        }

        // Controls pill for the active Geometry Instrument
        Surface(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(14.dp),
            shape = RoundedCornerShape(16.dp),
            color = MidnightNavyElevated,
            border = androidx.compose.foundation.BorderStroke(1.dp, SoftViolet.copy(alpha = 0.45f))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    "${instrument.label} (${angleDeg.roundToInt()}°)",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = { onRotate(-15f) }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.RotateLeft, contentDescription = "Rotate left", tint = Color.White, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = { onRotate(15f) }, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.RotateRight, contentDescription = "Rotate right", tint = Color.White, modifier = Modifier.size(18.dp))
                }
                if (instrument == GeometryInstrument.COMPASS) {
                    IconButton(onClick = { onRadiusChange(compassRadius - 20f) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease radius", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = { onRadiusChange(compassRadius + 20f) }, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase radius", tint = Color.White, modifier = Modifier.size(18.dp))
                    }
                    FilledTonalButton(onClick = onStampCompassCircle, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                        Text("Draw Circle", fontSize = 11.sp)
                    }
                } else if (instrument == GeometryInstrument.RULER) {
                    FilledTonalButton(onClick = onStampRulerLine, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                        Text("Trace Edge", fontSize = 11.sp)
                    }
                }
                IconButton(onClick = onClose, modifier = Modifier.size(34.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close geometry tool", tint = RosePdf, modifier = Modifier.size(18.dp))
                }
            }
        }
    }
}

@Composable
private fun SmartLassoSelectionOverlay(
    state: AnnotationUiState,
    docBounds: Rect,
    pageTopY: Float,
    scale: Float,
    panOffset: Offset,
    canvasSize: IntSize,
    isSelectionLocked: Boolean,
    isSelectionGrouped: Boolean,
    onRecordUndo: () -> Unit,
    onMoveSelection: (dx: Float, dy: Float) -> Unit,
    onMoveEnd: () -> Unit = {},
    onResizeSelection: (origBounds: Rect, newBounds: Rect) -> Unit,
    onRotateSelection: (deltaDeg: Float, pivotDoc: Offset) -> Unit,
    onUpdateColor: (Long) -> Unit,
    onUpdateOpacity: (Float) -> Unit,
    onUpdateStrokeWidth: (Float) -> Unit,
    onDuplicate: () -> Unit,
    onToTextOcr: () -> Unit,
    onToggleLock: () -> Unit,
    onDelete: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onFlipVertical: () -> Unit,
    onBringToFront: () -> Unit,
    onSendToBack: () -> Unit,
    onToggleKeepAspectRatio: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onToggleGroup: () -> Unit,
    onTakeScreenshot: () -> Unit
) {
    val density = LocalDensity.current
    var showStylePopover by remember { mutableStateOf(false) }
    var showMoreMenu by remember { mutableStateOf(false) }
    var liveOpacity by remember(
        state.lassoSelectedStrokeIds,
        state.lassoSelectedShapeIds,
        state.lassoSelectedTextBoxIds,
        state.lassoSelectedImageIds,
        state.lassoSelectedTapeIds
    ) { mutableFloatStateOf(1f) }
    var liveThickness by remember(
        state.lassoSelectedStrokeIds,
        state.lassoSelectedShapeIds,
        state.lassoSelectedTextBoxIds,
        state.lassoSelectedImageIds,
        state.lassoSelectedTapeIds
    ) { mutableFloatStateOf(5f) }

    fun docToScreen(dx: Float, dy: Float): Offset = Offset(
        x = dx * scale + panOffset.x,
        y = (pageTopY + dy) * scale + panOffset.y
    )

    val tl = docToScreen(docBounds.left, docBounds.top)
    val br = docToScreen(docBounds.right, docBounds.bottom)
    val sLeft = minOf(tl.x, br.x)
    val sTop = minOf(tl.y, br.y)
    val sRight = maxOf(tl.x, br.x)
    val sBottom = maxOf(tl.y, br.y)
    val sWidthPx = (sRight - sLeft).coerceAtLeast(32f)
    val sHeightPx = (sBottom - sTop).coerceAtLeast(32f)
    val midX = (sLeft + sRight) * 0.5f
    val midY = (sTop + sBottom) * 0.5f
    val boxCenterScreen = Offset(midX, midY)

    val latestBounds by rememberUpdatedState(docBounds)
    val latestScale by rememberUpdatedState(scale)
    val latestKeepRatio by rememberUpdatedState(state.lassoKeepAspectRatio)
    val latestLocked by rememberUpdatedState(isSelectionLocked)
    val latestBoxCenterScreen by rememberUpdatedState(boxCenterScreen)

    val handleVisualDp = 14.dp
    val handleHitDp = 36.dp
    val handleHitHalfPx = with(density) { (handleHitDp / 2).toPx() }
    val rotOffsetPx = with(density) { 28.dp.toPx() }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Multi-Object Bounding Box Body (Dashed Violet/Cyan border + Drag-to-Move)
        Box(
            modifier = Modifier
                .offset { IntOffset(sLeft.roundToInt(), sTop.roundToInt()) }
                .size(
                    width = with(density) { sWidthPx.toDp() },
                    height = with(density) { sHeightPx.toDp() }
                )
                .testTag("lasso_selected_box")
                .pointerInput(state.lassoSelectionPageIndex, state.totalLassoSelectedCount) {
                    detectDragGestures(
                        onDragStart = {
                            if (!latestLocked) onRecordUndo()
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            if (!latestLocked) {
                                val sc = latestScale.coerceAtLeast(0.1f)
                                onMoveSelection(dragAmount.x / sc, dragAmount.y / sc)
                            }
                        },
                        onDragEnd = {
                            if (!latestLocked) onMoveEnd()
                        },
                        onDragCancel = {
                            if (!latestLocked) onMoveEnd()
                        }
                    )
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(
                    color = ElectricViolet.copy(alpha = 0.05f),
                    topLeft = Offset.Zero,
                    size = size
                )
                drawRect(
                    color = if (isSelectionLocked) AmberHighlighter else CyanSpark,
                    topLeft = Offset.Zero,
                    size = size,
                    style = Stroke(
                        width = 2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
                    )
                )
            }
            if (isSelectionLocked) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(20.dp)
                        .clip(CircleShape)
                        .background(AmberHighlighter)
                        .testTag("lasso_locked_badge"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lock,
                        contentDescription = "Selection is locked",
                        tint = Color(0xFF0F1123),
                        modifier = Modifier.size(12.dp)
                    )
                }
            }
        }

        // 2. Top Rotation Handle + Stem Connector
        val rotHandleScreen = Offset(midX, sTop - rotOffsetPx)
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawLine(
                color = CyanSpark.copy(alpha = 0.85f),
                start = Offset(midX, sTop),
                end = rotHandleScreen,
                strokeWidth = 2.dp.toPx()
            )
        }
        Box(
            modifier = Modifier
                .offset {
                    IntOffset(
                        (rotHandleScreen.x - handleHitHalfPx).roundToInt(),
                        (rotHandleScreen.y - handleHitHalfPx).roundToInt()
                    )
                }
                .size(handleHitDp)
                .testTag("lasso_rotate_handle")
                .pointerInput(state.lassoSelectionPageIndex, state.totalLassoSelectedCount) {
                    var fingerGlobalPos = Offset.Zero
                    detectDragGestures(
                        onDragStart = {
                            if (!latestLocked) onRecordUndo()
                            fingerGlobalPos = Offset(midX, sTop - rotOffsetPx)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            if (latestLocked) return@detectDragGestures
                            val cScreen = latestBoxCenterScreen
                            val prevPos = fingerGlobalPos
                            val nextPos = prevPos + dragAmount
                            fingerGlobalPos = nextPos
                            val aPrev = atan2(prevPos.y - cScreen.y, prevPos.x - cScreen.x)
                            val aNext = atan2(nextPos.y - cScreen.y, nextPos.x - cScreen.x)
                            var dDeg = ((aNext - aPrev) * (180.0 / PI)).toFloat()
                            while (dDeg > 180f) dDeg -= 360f
                            while (dDeg < -180f) dDeg += 360f
                            onRotateSelection(dDeg, latestBounds.center)
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(24.dp)
                    .shadow(4.dp, CircleShape)
                    .clip(CircleShape)
                    .background(Color(0xFF0F1123))
                    .border(1.5.dp, CyanSpark, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Rotate selection",
                    tint = Color.White,
                    modifier = Modifier.size(14.dp)
                )
            }
        }

        // 3. 8 Circular Resize Handles (>= 28.dp touch target)
        val handles = listOf(
            "tl" to Offset(sLeft, sTop),
            "t" to Offset(midX, sTop),
            "tr" to Offset(sRight, sTop),
            "r" to Offset(sRight, midY),
            "br" to Offset(sRight, sBottom),
            "b" to Offset(midX, sBottom),
            "bl" to Offset(sLeft, sBottom),
            "l" to Offset(sLeft, midY)
        )
        handles.forEach { (key, pos) ->
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (pos.x - handleHitHalfPx).roundToInt(),
                            (pos.y - handleHitHalfPx).roundToInt()
                        )
                    }
                    .size(handleHitDp)
                    .testTag("lasso_handle_$key")
                    .pointerInput(key, state.lassoSelectionPageIndex, state.totalLassoSelectedCount) {
                        detectDragGestures(
                            onDragStart = {
                                if (!latestLocked) onRecordUndo()
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                if (latestLocked) return@detectDragGestures
                                val sc = latestScale.coerceAtLeast(0.1f)
                                val dx = dragAmount.x / sc
                                val dy = dragAmount.y / sc
                                val cur = latestBounds
                                val minSize = 24f
                                val isCorner = key == "tl" || key == "tr" || key == "br" || key == "bl"
                                if (latestKeepRatio && isCorner && cur.height > 12f) {
                                    val ratio = (cur.width / cur.height).coerceIn(0.15f, 8f)
                                    val signX = if ("l" in key) -1f else 1f
                                    val signY = if ("t" in key) -1f else 1f
                                    val rawW = (cur.width + dx * signX).coerceAtLeast(minSize)
                                    val rawH = (cur.height + dy * signY).coerceAtLeast(minSize)
                                    val (newW, newH) = if (abs(dx) >= abs(dy) * ratio) {
                                        rawW to (rawW / ratio).coerceAtLeast(minSize)
                                    } else {
                                        (rawH * ratio).coerceAtLeast(minSize) to rawH
                                    }
                                    val nl = if ("l" in key) cur.right - newW else cur.left
                                    val nr = if ("l" in key) cur.right else cur.left + newW
                                    val nt = if ("t" in key) cur.bottom - newH else cur.top
                                    val nb = if ("t" in key) cur.bottom else cur.top + newH
                                    onResizeSelection(cur, Rect(nl, nt, nr, nb))
                                } else {
                                    var nl = cur.left
                                    var nt = cur.top
                                    var nr = cur.right
                                    var nb = cur.bottom
                                    if ("l" in key) nl = minOf(nl + dx, nr - minSize)
                                    if ("r" in key) nr = maxOf(nr + dx, nl + minSize)
                                    if ("t" in key) nt = minOf(nt + dy, nb - minSize)
                                    if ("b" in key) nb = maxOf(nb + dy, nt + minSize)
                                    onResizeSelection(cur, Rect(nl, nt, nr, nb))
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(handleVisualDp)
                        .clip(CircleShape)
                        .background(Color.White)
                        .border(2.dp, if (isSelectionLocked) AmberHighlighter else CyanSpark, CircleShape)
                )
            }
        }

        // 4. Floating Capsule Selection Toolbar directly above bounding box
        val capsuleWidthDp = 318.dp
        val capsuleWidthPx = with(density) { capsuleWidthDp.toPx() }
        val edgeMarginPx = with(density) { 10.dp.toPx() }
        val topReservePx = with(density) { 58.dp.toPx() }
        val clampedX = (midX - capsuleWidthPx * 0.5f).coerceIn(
            edgeMarginPx,
            (canvasSize.width - capsuleWidthPx - edgeMarginPx).coerceAtLeast(edgeMarginPx)
        )
        val extraClearancePx = with(density) { if (showStylePopover) 172.dp.toPx() else 84.dp.toPx() }
        val candidateAboveY = sTop - extraClearancePx
        val capsuleY = if (candidateAboveY >= topReservePx) {
            candidateAboveY
        } else {
            (sBottom + with(density) { 14.dp.toPx() })
                .coerceAtMost((canvasSize.height - with(density) { 80.dp.toPx() }).coerceAtLeast(topReservePx))
        }

        Column(
            modifier = Modifier
                .offset { IntOffset(clampedX.roundToInt(), capsuleY.roundToInt()) }
                .testTag("floating_lasso_toolbar"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF0F1123).copy(alpha = 0.95f),
                shadowElevation = 12.dp,
                border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.55f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    // Color / Fill Style button
                    IconButton(
                        onClick = {
                            showStylePopover = !showStylePopover
                            showMoreMenu = false
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("lasso_bar_color")
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(state.activeColorArgb))
                                .border(1.5.dp, Color.White, CircleShape)
                        )
                    }

                    // Duplicate
                    IconButton(
                        onClick = onDuplicate,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("lasso_bar_duplicate")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Duplicate selection",
                            tint = Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    // To Text (OCR)
                    IconButton(
                        onClick = {
                            showStylePopover = false
                            showMoreMenu = false
                            onToTextOcr()
                        },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("lasso_bar_to_text")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.TextFields,
                            contentDescription = "Convert handwriting to text",
                            tint = CyanSpark,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Lock / Unlock
                    IconButton(
                        onClick = onToggleLock,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("lasso_bar_lock")
                    ) {
                        Icon(
                            imageVector = if (isSelectionLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = if (isSelectionLocked) "Unlock selection" else "Lock selection",
                            tint = if (isSelectionLocked) AmberHighlighter else Color.White,
                            modifier = Modifier.size(19.dp)
                        )
                    }

                    // Delete
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("lasso_bar_delete")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete selection",
                            tint = RosePdf,
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Overflow More Menu (⋮)
                    Box {
                        IconButton(
                            onClick = {
                                showMoreMenu = !showMoreMenu
                                showStylePopover = false
                            },
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("lasso_bar_more")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.MoreVert,
                                contentDescription = "More selection actions",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        DropdownMenu(
                            expanded = showMoreMenu,
                            onDismissRequest = { showMoreMenu = false },
                            containerColor = Color(0xFF0F1123),
                            modifier = Modifier
                                .widthIn(min = 236.dp)
                                .border(1.dp, ElectricViolet.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                .testTag("lasso_more_menu")
                        ) {
                            // Top 4-Icon Action Row: Flip H | Flip V | Front | Back
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                IconButton(
                                    onClick = { showMoreMenu = false; onFlipHorizontal() },
                                    modifier = Modifier.size(40.dp).testTag("lasso_more_flip_h")
                                ) {
                                    Icon(Icons.Rounded.Flip, contentDescription = "Flip horizontal", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = { showMoreMenu = false; onFlipVertical() },
                                    modifier = Modifier.size(40.dp).testTag("lasso_more_flip_v")
                                ) {
                                    Icon(Icons.Rounded.SwapVert, contentDescription = "Flip vertical", tint = Color.White, modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = { showMoreMenu = false; onBringToFront() },
                                    modifier = Modifier.size(40.dp).testTag("lasso_more_front")
                                ) {
                                    Icon(Icons.Rounded.FlipToFront, contentDescription = "Bring to front", tint = CyanSpark, modifier = Modifier.size(20.dp))
                                }
                                IconButton(
                                    onClick = { showMoreMenu = false; onSendToBack() },
                                    modifier = Modifier.size(40.dp).testTag("lasso_more_back")
                                ) {
                                    Icon(Icons.Rounded.FlipToBack, contentDescription = "Send to back", tint = SoftViolet, modifier = Modifier.size(20.dp))
                                }
                            }

                            HorizontalDivider(color = IndigoBorder.copy(alpha = 0.4f))

                            DropdownMenuItem(
                                text = { Text("Keep Aspect Ratio", color = Color.White, fontSize = 13.sp) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = if (state.lassoKeepAspectRatio) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                        contentDescription = null,
                                        tint = if (state.lassoKeepAspectRatio) CyanSpark else Color.White.copy(alpha = 0.7f)
                                    )
                                },
                                onClick = { onToggleKeepAspectRatio() },
                                modifier = Modifier.testTag("lasso_more_aspect_ratio")
                            )

                            DropdownMenuItem(
                                text = { Text("Copy", color = Color.White, fontSize = 13.sp) },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = Color.White) },
                                onClick = { showMoreMenu = false; onCopy() },
                                modifier = Modifier.testTag("lasso_more_copy")
                            )

                            DropdownMenuItem(
                                text = { Text("Cut", color = Color.White, fontSize = 13.sp) },
                                leadingIcon = { Icon(Icons.Rounded.ContentCut, contentDescription = null, tint = Color.White) },
                                onClick = { showMoreMenu = false; onCut() },
                                modifier = Modifier.testTag("lasso_more_cut")
                            )

                            DropdownMenuItem(
                                text = {
                                    Text(
                                        if (isSelectionLocked) "Unlock Selection" else "Lock Selection",
                                        color = Color.White,
                                        fontSize = 13.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (isSelectionLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                        contentDescription = null,
                                        tint = AmberHighlighter
                                    )
                                },
                                onClick = { showMoreMenu = false; onToggleLock() },
                                modifier = Modifier.testTag("lasso_more_lock")
                            )

                            DropdownMenuItem(
                                enabled = state.totalLassoSelectedCount >= 2 || isSelectionGrouped,
                                text = {
                                    Text(
                                        if (isSelectionGrouped) "Ungroup Objects" else "Group Objects",
                                        color = if (state.totalLassoSelectedCount >= 2 || isSelectionGrouped) Color.White else Color.White.copy(alpha = 0.4f),
                                        fontSize = 13.sp
                                    )
                                },
                                leadingIcon = {
                                    Icon(
                                        if (isSelectionGrouped) Icons.Rounded.LayersClear else Icons.Rounded.Workspaces,
                                        contentDescription = null,
                                        tint = SoftViolet
                                    )
                                },
                                onClick = { showMoreMenu = false; onToggleGroup() },
                                modifier = Modifier.testTag("lasso_more_group")
                            )

                            DropdownMenuItem(
                                text = { Text("Take Screenshot", color = CyanSpark, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) },
                                leadingIcon = { Icon(Icons.Rounded.Screenshot, contentDescription = null, tint = CyanSpark) },
                                onClick = { showMoreMenu = false; onTakeScreenshot() },
                                modifier = Modifier.testTag("lasso_more_screenshot")
                            )
                        }
                    }
                }
            }

            // Inline Color / Opacity / Thickness Sub-Popover
            if (showStylePopover) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFF0F1123).copy(alpha = 0.96f),
                    shadowElevation = 10.dp,
                    border = BorderStroke(1.dp, CyanSpark.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .width(272.dp)
                        .testTag("lasso_style_popover")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val swatches = (state.activeToolbarColors.ifEmpty { PresetColors } +
                            listOf(0xFF06B6D4L, 0xFFEF4444L, 0xFF10B981L)).distinct().take(7)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            swatches.forEachIndexed { idx, argb ->
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .clip(CircleShape)
                                        .background(Color(argb))
                                        .border(1.5.dp, Color.White.copy(alpha = 0.7f), CircleShape)
                                        .testTag("lasso_style_swatch_$idx")
                                        .clickable { onUpdateColor(argb) }
                                )
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Opacity", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, modifier = Modifier.width(56.dp))
                            Slider(
                                value = liveOpacity,
                                onValueChange = {
                                    liveOpacity = it
                                    onUpdateOpacity(it)
                                },
                                valueRange = 0.15f..1f,
                                modifier = Modifier.weight(1f).testTag("lasso_style_opacity_slider")
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Width", color = Color.White.copy(alpha = 0.8f), fontSize = 11.sp, modifier = Modifier.width(56.dp))
                            Slider(
                                value = liveThickness,
                                onValueChange = {
                                    liveThickness = it
                                    onUpdateStrokeWidth(it)
                                },
                                valueRange = 1.5f..18f,
                                modifier = Modifier.weight(1f).testTag("lasso_style_thickness_slider")
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun renderPageRegionToBitmap(
    layout: PageLayoutInfo,
    regionDoc: Rect,
    includeBackground: Boolean,
    ocrBackdrop: Boolean,
    bitmapCache: Map<String, ImageBitmap>,
    density: Density,
    selectedOnlyIds: Triple<Set<String>, Set<String>, Set<String>>? = null
): Bitmap? {
    val page = layout.page
    val srcW = regionDoc.width.coerceAtLeast(32f)
    val srcH = regionDoc.height.coerceAtLeast(32f)
    val maxDim = 1280f
    val outScale = (maxDim / maxOf(srcW, srcH)).coerceIn(0.4f, 2.0f)
    val outW = (srcW * outScale).roundToInt().coerceIn(64, 1600)
    val outH = (srcH * outScale).roundToInt().coerceIn(64, 1600)

    return runCatching {
        val bmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val composeCanvas = androidx.compose.ui.graphics.Canvas(android.graphics.Canvas(bmp))
        val drawScope = CanvasDrawScope()
        drawScope.draw(
            density = density,
            layoutDirection = LayoutDirection.Ltr,
            canvas = composeCanvas,
            size = Size(outW.toFloat(), outH.toFloat())
        ) {
            if (ocrBackdrop) {
                val bg = if (isPaperColorDark(page.backgroundColorArgb)) Color(page.backgroundColorArgb) else Color.White
                drawRect(color = bg, topLeft = Offset.Zero, size = size)
            }
            withTransform({
                scale(scaleX = outScale, scaleY = outScale, pivot = Offset.Zero)
                translate(left = -regionDoc.left, top = -regionDoc.top)
            }) {
                val isDarkPaper = isPaperColorDark(page.backgroundColorArgb)
                if (includeBackground) {
                    drawRect(
                        color = Color(page.backgroundColorArgb),
                        topLeft = Offset.Zero,
                        size = Size(layout.width, layout.height)
                    )
                    val marginGeometry = computePageMarginGeometry(layout.width, layout.height, page)
                    if (page.marginStyle != MarginStyle.NONE) {
                        drawExpandedPageMarginZones(
                            geometry = marginGeometry,
                            pattern = page.marginPattern,
                            density = page.templateDensity,
                            lineWidth = page.templateLineWidth,
                            isDarkPaper = isDarkPaper
                        )
                    }
                    val cRect = marginGeometry.contentRect
                    val bgBmp = page.backgroundImagePath?.let { path ->
                        bitmapCache[path] ?: runCatching {
                            if (File(path).exists()) BitmapFactory.decodeFile(path)?.asImageBitmap() else null
                        }.getOrNull()
                    }
                    if (bgBmp != null) {
                        drawImage(
                            image = bgBmp,
                            dstOffset = IntOffset(cRect.left.roundToInt(), cRect.top.roundToInt()),
                            dstSize = IntSize(
                                cRect.width.roundToInt().coerceAtLeast(16),
                                cRect.height.roundToInt().coerceAtLeast(16)
                            )
                        )
                    }
                    val mLeft = maxOf(cRect.left, layout.width * page.marginLeftRatio)
                    val mTop = maxOf(cRect.top, layout.height * page.marginTopRatio)
                    val mRight = minOf(cRect.right, layout.width * (1f - page.marginRightRatio)).coerceAtLeast(mLeft + 24f)
                    val mBottom = minOf(cRect.bottom, layout.height * (1f - page.marginBottomRatio)).coerceAtLeast(mTop + 24f)
                    clipRect(left = cRect.left, top = cRect.top, right = cRect.right, bottom = cRect.bottom) {
                        drawPaperTemplatePattern(
                            template = page.template,
                            backgroundColorArgb = page.backgroundColorArgb,
                            marginLeft = mLeft,
                            marginTop = mTop,
                            marginRight = mRight,
                            marginBottom = mBottom,
                            density = page.templateDensity,
                            lineWidth = page.templateLineWidth,
                            isThumbnail = false
                        )
                    }
                    if (page.marginStyle != MarginStyle.NONE) {
                        drawExpandedPageMarginDividers(
                            geometry = marginGeometry,
                            style = page.marginStyle,
                            lineWidth = page.templateLineWidth,
                            isDarkPaper = isDarkPaper
                        )
                    }
                }

                // Draw Images inside region
                if (!ocrBackdrop) {
                    page.images.forEach { img ->
                        val imgBmp = runCatching {
                            if (File(img.uriString).exists()) BitmapFactory.decodeFile(img.uriString)?.asImageBitmap() else null
                        }.getOrNull()
                        if (imgBmp != null) {
                            withTransform({
                                rotate(img.rotationDeg, pivot = Offset(img.x + img.width * 0.5f, img.y + img.height * 0.5f))
                                scale(
                                    scaleX = if (img.flipH) -1f else 1f,
                                    scaleY = if (img.flipV) -1f else 1f,
                                    pivot = Offset(img.x + img.width * 0.5f, img.y + img.height * 0.5f)
                                )
                            }) {
                                drawImage(
                                    image = imgBmp,
                                    dstOffset = IntOffset(img.x.roundToInt(), img.y.roundToInt()),
                                    dstSize = IntSize(img.width.roundToInt().coerceAtLeast(8), img.height.roundToInt().coerceAtLeast(8))
                                )
                            }
                        }
                    }
                }

                // Shapes
                val targetShapes = selectedOnlyIds?.second?.let { ids -> page.shapes.filter { it.id in ids } } ?: page.shapes
                targetShapes.forEach { InkEngine.drawCanvasShape(this, it) }

                // Strokes (highlighter first, then ink)
                val targetStrokes = selectedOnlyIds?.first?.let { ids -> page.strokes.filter { it.id in ids } } ?: page.strokes
                targetStrokes.filter { it.isHighlighter }.forEach { st ->
                    InkEngine.drawStyledCanvasStroke(drawScope = this, stroke = st, isSelected = false)
                }
                targetStrokes.filterNot { it.isHighlighter }.forEach { st ->
                    InkEngine.drawStyledCanvasStroke(drawScope = this, stroke = st, isSelected = false)
                }

                // Tapes
                if (!ocrBackdrop) {
                    page.tapes.forEach { drawTapeItem(it, isSelected = false) }
                }

                // TextBoxes rendered via StaticLayout onto native canvas
                val targetTextBoxes = selectedOnlyIds?.third?.let { ids -> page.textBoxes.filter { it.id in ids } } ?: page.textBoxes
                targetTextBoxes.forEach { tb ->
                    val native = drawContext.canvas.nativeCanvas
                    val tp = TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color(tb.colorArgb).copy(alpha = tb.opacity.coerceIn(0.15f, 1f)).toArgb()
                        textSize = tb.fontSizeSp * 2.4f
                        isFakeBoldText = tb.bold
                    }
                    val layoutW = tb.width.roundToInt().coerceIn(100, 680)
                    val sl = StaticLayout.Builder
                        .obtain(tb.text, 0, tb.text.length, tp, layoutW)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .build()
                    native.save()
                    native.translate(tb.x + 12f, tb.y + 8f)
                    native.rotate(tb.rotationDeg)
                    sl.draw(native)
                    native.restore()
                }
            }
        }
        bmp
    }.getOrNull()
}

