package com.example.ui.annotation

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.FileOutputStream
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.*
import com.example.data.remote.AiAssistantUiState
import com.example.data.remote.AiStudyAction
import com.example.ui.common.StyleXSettingsBody
import com.example.ui.common.drawPaperTemplatePattern
import com.example.ui.common.isPaperColorDark
import com.example.ui.theme.*
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun WorkspacePanelOverlay(
    state: AnnotationUiState,
    viewModel: AnnotationViewModel,
    onImportFiles: () -> Unit,
    modifier: Modifier = Modifier
) {
    when (state.activePanel) {
        WorkspacePanel.NONE -> Unit
        WorkspacePanel.MORE_MENU -> {
            MoreMenuPanel(
                onQuickSwitch = { viewModel.openPanel(WorkspacePanel.QUICK_SWITCH) },
                onPages = { viewModel.openPanel(WorkspacePanel.PAGES_MANAGER) },
                onTemplates = { viewModel.openPanel(WorkspacePanel.TEMPLATES_PICKER) },
                onImportFiles = onImportFiles,
                onPageMargins = { viewModel.openPanel(WorkspacePanel.PAGE_MARGINS) },
                onSettings = { viewModel.openPanel(WorkspacePanel.SETTINGS) },
                onUpgradePremium = { viewModel.openPanel(WorkspacePanel.PREMIUM_UPSELL) },
                modifier = modifier
            )
        }
        WorkspacePanel.PEN_SETTINGS -> PenStudioPanel(
            state = state,
            viewModel = viewModel,
            onDismiss = { viewModel.closePanel() },
            onOpenColorPicker = { viewModel.openPanel(WorkspacePanel.COLOR_PICKER) },
            modifier = modifier
        )
        WorkspacePanel.HIGHLIGHTER_SETTINGS -> HighlighterStudioPopover(
            state = state,
            viewModel = viewModel,
            modifier = modifier
        )
        WorkspacePanel.ERASER_SETTINGS -> EraserStudioPopover(
            state = state,
            viewModel = viewModel,
            modifier = modifier
        )
        WorkspacePanel.TAPE_SETTINGS -> StyleXTapeStudioPopover(
            state = state,
            viewModel = viewModel,
            onOpenColorPicker = { viewModel.openPanel(WorkspacePanel.COLOR_PICKER) },
            modifier = modifier
        )
        WorkspacePanel.LASSO_SETTINGS -> LassoSettingsPopover(
            state = state,
            viewModel = viewModel,
            modifier = modifier
        )
        WorkspacePanel.SHAPES_PICKER -> ShapeStudioPopover(
            state = state,
            viewModel = viewModel,
            modifier = modifier
        )
        WorkspacePanel.TEXT_FORMAT -> FloatingToolPopover(title = "Text Formatting", onDismiss = { viewModel.closePanel() }, modifier = modifier) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextFontChoice.entries.forEach { font ->
                    FilterChip(
                        selected = state.textFontChoice == font,
                        onClick = { viewModel.updateTextFormatting(fontChoice = font) },
                        label = { Text(font.label, fontSize = 11.sp) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Text("Font Size ${state.textFontSizeSp.toInt()}sp", color = Color.White, fontSize = 12.sp)
            Slider(value = state.textFontSizeSp, onValueChange = { viewModel.updateTextFormatting(sizeSp = it) }, valueRange = 12f..36f)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = state.textBold, onClick = { viewModel.updateTextFormatting(bold = !state.textBold) }, label = { Text("B", fontWeight = FontWeight.Bold) })
                FilterChip(selected = state.textItalic, onClick = { viewModel.updateTextFormatting(italic = !state.textItalic) }, label = { Text("I") })
                FilterChip(selected = state.textUnderline, onClick = { viewModel.updateTextFormatting(underline = !state.textUnderline) }, label = { Text("U") })
                FilterChip(selected = state.textStrikethrough, onClick = { viewModel.updateTextFormatting(strikethrough = !state.textStrikethrough) }, label = { Text("S") })
            }
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextAlignMode.entries.forEach { align ->
                    FilterChip(
                        selected = state.textAlignment == align,
                        onClick = { viewModel.updateTextFormatting(alignment = align) },
                        label = { Text(align.label, fontSize = 11.sp) }
                    )
                }
            }
        }
        WorkspacePanel.GEOMETRY_BOX -> FloatingToolPopover(title = "Geometry Box", onDismiss = { viewModel.closePanel() }, modifier = modifier) {
            Text("Select a mathematical instrument overlay:", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
            Spacer(Modifier.height(8.dp))
            listOf(
                GeometryInstrument.RULER,
                GeometryInstrument.PROTRACTOR,
                GeometryInstrument.COMPASS,
                GeometryInstrument.SET_SQUARE
            ).forEach { inst ->
                val active = state.geometryInstrument == inst
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clickable { viewModel.setGeometryInstrument(inst) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (active) ElectricViolet else DeepIndigo
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Rounded.Straighten, contentDescription = null, tint = CyanSpark, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(inst.label, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    }
                }
            }
        }
        WorkspacePanel.LASER_SETTINGS -> LaserPresentationStudioPopover(
            state = state,
            viewModel = viewModel,
            modifier = modifier
        )
        WorkspacePanel.TIMER -> TimerPopover(state = state, viewModel = viewModel, modifier = modifier)
        WorkspacePanel.AUDIO_RECORDER -> AudioRecorderPopover(state = state, viewModel = viewModel, modifier = modifier)
        WorkspacePanel.CALCULATOR -> ScientificCalculatorPopover(state = state, viewModel = viewModel, modifier = modifier)
        WorkspacePanel.TABLE_EDITOR -> TableEditorPopover(state = state, viewModel = viewModel, modifier = modifier)
        WorkspacePanel.VIDEO_BOOKMARKS -> VideoBookmarksPopover(state = state, viewModel = viewModel, modifier = modifier)
        WorkspacePanel.CLIPBOARD_STORER -> ClipboardStorerPopover(state = state, viewModel = viewModel, modifier = modifier)
        WorkspacePanel.AI_ASSISTANT -> AiAssistantPopover(state = state, viewModel = viewModel, modifier = modifier)
        WorkspacePanel.QUICK_SWITCH -> QuickSwitchPopover(state = state, viewModel = viewModel, modifier = modifier)
        WorkspacePanel.PAGES_MANAGER -> PagesManagerPopover(state = state, viewModel = viewModel, modifier = modifier)
        WorkspacePanel.TEMPLATES_PICKER -> Unit
        WorkspacePanel.SETTINGS -> WorkspaceSettingsPopover(state = state, viewModel = viewModel, modifier = modifier)
        WorkspacePanel.PREMIUM_UPSELL -> PremiumUpsellPopover(state = state, viewModel = viewModel, modifier = modifier)
        WorkspacePanel.THICKNESS_CUSTOMIZER -> ThicknessCustomizerPopover(state = state, viewModel = viewModel, modifier = modifier)
        WorkspacePanel.COLOR_PICKER -> {
            val selectedSh = state.selectedShapeId?.let { id ->
                state.activePage?.shapes?.firstOrNull { it.id == id }
            }
            val initialColor = when (state.colorPickerTarget) {
                ColorPickerTarget.SHAPE_FILL -> {
                    selectedSh?.fillColorArgb?.takeIf { (it ushr 24) > 0L }
                        ?: selectedSh?.colorArgb
                        ?: state.activeColorArgb
                }
                ColorPickerTarget.SHAPE_BORDER -> selectedSh?.colorArgb ?: state.activeColorArgb
                ColorPickerTarget.LASER_COLOR -> state.laserColorArgb
                ColorPickerTarget.ACTIVE_TOOL -> if (state.activeTool == ToolType.TAPE) state.tapeColorArgb else state.activeColorArgb
            }
            StyleXColorPickerDialog(
                initialColorArgb = initialColor,
                favouriteColors = state.settings.favouriteColors,
                recentColors = state.settings.recentColors,
                favouriteCollectionIds = state.settings.favouriteCollectionIds,
                activeCollectionIdInitial = state.activeColourCollectionId,
                onToggleFavourite = { viewModel.toggleFavouriteColor(it) },
                onToggleFavouriteCollection = { viewModel.toggleFavouriteCollection(it) },
                onClearRecent = { viewModel.clearRecentColors() },
                onSelectColor = { viewModel.applyPickedColor(it) },
                onSelectCollection = { id, colors, swatch ->
                    if (state.colorPickerTarget == ColorPickerTarget.LASER_COLOR) {
                        viewModel.applyPickedColor(swatch)
                    } else {
                        viewModel.applyColourCollection(id, colors, swatch)
                        if (state.colorPickerTarget == ColorPickerTarget.SHAPE_BORDER ||
                            state.colorPickerTarget == ColorPickerTarget.SHAPE_FILL
                        ) {
                            viewModel.applyPickedColor(swatch)
                        }
                    }
                },
                onDismiss = { viewModel.closeColorPicker() },
                modifier = modifier
            )
        }
        WorkspacePanel.PAGE_MARGINS -> PageMarginAdjustmentPopover(state = state, viewModel = viewModel, modifier = modifier)
    }
}

@Composable
private fun FloatingToolPopover(
    title: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    widthDp: Int = 320,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier
            .widthIn(min = 280.dp, max = widthDp.dp)
            .padding(horizontal = 10.dp)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Main).changes.forEach { it.consume() }
                    }
                }
            },
        shape = RoundedCornerShape(20.dp),
        color = MidnightNavyElevated,
        shadowElevation = 18.dp,
        border = BorderStroke(1.dp, VioletGlow.copy(alpha = 0.45f))
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Rounded.Close, contentDescription = "Close panel", tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                }
            }
            HorizontalDivider(color = IndigoBorder, modifier = Modifier.padding(vertical = 8.dp))
            content()
        }
    }
}

@Composable
fun HighlighterStudioPopover(
    state: AnnotationUiState,
    viewModel: AnnotationViewModel,
    modifier: Modifier = Modifier
) {
    val activeColor = Color(state.activeColorArgb).copy(alpha = state.highlighterOpacity.coerceIn(0.15f, 0.75f))
    val previewStrokeWidth = (state.activeThickness * 2.1f).coerceIn(8f, 34f)
    FloatingToolPopover(
        title = "Highlighter Studio",
        onDismiss = { viewModel.closePanel() },
        modifier = modifier,
        widthDp = 315
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .testTag("highlighter_studio_popover"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Live Tip & Opacity Preview Bar
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF171A34),
                border = BorderStroke(1.dp, IndigoBorder.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(44.dp)
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    val midY = size.height / 2f
                    val cap = if (state.highlighterTip == HighlighterTip.ROUND) StrokeCap.Round else StrokeCap.Butt
                    if (state.highlighterStraightMode == HighlighterStraightMode.NEVER) {
                        val path = Path().apply {
                            moveTo(0f, midY + 4f)
                            cubicTo(size.width * 0.28f, midY - 10f, size.width * 0.65f, midY + 10f, size.width, midY - 3f)
                        }
                        drawPath(
                            path = path,
                            color = activeColor,
                            style = Stroke(width = previewStrokeWidth, cap = cap)
                        )
                    } else {
                        drawLine(
                            color = activeColor,
                            start = Offset(0f, midY),
                            end = Offset(size.width, midY),
                            strokeWidth = previewStrokeWidth,
                            cap = cap
                        )
                    }
                }
            }

            // 1. 3-Mode Straight-Line Segmented Selector
            Text(
                text = "STRAIGHT LINE MODE",
                color = SoftViolet,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HighlighterStraightMode.entries.forEach { mode ->
                    val selected = state.highlighterStraightMode == mode
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) ElectricViolet.copy(alpha = 0.30f) else Color(0xFF171A34),
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) CyanSpark else IndigoBorder.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .testTag("highlighter_mode_${mode.name.lowercase()}")
                            .clickable { viewModel.setHighlighterStraightMode(mode) }
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = mode.label,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.78f),
                                fontSize = 10.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 2. Tip Appearance
            Text(
                text = "LINE TIP APPEARANCE",
                color = SoftViolet,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HighlighterTip.entries.forEach { tip ->
                    val selected = state.highlighterTip == tip
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) ElectricViolet.copy(alpha = 0.28f) else Color(0xFF171A34),
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) CyanSpark else IndigoBorder.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .testTag("highlighter_tip_${tip.name.lowercase()}")
                            .clickable { viewModel.setHighlighterTip(tip) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = if (tip == HighlighterTip.ROUND) Icons.Rounded.Circle else Icons.Rounded.Square,
                                contentDescription = null,
                                tint = if (selected) CyanSpark else Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = tip.label,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.82f),
                                fontSize = 11.5.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 3. Highlighter Colour (Active Glow Swatch + 4 Quick Pastel/Neon Swatches + Full Palette Button)
            Text(
                text = "HIGHLIGHTER COLOUR",
                color = SoftViolet,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            val quickHighlighterSwatches = listOf(
                0xFFFDE047L, // Neon Lemon
                0xFF67E8F9L, // Luminous Cyan
                0xFF86EFACL, // Mint Neon
                0xFFF9A8D4L  // Sakura Pastel
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(state.activeColorArgb))
                        .border(2.dp, CyanSpark, CircleShape)
                        .testTag("highlighter_active_color_swatch")
                )
                quickHighlighterSwatches.forEachIndexed { idx, argb ->
                    val isSelected = state.activeColorArgb == argb
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.25f),
                                shape = CircleShape
                            )
                            .testTag("highlighter_quick_color_$idx")
                            .clickable {
                                viewModel.selectAndRememberColor(argb, replaceActiveSlotIfMissing = false)
                            }
                    )
                }
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(ElectricViolet.copy(alpha = 0.85f), CyanSpark.copy(alpha = 0.85f))
                            )
                        )
                        .border(1.5.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                        .testTag("highlighter_open_color_picker")
                        .clickable {
                            viewModel.openColorPicker(
                                target = ColorPickerTarget.ACTIVE_TOOL,
                                returnToPanel = WorkspacePanel.HIGHLIGHTER_SETTINGS
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = "Open full highlighter colour palette",
                        tint = Color.White,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            // 4. Thickness Slider
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Thickness", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(
                    "${state.activeThickness.roundToInt()} px",
                    color = CyanSpark,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = state.activeThickness.coerceIn(2f, 28f),
                onValueChange = { viewModel.setThickness(it) },
                valueRange = 2f..28f,
                colors = SliderDefaults.colors(
                    thumbColor = CyanSpark,
                    activeTrackColor = ElectricViolet
                ),
                modifier = Modifier.testTag("highlighter_thickness_slider")
            )

            // 5. Opacity Slider
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Opacity", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Text(
                    "${(state.highlighterOpacity * 100).roundToInt()}%",
                    color = CyanSpark,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            Slider(
                value = state.highlighterOpacity.coerceIn(0.15f, 0.75f),
                onValueChange = { viewModel.setHighlighterOpacity(it) },
                valueRange = 0.15f..0.75f,
                colors = SliderDefaults.colors(
                    thumbColor = CyanSpark,
                    activeTrackColor = ElectricViolet
                ),
                modifier = Modifier.testTag("highlighter_opacity_slider")
            )
        }
    }
}

private val LaserSignatureColors = listOf(
    0xFFF43F5EL, // Crimson Coral
    0xFF06B6D4L, // Luminous Cyan
    0xFF10B981L, // Emerald Glow
    0xFFF59E0BL, // Solar Amber
    0xFF8B5CF6L  // Electric Violet
)

@Composable
fun LaserPresentationStudioPopover(
    state: AnnotationUiState,
    viewModel: AnnotationViewModel,
    modifier: Modifier = Modifier
) {
    FloatingToolPopover(
        title = "Laser Studio",
        onDismiss = { viewModel.closePanel() },
        modifier = modifier,
        widthDp = 295
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .testTag("laser_studio_popover"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. 2 Interactive Mode Cards (Pointer & Inker)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple(LaserMode.POINTER, "Pointer", "Live spotlight dot" to Icons.Rounded.CenterFocusStrong),
                    Triple(LaserMode.INKER, "Inker", "Auto-fading annotation" to Icons.Rounded.AutoFixHigh)
                ).forEach { (mode, title, meta) ->
                    val (subtitle, icon) = meta
                    val selected = state.laserMode == mode
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) ElectricViolet.copy(alpha = 0.28f) else Color(0xFF171A34),
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) CyanSpark else IndigoBorder.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 64.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .testTag("laser_mode_${mode.name.lowercase()}")
                            .clickable { viewModel.setLaserMode(mode) }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = "$title mode",
                                    tint = if (selected) CyanSpark else Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = title,
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = subtitle,
                                color = Color.White.copy(alpha = 0.65f),
                                fontSize = 10.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // 2. 5 Signature Glow Swatches + Custom Colour Palette Button
            val isCustomLaserColor = state.laserColorArgb !in LaserSignatureColors
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "GLOW COLOR",
                    color = SoftViolet,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                if (isCustomLaserColor) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color(state.laserColorArgb))
                            .border(1.5.dp, Color.White, CircleShape)
                            .testTag("laser_custom_active_dot")
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LaserSignatureColors.forEachIndexed { idx, argb ->
                    val isSelected = state.laserColorArgb == argb
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (isSelected) 2.5.dp else 1.dp,
                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.25f),
                                shape = CircleShape
                            )
                            .testTag("laser_color_$idx")
                            .clickable { viewModel.setLaserColor(argb) }
                    )
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.linearGradient(
                                listOf(ElectricViolet.copy(alpha = 0.85f), CyanSpark.copy(alpha = 0.85f))
                            )
                        )
                        .border(
                            width = if (isCustomLaserColor) 2.dp else 1.2.dp,
                            color = Color.White.copy(alpha = 0.85f),
                            shape = CircleShape
                        )
                        .testTag("laser_open_color_picker")
                        .clickable {
                            viewModel.openColorPicker(
                                target = ColorPickerTarget.LASER_COLOR,
                                returnToPanel = WorkspacePanel.LASER_SETTINGS
                            )
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = "Open full laser colour palette",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // 3. S / M / L Beam Size Selector
            Text(
                text = "BEAM SIZE",
                color = SoftViolet,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple("S", 5f, "laser_size_s"),
                    Triple("M", 8f, "laser_size_m"),
                    Triple("L", 13f, "laser_size_l")
                ).forEach { (label, px, tag) ->
                    val selected = abs(state.laserSizePx - px) < 1.5f
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) ElectricViolet.copy(alpha = 0.30f) else Color(0xFF171A34),
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) CyanSpark else IndigoBorder.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .testTag(tag)
                            .clickable { viewModel.setLaserSize(px) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = label,
                                color = if (selected) CyanSpark else Color.White.copy(alpha = 0.85f),
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // 4. Fade Duration Slider (shown only in Inker mode)
            if (state.laserMode == LaserMode.INKER) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text("Fade Duration", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Text(
                        String.format(Locale.US, "%.1fs", state.laserFadeDurationMs / 1000f),
                        color = CyanSpark,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Slider(
                    value = state.laserFadeDurationMs.toFloat().coerceIn(1500f, 5000f),
                    onValueChange = { viewModel.setLaserFadeDuration(it.roundToInt().toLong()) },
                    valueRange = 1500f..5000f,
                    colors = SliderDefaults.colors(
                        thumbColor = CyanSpark,
                        activeTrackColor = ElectricViolet
                    ),
                    modifier = Modifier.testTag("laser_fade_slider")
                )
            }
        }
    }
}

@Composable
private fun TimerPopover(state: AnnotationUiState, viewModel: AnnotationViewModel, modifier: Modifier) {
    val displayMs = if (state.isStopwatch) state.stopwatchElapsedMs else state.timerRemainingMs
    val totalSec = (displayMs / 1000L).toInt().coerceAtLeast(0)
    val formatted = String.format(Locale.US, "%02d:%02d", totalSec / 60, totalSec % 60)

    val rawProgress = if (state.isStopwatch) {
        ((state.stopwatchElapsedMs % 60_000L).toFloat() / 60_000f).coerceIn(0f, 1f)
    } else {
        val totalMs = (state.timerPresetMinutes.coerceAtLeast(1) * 60_000L).toFloat()
        (state.timerRemainingMs.toFloat() / totalMs).coerceIn(0f, 1f)
    }
    val animatedProgress by animateFloatAsState(
        targetValue = rawProgress,
        animationSpec = tween(durationMillis = 320),
        label = "studyClockProgress"
    )
    val statusLabel = when {
        state.isStopwatch && state.timerRunning -> "ELAPSED"
        state.isStopwatch -> if (state.stopwatchElapsedMs > 0L) "PAUSED" else "STOPWATCH"
        state.timerRemainingMs == 0L -> "SESSION DONE"
        state.timerRunning -> "FOCUS SESSION"
        else -> "PAUSED"
    }

    FloatingToolPopover(
        title = "Study Clock Studio",
        onDismiss = { viewModel.closePanel() },
        modifier = modifier.testTag("timer_studio_popover"),
        widthDp = 295
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Segmented Pill Switcher: Focus Timer | Stopwatch
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF171A34),
                border = BorderStroke(1.dp, IndigoBorder.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf(
                        Triple(false, "Focus Timer", "timer_mode_countdown"),
                        Triple(true, "Stopwatch", "timer_mode_stopwatch")
                    ).forEach { (modeIsStopwatch, label, tag) ->
                        val selected = state.isStopwatch == modeIsStopwatch
                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = if (selected) ElectricViolet else Color.Transparent,
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(11.dp))
                                .testTag(tag)
                                .clickable { viewModel.setTimerMode(modeIsStopwatch) }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
                                Text(
                                    text = label,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.72f),
                                    fontSize = 12.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            // 2. Centered 148.dp Animated Circular Progress Ring + JetBrainsMono Digits
            Box(
                modifier = Modifier
                    .size(148.dp)
                    .testTag("study_clock_ring"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 10.dp.toPx()
                    val radius = (size.minDimension - strokePx) * 0.5f
                    val arcTopLeft = Offset(center.x - radius, center.y - radius)
                    val arcSize = Size(radius * 2f, radius * 2f)

                    drawArc(
                        color = Color(0xFF1E2342),
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = arcTopLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx)
                    )

                    val sweep = (360f * animatedProgress).coerceIn(0f, 360f)
                    if (sweep > 0.5f) {
                        drawArc(
                            brush = Brush.linearGradient(listOf(ElectricViolet, CyanSpark)),
                            startAngle = -90f,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = arcTopLeft,
                            size = arcSize,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                        val tipAngleRad = Math.toRadians((-90f + sweep).toDouble())
                        val tipCenter = Offset(
                            x = center.x + radius * cos(tipAngleRad).toFloat(),
                            y = center.y + radius * sin(tipAngleRad).toFloat()
                        )
                        drawCircle(
                            color = CyanSpark.copy(alpha = 0.35f),
                            radius = strokePx * 0.9f,
                            center = tipCenter
                        )
                        drawCircle(
                            color = Color.White,
                            radius = strokePx * 0.42f,
                            center = tipCenter
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = formatted,
                        color = Color.White,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("study_clock_digits")
                    )
                    Text(
                        text = statusLabel,
                        color = if (state.timerRunning) CyanSpark else SoftViolet,
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                }
            }

            // 3. Quick Focus Presets (Countdown mode)
            if (!state.isStopwatch) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(15, 25, 45, 60).forEach { mins ->
                        val selected = state.timerPresetMinutes == mins
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) ElectricViolet.copy(alpha = 0.28f) else Color(0xFF171A34),
                            border = BorderStroke(
                                width = if (selected) 1.5.dp else 1.dp,
                                color = if (selected) CyanSpark else IndigoBorder.copy(alpha = 0.45f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .testTag("timer_preset_${mins}m")
                                .clickable { viewModel.setTimerPresetMinutes(mins) }
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(vertical = 6.dp)) {
                                Text(
                                    text = "${mins}m",
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.80f),
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // 4. Primary Controls: Full-Width Start / Pause & Reset
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { viewModel.toggleStartPauseTimer() },
                    modifier = Modifier
                        .weight(1.35f)
                        .defaultMinSize(minHeight = 42.dp)
                        .testTag("timer_start_pause_btn"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (state.timerRunning) RosePdf else ElectricViolet,
                        contentColor = Color.White
                    )
                ) {
                    Icon(
                        imageVector = if (state.timerRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = if (state.timerRunning) "Pause" else "Start",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = { viewModel.resetTimer() },
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 42.dp)
                        .testTag("timer_reset_btn"),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, IndigoBorder)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Reset", color = Color.White, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun AudioRecorderPopover(state: AnnotationUiState, viewModel: AnnotationViewModel, modifier: Modifier) {
    val context = LocalContext.current
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        if (granted) viewModel.startAudioRecording()
    }

    val elapsedLabel = formatAudioDockTime(state.recordingElapsedMs)

    FloatingToolPopover(
        title = "Lecture Audio & Ink Sync",
        onDismiss = { viewModel.closePanel() },
        modifier = modifier.testTag("audio_recorder_popover")
    ) {
        if (state.isRecordingAudio) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(RosePdf))
                Text(
                    text = if (state.isRecordingPaused) "Paused  $elapsedLabel" else "Recording  $elapsedLabel",
                    color = Color.White,
                    fontFamily = JetBrainsMonoFamily,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth().height(30.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                val waves = state.waveformAmplitudes.ifEmpty { listOf(0.2f, 0.4f, 0.25f, 0.5f) }
                waves.forEach { amp ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height((5f + amp * 23f).dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(CyanSpark)
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(
                    onClick = { viewModel.addRecordingBookmark() },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Rounded.Flag, contentDescription = null, tint = CyanSpark, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bookmark", color = CyanSpark, fontSize = 11.sp)
                }
                OutlinedButton(
                    onClick = { viewModel.togglePauseResumeAudio() },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Text(if (state.isRecordingPaused) "Resume" else "Pause", color = Color.White, fontSize = 11.sp)
                }
                Button(
                    onClick = { viewModel.stopAndSaveAudioRecording() },
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RosePdf)
                ) {
                    Text("Stop", fontSize = 11.sp)
                }
            }
        } else {
            Button(
                onClick = {
                    if (hasMicPermission) viewModel.startAudioRecording()
                    else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("audio_start_recording_button"),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
            ) {
                Icon(Icons.Rounded.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (hasMicPermission) "Start Lecture Recording" else "Grant Mic & Record")
            }
            Spacer(Modifier.height(4.dp))
            Text(
                text = "Handwriting is automatically synced to voice timestamps.",
                color = Color(0xFF94A3B8),
                fontSize = 11.sp
            )
        }

        val recordings = state.notebook?.audioRecordings.orEmpty()
        if (recordings.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("Saved Recordings", color = SoftViolet, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            LazyColumn(modifier = Modifier.heightIn(max = 170.dp)) {
                items(recordings, key = { it.id }) { item ->
                    val active = state.activePlaybackSessionId == item.id
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (active) ElectricViolet.copy(alpha = 0.22f) else DeepIndigo.copy(alpha = 0.55f),
                        border = BorderStroke(1.dp, if (active) CyanSpark.copy(alpha = 0.6f) else Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 3.dp)
                            .clickable { viewModel.toggleAudioPlayback(item) }
                            .testTag("audio_recording_item_${item.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { viewModel.toggleAudioPlayback(item) },
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = if (active) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = if (active) "Stop recording" else "Play recording",
                                    tint = if (active) RosePdf else CyanSpark
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = formatAudioDockTime(item.durationMs),
                                        color = Color.White.copy(alpha = 0.7f),
                                        fontFamily = JetBrainsMonoFamily,
                                        fontSize = 10.sp
                                    )
                                    if (item.bookmarks.isNotEmpty()) {
                                        Text(
                                            text = "${item.bookmarks.size} pin${if (item.bookmarks.size > 1) "s" else ""}",
                                            color = CyanSpark,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }
                            IconButton(
                                onClick = { viewModel.deleteAudioRecording(item) },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete recording",
                                    tint = Color(0xFF94A3B8),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FloatingAudioSyncDock(
    state: AnnotationUiState,
    viewModel: AnnotationViewModel,
    modifier: Modifier = Modifier
) {
    if (!state.isRecordingAudio && state.activePlaybackSessionId == null) return

    var isCollapsed by remember(state.isRecordingAudio, state.activePlaybackSessionId) { mutableStateOf(false) }
    val glassBg = Color(0xFF0F1123).copy(alpha = 0.94f)
    val glassBorder = Brush.horizontalGradient(
        listOf(ElectricViolet.copy(alpha = 0.72f), CyanSpark.copy(alpha = 0.72f))
    )

    val pulseTransition = rememberInfiniteTransition(label = "audio_rec_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.32f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Surface(
        modifier = modifier
            .widthIn(min = if (isCollapsed) 120.dp else 256.dp, max = 306.dp)
            .testTag("floating_audio_sync_dock"),
        shape = RoundedCornerShape(16.dp),
        color = glassBg,
        shadowElevation = 12.dp,
        border = BorderStroke(1.dp, glassBorder)
    ) {
        if (isCollapsed) {
            Row(
                modifier = Modifier
                    .clickable { isCollapsed = false }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (state.isRecordingAudio) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(
                                if (state.isRecordingPaused) AmberHighlighter
                                else RosePdf.copy(alpha = pulseAlpha)
                            )
                    )
                    Text(
                        text = "REC ${formatAudioDockTime(state.recordingElapsedMs)}",
                        color = Color.White,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Icon(
                        imageVector = if (state.isPlaybackPlaying) Icons.Rounded.GraphicEq else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = CyanSpark,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = formatAudioDockTime(state.currentPlaybackMs),
                        color = Color.White,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Expand audio dock",
                    tint = SoftViolet,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else if (state.isRecordingAudio) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(
                            if (state.isRecordingPaused) AmberHighlighter
                            else RosePdf.copy(alpha = pulseAlpha)
                        )
                )
                // Mini live waveform (compact so 90%+ canvas stays clear)
                Row(
                    modifier = Modifier
                        .width(26.dp)
                        .height(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    val bars = state.waveformAmplitudes.takeLast(6).ifEmpty { listOf(0.25f, 0.5f, 0.3f, 0.6f, 0.35f) }
                    bars.forEach { amp ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height((4f + amp * 12f).dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(
                                    if (state.isRecordingPaused) Color(0xFF64748B) else CyanSpark
                                )
                        )
                    }
                }
                Text(
                    text = formatAudioDockTime(state.recordingElapsedMs),
                    color = Color.White,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("audio_dock_timer")
                )
                // + Bookmark pin button
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = CyanSpark.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, CyanSpark.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { viewModel.addRecordingBookmark() }
                        .testTag("audio_add_bookmark_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Flag,
                            contentDescription = "Pin bookmark",
                            tint = CyanSpark,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (state.activeRecordingBookmarks.isEmpty()) "+ Bookmark"
                            else "+${state.activeRecordingBookmarks.size}",
                            color = CyanSpark,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
                IconButton(
                    onClick = { viewModel.togglePauseResumeAudio() },
                    modifier = Modifier
                        .size(26.dp)
                        .testTag("audio_record_pause_button")
                ) {
                    Icon(
                        imageVector = if (state.isRecordingPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                        contentDescription = if (state.isRecordingPaused) "Resume recording" else "Pause recording",
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = { viewModel.stopAndSaveAudioRecording() },
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(RosePdf.copy(alpha = 0.22f))
                        .testTag("audio_record_stop_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = "Stop recording",
                        tint = RosePdf,
                        modifier = Modifier.size(15.dp)
                    )
                }
                IconButton(
                    onClick = { isCollapsed = true },
                    modifier = Modifier.size(20.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowUp,
                        contentDescription = "Minimize audio dock",
                        tint = Color(0xFF94A3B8),
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        } else {
            val activeItem = state.notebook?.audioRecordings?.firstOrNull { it.id == state.activePlaybackSessionId }
            val durationMs = state.playbackDurationMs.coerceAtLeast(activeItem?.durationMs ?: 1L).coerceAtLeast(1L)
            val currentMs = state.currentPlaybackMs.coerceIn(0L, durationMs)
            val bookmarks = activeItem?.bookmarks.orEmpty()

            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                // Row 1: Play/Pause, -10s, +10s, Time, Speed, Minimize, Close
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(ElectricViolet)
                            .clickable { viewModel.togglePlayPausePlayback() }
                            .testTag("audio_play_pause_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (state.isPlaybackPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (state.isPlaybackPlaying) "Pause audio" else "Play audio",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.skipAudioPlayback(-10_000L) },
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("audio_skip_back_10s")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Replay10,
                            contentDescription = "Back 10 seconds",
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.skipAudioPlayback(10_000L) },
                        modifier = Modifier
                            .size(28.dp)
                            .testTag("audio_skip_fwd_10s")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Forward10,
                            contentDescription = "Forward 10 seconds",
                            tint = Color.White.copy(alpha = 0.9f),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Text(
                        text = "${formatAudioDockTime(currentMs)} / ${formatAudioDockTime(durationMs)}",
                        color = Color.White.copy(alpha = 0.9f),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("audio_playback_time_label")
                    )
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = DeepIndigo,
                        border = BorderStroke(1.dp, VioletGlow.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { viewModel.cyclePlaybackSpeed() }
                            .testTag("audio_speed_toggle")
                    ) {
                        Text(
                            text = formatPlaybackSpeed(state.playbackSpeed),
                            color = CyanSpark,
                            fontFamily = JetBrainsMonoFamily,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                        )
                    }
                    IconButton(
                        onClick = { isCollapsed = true },
                        modifier = Modifier.size(22.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.KeyboardArrowUp,
                            contentDescription = "Minimize audio dock",
                            tint = Color(0xFF94A3B8),
                            modifier = Modifier.size(15.dp)
                        )
                    }
                    IconButton(
                        onClick = { viewModel.stopAudioPlayback() },
                        modifier = Modifier
                            .size(24.dp)
                            .testTag("audio_playback_close_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Stop playback",
                            tint = RosePdf,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }

                // Row 2: Seekbar with Bookmark Tick Markers
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .padding(horizontal = 6.dp)
                    ) {
                        val barH = 4.dp.toPx()
                        val cy = size.height / 2f
                        drawRoundRect(
                            color = Color(0xFF23284A),
                            topLeft = Offset(0f, cy - barH / 2f),
                            size = Size(size.width, barH),
                            cornerRadius = CornerRadius(barH / 2f, barH / 2f)
                        )
                        val progressFrac = (currentMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                        if (progressFrac > 0f) {
                            drawRoundRect(
                                brush = Brush.horizontalGradient(listOf(ElectricViolet, CyanSpark)),
                                topLeft = Offset(0f, cy - barH / 2f),
                                size = Size(size.width * progressFrac, barH),
                                cornerRadius = CornerRadius(barH / 2f, barH / 2f)
                            )
                        }
                        bookmarks.forEach { bm ->
                            val frac = (bm.timestampMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
                            val bx = size.width * frac
                            drawLine(
                                color = AmberHighlighter,
                                start = Offset(bx, cy - 4.5.dp.toPx()),
                                end = Offset(bx, cy + 4.5.dp.toPx()),
                                strokeWidth = 2.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                    Slider(
                        value = currentMs.toFloat(),
                        onValueChange = { viewModel.seekAudioPlayback(it.toLong()) },
                        valueRange = 0f..durationMs.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = CyanSpark,
                            activeTrackColor = Color.Transparent,
                            inactiveTrackColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(22.dp)
                            .testTag("audio_playback_seekbar")
                    )
                }

                // Row 3: "Tap Ink to Seek" toggle pill + Bookmark quick-jump chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (state.tapInkToSeekEnabled) CyanSpark.copy(alpha = 0.16f) else Color(0xFF1A1F38),
                        border = BorderStroke(
                            1.dp,
                            if (state.tapInkToSeekEnabled) CyanSpark else Color.White.copy(alpha = 0.16f)
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.toggleTapInkToSeek() }
                            .testTag("audio_tap_ink_seek_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.TouchApp,
                                contentDescription = "Toggle Tap Ink to Seek",
                                tint = if (state.tapInkToSeekEnabled) CyanSpark else Color(0xFF94A3B8),
                                modifier = Modifier.size(13.dp)
                            )
                            Text(
                                text = "Tap Ink to Seek",
                                color = if (state.tapInkToSeekEnabled) CyanSpark else Color(0xFF94A3B8),
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1
                            )
                        }
                    }

                    bookmarks.forEach { bm ->
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AmberHighlighter.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, AmberHighlighter.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { viewModel.seekToAudioBookmark(bm) }
                                .testTag("audio_bookmark_chip_${bm.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Flag,
                                    contentDescription = null,
                                    tint = AmberHighlighter,
                                    modifier = Modifier.size(11.dp)
                                )
                                Text(
                                    text = formatAudioDockTime(bm.timestampMs),
                                    color = AmberHighlighter,
                                    fontFamily = JetBrainsMonoFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatAudioDockTime(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.US, "%02d:%02d", totalSec / 60L, totalSec % 60L)
}

private fun formatPlaybackSpeed(speed: Float): String {
    return when {
        kotlin.math.abs(speed - 1.0f) < 0.05f -> "1.0x"
        kotlin.math.abs(speed - 1.25f) < 0.05f -> "1.25x"
        kotlin.math.abs(speed - 1.5f) < 0.05f -> "1.5x"
        else -> "2.0x"
    }
}

@Composable
private fun ScientificCalculatorPopover(
    state: AnnotationUiState,
    viewModel: AnnotationViewModel,
    modifier: Modifier
) {
    FloatingToolPopover(title = "Scientific Calculator", onDismiss = { viewModel.closePanel() }, modifier = modifier, widthDp = 340) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MidnightNavy,
            border = BorderStroke(1.dp, IndigoBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = if (state.calcDegrees) "DEG" else "RAD",
                        color = CyanSpark,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickable { viewModel.toggleCalculatorDegRad() }
                    )
                    Text(
                        text = state.calcExpression.ifEmpty { "0" },
                        color = Color.White.copy(alpha = 0.8f),
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = state.calcResult,
                    color = Color.White,
                    fontFamily = JetBrainsMonoFamily,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        val rows = listOf(
            listOf("sin(" to "sin", "cos(" to "cos", "tan(" to "tan", "sqrt(" to "√", "^" to "^"),
            listOf("asin(" to "sin⁻¹", "acos(" to "cos⁻¹", "log(" to "log", "ln(" to "ln", "pi" to "π"),
            listOf("7" to "7", "8" to "8", "9" to "9", "(" to "(", ")" to ")"),
            listOf("4" to "4", "5" to "5", "6" to "6", "*" to "×", "/" to "÷"),
            listOf("1" to "1", "2" to "2", "3" to "3", "+" to "+", "-" to "−"),
            listOf("0" to "0", "." to ".", "e" to "e", "DEL" to "⌫", "AC" to "C")
        )
        rows.forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                row.forEach { (token, label) ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clickable {
                                when (token) {
                                    "DEL" -> viewModel.backspaceCalculator()
                                    "AC" -> viewModel.clearCalculator()
                                    else -> viewModel.appendCalculatorToken(token)
                                }
                            },
                        shape = RoundedCornerShape(8.dp),
                        color = if (token in listOf("AC", "DEL")) Color(0xFF3F1D38) else DeepIndigo
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = { viewModel.evaluateCalculator() },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
            ) {
                Text("=")
            }
            OutlinedButton(
                onClick = {
                    val text = if (state.calcExpression.isNotBlank()) "${state.calcExpression} = ${state.calcResult}" else state.calcResult
                    viewModel.addOrUpdateTextBox(120f, 180f, text)
                    viewModel.closePanel()
                },
                modifier = Modifier.weight(1.4f)
            ) {
                Text("Insert to Page", color = CyanSpark, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun TableEditorPopover(state: AnnotationUiState, viewModel: AnnotationViewModel, modifier: Modifier) {
    val activeTable = state.activePage?.tables?.firstOrNull { it.id == state.selectedTableId }
        ?: state.activePage?.tables?.lastOrNull()

    FloatingToolPopover(title = "Table Tool", onDismiss = { viewModel.closePanel() }, modifier = modifier, widthDp = 340) {
        if (activeTable == null) {
            Text("Insert a structured editable table onto the current page.", color = Color.White.copy(alpha = 0.8f), fontSize = 12.sp)
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = { viewModel.insertTable(3, 3) },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
            ) {
                Text("Insert 3 × 3 Table")
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedButton(onClick = { viewModel.addTableRow(activeTable.id) }, modifier = Modifier.weight(1f)) {
                    Text("+Row", color = Color.White, fontSize = 11.sp)
                }
                OutlinedButton(onClick = { viewModel.removeTableRow(activeTable.id) }, modifier = Modifier.weight(1f)) {
                    Text("-Row", color = Color.White, fontSize = 11.sp)
                }
                OutlinedButton(onClick = { viewModel.addTableColumn(activeTable.id) }, modifier = Modifier.weight(1f)) {
                    Text("+Col", color = Color.White, fontSize = 11.sp)
                }
                OutlinedButton(onClick = { viewModel.removeTableColumn(activeTable.id) }, modifier = Modifier.weight(1f)) {
                    Text("-Col", color = Color.White, fontSize = 11.sp)
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text("Borders", color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
                Switch(checked = activeTable.hasBorders, onCheckedChange = { viewModel.toggleTableBorders(activeTable.id) })
            }
            Spacer(Modifier.height(6.dp))
            Text("Edit Cells", color = SoftViolet, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Column(modifier = Modifier.heightIn(max = 170.dp).verticalScroll(rememberScrollState())) {
                activeTable.cells.forEachIndexed { rIdx, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(vertical = 2.dp)) {
                        row.forEachIndexed { cIdx, cellValue ->
                            OutlinedTextField(
                                value = cellValue,
                                onValueChange = { viewModel.updateTableCell(activeTable.id, rIdx, cIdx, it) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 11.sp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoBookmarksPopover(state: AnnotationUiState, viewModel: AnnotationViewModel, modifier: Modifier) {
    var title by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var startSecText by remember { mutableStateOf("0") }
    var endSecText by remember { mutableStateOf("") }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            url = uri.toString()
            if (title.isBlank()) {
                title = "Device Video Clip"
            }
        }
    }

    val lectureRefs = remember {
        listOf(
            "MATH 302 · Stokes' Theorem" to "Classroom Ref: MATH 302 (48m audio)",
            "CS 240 · Shortest Paths" to "Classroom Ref: CS 240 (55m audio)"
        )
    }

    FloatingToolPopover(
        title = "Video Lecture & Clips",
        onDismiss = { viewModel.closePanel() },
        modifier = modifier,
        widthDp = 350
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        videoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("video_pick_device_button"),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Rounded.VideoLibrary, contentDescription = null, tint = CyanSpark, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Pick Video", color = Color.White, fontSize = 11.sp)
                }
                lectureRefs.forEachIndexed { idx, (lecTitle, lecSource) ->
                    FilterChip(
                        selected = url == lecSource,
                        onClick = {
                            title = lecTitle
                            url = lecSource
                        },
                        label = {
                            Text(if (idx == 0) "MATH 302" else "CS 240", fontSize = 10.sp)
                        }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Clip / Topic label") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 12.sp)
            )
            Spacer(Modifier.height(6.dp))
            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("Video URI / Lecture Ref") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 12.sp)
            )
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = startSecText,
                    onValueChange = { startSecText = it.filter { ch -> ch.isDigit() }.take(5) },
                    label = { Text("Start (sec)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 12.sp)
                )
                OutlinedTextField(
                    value = endSecText,
                    onValueChange = { endSecText = it.filter { ch -> ch.isDigit() }.take(5) },
                    label = { Text("End (sec)") },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 12.sp)
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        val s = startSecText.toIntOrNull() ?: 0
                        val e = endSecText.toIntOrNull()
                        viewModel.addVideoBookmark(title, url, s, "", e)
                        title = ""
                        url = ""
                        endSecText = ""
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Bookmark", color = SoftViolet, fontSize = 11.sp)
                }
                Button(
                    onClick = {
                        val s = startSecText.toIntOrNull() ?: 0
                        val e = endSecText.toIntOrNull()
                        viewModel.insertVideoToCanvas(title, url, s, e)
                        title = ""
                        url = ""
                        endSecText = ""
                    },
                    modifier = Modifier
                        .weight(1.2f)
                        .testTag("video_pin_canvas_button"),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                ) {
                    Text("Pin Video Card", fontSize = 11.sp)
                }
            }

            val list = state.notebook?.videoBookmarks.orEmpty()
            if (list.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text("Saved Clips & Timestamps", color = SoftViolet, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Column(modifier = Modifier.heightIn(max = 150.dp).verticalScroll(rememberScrollState())) {
                    list.forEach { bm ->
                        val startLabel = String.format(Locale.US, "%02d:%02d", bm.timestampSeconds / 60, bm.timestampSeconds % 60)
                        val endLabel = bm.endTimestampSeconds?.let { end ->
                            String.format(Locale.US, " – %02d:%02d", end / 60, end % 60)
                        }.orEmpty()
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$startLabel$endLabel",
                                color = CyanSpark,
                                fontFamily = JetBrainsMonoFamily,
                                fontSize = 11.sp
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(bm.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(bm.videoSource, color = Color.White.copy(alpha = 0.6f), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(
                                onClick = {
                                    viewModel.insertVideoToCanvas(
                                        bm.title,
                                        bm.videoSource,
                                        bm.timestampSeconds,
                                        bm.endTimestampSeconds
                                    )
                                },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(Icons.Rounded.PushPin, contentDescription = "Pin to canvas", tint = CyanSpark, modifier = Modifier.size(15.dp))
                            }
                            IconButton(onClick = { viewModel.deleteVideoBookmark(bm.id) }, modifier = Modifier.size(28.dp)) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete bookmark", tint = RosePdf, modifier = Modifier.size(15.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ClipboardStorerPopover(
    state: AnnotationUiState,
    viewModel: AnnotationViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var draft by remember { mutableStateOf("") }
    Surface(
        modifier = modifier
            .width(315.dp)
            .padding(horizontal = 8.dp)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Main).changes.forEach { it.consume() }
                    }
                }
            }
            .testTag("clipboard_vault_popover"),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF0F1123),
        shadowElevation = 18.dp,
        border = BorderStroke(1.dp, VioletGlow.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header: Cyan clipboard icon + Clipboard Vault + Count Badge + Clear All + Close
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentPaste,
                    contentDescription = null,
                    tint = CyanSpark,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Clipboard Vault",
                    color = Color.White,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = ElectricViolet.copy(alpha = 0.28f),
                    border = BorderStroke(1.dp, CyanSpark.copy(alpha = 0.4f))
                ) {
                    Text(
                        text = "${state.clipboardSnippets.size}",
                        color = CyanSpark,
                        fontFamily = JetBrainsMonoFamily,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.weight(1f))
                if (state.clipboardSnippets.isNotEmpty()) {
                    Text(
                        text = "Clear All",
                        color = RosePdf,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .testTag("clipboard_clear_all_btn")
                            .clickable { viewModel.clearClipboardHistory() }
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    )
                }
                IconButton(
                    onClick = { viewModel.closePanel() },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Clipboard Vault",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(17.dp)
                    )
                }
            }

            HorizontalDivider(color = IndigoBorder.copy(alpha = 0.6f))

            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                placeholder = {
                    Text(
                        text = "Type or paste study notes...",
                        color = Color.White.copy(alpha = 0.45f),
                        fontSize = 12.sp
                    )
                },
                singleLine = true,
                textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 12.5.sp),
                trailingIcon = {
                    IconButton(
                        onClick = {
                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            val clipText = cm?.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()
                            if (!clipText.isNullOrBlank()) draft = clipText
                        },
                        modifier = Modifier.testTag("clipboard_paste_system_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentPaste,
                            contentDescription = "Paste from system clipboard",
                            tint = CyanSpark,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = CyanSpark,
                    unfocusedBorderColor = IndigoBorder,
                    cursorColor = CyanSpark,
                    focusedContainerColor = Color(0xFF171A34),
                    unfocusedContainerColor = Color(0xFF171A34)
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clipboard_draft_input")
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        brush = if (draft.isNotBlank()) {
                            Brush.horizontalGradient(listOf(ElectricViolet, CyanSpark))
                        } else {
                            Brush.horizontalGradient(listOf(Color(0xFF232746), Color(0xFF232746)))
                        }
                    )
                    .testTag("clipboard_save_btn")
                    .clickable(enabled = draft.isNotBlank()) {
                        viewModel.saveClipboardSnippet(draft)
                        draft = ""
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "+ Save to Vault",
                    color = if (draft.isNotBlank()) Color.White else Color.White.copy(alpha = 0.45f),
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Bold
                )
            }

            if (state.clipboardSnippets.isEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF171A34),
                    border = BorderStroke(1.dp, IndigoBorder.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Save formulas, definitions & study snippets for instant smart placement",
                        color = Color.White.copy(alpha = 0.65f),
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(state.clipboardSnippets, key = { it.id }) { clip ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF171A34),
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (clip.isPinned) CyanSpark.copy(alpha = 0.55f) else IndigoBorder.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .testTag("clipboard_item_${clip.id}")
                                .clickable { viewModel.insertClipboardSnippetAtSmartPosition(clip.text) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = clip.text,
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = { viewModel.toggleClipboardPin(clip.id) },
                                    modifier = Modifier
                                        .size(28.dp)
                                        .testTag("clipboard_pin_${clip.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PushPin,
                                        contentDescription = if (clip.isPinned) "Unpin snippet" else "Pin snippet",
                                        tint = if (clip.isPinned) CyanSpark else Color.White.copy(alpha = 0.42f),
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("StyleX Snippet", clip.text))
                                    },
                                    modifier = Modifier
                                        .size(28.dp)
                                        .testTag("clipboard_copy_${clip.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy to clipboard",
                                        tint = SoftViolet,
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.deleteClipboardItem(clip.id) },
                                    modifier = Modifier
                                        .size(28.dp)
                                        .testTag("clipboard_delete_${clip.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove clip",
                                        tint = RosePdf,
                                        modifier = Modifier.size(15.dp)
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

@Composable
private fun AiAssistantPopover(state: AnnotationUiState, viewModel: AnnotationViewModel, modifier: Modifier) {
    var question by remember { mutableStateOf("") }
    val consentGranted = state.settings.aiExternalDataConsentGranted

    FloatingToolPopover(title = "StyleX AI Study Assistant", onDismiss = { viewModel.closePanel() }, modifier = modifier, widthDp = 350) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = DeepIndigo,
            border = BorderStroke(1.dp, if (consentGranted) EmeraldAccent.copy(alpha = 0.5f) else AmberHighlighter.copy(alpha = 0.6f))
        ) {
            Row(
                modifier = Modifier.padding(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(checked = consentGranted, onCheckedChange = { viewModel.grantAiConsent(it) })
                Text(
                    text = "I consent to send selected page text to Google Gemini via Firebase AI Logic for study help.",
                    color = Color.White.copy(alpha = 0.9f),
                    fontSize = 11.sp
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = question,
            onValueChange = { question = it },
            label = { Text("Ask about this page (optional)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            textStyle = LocalTextStyle.current.copy(color = Color.White)
        )
        Spacer(Modifier.height(8.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.height(126.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(AiStudyAction.entries) { action ->
                FilledTonalButton(
                    onClick = { viewModel.runAiStudyAction(action, question) },
                    enabled = consentGranted,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Text(action.label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        when (val ai = state.aiState) {
            AiAssistantUiState.Idle -> Unit
            AiAssistantUiState.Loading -> LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = CyanSpark)
            is AiAssistantUiState.Streaming -> {
                Text(ai.text, color = Color.White, fontSize = 12.sp, modifier = Modifier.heightIn(max = 160.dp).verticalScroll(rememberScrollState()))
            }
            is AiAssistantUiState.Success -> {
                Column(modifier = Modifier.heightIn(max = 170.dp).verticalScroll(rememberScrollState())) {
                    Text(ai.text, color = Color.White, fontSize = 12.sp)
                    Spacer(Modifier.height(6.dp))
                    TextButton(onClick = { viewModel.addOrUpdateTextBox(120f, 200f, ai.text.take(800)) }) {
                        Text("Insert Answer onto Page", color = CyanSpark)
                    }
                }
            }
            is AiAssistantUiState.Error -> {
                Text(ai.message, color = RosePdf, fontSize = 12.sp)
            }
        }
    }
}

@Composable
private fun QuickSwitchPopover(state: AnnotationUiState, viewModel: AnnotationViewModel, modifier: Modifier) {
    FloatingToolPopover(title = "Quick Switch", onDismiss = { viewModel.closePanel() }, modifier = modifier) {
        LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
            items(state.recentNotebooks) { doc ->
                val isCurrent = doc.id == state.notebook?.id
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 3.dp)
                        .clickable { viewModel.switchNotebook(doc.id) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (isCurrent) ElectricViolet else DeepIndigo
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Description, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(doc.title, color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${doc.pages.size} page(s)", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PagesManagerPopover(state: AnnotationUiState, viewModel: AnnotationViewModel, modifier: Modifier) {
    val pages = state.notebook?.pages.orEmpty()
    val activeIdx = state.activePageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0))

    FloatingToolPopover(
        title = "Pages (${pages.size})",
        onDismiss = { viewModel.closePanel() },
        modifier = modifier,
        widthDp = 360
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = { viewModel.addPage(state.activePage?.template ?: PaperTemplate.BLANK) },
                modifier = Modifier
                    .weight(1f)
                    .testTag("pages_add_button"),
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Page", fontSize = 12.sp)
            }
            if (pages.isNotEmpty()) {
                IconButton(
                    onClick = { viewModel.movePage(activeIdx, activeIdx - 1) },
                    enabled = activeIdx > 0,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Move page backward", tint = Color.White)
                }
                IconButton(
                    onClick = { viewModel.movePage(activeIdx, activeIdx + 1) },
                    enabled = activeIdx < pages.lastIndex,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Move page forward", tint = Color.White)
                }
                IconButton(
                    onClick = { viewModel.duplicatePage(activeIdx) },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Rounded.FileCopy, contentDescription = "Duplicate active page", tint = CyanSpark, modifier = Modifier.size(18.dp))
                }
                IconButton(
                    onClick = { viewModel.deletePage(activeIdx) },
                    enabled = pages.size > 1,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        Icons.Rounded.Delete,
                        contentDescription = "Delete active page",
                        tint = if (pages.size > 1) RosePdf else Color.Gray,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier
                .heightIn(max = 310.dp)
                .testTag("pages_thumbnail_grid"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(pages, key = { _, p -> p.id }) { idx, page ->
                val isSelected = idx == state.activePageIndex
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("page_thumb_$idx")
                        .clickable {
                            viewModel.selectPage(idx)
                            viewModel.closePanel()
                        },
                    shape = RoundedCornerShape(12.dp),
                    color = DeepIndigo,
                    border = BorderStroke(
                        width = if (isSelected) 2.dp else 1.dp,
                        color = if (isSelected) CyanSpark else IndigoBorder
                    )
                ) {
                    Column(modifier = Modifier.padding(6.dp)) {
                        val pageRatio = (page.aspectRatioOverride
                            ?: page.sizePreset.effectiveAspectRatio(page.isLandscape))
                            .coerceIn(0.60f, 1.80f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(0.75f),
                            contentAlignment = Alignment.Center
                        ) {
                            val sheetMod = if (pageRatio >= 0.75f) {
                                Modifier.fillMaxWidth().aspectRatio(pageRatio)
                            } else {
                                Modifier.fillMaxHeight().aspectRatio(pageRatio)
                            }
                            Box(
                                modifier = sheetMod
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(page.backgroundColorArgb))
                            ) {
                                val bgPath = page.backgroundImagePath
                                if (!bgPath.isNullOrBlank() && File(bgPath).exists()) {
                                    AsyncImage(
                                        model = File(bgPath),
                                        contentDescription = "Page ${idx + 1} preview",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    if (bgPath.isNullOrBlank() || !File(bgPath).exists()) {
                                        drawPaperTemplatePattern(
                                            template = page.template,
                                            backgroundColorArgb = page.backgroundColorArgb,
                                            density = page.templateDensity,
                                            lineWidth = page.templateLineWidth,
                                            isThumbnail = true
                                        )
                                    }
                                    val sx = size.width / 1080f
                                    val sy = size.height / 1440f
                                    page.strokes.take(40).forEach { st ->
                                        if (st.points.size >= 2) {
                                            val path = Path().apply {
                                                moveTo(st.points.first().x * sx, st.points.first().y * sy)
                                                st.points.drop(1).forEach { pt ->
                                                    lineTo(pt.x * sx, pt.y * sy)
                                                }
                                            }
                                            drawPath(
                                                path = path,
                                                color = Color(st.colorArgb).copy(alpha = st.opacity),
                                                style = Stroke(width = (st.width * 0.22f).coerceAtLeast(1.2f), cap = StrokeCap.Round)
                                            )
                                        }
                                    }
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (isSelected) ElectricViolet else MidnightNavy.copy(alpha = 0.8f),
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(4.dp)
                                ) {
                                    Text(
                                        text = "Page ${idx + 1}",
                                        color = Color.White,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = page.template.label,
                            color = if (isSelected) CyanSpark else SoftViolet,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PageMarginAdjustmentPopover(
    state: AnnotationUiState,
    viewModel: AnnotationViewModel,
    modifier: Modifier
) {
    val page = state.activePage
    var selectedSize by remember(page?.id) { mutableStateOf((page?.sizePreset ?: PageSizePreset.A4).canonical()) }
    val isLandscape = page?.isLandscape ?: false
    var selectedBgArgb by remember(page?.id) { mutableLongStateOf(page?.backgroundColorArgb ?: 0xFFFFFFFFL) }
    var marginStyle by remember(page?.id) { mutableStateOf(page?.marginStyle ?: MarginStyle.NONE) }
    var marginPattern by remember(page?.id) { mutableStateOf(page?.marginPattern ?: MarginPattern.EMPTY) }
    var marginSpaceDp by remember(page?.id) { mutableFloatStateOf(page?.marginSpaceDp ?: 32.88f) }
    var topRatio by remember(page?.id) { mutableFloatStateOf(page?.marginTopRatio ?: 0.04f) }
    var bottomRatio by remember(page?.id) { mutableFloatStateOf(page?.marginBottomRatio ?: 0.04f) }
    var leftRatio by remember(page?.id) { mutableFloatStateOf(page?.marginLeftRatio ?: 0.04f) }
    var rightRatio by remember(page?.id) { mutableFloatStateOf(page?.marginRightRatio ?: 0.04f) }

    val bgOptions = remember {
        TemplateStudioPaperTints.map { it.argb }
    }

    FloatingToolPopover(
        title = "Page Size & Margin",
        onDismiss = { viewModel.closePanel() },
        modifier = modifier,
        widthDp = 360
    ) {
        Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
            // Live visual page preview showing size aspect ratio + expandable margin layout + pattern + inset margins
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(116.dp),
                contentAlignment = Alignment.Center
            ) {
                val previewRatio = selectedSize.effectiveAspectRatio(isLandscape).coerceIn(0.6f, 1.8f)
                Box(
                    modifier = Modifier
                        .fillMaxHeight()
                        .aspectRatio(previewRatio)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color(selectedBgArgb))
                        .border(1.dp, IndigoBorder, RoundedCornerShape(8.dp))
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val frac = (marginSpaceDp.coerceIn(8f, 64f) / 220f)
                        val padX = w * frac
                        val padY = (padX * 0.56f).coerceAtMost(h * 0.24f)

                        if (marginStyle != MarginStyle.NONE) {
                            val isDark = isPaperColorDark(selectedBgArgb)
                            val zoneTint = if (isDark) Color(0xFF172136) else Color(0xFFF1F5F9)
                            val ruleTint = if (isDark) Color(0xFF475569) else Color(0xFFCBD5E1)
                            val zones = when (marginStyle) {
                                MarginStyle.NONE -> emptyList()
                                MarginStyle.STANDARD -> {
                                    val inset = padX * 0.65f
                                    listOf(
                                        androidx.compose.ui.geometry.Rect(0f, 0f, w, inset),
                                        androidx.compose.ui.geometry.Rect(0f, h - inset, w, h),
                                        androidx.compose.ui.geometry.Rect(0f, inset, inset, h - inset),
                                        androidx.compose.ui.geometry.Rect(w - inset, inset, w, h - inset)
                                    )
                                }
                                MarginStyle.CORNELL_LEFT -> listOf(androidx.compose.ui.geometry.Rect(0f, 0f, padX, h))
                                MarginStyle.CORNELL_RIGHT -> listOf(androidx.compose.ui.geometry.Rect(w - padX, 0f, w, h))
                                MarginStyle.TOKYO_UNIVERSITY_LEFT -> listOf(
                                    androidx.compose.ui.geometry.Rect(0f, 0f, w, padY),
                                    androidx.compose.ui.geometry.Rect(0f, padY, padX, h)
                                )
                                MarginStyle.TOKYO_UNIVERSITY_RIGHT -> listOf(
                                    androidx.compose.ui.geometry.Rect(0f, 0f, w, padY),
                                    androidx.compose.ui.geometry.Rect(w - padX, padY, w, h)
                                )
                            }
                            zones.forEach { zr ->
                                drawRect(zoneTint, topLeft = zr.topLeft, size = zr.size)
                                when (marginPattern) {
                                    MarginPattern.EMPTY -> Unit
                                    MarginPattern.HORIZONTAL_LINE -> {
                                        var py = zr.top + 8f
                                        while (py < zr.bottom) {
                                            drawLine(ruleTint, Offset(zr.left, py), Offset(zr.right, py), strokeWidth = 0.8f)
                                            py += 8f
                                        }
                                    }
                                    MarginPattern.GRID -> {
                                        var px = zr.left + 8f
                                        while (px < zr.right) {
                                            drawLine(ruleTint, Offset(px, zr.top), Offset(px, zr.bottom), strokeWidth = 0.7f)
                                            px += 8f
                                        }
                                        var py = zr.top + 8f
                                        while (py < zr.bottom) {
                                            drawLine(ruleTint, Offset(zr.left, py), Offset(zr.right, py), strokeWidth = 0.7f)
                                            py += 8f
                                        }
                                    }
                                    MarginPattern.DOTTED -> {
                                        var px = zr.left + 6f
                                        while (px < zr.right) {
                                            var py = zr.top + 6f
                                            while (py < zr.bottom) {
                                                drawCircle(ruleTint, radius = 1f, center = Offset(px, py))
                                                py += 7f
                                            }
                                            px += 7f
                                        }
                                    }
                                }
                            }
                            val divColor = Color(0xFFE11D48).copy(alpha = 0.55f)
                            when (marginStyle) {
                                MarginStyle.STANDARD -> {
                                    val inset = padX * 0.65f
                                    drawRect(
                                        color = divColor,
                                        topLeft = Offset(inset, inset),
                                        size = androidx.compose.ui.geometry.Size((w - 2f * inset).coerceAtLeast(4f), (h - 2f * inset).coerceAtLeast(4f)),
                                        style = Stroke(width = 1.4f)
                                    )
                                }
                                MarginStyle.CORNELL_LEFT -> drawLine(divColor, Offset(padX, 0f), Offset(padX, h), strokeWidth = 1.5f)
                                MarginStyle.CORNELL_RIGHT -> drawLine(divColor, Offset(w - padX, 0f), Offset(w - padX, h), strokeWidth = 1.5f)
                                MarginStyle.TOKYO_UNIVERSITY_LEFT -> {
                                    drawLine(divColor, Offset(padX, 0f), Offset(padX, h), strokeWidth = 1.5f)
                                    drawLine(divColor, Offset(0f, padY), Offset(w, padY), strokeWidth = 1.5f)
                                }
                                MarginStyle.TOKYO_UNIVERSITY_RIGHT -> {
                                    drawLine(divColor, Offset(w - padX, 0f), Offset(w - padX, h), strokeWidth = 1.5f)
                                    drawLine(divColor, Offset(0f, padY), Offset(w, padY), strokeWidth = 1.5f)
                                }
                                MarginStyle.NONE -> Unit
                            }
                        }

                        val l = w * leftRatio
                        val t = h * topRatio
                        val r = w * (1f - rightRatio)
                        val b = h * (1f - bottomRatio)
                        drawRect(
                            color = ElectricViolet.copy(alpha = 0.65f),
                            topLeft = Offset(l, t),
                            size = androidx.compose.ui.geometry.Size((r - l).coerceAtLeast(4f), (b - t).coerceAtLeast(4f)),
                            style = Stroke(width = 1.8f)
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Text("Expandable Margin Layout", color = SoftViolet, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(MarginStyle.entries) { style ->
                    val sel = marginStyle == style
                    FilterChip(
                        selected = sel,
                        onClick = { marginStyle = style },
                        label = { Text(style.label, fontSize = 11.sp) },
                        modifier = Modifier.testTag("margin_style_${style.name.lowercase()}")
                    )
                }
            }

            if (marginStyle != MarginStyle.NONE) {
                Spacer(Modifier.height(6.dp))
                Text("Margin Fill Pattern", color = SoftViolet, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(MarginPattern.entries) { pattern ->
                        val sel = marginPattern == pattern
                        FilterChip(
                            selected = sel,
                            onClick = { marginPattern = pattern },
                            label = { Text(pattern.label, fontSize = 11.sp) },
                            modifier = Modifier.testTag("margin_pattern_${pattern.name.lowercase()}")
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Margin Space: ${String.format(Locale.US, "%.1f", marginSpaceDp)} dp",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    TextButton(
                        onClick = { marginSpaceDp = 32.88f },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(24.dp)
                    ) {
                        Text("Default (32.9)", color = CyanSpark, fontSize = 10.5.sp)
                    }
                }
                Slider(
                    value = marginSpaceDp,
                    onValueChange = { marginSpaceDp = it.coerceIn(8f, 64f) },
                    valueRange = 8f..64f,
                    modifier = Modifier.testTag("margin_space_slider")
                )
            }

            Spacer(Modifier.height(8.dp))
            Text("Page Size Preset", color = SoftViolet, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(PageSizePreset.studioSizes) { preset ->
                    FilterChip(
                        selected = selectedSize == preset,
                        onClick = { selectedSize = preset },
                        label = { Text(preset.label, fontSize = 11.sp) }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Text("Page Background", color = SoftViolet, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                bgOptions.forEach { argb ->
                    val sel = selectedBgArgb == argb
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(if (sel) 2.5.dp else 1.dp, if (sel) CyanSpark else IndigoBorder, CircleShape)
                            .clickable { selectedBgArgb = argb }
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text("Top Margin: ${(topRatio * 100).toInt()}%", color = Color.White, fontSize = 11.sp)
            Slider(value = topRatio, onValueChange = { topRatio = it }, valueRange = 0f..0.2f)
            Text("Bottom Margin: ${(bottomRatio * 100).toInt()}%", color = Color.White, fontSize = 11.sp)
            Slider(value = bottomRatio, onValueChange = { bottomRatio = it }, valueRange = 0f..0.2f)
            Text("Left Margin: ${(leftRatio * 100).toInt()}%", color = Color.White, fontSize = 11.sp)
            Slider(value = leftRatio, onValueChange = { leftRatio = it }, valueRange = 0f..0.2f)
            Text("Right Margin: ${(rightRatio * 100).toInt()}%", color = Color.White, fontSize = 11.sp)
            Slider(value = rightRatio, onValueChange = { rightRatio = it }, valueRange = 0f..0.2f)

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        viewModel.applyPageMargins(
                            sizePreset = selectedSize,
                            backgroundColorArgb = selectedBgArgb,
                            topRatio = topRatio,
                            bottomRatio = bottomRatio,
                            leftRatio = leftRatio,
                            rightRatio = rightRatio,
                            marginStyle = marginStyle,
                            marginPattern = marginPattern,
                            marginSpaceDp = marginSpaceDp,
                            applyToAllPages = true
                        )
                    },
                    modifier = Modifier.weight(1f).testTag("page_margin_apply_all")
                ) {
                    Text("Apply to All", color = CyanSpark, fontSize = 12.sp)
                }
                Button(
                    onClick = {
                        viewModel.applyPageMargins(
                            sizePreset = selectedSize,
                            backgroundColorArgb = selectedBgArgb,
                            topRatio = topRatio,
                            bottomRatio = bottomRatio,
                            leftRatio = leftRatio,
                            rightRatio = rightRatio,
                            marginStyle = marginStyle,
                            marginPattern = marginPattern,
                            marginSpaceDp = marginSpaceDp,
                            applyToAllPages = false
                        )
                    },
                    modifier = Modifier.weight(1f).testTag("page_margin_apply_page"),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
                ) {
                    Text("Apply to Page", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ThicknessCustomizerPopover(
    state: AnnotationUiState,
    viewModel: AnnotationViewModel,
    modifier: Modifier
) {
    val slot = state.activeThicknessSlot.coerceIn(0, 2)
    val currentWidth = state.settings.customThicknesses.getOrNull(slot) ?: state.activeThickness
    FloatingToolPopover(
        title = "Stroke Thickness (Slot ${slot + 1})",
        onDismiss = { viewModel.closePanel() },
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Width: ${currentWidth.toInt()} px",
                color = CyanSpark,
                fontFamily = JetBrainsMonoFamily,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold
            )
            Box(
                modifier = Modifier
                    .width(96.dp)
                    .height(28.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(currentWidth.coerceIn(1f, 24f).dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(state.activeColorArgb))
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Slider(
            value = currentWidth,
            onValueChange = { viewModel.customizeThicknessSlot(slot, it) },
            valueRange = 1f..32f,
            modifier = Modifier.testTag("thickness_custom_slider")
        )
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val defaultWidth = PresetThicknesses.getOrNull(slot) ?: 7f
            TextButton(onClick = { viewModel.customizeThicknessSlot(slot, defaultWidth) }) {
                Text("Reset (${defaultWidth.toInt()}px)", color = SoftViolet, fontSize = 12.sp)
            }
            Button(
                onClick = { viewModel.closePanel() },
                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet)
            ) {
                Text("Done")
            }
        }
    }
}

@Composable
private fun WorkspaceSettingsPopover(state: AnnotationUiState, viewModel: AnnotationViewModel, modifier: Modifier) {
    var renameDraft by remember(state.notebook?.id) { mutableStateOf(state.notebook?.title ?: "") }
    FloatingToolPopover(title = "Workspace Settings", onDismiss = { viewModel.closePanel() }, modifier = modifier, widthDp = 360) {
        OutlinedTextField(
            value = renameDraft,
            onValueChange = { renameDraft = it },
            label = { Text("Notebook Title") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            textStyle = LocalTextStyle.current.copy(color = Color.White),
            trailingIcon = {
                TextButton(onClick = { viewModel.renameNotebook(renameDraft) }) {
                    Text("Save", color = CyanSpark)
                }
            }
        )
        Spacer(Modifier.height(10.dp))
        StyleXSettingsBody(
            settings = state.settings,
            onSelectTheme = { viewModel.setThemeMode(it) },
            onSelectDefaultInputMode = { viewModel.setDefaultInputMode(it) },
            onSelectDefaultTemplate = { viewModel.setDefaultTemplate(it) },
            onSetPressureSensitivity = { viewModel.setPressureSensitive(it) },
            onSetPalmRejection = { viewModel.setPalmRejection(it) },
            onSetTwoFingerTap = { viewModel.setTwoFingerTapAction(it) },
            onSetThreeFingerTap = { viewModel.setThreeFingerTapAction(it) },
            onSetDoubleTap = { viewModel.setDoubleTapAction(it) },
            onSetStylusDoubleClick = { viewModel.setStylusDoubleClickAction(it) },
            onSetStylusHold = { viewModel.setStylusHoldAction(it) },
            onSetStylusPrimary = { viewModel.setStylusPrimaryClickAction(it) },
            onSetStylusSqueeze = { viewModel.setStylusSqueezeAction(it) },
            onSetAutoHideToolbar = { viewModel.setAutoHideToolbar(it) }
        )
    }
}

@Composable
private fun PremiumUpsellPopover(state: AnnotationUiState, viewModel: AnnotationViewModel, modifier: Modifier) {
    val now = System.currentTimeMillis()
    val passActive = state.settings.rewardedPassExpiresAtMs > now
    val hoursLeft = ((state.settings.rewardedPassExpiresAtMs - now) / 3_600_000L).coerceAtLeast(0L)

    FloatingToolPopover(title = "StyleX Premium & Pass", onDismiss = { viewModel.closePanel() }, modifier = modifier, widthDp = 340) {
        Text(
            text = stringResource(R.string.rewarded_access_disclosure),
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))
        if (passActive) {
            Surface(shape = RoundedCornerShape(10.dp), color = EmeraldAccent.copy(alpha = 0.2f), modifier = Modifier.fillMaxWidth()) {
                Text("24h Study Pass Active (~${hoursLeft}h remaining)", color = EmeraldAccent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(10.dp))
            }
        } else {
            OutlinedButton(onClick = { viewModel.grantRewardedPass() }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.PlayCircle, contentDescription = null, tint = CyanSpark)
                Spacer(Modifier.width(8.dp))
                Text("Unlock 24h Rewarded Pass", color = Color.White)
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            "Premium subscriptions are verified server-side and include ad-free study tools, cloud sync backup, and extended storage.",
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 11.sp
        )
    }
}

@Composable
fun LassoSettingsPopover(
    state: AnnotationUiState,
    viewModel: AnnotationViewModel,
    modifier: Modifier = Modifier
) {
    val cfg = state.lassoConfig
    FloatingToolPopover(
        title = "Smart Lasso Studio",
        onDismiss = { viewModel.closePanel() },
        modifier = modifier,
        widthDp = 280
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. 3 Selection Mode Selector Cards
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    Triple(LassoMode.FREEHAND, Icons.Rounded.Gesture, "Freehand"),
                    Triple(LassoMode.RECTANGLE, Icons.Rounded.CropFree, "Rectangle"),
                    Triple(LassoMode.SCREENSHOT, Icons.Rounded.Screenshot, "Screenshot")
                ).forEach { (mode, icon, label) ->
                    val selected = cfg.mode == mode
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) ElectricViolet.copy(alpha = 0.28f) else DeepIndigo.copy(alpha = 0.72f),
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) CyanSpark else IndigoBorder.copy(alpha = 0.45f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 56.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .testTag("lasso_mode_${mode.name.lowercase()}")
                            .clickable { viewModel.setLassoMode(mode) }
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = "$label lasso mode",
                                tint = if (selected) CyanSpark else Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = label,
                                color = if (selected) Color.White else Color.White.copy(alpha = 0.8f),
                                fontSize = 11.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            HorizontalDivider(color = IndigoBorder.copy(alpha = 0.35f))

            // 2. Precision Options & Quick Screenshot Action
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Select Locked Objects",
                    color = Color.White,
                    fontSize = 12.5.sp,
                    modifier = Modifier.weight(1f)
                )
                Switch(
                    checked = cfg.selectLockedObjects,
                    onCheckedChange = { checked ->
                        viewModel.updateLassoConfig { it.copy(selectLockedObjects = checked) }
                    },
                    modifier = Modifier.testTag("lasso_select_locked_switch")
                )
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = CyanSpark.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, CyanSpark.copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .testTag("lasso_take_screenshot_action")
                    .clickable { viewModel.triggerScreenshotFromLassoMenu() }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = "Take screenshot",
                        tint = CyanSpark,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (state.hasLassoSelection) "Screenshot Selection" else "Take Screenshot",
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = CyanSpark,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Full Selection Only", color = Color.White, fontSize = 12.5.sp)
                    Text(
                        "Require full enclosure instead of intersect",
                        color = Color.White.copy(alpha = 0.58f),
                        fontSize = 10.sp
                    )
                }
                Switch(
                    checked = cfg.fullSelectionOnly,
                    onCheckedChange = { checked ->
                        viewModel.updateLassoConfig { it.copy(fullSelectionOnly = checked) }
                    },
                    modifier = Modifier.testTag("lasso_full_selection_switch")
                )
            }

            HorizontalDivider(color = IndigoBorder.copy(alpha = 0.35f))

            // 3. 5 Object Type Filter Toggles
            Text(
                text = "INCLUDE OBJECT TYPES",
                color = SoftViolet,
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )

            val filterRows: List<Triple<String, androidx.compose.ui.graphics.vector.ImageVector, Triple<Boolean, (LassoConfig, Boolean) -> LassoConfig, String>>> = listOf(
                Triple("Handwriting", Icons.Rounded.Edit, Triple(cfg.includeHandwriting, { c, v -> c.copy(includeHandwriting = v) }, "lasso_filter_handwriting")),
                Triple("Shapes", Icons.Rounded.Category, Triple(cfg.includeShapes, { c, v -> c.copy(includeShapes = v) }, "lasso_filter_shapes")),
                Triple("Text Boxes", Icons.Rounded.Title, Triple(cfg.includeText, { c, v -> c.copy(includeText = v) }, "lasso_filter_text")),
                Triple("Images", Icons.Rounded.Image, Triple(cfg.includeImages, { c, v -> c.copy(includeImages = v) }, "lasso_filter_images")),
                Triple("Study Tapes", Icons.Rounded.BookmarkBorder, Triple(cfg.includeTapes, { c, v -> c.copy(includeTapes = v) }, "lasso_filter_tapes"))
            )
            filterRows.forEach { (label, icon, meta) ->
                val (checked, updater, tag) = meta
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(icon, contentDescription = null, tint = SoftViolet, modifier = Modifier.size(16.dp))
                    Text(label, color = Color.White, fontSize = 12.5.sp, modifier = Modifier.weight(1f))
                    Switch(
                        checked = checked,
                        onCheckedChange = { enabled ->
                            viewModel.updateLassoConfig { curr -> updater(curr, enabled) }
                        },
                        modifier = Modifier.testTag(tag)
                    )
                }
            }

            if (state.hasCopiedCanvasSelection) {
                HorizontalDivider(color = IndigoBorder.copy(alpha = 0.35f))
                OutlinedButton(
                    onClick = {
                        viewModel.pasteCopiedSelection()
                        viewModel.closePanel()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("lasso_paste_selection_btn"),
                    border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.65f))
                ) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, tint = CyanSpark, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Paste Selection", color = Color.White, fontSize = 12.5.sp)
                }
            }
        }
    }
}

@Composable
fun LassoScreenshotPreviewDialog(
    capture: ScreenshotCapturePayload,
    previewBitmap: Bitmap?,
    onToggleIncludeBackground: () -> Unit,
    onDismiss: () -> Unit,
    onStatusMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isProcessingExport by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth(0.92f)
                .testTag("screenshot_preview_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0F1123),
            border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.55f)),
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Screenshot, contentDescription = null, tint = CyanSpark, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Screenshot Preview",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("screenshot_dialog_close")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close screenshot preview", tint = Color.White.copy(alpha = 0.8f))
                    }
                }

                // Checkerboard transparency stage + cropped preview bitmap
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 340.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, IndigoBorder.copy(alpha = 0.5f), RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.matchParentSize()) {
                        val cell = 14.dp.toPx()
                        val cols = (size.width / cell).toInt() + 1
                        val rows = (size.height / cell).toInt() + 1
                        for (r in 0 until rows) {
                            for (c in 0 until cols) {
                                val checkerColor = if ((r + c) % 2 == 0) Color(0xFF1E2438) else Color(0xFF262D45)
                                drawRect(
                                    color = checkerColor,
                                    topLeft = Offset(c * cell, r * cell),
                                    size = Size(cell, cell)
                                )
                            }
                        }
                    }
                    if (previewBitmap != null) {
                        Image(
                            bitmap = previewBitmap.asImageBitmap(),
                            contentDescription = "Captured region preview",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 180.dp, max = 340.dp)
                                .padding(8.dp)
                                .testTag("screenshot_preview_image")
                        )
                    } else {
                        CircularProgressIndicator(color = CyanSpark, modifier = Modifier.size(32.dp))
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onToggleIncludeBackground() }
                        .padding(horizontal = 4.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = capture.includeBackground,
                        onCheckedChange = { onToggleIncludeBackground() },
                        colors = CheckboxDefaults.colors(
                            checkedColor = ElectricViolet,
                            checkmarkColor = Color.White
                        ),
                        modifier = Modifier.testTag("screenshot_include_bg_checkbox")
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Include Background",
                        color = Color.White,
                        fontSize = 13.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        enabled = previewBitmap != null && !isProcessingExport,
                        onClick = {
                            val bmp = previewBitmap ?: return@OutlinedButton
                            scope.launch {
                                isProcessingExport = true
                                val uri = withContext(Dispatchers.IO) { saveScreenshotToCacheUri(context, bmp) }
                                isProcessingExport = false
                                if (uri != null) {
                                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                    cm?.setPrimaryClip(ClipData.newUri(context.contentResolver, "StyleX Screenshot", uri))
                                    onStatusMessage("Screenshot copied to clipboard")
                                    onDismiss()
                                } else {
                                    onStatusMessage("Unable to copy screenshot")
                                }
                            }
                        },
                        border = BorderStroke(1.dp, CyanSpark.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 46.dp)
                            .testTag("screenshot_copy_btn")
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = CyanSpark, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Copy", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }

                    Button(
                        enabled = previewBitmap != null && !isProcessingExport,
                        onClick = {
                            val bmp = previewBitmap ?: return@Button
                            scope.launch {
                                isProcessingExport = true
                                val uri = withContext(Dispatchers.IO) { saveScreenshotToCacheUri(context, bmp) }
                                isProcessingExport = false
                                if (uri != null) {
                                    runCatching {
                                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                            type = "image/png"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(shareIntent, "Share Screenshot"))
                                    }.onFailure {
                                        onStatusMessage("No app available to share image")
                                    }
                                    onDismiss()
                                } else {
                                    onStatusMessage("Unable to prepare screenshot")
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 46.dp)
                            .testTag("screenshot_share_btn")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Share", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private fun saveScreenshotToCacheUri(context: Context, bitmap: Bitmap): android.net.Uri? {
    return runCatching {
        val dir = File(context.cacheDir, "screenshots").apply { mkdirs() }
        val file = File(dir, "stylex_capture_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }.getOrNull()
}

@Composable
fun LassoOcrDialog(
    state: AnnotationUiState,
    viewModel: AnnotationViewModel,
    onRetryOcr: () -> Unit
) {
    val ocr = state.lassoOcrState
    if (!ocr.isVisible) return
    val context = LocalContext.current
    var editableText by remember(ocr.uiState) {
        mutableStateOf(
            when (val ui = ocr.uiState) {
                is AiAssistantUiState.Success -> ui.text
                is AiAssistantUiState.Streaming -> ui.text
                else -> ""
            }
        )
    }

    Dialog(
        onDismissRequest = { viewModel.dismissLassoOcr() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .widthIn(max = 500.dp)
                .fillMaxWidth(0.92f)
                .testTag("lasso_ocr_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF0F1123),
            border = BorderStroke(1.dp, CyanSpark.copy(alpha = 0.5f)),
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.TextFields, contentDescription = null, tint = CyanSpark, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Handwriting to Text",
                        color = Color.White,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = { viewModel.dismissLassoOcr() },
                        modifier = Modifier.testTag("ocr_dialog_close")
                    ) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close OCR dialog", tint = Color.White.copy(alpha = 0.8f))
                    }
                }

                if (!state.settings.aiExternalDataConsentGranted) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = DeepIndigo.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, ElectricViolet.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "Selected handwriting will be sent as an image snapshot to Gemini AI for text and formula transcription.",
                                color = Color.White.copy(alpha = 0.88f),
                                fontSize = 12.5.sp
                            )
                            Button(
                                onClick = {
                                    viewModel.grantAiConsent(true)
                                    onRetryOcr()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ocr_grant_consent_btn")
                            ) {
                                Text("Confirm & Recognize Handwriting", color = Color.White)
                            }
                        }
                    }
                } else {
                    when (val ui = ocr.uiState) {
                        is AiAssistantUiState.Idle,
                        is AiAssistantUiState.Loading -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 24.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(color = CyanSpark, modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                                Spacer(Modifier.width(12.dp))
                                Text("Recognizing handwriting...", color = Color.White, fontSize = 13.sp)
                            }
                        }
                        is AiAssistantUiState.Streaming -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = DeepIndigo.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = ui.text.ifBlank { "Transcribing..." },
                                    color = Color.White,
                                    fontSize = 13.5.sp,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }
                        is AiAssistantUiState.Success -> {
                            OutlinedTextField(
                                value = editableText,
                                onValueChange = { editableText = it },
                                minLines = 3,
                                maxLines = 7,
                                label = { Text("Recognized Text", color = SoftViolet) },
                                textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 14.sp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ocr_result_input")
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                        cm?.setPrimaryClip(ClipData.newPlainText("Recognized Text", editableText))
                                    },
                                    modifier = Modifier.testTag("ocr_copy_btn"),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, tint = CyanSpark, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy", color = Color.White, fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { viewModel.convertSelectionToText(editableText) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ocr_convert_btn"),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Text("Convert to Text", color = CyanSpark, fontSize = 12.sp, maxLines = 1)
                                }
                                Button(
                                    onClick = { viewModel.replaceSelectionWithText(editableText) },
                                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("ocr_replace_btn"),
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
                                ) {
                                    Text("Replace", color = Color.White, fontSize = 12.sp, maxLines = 1)
                                }
                            }
                        }
                        is AiAssistantUiState.Error -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = RosePdf.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, RosePdf.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = ui.message,
                                    color = Color.White,
                                    fontSize = 12.5.sp,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                            Button(
                                onClick = onRetryOcr,
                                colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("ocr_retry_btn")
                            ) {
                                Text("Retry Recognition", color = Color.White)
                            }
                        }
                    }
                }
            }
        }
    }
}

private sealed class ShapeStudioGridEntry {
    data class SavedPresetEntry(val preset: SavedShapePreset) : ShapeStudioGridEntry()
    data class BuiltInShapeEntry(val kind: ShapeKind) : ShapeStudioGridEntry()
}

@Composable
fun ShapeStudioPopover(
    state: AnnotationUiState,
    viewModel: AnnotationViewModel,
    modifier: Modifier = Modifier
) {
    val selectedCanvasShape = remember(state.selectedShapeId, state.activePage) {
        state.selectedShapeId?.let { id ->
            state.activePage?.shapes?.firstOrNull { it.id == id }
        }
    }
    val activeKind = selectedCanvasShape?.kind ?: state.selectedShapeKind
    val activeFilled = selectedCanvasShape?.filled ?: state.shapeFilled
    val activeColor = selectedCanvasShape?.colorArgb ?: state.activeColorArgb
    val activeFillColor = selectedCanvasShape?.fillColorArgb?.takeIf { (it ushr 24) > 0L } ?: activeColor
    val activeStrokeWidth = selectedCanvasShape?.strokeWidth ?: state.activeThickness
    val activeLineType = selectedCanvasShape?.lineType ?: state.shapeLineType
    val activeCornerRadius = selectedCanvasShape?.cornerRadiusRatio ?: state.shapeCornerRadiusRatio
    val activePointCount = selectedCanvasShape?.pointCount ?: state.shapePointCount

    val allEntries = remember(state.settings.savedShapePresets) {
        buildList<ShapeStudioGridEntry> {
            state.settings.savedShapePresets.forEach { add(ShapeStudioGridEntry.SavedPresetEntry(it)) }
            ShapeKind.entries.forEach { add(ShapeStudioGridEntry.BuiltInShapeEntry(it)) }
        }
    }
    val pagedEntries = remember(allEntries) { allEntries.chunked(12).ifEmpty { listOf(emptyList()) } }
    val pagerState = rememberPagerState(pageCount = { pagedEntries.size })
    val scope = rememberCoroutineScope()

    val obsidianGlass = Color(0xFF0F1123).copy(alpha = 0.96f)
    val cardTileBg = Color(0xFF171A34)
    val studioAccent = Color(0xFF8B5CF6)
    val cyanAccent = Color(0xFF06B6D4)
    val goldStar = Color(0xFFFBBF24)

    Surface(
        modifier = modifier
            .widthIn(min = 296.dp, max = 332.dp)
            .padding(horizontal = 8.dp)
            .testTag("shape_studio_popover")
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Main).changes.forEach { it.consume() }
                    }
                }
            },
        shape = RoundedCornerShape(22.dp),
        color = obsidianGlass,
        shadowElevation = 20.dp,
        border = BorderStroke(
            1.dp,
            Brush.horizontalGradient(listOf(studioAccent.copy(alpha = 0.65f), cyanAccent.copy(alpha = 0.55f)))
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            // Compact Clean Header (no Basic/Advanced tabs, no category chips)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(studioAccent.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Category,
                        contentDescription = null,
                        tint = cyanAccent,
                        modifier = Modifier.size(15.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Shape Studio",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.settings.savedShapePresets.isNotEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = goldStar.copy(alpha = 0.18f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Star,
                                contentDescription = null,
                                tint = goldStar,
                                modifier = Modifier.size(11.dp)
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = "${state.settings.savedShapePresets.size}",
                                color = goldStar,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = studioAccent.copy(alpha = 0.20f)
                ) {
                    Text(
                        text = "${pagerState.currentPage + 1}/${pagedEntries.size}",
                        color = Color(0xFFC4B5FD),
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
                Spacer(Modifier.width(4.dp))
                IconButton(
                    onClick = { viewModel.closePanel() },
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("shape_studio_close")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close shape studio",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // Side-by-Side HorizontalPager (4 columns x 3 rows = 12 items/page)
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(206.dp)
                    .testTag("shape_studio_pager")
            ) { pageIndex ->
                val pageItems = pagedEntries.getOrNull(pageIndex).orEmpty()
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    for (rowIdx in 0 until 3) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (colIdx in 0 until 4) {
                                val itemIdx = rowIdx * 4 + colIdx
                                val entry = pageItems.getOrNull(itemIdx)
                                when (entry) {
                                    is ShapeStudioGridEntry.SavedPresetEntry -> {
                                        val preset = entry.preset
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(11.dp))
                                                .background(cardTileBg)
                                                .border(
                                                    width = 1.2.dp,
                                                    color = goldStar.copy(alpha = 0.55f),
                                                    shape = RoundedCornerShape(11.dp)
                                                )
                                                .testTag("saved_shape_preset_${preset.id}")
                                                .clickable {
                                                    viewModel.applySavedShapePreset(preset)
                                                    viewModel.closePanel()
                                                }
                                                .padding(4.dp)
                                        ) {
                                            Column(
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center,
                                                modifier = Modifier.fillMaxSize()
                                            ) {
                                                Canvas(modifier = Modifier.size(28.dp)) {
                                                    val pad = 3.5f
                                                    val k = preset.kind
                                                    InkEngine.drawCanvasShape(
                                                        this,
                                                        CanvasShape(
                                                            id = preset.id,
                                                            kind = k,
                                                            left = pad,
                                                            top = pad,
                                                            right = size.width - pad,
                                                            bottom = size.height - pad,
                                                            colorArgb = preset.colorArgb,
                                                            fillColorArgb = preset.fillColorArgb,
                                                            strokeWidth = preset.strokeWidth.coerceIn(2f, 4.5f),
                                                            filled = preset.filled,
                                                            startX = if (k.usesEndpoints) pad else null,
                                                            startY = if (k.usesEndpoints) size.height - pad else null,
                                                            endX = if (k.usesEndpoints) size.width - pad else null,
                                                            endY = if (k.usesEndpoints) pad else null,
                                                            lineType = preset.lineType,
                                                            cornerRadiusRatio = preset.cornerRadiusRatio,
                                                            pointCount = preset.pointCount,
                                                            fillOpacity = preset.fillOpacity,
                                                            originXRatio = preset.originXRatio,
                                                            originYRatio = preset.originYRatio,
                                                            show3dHiddenEdges = preset.show3dHiddenEdges,
                                                            startHeadType = preset.startHeadType,
                                                            endHeadType = preset.endHeadType,
                                                            starInnerRadiusRatio = preset.starInnerRadiusRatio
                                                        )
                                                    )
                                                }
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = preset.name,
                                                    color = Color.White,
                                                    fontSize = 8.4.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Rounded.Star,
                                                contentDescription = "Library preset",
                                                tint = goldStar,
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .size(11.dp)
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(15.dp)
                                                    .clip(CircleShape)
                                                    .background(Color.Black.copy(alpha = 0.52f))
                                                    .testTag("delete_saved_shape_preset_${preset.id}")
                                                    .clickable { viewModel.deleteSavedShapePreset(preset.id) },
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Remove preset",
                                                    tint = Color.White.copy(alpha = 0.85f),
                                                    modifier = Modifier.size(9.dp)
                                                )
                                            }
                                        }
                                    }
                                    is ShapeStudioGridEntry.BuiltInShapeEntry -> {
                                        val kind = entry.kind
                                        val isSel = activeKind == kind
                                        Surface(
                                            shape = RoundedCornerShape(11.dp),
                                            color = if (isSel) studioAccent.copy(alpha = 0.32f) else cardTileBg,
                                            border = BorderStroke(
                                                width = if (isSel) 1.5.dp else 1.dp,
                                                color = if (isSel) cyanAccent else Color.White.copy(alpha = 0.08f)
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .fillMaxHeight()
                                                .testTag("shape_tile_${kind.name.lowercase()}")
                                                .clickable {
                                                    viewModel.setShapeKind(kind)
                                                    viewModel.closePanel()
                                                }
                                        ) {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxSize()
                                                    .padding(horizontal = 3.dp, vertical = 4.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally,
                                                verticalArrangement = Arrangement.Center
                                            ) {
                                                Canvas(modifier = Modifier.size(28.dp)) {
                                                    val pad = 4f
                                                    val previewStartHead = when (kind) {
                                                        ShapeKind.BIDIRECTIONAL_ARROW,
                                                        ShapeKind.BIDIRECTIONAL_CURVY_ARROW -> LineHeadType.ARROW
                                                        else -> LineHeadType.NONE
                                                    }
                                                    val previewEndHead = when (kind) {
                                                        ShapeKind.ARROW,
                                                        ShapeKind.BIDIRECTIONAL_ARROW,
                                                        ShapeKind.CURVY_ARROW,
                                                        ShapeKind.BIDIRECTIONAL_CURVY_ARROW,
                                                        ShapeKind.ELBOW_CONNECTOR -> LineHeadType.ARROW
                                                        else -> LineHeadType.NONE
                                                    }
                                                    val preview = CanvasShape(
                                                        id = "thumb_${kind.name}",
                                                        kind = kind,
                                                        left = pad,
                                                        top = pad,
                                                        right = size.width - pad,
                                                        bottom = size.height - pad,
                                                        colorArgb = if (isSel) 0xFF38BDF8L else 0xFFE2E8F0L,
                                                        fillColorArgb = if (isSel) 0xFF8B5CF6L else 0xFF94A3B8L,
                                                        strokeWidth = 2.3f,
                                                        filled = activeFilled,
                                                        startX = if (kind.usesEndpoints) pad else null,
                                                        startY = if (kind.usesEndpoints) size.height - pad else null,
                                                        endX = if (kind.usesEndpoints) size.width - pad else null,
                                                        endY = if (kind.usesEndpoints) pad else null,
                                                        lineType = when (kind) {
                                                            ShapeKind.DASH_LINE -> PenLineType.DASHED
                                                            ShapeKind.DOTTED_LINE -> PenLineType.DOTTED
                                                            else -> activeLineType
                                                        },
                                                        cornerRadiusRatio = if (kind == ShapeKind.ROUND_RECTANGLE) maxOf(activeCornerRadius, 0.25f) else 0.12f,
                                                        pointCount = when (kind) {
                                                            ShapeKind.PENTAGON -> 5
                                                            ShapeKind.HEXAGON -> 6
                                                            ShapeKind.HEPTAGON -> 7
                                                            ShapeKind.OCTAGON -> 8
                                                            ShapeKind.DECAGON -> 10
                                                            ShapeKind.CUSTOM_POLYGON -> activePointCount.coerceIn(3, 12)
                                                            ShapeKind.CUSTOM_STAR -> activePointCount.coerceIn(3, 10)
                                                            else -> 5
                                                        },
                                                        originXRatio = when (kind) {
                                                            ShapeKind.COORDINATE_AXIS_3D -> 0.333f
                                                            ShapeKind.LEFT_HAND_COORDINATE -> 0.18f
                                                            else -> 0.5f
                                                        },
                                                        originYRatio = when (kind) {
                                                            ShapeKind.COORDINATE_AXIS_3D -> 0.667f
                                                            ShapeKind.LEFT_HAND_COORDINATE -> 0.82f
                                                            else -> 0.5f
                                                        },
                                                        show3dHiddenEdges = true,
                                                        startHeadType = previewStartHead,
                                                        endHeadType = previewEndHead
                                                    )
                                                    InkEngine.drawCanvasShape(this, preview)
                                                }
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = kind.label,
                                                    color = if (isSel) Color.White else Color.White.copy(alpha = 0.84f),
                                                    fontSize = 8.4.sp,
                                                    fontWeight = if (isSel) FontWeight.Bold else FontWeight.Normal,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                    null -> {
                                        Spacer(modifier = Modifier.weight(1f).fillMaxHeight())
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Centered Dot Page Indicators
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("shape_studio_pager_dots"),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(pagedEntries.size) { idx ->
                    val isCurrent = pagerState.currentPage == idx
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .height(6.dp)
                            .width(if (isCurrent) 18.dp else 6.dp)
                            .clip(CircleShape)
                            .background(if (isCurrent) cyanAccent else Color.White.copy(alpha = 0.28f))
                            .testTag("shape_studio_dot_$idx")
                            .clickable {
                                scope.launch { pagerState.animateScrollToPage(idx) }
                            }
                    )
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f), modifier = Modifier.padding(vertical = 8.dp))

            // Live Stroke Preview & Thickness Slider
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF151933),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
                    modifier = Modifier
                        .width(68.dp)
                        .height(28.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(horizontal = 8.dp, vertical = 5.dp)) {
                        InkEngine.drawCanvasShape(
                            this,
                            CanvasShape(
                                id = "thickness_preview",
                                kind = ShapeKind.LINE,
                                left = 0f,
                                top = size.height * 0.5f,
                                right = size.width,
                                bottom = size.height * 0.5f,
                                startX = 2f,
                                startY = size.height * 0.5f,
                                endX = size.width - 2f,
                                endY = size.height * 0.5f,
                                colorArgb = activeColor,
                                fillColorArgb = activeFillColor,
                                strokeWidth = activeStrokeWidth.coerceIn(1.5f, 14f),
                                lineType = activeLineType
                            )
                        )
                    }
                }
                Slider(
                    value = activeStrokeWidth.coerceIn(1f, 24f),
                    onValueChange = { viewModel.applyThicknessToSelectionOrTool(it) },
                    valueRange = 1f..24f,
                    colors = SliderDefaults.colors(
                        thumbColor = cyanAccent,
                        activeTrackColor = studioAccent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("shape_studio_thickness_slider")
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = cardTileBg,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f))
                ) {
                    Text(
                        text = "${activeStrokeWidth.roundToInt()} px",
                        color = cyanAccent,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))

            // Bottom Action Row: Color Picker Button + Fill Toggle + Solid/Dashed/Dotted Line Styles
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = cardTileBg,
                    border = BorderStroke(1.dp, studioAccent.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .testTag("shape_studio_color_button")
                        .clickable {
                            viewModel.openColorPicker(
                                target = if (selectedCanvasShape != null) ColorPickerTarget.SHAPE_BORDER else ColorPickerTarget.ACTIVE_TOOL,
                                returnToPanel = WorkspacePanel.SHAPES_PICKER
                            )
                        }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(14.dp)
                                .clip(CircleShape)
                                .background(Color(activeColor))
                                .border(1.2.dp, Color.White, CircleShape)
                        )
                        Text(
                            text = "Color",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(9.dp),
                    color = if (activeFilled) cyanAccent.copy(alpha = 0.24f) else cardTileBg,
                    border = BorderStroke(1.dp, if (activeFilled) cyanAccent else Color.White.copy(alpha = 0.10f)),
                    modifier = Modifier
                        .testTag("shape_fill_toggle")
                        .clickable { viewModel.setShapeFilled(!activeFilled) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (activeFilled) Icons.Rounded.FormatColorFill else Icons.Rounded.CheckBoxOutlineBlank,
                            contentDescription = "Toggle fill",
                            tint = if (activeFilled) cyanAccent else Color.White.copy(alpha = 0.78f),
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = if (activeFilled) "Fill" else "Hollow",
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                PenLineType.entries.forEach { lt ->
                    val sel = activeLineType == lt
                    Surface(
                        shape = RoundedCornerShape(9.dp),
                        color = if (sel) studioAccent.copy(alpha = 0.32f) else cardTileBg,
                        border = BorderStroke(1.dp, if (sel) studioAccent else Color.White.copy(alpha = 0.08f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("shape_line_type_${lt.name.lowercase()}")
                            .clickable { viewModel.setShapeLineType(lt) }
                    ) {
                        Text(
                            text = lt.label,
                            color = Color.White,
                            fontSize = 9.5.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            modifier = Modifier
                                .padding(vertical = 6.dp)
                                .wrapContentWidth(Alignment.CenterHorizontally)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun EraserStudioPopover(
    state: AnnotationUiState,
    viewModel: AnnotationViewModel,
    modifier: Modifier = Modifier
) {
    var confirmClearPage by remember { mutableStateOf(false) }
    val roseAccent = RosePdf
    val violetAccent = ElectricViolet

    Surface(
        modifier = modifier
            .width(285.dp)
            .testTag("eraser_studio_popover"),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF0F1123).copy(alpha = 0.96f),
        border = BorderStroke(
            1.2.dp,
            Brush.linearGradient(listOf(roseAccent.copy(alpha = 0.72f), violetAccent.copy(alpha = 0.62f)))
        ),
        shadowElevation = 18.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.AutoFixNormal,
                    contentDescription = null,
                    tint = roseAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Smart Eraser Studio",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { viewModel.closePanel() },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close panel",
                        tint = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = IndigoBorder.copy(alpha = 0.55f)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Eraser Mode",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    EraserMode.entries.forEach { mode ->
                        val selected = state.eraserMode == mode
                        val icon = when (mode) {
                            EraserMode.STROKE -> Icons.Rounded.Gesture
                            EraserMode.PIXEL -> Icons.Rounded.ContentCut
                            EraserMode.CIRCLE -> Icons.Rounded.RadioButtonUnchecked
                        }
                        val tag = when (mode) {
                            EraserMode.STROKE -> "eraser_mode_stroke"
                            EraserMode.PIXEL -> "eraser_mode_pixel"
                            EraserMode.CIRCLE -> "eraser_mode_circle"
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .testTag(tag)
                                .clickable {
                                    confirmClearPage = false
                                    viewModel.setEraserMode(mode)
                                },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) roseAccent.copy(alpha = 0.22f) else DeepIndigo.copy(alpha = 0.75f),
                            border = BorderStroke(
                                1.2.dp,
                                if (selected) roseAccent else IndigoBorder.copy(alpha = 0.55f)
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = mode.label,
                                    tint = if (selected) roseAccent else Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = mode.label,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.82f),
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Size Preview + Slider + S/M/L Presets
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(DeepIndigo.copy(alpha = 0.85f))
                                .border(1.dp, IndigoBorder.copy(alpha = 0.55f), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Canvas(modifier = Modifier.size(44.dp)) {
                                val r = ((state.eraserSize / 72f) * (size.minDimension * 0.44f)).coerceIn(3.5f, size.minDimension * 0.44f)
                                drawCircle(
                                    color = roseAccent.copy(alpha = 0.18f),
                                    radius = r
                                )
                                drawCircle(
                                    color = roseAccent,
                                    radius = r,
                                    style = Stroke(width = 2.dp.toPx())
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Size",
                                    color = Color.White.copy(alpha = 0.78f),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${state.eraserSize.roundToInt()} px",
                                    color = roseAccent,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Slider(
                                value = state.eraserSize.coerceIn(10f, 72f),
                                onValueChange = { viewModel.setEraserSize(it) },
                                valueRange = 10f..72f,
                                colors = SliderDefaults.colors(
                                    thumbColor = roseAccent,
                                    activeTrackColor = roseAccent,
                                    inactiveTrackColor = IndigoBorder.copy(alpha = 0.5f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("eraser_size_slider")
                            )
                        }
                    }

                    val presets = state.eraserPresetSizes.ifEmpty { listOf(14f, 28f, 48f) }.take(3)
                    val presetLabels = listOf("S", "M", "L")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        presets.forEachIndexed { index, presetPx ->
                            val label = presetLabels.getOrElse(index) { "P${index + 1}" }
                            val isActive = abs(state.eraserSize - presetPx) < 2f
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("eraser_preset_${presetPx.roundToInt()}")
                                    .clickable { viewModel.setEraserSize(presetPx) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isActive) roseAccent.copy(alpha = 0.24f) else DeepIndigo.copy(alpha = 0.75f),
                                border = BorderStroke(
                                    1.dp,
                                    if (isActive) roseAccent else IndigoBorder.copy(alpha = 0.5f)
                                )
                            ) {
                                Box(
                                    modifier = Modifier.padding(vertical = 6.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "$label · ${presetPx.roundToInt()}px",
                                        color = if (isActive) Color.White else Color.White.copy(alpha = 0.8f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = IndigoBorder.copy(alpha = 0.45f))

                Text(
                    text = "Target Filters & Behavior",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )

                EraserFilterToggleRow(
                    label = "Ink Strokes",
                    checked = state.eraseInkStrokes,
                    tag = "eraser_filter_ink_switch",
                    accent = roseAccent,
                    onCheckedChange = { viewModel.setEraseInkStrokes(it) }
                )
                EraserFilterToggleRow(
                    label = "Highlighter Only",
                    checked = state.eraseHighlighterOnly,
                    tag = "eraser_filter_highlighter_switch",
                    accent = roseAccent,
                    onCheckedChange = { viewModel.setEraseHighlighterOnly(it) }
                )
                EraserFilterToggleRow(
                    label = "Erase Shapes",
                    checked = state.eraseShapes,
                    tag = "eraser_filter_shapes_switch",
                    accent = roseAccent,
                    onCheckedChange = { viewModel.setEraseShapes(it) }
                )
                EraserFilterToggleRow(
                    label = "Erase Locked Objects",
                    checked = state.eraseLockedObjects,
                    tag = "eraser_filter_locked_switch",
                    accent = roseAccent,
                    onCheckedChange = { viewModel.setEraseLockedObjects(it) }
                )
                EraserFilterToggleRow(
                    label = "Auto-Return to Pen",
                    checked = state.autoSwitchBackToPreviousTool,
                    tag = "eraser_auto_return_switch",
                    accent = violetAccent,
                    onCheckedChange = { viewModel.setAutoSwitchBackToPreviousTool(it) }
                )

                Spacer(Modifier.height(2.dp))

                Button(
                    onClick = {
                        if (!confirmClearPage) {
                            confirmClearPage = true
                        } else {
                            confirmClearPage = false
                            viewModel.clearActivePage()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (confirmClearPage) roseAccent else roseAccent.copy(alpha = 0.16f)
                    ),
                    border = BorderStroke(1.dp, roseAccent.copy(alpha = if (confirmClearPage) 1f else 0.7f)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(vertical = 8.dp, horizontal = 12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(42.dp)
                        .testTag("eraser_clear_page_btn")
                ) {
                    Icon(
                        imageVector = if (confirmClearPage) Icons.Rounded.WarningAmber else Icons.Rounded.DeleteSweep,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (confirmClearPage) "Tap again to confirm" else "Clear Entire Page",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun EraserFilterToggleRow(
    label: String,
    checked: Boolean,
    tag: String,
    accent: Color,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = accent
            ),
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
fun StyleXTapeStudioPopover(
    state: AnnotationUiState,
    viewModel: AnnotationViewModel,
    onOpenColorPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val violetAccent = ElectricViolet
    val cyanAccent = CyanSpark
    val vibrantSwatches = listOf(
        0xFF38BDF8L,
        0xFF8B5CF6L,
        0xFFF43F5EL,
        0xFF10B981L,
        0xFFF59E0BL,
        0xFFEC4899L
    )

    Surface(
        modifier = modifier
            .width(275.dp)
            .testTag("tape_studio_popover"),
        shape = RoundedCornerShape(18.dp),
        color = Color(0xFF0F1123).copy(alpha = 0.96f),
        border = BorderStroke(
            1.2.dp,
            Brush.linearGradient(listOf(violetAccent.copy(alpha = 0.72f), cyanAccent.copy(alpha = 0.65f)))
        ),
        shadowElevation = 18.dp
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.ContentCopy,
                    contentDescription = null,
                    tint = cyanAccent,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Study Tape Studio",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = { viewModel.closePanel() },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close panel",
                        tint = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                color = IndigoBorder.copy(alpha = 0.55f)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Draw Mode",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TapeDrawMode.entries.forEach { mode ->
                        val selected = state.tapeDrawMode == mode
                        val tag = if (mode == TapeDrawMode.FREE_STRIP) "tape_mode_free_strip" else "tape_mode_box"
                        val icon = if (mode == TapeDrawMode.FREE_STRIP) Icons.Rounded.HorizontalRule else Icons.Rounded.CropSquare
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .testTag(tag)
                                .clickable { viewModel.setTapeDrawMode(mode) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) violetAccent.copy(alpha = 0.24f) else DeepIndigo.copy(alpha = 0.75f),
                            border = BorderStroke(
                                1.2.dp,
                                if (selected) cyanAccent else IndigoBorder.copy(alpha = 0.55f)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 9.dp, horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = mode.label,
                                    tint = if (selected) cyanAccent else Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = mode.label,
                                    color = Color.White,
                                    fontSize = 11.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Text(
                    text = "Washi Pattern",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    TapePattern.entries.forEach { pattern ->
                        val selected = state.tapePattern == pattern
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("tape_pattern_${pattern.name.lowercase()}")
                                .clickable { viewModel.setTapePattern(pattern) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) violetAccent.copy(alpha = 0.22f) else DeepIndigo.copy(alpha = 0.75f),
                            border = BorderStroke(
                                1.2.dp,
                                if (selected) cyanAccent else IndigoBorder.copy(alpha = 0.5f)
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(6.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Canvas(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(22.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                ) {
                                    val baseColor = Color(state.tapeColorArgb)
                                    drawRect(color = baseColor)
                                    when (pattern) {
                                        TapePattern.SOLID -> {
                                            drawLine(
                                                color = Color.White.copy(alpha = 0.28f),
                                                start = Offset(0f, 3f),
                                                end = Offset(size.width, 3f),
                                                strokeWidth = 2f
                                            )
                                        }
                                        TapePattern.STRIPES -> {
                                            var sx = -size.height
                                            while (sx < size.width + size.height) {
                                                drawLine(
                                                    color = Color.White.copy(alpha = 0.34f),
                                                    start = Offset(sx, size.height),
                                                    end = Offset(sx + size.height, 0f),
                                                    strokeWidth = 3f
                                                )
                                                sx += 9f
                                            }
                                        }
                                        TapePattern.DOTS -> {
                                            var dx = 6f
                                            while (dx < size.width) {
                                                var dy = 6f
                                                while (dy < size.height) {
                                                    drawCircle(
                                                        color = Color.White.copy(alpha = 0.42f),
                                                        radius = 2f,
                                                        center = Offset(dx, dy)
                                                    )
                                                    dy += 9f
                                                }
                                                dx += 9f
                                            }
                                        }
                                        TapePattern.GRID -> {
                                            var gx = 6f
                                            while (gx < size.width) {
                                                drawLine(
                                                    color = Color.White.copy(alpha = 0.30f),
                                                    start = Offset(gx, 0f),
                                                    end = Offset(gx, size.height),
                                                    strokeWidth = 1.5f
                                                )
                                                gx += 8f
                                            }
                                            var gy = 6f
                                            while (gy < size.height) {
                                                drawLine(
                                                    color = Color.White.copy(alpha = 0.30f),
                                                    start = Offset(0f, gy),
                                                    end = Offset(size.width, gy),
                                                    strokeWidth = 1.5f
                                                )
                                                gy += 8f
                                            }
                                        }
                                    }
                                }
                                Text(
                                    text = pattern.label,
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.8f),
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }

                // Thickness Slider & Strip Preview
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Thickness",
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${state.tapeThickness.roundToInt()} px",
                            color = cyanAccent,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Slider(
                        value = state.tapeThickness.coerceIn(16f, 84f),
                        onValueChange = { viewModel.setTapeThickness(it) },
                        valueRange = 16f..84f,
                        colors = SliderDefaults.colors(
                            thumbColor = cyanAccent,
                            activeTrackColor = cyanAccent,
                            inactiveTrackColor = IndigoBorder.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("tape_thickness_slider")
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(DeepIndigo.copy(alpha = 0.75f)),
                        contentAlignment = Alignment.Center
                    ) {
                        val previewH = ((state.tapeThickness / 84f) * 20f).coerceIn(4f, 20f).dp
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.84f)
                                .height(previewH)
                                .clip(RoundedCornerShape(4.dp))
                                .background(Color(state.tapeColorArgb))
                        )
                    }
                }

                // Color Swatches + Custom Color Picker
                Text(
                    text = "Tape Color",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    vibrantSwatches.forEachIndexed { idx, argb ->
                        val isSelected = state.tapeColorArgb == argb
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.2.dp,
                                    color = if (isSelected) Color.White else Color.White.copy(alpha = 0.45f),
                                    shape = CircleShape
                                )
                                .testTag("tape_color_swatch_$idx")
                                .clickable { viewModel.setTapeColor(argb) }
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.sweepGradient(
                                    listOf(
                                        Color(0xFFF43F5E),
                                        Color(0xFFF59E0B),
                                        Color(0xFF10B981),
                                        Color(0xFF38BDF8),
                                        Color(0xFF8B5CF6),
                                        Color(0xFFF43F5E)
                                    )
                                )
                            )
                            .border(1.5.dp, Color.White, CircleShape)
                            .testTag("tape_custom_color_btn")
                            .clickable { onOpenColorPicker() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "Custom Color",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}



