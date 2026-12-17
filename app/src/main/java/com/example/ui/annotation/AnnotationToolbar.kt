package com.example.ui.annotation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.InputMode
import com.example.data.model.ToolType
import com.example.ui.theme.*

/**
 * Single unified upper toolbar matching the StyleX Midnight Navy + Electric Violet design.
 * Fixed non-customizable order covering all 25 required tools across Groups A through K.
 */
@Composable
fun AnnotationToolbar(
    state: AnnotationUiState,
    onBack: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onSelectTool: (ToolType) -> Unit,
    onImportImage: () -> Unit,
    onOpenPanel: (WorkspacePanel) -> Unit,
    onToggleInputMode: () -> Unit,
    onSelectColor: (Long) -> Unit,
    onSelectThicknessSlot: (Int) -> Unit,
    onToggleFullscreen: () -> Unit,
    modifier: Modifier = Modifier,
    onSelectToolbarColor: (Int, Long) -> Unit = { _, argb -> onSelectColor(argb) },
    onToggleFavouriteColor: (Long) -> Unit = {},
    onReportAnchor: (WorkspacePanel, Float) -> Unit = { _, _ -> },
    onToolbarBottomMeasured: (Float) -> Unit = {}
) {
    val barBrush = Brush.horizontalGradient(
        colors = listOf(MidnightNavy, MidnightNavyElevated, DeepIndigo, MidnightNavy)
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { coords ->
                onToolbarBottomMeasured(coords.boundsInRoot().bottom)
            }
            .shadow(
                elevation = 10.dp,
                shape = RoundedCornerShape(0.dp),
                ambientColor = ElectricViolet,
                spotColor = ElectricViolet
            ),
        shape = RoundedCornerShape(0.dp),
        color = Color.Transparent
    ) {
        Column(modifier = Modifier.fillMaxWidth().background(barBrush)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 3.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Pinned GROUP A: Navigation & History (Always visible regardless of horizontal scroll)
                ToolbarIconBtn(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tag = "toolbar_back_button",
                    onClick = onBack
                )
                ToolbarDivider()
                ToolbarIconBtn(
                    icon = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = stringResource(R.string.cd_undo),
                    tag = "toolbar_undo_button",
                    enabled = state.canUndo,
                    onClick = onUndo
                )
                ToolbarIconBtn(
                    icon = Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = stringResource(R.string.cd_redo),
                    tag = "toolbar_redo_button",
                    enabled = state.canRedo,
                    onClick = onRedo
                )
                ToolbarDivider()

                // Scrollable Tools (Groups B through K)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(1.dp)
                ) {
            // GROUP B: Writing Tools (4. Pen, 5. Highlighter, 6. Tape, 7. Eraser)
            ToolbarCustomToolBtn(
                contentDescription = stringResource(R.string.cd_pen),
                tag = "toolbar_pen_button",
                selected = state.activeTool == ToolType.PEN,
                hasDropdown = true,
                modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.PEN_SETTINGS, it.boundsInRoot().center.x) },
                onClick = { onSelectTool(ToolType.PEN) }
            ) {
                PenNibVectorIcon(
                    tint = Color.White,
                    accent = if (state.activeTool == ToolType.PEN) ElectricViolet else DeepIndigo
                )
            }
            ToolbarCustomToolBtn(
                contentDescription = stringResource(R.string.cd_highlighter),
                tag = "toolbar_highlighter_button",
                selected = state.activeTool == ToolType.HIGHLIGHTER,
                hasDropdown = true,
                modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.HIGHLIGHTER_SETTINGS, it.boundsInRoot().center.x) },
                onClick = { onSelectTool(ToolType.HIGHLIGHTER) }
            ) {
                HighlighterMarkerVectorIcon(
                    bodyFill = AmberHighlighter,
                    outlineTint = Color.White
                )
            }
            ToolbarCustomToolBtn(
                contentDescription = stringResource(R.string.cd_tape),
                tag = "toolbar_tape_button",
                selected = state.activeTool == ToolType.TAPE,
                hasDropdown = false,
                modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.TAPE_SETTINGS, it.boundsInRoot().center.x) },
                onClick = { onSelectTool(ToolType.TAPE) }
            ) {
                TapeRollVectorIcon(tint = if (state.activeTool == ToolType.TAPE) Color.White else CyanSpark)
            }
            ToolbarCustomToolBtn(
                contentDescription = stringResource(R.string.cd_eraser),
                tag = "toolbar_eraser_button",
                selected = state.activeTool == ToolType.ERASER,
                hasDropdown = true,
                modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.ERASER_SETTINGS, it.boundsInRoot().center.x) },
                onClick = { onSelectTool(ToolType.ERASER) }
            ) {
                EraserBlockVectorIcon(tint = Color(0xFFE2E8F0))
            }
            ToolbarDivider()

            // GROUP C: Selection & Drawing (8. Lasso, 9. Shapes, 10. Text)
            ToolbarCustomToolBtn(
                contentDescription = stringResource(R.string.cd_lasso),
                tag = "toolbar_lasso_button",
                selected = state.activeTool == ToolType.LASSO,
                hasDropdown = true,
                modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.LASSO_SETTINGS, it.boundsInRoot().center.x) },
                onClick = { onSelectTool(ToolType.LASSO) }
            ) {
                LassoPointerVectorIcon(
                    loopTint = Color.White,
                    fillTint = CyanSpark.copy(alpha = 0.28f)
                )
            }
            ToolbarToolBtn(
                icon = Icons.Rounded.Category,
                contentDescription = stringResource(R.string.cd_shapes),
                tag = "toolbar_shapes_button",
                selected = state.activeTool == ToolType.SHAPES,
                hasDropdown = true,
                tint = Color(0xFFE2E8F0),
                modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.SHAPES_PICKER, it.boundsInRoot().center.x) },
                onClick = { onSelectTool(ToolType.SHAPES) }
            )
            ToolbarToolBtn(
                icon = Icons.Rounded.Title,
                contentDescription = stringResource(R.string.cd_text),
                tag = "toolbar_text_button",
                selected = state.activeTool == ToolType.TEXT,
                tint = Color.White,
                modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.TEXT_FORMAT, it.boundsInRoot().center.x) },
                onClick = { onSelectTool(ToolType.TEXT) }
            )
            ToolbarDivider()

            // GROUP D: Media (11. Import Images, 12. Import Video, 13. Clipboard Storer)
            ToolbarIconBtn(
                icon = Icons.Rounded.Image,
                contentDescription = stringResource(R.string.cd_import_image),
                tag = "toolbar_image_button",
                onClick = onImportImage
            )
            ToolbarIconBtn(
                icon = Icons.Rounded.OndemandVideo,
                contentDescription = stringResource(R.string.cd_import_video),
                tag = "toolbar_video_button",
                selected = state.activePanel == WorkspacePanel.VIDEO_BOOKMARKS,
                modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.VIDEO_BOOKMARKS, it.boundsInRoot().center.x) },
                onClick = { onOpenPanel(WorkspacePanel.VIDEO_BOOKMARKS) }
            )
            ToolbarIconBtn(
                icon = Icons.Rounded.ContentCopy,
                contentDescription = stringResource(R.string.cd_clipboard),
                tag = "toolbar_clipboard_button",
                selected = state.activePanel == WorkspacePanel.CLIPBOARD_STORER,
                modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.CLIPBOARD_STORER, it.boundsInRoot().center.x) },
                onClick = { onOpenPanel(WorkspacePanel.CLIPBOARD_STORER) }
            )
            ToolbarDivider()

            // GROUP E: Geometry (14. Geometry Box)
            ToolbarIconBtn(
                icon = Icons.Rounded.Straighten,
                contentDescription = stringResource(R.string.cd_geometry_box),
                tag = "toolbar_geometry_button",
                selected = state.geometryInstrument != com.example.data.model.GeometryInstrument.NONE ||
                    state.activePanel == WorkspacePanel.GEOMETRY_BOX,
                modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.GEOMETRY_BOX, it.boundsInRoot().center.x) },
                onClick = { onOpenPanel(WorkspacePanel.GEOMETRY_BOX) }
            )

            // GROUP F: Laser (15. Laser)
            ToolbarToolBtn(
                icon = Icons.Rounded.Flare,
                contentDescription = stringResource(R.string.cd_laser),
                tag = "toolbar_laser_button",
                selected = state.activeTool == ToolType.LASER,
                hasDropdown = true,
                tint = RosePdf,
                modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.LASER_SETTINGS, it.boundsInRoot().center.x) },
                onClick = { onSelectTool(ToolType.LASER) }
            )
            ToolbarDivider()

            // GROUP G: Time & Audio (16. Timer, 17. Audio Recorder)
            Box(contentAlignment = Alignment.TopEnd) {
                ToolbarIconBtn(
                    icon = Icons.Rounded.Timer,
                    contentDescription = stringResource(R.string.cd_timer),
                    tag = "toolbar_timer_button",
                    selected = state.activePanel == WorkspacePanel.TIMER || state.timerRunning,
                    modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.TIMER, it.boundsInRoot().center.x) },
                    onClick = { onOpenPanel(WorkspacePanel.TIMER) }
                )
                if (state.timerRunning) {
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .size(7.dp)
                            .clip(CircleShape)
                            .background(EmeraldAccent)
                    )
                }
            }
            Box(contentAlignment = Alignment.TopEnd) {
                ToolbarIconBtn(
                    icon = Icons.Rounded.Mic,
                    contentDescription = stringResource(R.string.cd_audio_recorder),
                    tag = "toolbar_audio_button",
                    selected = state.activePanel == WorkspacePanel.AUDIO_RECORDER || state.isRecordingAudio,
                    modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.AUDIO_RECORDER, it.boundsInRoot().center.x) },
                    onClick = { onOpenPanel(WorkspacePanel.AUDIO_RECORDER) }
                )
                if (state.isRecordingAudio) {
                    Box(
                        modifier = Modifier
                            .padding(4.dp)
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(RosePdf)
                    )
                }
            }
            ToolbarDivider()

            // GROUP H: Productivity (18. Table, 19. AI, 20. Calculator)
            Surface(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .onGloballyPositioned { onReportAnchor(WorkspacePanel.TABLE_EDITOR, it.boundsInRoot().center.x) }
                    .testTag("toolbar_table_button")
                    .clickable { onOpenPanel(WorkspacePanel.TABLE_EDITOR) },
                shape = RoundedCornerShape(10.dp),
                color = if (state.activePanel == WorkspacePanel.TABLE_EDITOR) ElectricViolet else Color.Transparent
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.TableChart,
                        contentDescription = stringResource(R.string.cd_table),
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
            ToolbarIconBtn(
                icon = Icons.Rounded.AutoAwesome,
                contentDescription = stringResource(R.string.cd_ai_assistant),
                tag = "toolbar_ai_button",
                selected = state.activePanel == WorkspacePanel.AI_ASSISTANT,
                tint = CyanSpark,
                modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.AI_ASSISTANT, it.boundsInRoot().center.x) },
                onClick = { onOpenPanel(WorkspacePanel.AI_ASSISTANT) }
            )
            ToolbarIconBtn(
                icon = Icons.Rounded.Calculate,
                contentDescription = stringResource(R.string.cd_calculator),
                tag = "toolbar_calculator_button",
                selected = state.activePanel == WorkspacePanel.CALCULATOR,
                tint = Color.White,
                modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.CALCULATOR, it.boundsInRoot().center.x) },
                onClick = { onOpenPanel(WorkspacePanel.CALCULATOR) }
            )
            ToolbarDivider()

            // GROUP I: Input Mode (21. Stylus / Finger Switch)
            Surface(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .testTag("toolbar_input_mode_toggle")
                    .clickable { onToggleInputMode() },
                shape = RoundedCornerShape(18.dp),
                color = DeepIndigo,
                border = BorderStroke(1.dp, SoftViolet.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (state.inputMode == InputMode.STYLUS) ElectricViolet else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Stylus mode",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (state.inputMode == InputMode.FINGER) ElectricViolet else Color.Transparent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PanToolAlt,
                            contentDescription = "Finger mode",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
            ToolbarDivider()

            // GROUP J: Colour & Thickness (5 Reactive Swatches with integrated active-swatch dropdown & #A78BFA square frame + Favourite ★ button, 3 Customizable Thickness Slots)
            var favMenuExpanded by remember { mutableStateOf(false) }
            val toolbarColors = state.activeToolbarColors.takeIf { it.size == 5 } ?: PresetColors
            val activeSwatchSlot = toolbarColors.indexOf(state.activeColorArgb).let {
                if (it >= 0) it else state.activeToolbarSlot.coerceIn(0, toolbarColors.lastIndex)
            }
            val isCurrentColorFav = state.activeColorArgb in state.settings.favouriteColors

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier
                    .padding(horizontal = 3.dp)
                    .onGloballyPositioned { onReportAnchor(WorkspacePanel.COLOR_PICKER, it.boundsInRoot().center.x) }
            ) {
                toolbarColors.forEachIndexed { index, argb ->
                    val selected = index == activeSwatchSlot
                    val swatchColor = Color(argb)
                    val chevronTint = if (swatchColor.luminance() > 0.55f) Color(0xFF0F172A) else Color.White
                    Box(
                        modifier = Modifier
                            .size(29.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .testTag("toolbar_color_$index")
                            .then(
                                if (!selected) {
                                    Modifier.clickable { onSelectToolbarColor(index, argb) }
                                } else {
                                    Modifier
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(6.dp))
                                .then(
                                    if (selected) {
                                        Modifier
                                            .background(SoftViolet.copy(alpha = 0.14f))
                                            .border(1.5.dp, Color(0xFFA78BFA), RoundedCornerShape(6.dp))
                                            .testTag("toolbar_color_picker_button")
                                            .clickable { onOpenPanel(WorkspacePanel.COLOR_PICKER) }
                                    } else {
                                        Modifier
                                    }
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(21.dp)
                                    .clip(CircleShape)
                                    .background(swatchColor)
                                    .border(
                                        width = if (selected) 1.2.dp else 1.dp,
                                        color = if (selected) Color.White.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.35f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                if (selected) {
                                    Icon(
                                        imageVector = Icons.Rounded.KeyboardArrowDown,
                                        contentDescription = "Open Colour Palette",
                                        tint = chevronTint,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Right Reactive Favourite Colour Selector button (★)
                Box {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(if (isCurrentColorFav) AmberHighlighter.copy(alpha = 0.18f) else DeepIndigo)
                            .border(
                                width = if (isCurrentColorFav) 1.5.dp else 1.dp,
                                color = if (isCurrentColorFav) AmberHighlighter else AmberHighlighter.copy(alpha = 0.55f),
                                shape = CircleShape
                            )
                            .testTag("toolbar_fav_colors_button")
                            .clickable { favMenuExpanded = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (isCurrentColorFav) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            contentDescription = "Favourite Colours",
                            tint = if (isCurrentColorFav) AmberHighlighter else AmberHighlighter.copy(alpha = 0.8f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = favMenuExpanded,
                        onDismissRequest = { favMenuExpanded = false },
                        containerColor = MidnightNavyElevated
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (isCurrentColorFav) "Remove Active Colour ★" else "Save Active Colour to ★",
                                    color = if (isCurrentColorFav) RosePdf else AmberHighlighter,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (isCurrentColorFav) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                    contentDescription = null,
                                    tint = if (isCurrentColorFav) AmberHighlighter else SoftViolet,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            modifier = Modifier.testTag("toolbar_fav_toggle_active"),
                            onClick = {
                                onToggleFavouriteColor(state.activeColorArgb)
                            }
                        )
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    state.settings.favouriteColors.take(6).forEach { favArgb ->
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color(favArgb))
                                                .border(
                                                    width = if (state.activeColorArgb == favArgb) 2.5.dp else 1.dp,
                                                    color = if (state.activeColorArgb == favArgb) Color.White else IndigoBorder,
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    onSelectColor(favArgb)
                                                    favMenuExpanded = false
                                                }
                                        )
                                    }
                                    if (state.settings.favouriteColors.isEmpty()) {
                                        Text("No favourites yet", color = Color.White.copy(alpha = 0.7f), fontSize = 11.sp)
                                    }
                                }
                            },
                            onClick = {}
                        )
                        DropdownMenuItem(
                            text = {
                                Text("Open Colour Palette", color = CyanSpark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            },
                            leadingIcon = {
                                Icon(Icons.Rounded.Palette, contentDescription = null, tint = CyanSpark, modifier = Modifier.size(16.dp))
                            },
                            onClick = {
                                favMenuExpanded = false
                                onOpenPanel(WorkspacePanel.COLOR_PICKER)
                            }
                        )
                    }
                }
            }
            ToolbarDivider()

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = DeepIndigo,
                border = BorderStroke(1.dp, IndigoBorder),
                modifier = Modifier.onGloballyPositioned { onReportAnchor(WorkspacePanel.THICKNESS_CUSTOMIZER, it.boundsInRoot().center.x) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 3.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    state.settings.customThicknesses.forEachIndexed { idx, thickness ->
                        val selected = state.activeThicknessSlot == idx
                        val lineHeight = (thickness / 3.2f).coerceIn(1.5f, 6.8f).dp
                        Box(
                            modifier = Modifier
                                .size(width = 26.dp, height = 26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(if (selected) ElectricViolet else Color.Transparent)
                                .testTag("toolbar_thickness_$idx")
                                .clickable { onSelectThicknessSlot(idx) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(14.dp)
                                    .height(lineHeight)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(Color.White)
                            )
                        }
                    }
                }
            }
            ToolbarDivider()

            // GROUP K: Display & More (24. Fullscreen, 25. Three-dot More Menu)
            ToolbarIconBtn(
                icon = if (state.isToolbarCollapsed) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen,
                contentDescription = stringResource(R.string.cd_fullscreen),
                tag = "toolbar_fullscreen_button",
                onClick = onToggleFullscreen
            )

            Surface(
                modifier = Modifier
                    .height(34.dp)
                    .width(32.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .onGloballyPositioned { onReportAnchor(WorkspacePanel.MORE_MENU, it.boundsInRoot().center.x) }
                    .testTag("toolbar_more_menu_button")
                    .clickable { onOpenPanel(WorkspacePanel.MORE_MENU) },
                shape = RoundedCornerShape(10.dp),
                color = if (state.activePanel == WorkspacePanel.MORE_MENU) ElectricVioletBright else ElectricViolet
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.cd_more_menu),
                        tint = Color.White,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
                }
            }
            HorizontalDivider(color = VioletGlow.copy(alpha = 0.42f), thickness = 1.dp)
        }
    }
}

@Composable
private fun ToolbarDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 2.dp)
            .width(1.dp)
            .height(20.dp)
            .background(Color.White.copy(alpha = 0.16f))
    )
}

@Composable
private fun ToolbarIconBtn(
    icon: ImageVector,
    contentDescription: String,
    tag: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    selected: Boolean = false,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    val bg = if (selected) ElectricViolet else Color.Transparent
    val iconTint = when {
        !enabled -> Color.White.copy(alpha = 0.30f)
        selected -> Color.White
        else -> tint
    }
    Box(
        modifier = modifier
            .size(34.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(bg)
            .testTag(tag)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconTint,
            modifier = Modifier.size(19.dp)
        )
    }
}

@Composable
private fun ToolbarToolBtn(
    icon: ImageVector,
    contentDescription: String,
    tag: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    hasDropdown: Boolean = false,
    tint: Color = Color.White,
    onClick: () -> Unit
) {
    val bgBrush = if (selected) {
        Brush.linearGradient(listOf(ElectricViolet, ElectricVioletBright))
    } else {
        Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
    }

    Box(
        modifier = modifier
            .height(34.dp)
            .defaultMinSize(minWidth = 34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgBrush)
            .then(
                if (selected) Modifier.border(1.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(10.dp))
                else Modifier
            )
            .testTag(tag)
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (selected) Color.White else tint,
                modifier = Modifier.size(19.dp)
            )
            if (hasDropdown) {
                Icon(
                    imageVector = Icons.Rounded.ArrowDropDown,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = if (selected) 0.95f else 0.6f),
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
private fun ToolbarCustomToolBtn(
    contentDescription: String,
    tag: String,
    selected: Boolean,
    hasDropdown: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    iconContent: @Composable () -> Unit
) {
    val bgBrush = if (selected) {
        Brush.linearGradient(listOf(ElectricViolet, ElectricVioletBright))
    } else {
        Brush.linearGradient(listOf(Color.Transparent, Color.Transparent))
    }

    Box(
        modifier = modifier
            .height(34.dp)
            .defaultMinSize(minWidth = 34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(bgBrush)
            .then(
                if (selected) Modifier.border(1.dp, Color.White.copy(alpha = 0.38f), RoundedCornerShape(10.dp))
                else Modifier
            )
            .testTag(tag)
            .clickable(onClick = onClick)
            .padding(horizontal = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(1.dp)
        ) {
            Box(
                modifier = Modifier.size(19.dp),
                contentAlignment = Alignment.Center
            ) {
                iconContent()
            }
            if (hasDropdown) {
                Icon(
                    imageVector = Icons.Rounded.ArrowDropDown,
                    contentDescription = contentDescription,
                    tint = Color.White.copy(alpha = if (selected) 0.95f else 0.6f),
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
private fun PenNibVectorIcon(tint: Color, accent: Color) {
    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val nib = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.12f, h * 0.88f)
            lineTo(w * 0.30f, h * 0.38f)
            lineTo(w * 0.72f, h * 0.14f)
            lineTo(w * 0.88f, h * 0.30f)
            lineTo(w * 0.64f, h * 0.72f)
            close()
        }
        drawPath(nib, color = tint)
        drawLine(
            color = accent,
            start = androidx.compose.ui.geometry.Offset(w * 0.14f, h * 0.86f),
            end = androidx.compose.ui.geometry.Offset(w * 0.48f, h * 0.52f),
            strokeWidth = 2.2f,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
        drawCircle(
            color = accent,
            radius = w * 0.085f,
            center = androidx.compose.ui.geometry.Offset(w * 0.50f, h * 0.50f)
        )
    }
}

@Composable
private fun HighlighterMarkerVectorIcon(bodyFill: Color, outlineTint: Color) {
    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val body = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.32f, h * 0.54f)
            lineTo(w * 0.60f, h * 0.18f)
            lineTo(w * 0.86f, h * 0.38f)
            lineTo(w * 0.54f, h * 0.72f)
            close()
        }
        drawPath(body, color = bodyFill)
        drawPath(
            body,
            color = outlineTint,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        )
        val tip = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.32f, h * 0.54f)
            lineTo(w * 0.54f, h * 0.72f)
            lineTo(w * 0.26f, h * 0.88f)
            lineTo(w * 0.14f, h * 0.78f)
            close()
        }
        drawPath(
            tip,
            color = outlineTint,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2f, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        )
    }
}

@Composable
private fun TapeRollVectorIcon(tint: Color) {
    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val c = androidx.compose.ui.geometry.Offset(w * 0.44f, h * 0.46f)
        drawCircle(
            color = tint,
            radius = w * 0.32f,
            center = c,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.4f)
        )
        drawCircle(
            color = tint,
            radius = w * 0.14f,
            center = c,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.0f)
        )
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(w * 0.44f, h * 0.78f),
            end = androidx.compose.ui.geometry.Offset(w * 0.90f, h * 0.78f),
            strokeWidth = 2.6f,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
    }
}

@Composable
private fun EraserBlockVectorIcon(tint: Color) {
    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val block = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.18f, h * 0.62f)
            lineTo(w * 0.56f, h * 0.20f)
            lineTo(w * 0.86f, h * 0.48f)
            lineTo(w * 0.48f, h * 0.84f)
            lineTo(w * 0.30f, h * 0.84f)
            close()
        }
        drawPath(
            block,
            color = tint,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.2f, join = androidx.compose.ui.graphics.StrokeJoin.Round)
        )
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(w * 0.34f, h * 0.46f),
            end = androidx.compose.ui.geometry.Offset(w * 0.64f, h * 0.70f),
            strokeWidth = 2.0f
        )
        drawLine(
            color = tint,
            start = androidx.compose.ui.geometry.Offset(w * 0.32f, h * 0.84f),
            end = androidx.compose.ui.geometry.Offset(w * 0.88f, h * 0.84f),
            strokeWidth = 2.4f,
            cap = androidx.compose.ui.graphics.StrokeCap.Round
        )
    }
}

@Composable
private fun LassoPointerVectorIcon(loopTint: Color, fillTint: Color) {
    androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val loop = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.16f, h * 0.38f)
            cubicTo(w * 0.10f, h * 0.14f, w * 0.78f, h * 0.10f, w * 0.72f, h * 0.44f)
            cubicTo(w * 0.68f, h * 0.72f, w * 0.20f, h * 0.76f, w * 0.16f, h * 0.38f)
            close()
        }
        drawPath(loop, color = fillTint)
        drawPath(
            loop,
            color = loopTint,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = 2.1f,
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5f, 4f), 0f)
            )
        )
        val arrow = androidx.compose.ui.graphics.Path().apply {
            moveTo(w * 0.48f, h * 0.50f)
            lineTo(w * 0.88f, h * 0.68f)
            lineTo(w * 0.68f, h * 0.76f)
            lineTo(w * 0.58f, h * 0.94f)
            close()
        }
        drawPath(arrow, color = loopTint)
    }
}
