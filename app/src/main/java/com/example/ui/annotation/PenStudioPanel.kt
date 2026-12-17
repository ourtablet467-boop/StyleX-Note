package com.example.ui.annotation

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CanvasStroke
import com.example.data.model.PenInstrumentConfig
import com.example.data.model.PenLineType
import com.example.data.model.PenVariant
import com.example.data.model.PencilHardness
import com.example.data.model.StrokePoint
import com.example.ui.theme.*
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Compact, zero-scroll Pen Studio popover anchored directly beneath the Pen toolbar button.
 * Supports strictly the 4 StyleX pens: Fountain, Calligraphy, Ballpoint, Pencil (NO Softpaint).
 */
@Composable
fun PenStudioPanel(
    state: AnnotationUiState,
    viewModel: AnnotationViewModel,
    onDismiss: () -> Unit,
    onOpenColorPicker: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeVariant = state.penVariant
    val activeConfig = state.settings.penConfigs[activeVariant]
        ?: PenInstrumentConfig.defaultFor(activeVariant)

    fun updateConfig(transform: (PenInstrumentConfig) -> PenInstrumentConfig) {
        viewModel.updateActivePenConfig(transform(activeConfig))
    }

    val liveTestPoints = remember(activeVariant) { mutableStateListOf<StrokePoint>() }
    val inkColor = Color(state.activeColorArgb)
    val accentColor = if (inkColor.luminance() < 0.08f) SoftViolet else inkColor
    val thicknessMm = activeConfig.size / 10f

    Surface(
        modifier = modifier
            .width(280.dp)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Main).changes.forEach { it.consume() }
                    }
                }
            }
            .testTag("pen_studio_panel"),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF101530),
        shadowElevation = 22.dp,
        border = BorderStroke(1.dp, VioletGlow.copy(alpha = 0.55f))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // 1. Compact Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Pen Studio",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = {
                        liveTestPoints.clear()
                        viewModel.resetActivePenConfig()
                    },
                    modifier = Modifier
                        .size(26.dp)
                        .testTag("pen_studio_reset_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Reset pen settings",
                        tint = CyanSpark,
                        modifier = Modifier.size(16.dp)
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(26.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Pen Studio",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // 2. Interactive Touch-to-Test Live Preview Header (dot-grid background)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color(0xFF0A0F24),
                border = BorderStroke(1.dp, IndigoBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .testTag("pen_studio_preview_canvas")
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(activeVariant) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    liveTestPoints.clear()
                                    liveTestPoints.add(
                                        StrokePoint(
                                            x = offset.x.coerceIn(4f, size.width - 4f),
                                            y = offset.y.coerceIn(4f, size.height - 4f),
                                            pressure = 0.6f,
                                            tMs = System.currentTimeMillis()
                                        )
                                    )
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    liveTestPoints.add(
                                        StrokePoint(
                                            x = change.position.x.coerceIn(4f, size.width - 4f),
                                            y = change.position.y.coerceIn(4f, size.height - 4f),
                                            pressure = change.pressure.coerceIn(0.2f, 1f),
                                            tMs = System.currentTimeMillis()
                                        )
                                    )
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Subtle dot grid backdrop
                        val step = 14.dp.toPx()
                        var gx = step * 0.6f
                        while (gx < size.width) {
                            var gy = step * 0.5f
                            while (gy < size.height) {
                                drawCircle(
                                    color = Color(0xFF28325C),
                                    radius = 1.0.dp.toPx(),
                                    center = Offset(gx, gy)
                                )
                                gy += step
                            }
                            gx += step
                        }

                        val pts = if (liveTestPoints.size >= 2) {
                            liveTestPoints.toList()
                        } else {
                            InkEngine.samplePointsForPen(activeVariant, size.width, size.height)
                        }
                        val previewColorArgb = if (inkColor.luminance() < 0.05f) 0xFFE2E8F0L else state.activeColorArgb
                        val previewStroke = CanvasStroke(
                            id = "studio_preview",
                            points = pts,
                            colorArgb = previewColorArgb,
                            width = activeConfig.size,
                            opacity = activeConfig.opacity,
                            isHighlighter = false,
                            penVariant = activeVariant,
                            nibAngleDeg = activeConfig.nibAngleDeg,
                            strokeContrast = activeConfig.strokeContrast,
                            inkDensity = if (activeVariant == PenVariant.PENCIL) activeConfig.pencilHardness.darkness else activeConfig.inkDensity,
                            textureIntensity = if (activeVariant == PenVariant.PENCIL) activeConfig.pencilHardness.textureIntensity else activeConfig.textureIntensity,
                            softness = if (activeVariant == PenVariant.PENCIL) activeConfig.pencilHardness.softness else activeConfig.softness,
                            velocityResponse = activeConfig.velocityResponse,
                            pressureResponse = activeConfig.pressureResponse,
                            lineType = activeConfig.lineType,
                            pencilHardness = activeConfig.pencilHardness
                        )
                        InkEngine.drawStyledCanvasStroke(this, previewStroke, isSelected = false)
                    }
                    Text(
                        text = if (liveTestPoints.size >= 2) "Live Test" else "Touch-to-Test",
                        color = Color.White.copy(alpha = 0.58f),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                    if (liveTestPoints.size >= 2) {
                        Text(
                            text = "Clear",
                            color = CyanSpark,
                            fontSize = 9.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .clickable { liveTestPoints.clear() }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // 3. Strictly 4 Realistic Vertical Pen Nib Illustrations (Fountain, Calligraphy, Ballpoint, Pencil)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF0A0E22),
                border = BorderStroke(1.dp, IndigoBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp, vertical = 5.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PenVariant.entries.forEach { variant ->
                        val selected = activeVariant == variant
                        val liftOffset by animateDpAsState(
                            targetValue = if (selected) (-3).dp else 0.dp,
                            animationSpec = tween(durationMillis = 160),
                            label = "pen_lift_${variant.name}"
                        )
                        val tileInk = Color(state.settings.penConfigs[variant]?.colorArgb ?: state.activeColorArgb)
                        val glowTint = if (tileInk.luminance() < 0.08f) SoftViolet else tileInk

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .offset(y = liftOffset)
                                .clip(RoundedCornerShape(11.dp))
                                .testTag("pen_variant_${variant.name.lowercase()}")
                                .clickable { viewModel.setPenVariant(variant) },
                            shape = RoundedCornerShape(11.dp),
                            color = if (selected) glowTint.copy(alpha = 0.16f) else Color.Transparent,
                            border = if (selected) BorderStroke(1.3.dp, glowTint.copy(alpha = 0.85f)) else null
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 4.dp, horizontal = 2.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                RealisticVerticalPenNib(
                                    variant = variant,
                                    accentColor = glowTint,
                                    selected = selected,
                                    modifier = Modifier.size(width = 30.dp, height = 34.dp)
                                )
                                Text(
                                    text = when (variant) {
                                        PenVariant.FOUNTAIN -> "Fountain"
                                        PenVariant.CALLIGRAPHY -> "Calligraphy"
                                        PenVariant.BALLPOINT -> "Ballpoint"
                                        PenVariant.PENCIL -> "Pencil"
                                    },
                                    color = if (selected) Color.White else Color.White.copy(alpha = 0.68f),
                                    fontSize = 9.5.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // 4. Pen-Specific Controls (Thickness in mm + 0.4/0.8/1.5 quick chips + 2 tailored controls)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Thickness",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = String.format(Locale.US, "%.2f mm", thicknessMm),
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 11.sp,
                        modifier = Modifier.weight(1f)
                    )
                    listOf(0.4f to 4.0f, 0.8f to 8.0f, 1.5f to 15.0f).forEach { (mm, px) ->
                        val chipSelected = kotlin.math.abs(activeConfig.size - px) < 0.7f
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .testTag("pen_chip_${String.format(Locale.US, "%.1f", mm)}")
                                .clickable { updateConfig { it.copy(size = px) } },
                            shape = RoundedCornerShape(8.dp),
                            color = if (chipSelected) ElectricViolet else DeepIndigo,
                            border = BorderStroke(1.dp, if (chipSelected) SoftViolet else IndigoBorder)
                        ) {
                            Text(
                                text = String.format(Locale.US, "%.1f", mm),
                                color = Color.White,
                                fontSize = 10.sp,
                                fontWeight = if (chipSelected) FontWeight.Bold else FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Slider(
                    value = activeConfig.size,
                    onValueChange = { newVal -> updateConfig { it.copy(size = newVal) } },
                    valueRange = 2.0f..25.0f,
                    modifier = Modifier
                        .height(22.dp)
                        .testTag("pen_slider_size"),
                    colors = SliderDefaults.colors(
                        thumbColor = accentColor,
                        activeTrackColor = ElectricViolet
                    )
                )
            }

            when (activeVariant) {
                PenVariant.FOUNTAIN -> {
                    PenStudioCompactSlider(
                        label = "Stabilization",
                        valueText = "${(activeConfig.stabilization * 100).roundToInt()}%",
                        value = activeConfig.stabilization,
                        range = 0f..1f,
                        accent = accentColor,
                        tag = "pen_slider_stabilization",
                        onValueChange = { v -> updateConfig { it.copy(stabilization = v) } }
                    )
                    PenStudioCompactSlider(
                        label = "Pressure Sensitivity",
                        valueText = "${(activeConfig.pressureResponse * 100).roundToInt()}%",
                        value = activeConfig.pressureResponse,
                        range = 0f..1f,
                        accent = accentColor,
                        tag = "pen_slider_pressure",
                        onValueChange = { v -> updateConfig { it.copy(pressureResponse = v) } }
                    )
                }

                PenVariant.CALLIGRAPHY -> {
                    PenStudioCompactSlider(
                        label = "Stabilization",
                        valueText = "${(activeConfig.stabilization * 100).roundToInt()}%",
                        value = activeConfig.stabilization,
                        range = 0f..1f,
                        accent = accentColor,
                        tag = "pen_slider_stabilization",
                        onValueChange = { v -> updateConfig { it.copy(stabilization = v) } }
                    )
                }

                PenVariant.BALLPOINT -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "Line Type",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        PenLineType.entries.forEach { lt ->
                            val sel = activeConfig.lineType == lt
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .testTag("pen_line_${lt.name.lowercase()}")
                                    .clickable { updateConfig { it.copy(lineType = lt) } },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) ElectricViolet else DeepIndigo,
                                border = BorderStroke(1.dp, if (sel) SoftViolet else IndigoBorder)
                            ) {
                                Text(
                                    text = lt.label,
                                    color = Color.White,
                                    fontSize = 10.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    PenStudioCompactSlider(
                        label = "Stabilization",
                        valueText = "${(activeConfig.stabilization * 100).roundToInt()}%",
                        value = activeConfig.stabilization,
                        range = 0f..1f,
                        accent = accentColor,
                        tag = "pen_slider_stabilization",
                        onValueChange = { v -> updateConfig { it.copy(stabilization = v) } }
                    )
                }

                PenVariant.PENCIL -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Text(
                            text = "Hardness",
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        PencilHardness.entries.forEach { h ->
                            val sel = activeConfig.pencilHardness == h
                            Surface(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .testTag("pen_hardness_${h.label.lowercase()}")
                                    .clickable {
                                        updateConfig {
                                            it.copy(
                                                pencilHardness = h,
                                                graphiteDarkness = h.darkness,
                                                textureIntensity = h.textureIntensity,
                                                softness = h.softness
                                            )
                                        }
                                    },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) ElectricViolet else DeepIndigo,
                                border = BorderStroke(1.dp, if (sel) SoftViolet else IndigoBorder)
                            ) {
                                Text(
                                    text = h.label,
                                    color = Color.White,
                                    fontSize = 10.5.sp,
                                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                    PenStudioCompactSlider(
                        label = "Opacity",
                        valueText = "${(activeConfig.opacity * 100).roundToInt()}%",
                        value = activeConfig.opacity,
                        range = 0.20f..1f,
                        accent = accentColor,
                        tag = "pen_slider_opacity",
                        onValueChange = { v -> updateConfig { it.copy(opacity = v) } }
                    )
                }
            }

            // 5. Integrated Ink Colors Row at Bottom (6 Quick Swatches + Rainbow '+' Wheel)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val base5 = state.activeToolbarColors.takeIf { it.size == 5 } ?: PresetColors
                val fallbackPool = listOf(0xFF06B6D4L, 0xFFEF4444L, 0xFFEC4899L, 0xFFF59E0BL, 0xFF10B981L, 0xFF6366F1L, 0xFF111827L)
                val sixthSwatch = fallbackPool.firstOrNull { it !in base5 } ?: 0xFF06B6D4L
                val quickSwatches = base5 + sixthSwatch
                quickSwatches.forEachIndexed { idx, argb ->
                    val isSel = state.activeColorArgb == argb
                    Box(
                        modifier = Modifier
                            .size(25.dp)
                            .clip(CircleShape)
                            .background(Color(argb))
                            .border(
                                width = if (isSel) 2.2.dp else 1.dp,
                                color = if (isSel) Color.White else Color.White.copy(alpha = 0.30f),
                                shape = CircleShape
                            )
                            .testTag("pen_quick_color_$idx")
                            .clickable {
                                if (idx < 5) viewModel.selectToolbarColor(idx, argb)
                                else viewModel.selectAndRememberColor(argb, replaceActiveSlotIfMissing = true)
                            }
                    )
                }

                // Custom Rainbow '+' Color Wheel Button
                Box(
                    modifier = Modifier
                        .size(25.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.sweepGradient(
                                listOf(
                                    Color(0xFFEF4444),
                                    Color(0xFFF59E0B),
                                    Color(0xFF10B981),
                                    Color(0xFF06B6D4),
                                    Color(0xFF6366F1),
                                    Color(0xFFEC4899),
                                    Color(0xFFEF4444)
                                )
                            )
                        )
                        .border(1.2.dp, Color.White.copy(alpha = 0.85f), CircleShape)
                        .testTag("pen_studio_color_button")
                        .clickable { onOpenColorPicker() },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Custom Colour Picker",
                        tint = Color(0xFF0F172A),
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            // 6. Subtle Velocity / Hardware Pressure Indicator Pill
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFF171E3E),
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(if (state.hasHardwarePressureDetected) EmeraldAccent else SoftViolet)
                    )
                    Text(
                        text = if (state.hasHardwarePressureDetected) {
                            "Hardware Pressure Active"
                        } else {
                            "Velocity Engine Active"
                        },
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 9.5.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun PenStudioCompactSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    tag: String,
    onValueChange: (Float) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Text(valueText, color = Color.White.copy(alpha = 0.78f), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            modifier = Modifier
                .height(22.dp)
                .testTag(tag),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = ElectricViolet
            )
        )
    }
}

/**
 * Custom-drawn realistic vertical pen/pencil nib illustrations matching the StyleX dark studio look.
 */
@Composable
private fun RealisticVerticalPenNib(
    variant: PenVariant,
    accentColor: Color,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val metalLight = Color(0xFFF1F5F9)
    val metalMid = Color(0xFF94A3B8)
    val metalDark = Color(0xFF475569)
    val tintHighlight = if (selected) accentColor.copy(alpha = 0.45f) else Color.Transparent

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val cx = w * 0.5f

        when (variant) {
            PenVariant.FOUNTAIN -> {
                // Classic pointed split nib
                val nib = Path().apply {
                    moveTo(cx, h * 0.08f)
                    lineTo(cx + w * 0.25f, h * 0.48f)
                    lineTo(cx + w * 0.17f, h * 0.72f)
                    lineTo(cx - w * 0.17f, h * 0.72f)
                    lineTo(cx - w * 0.25f, h * 0.48f)
                    close()
                }
                drawPath(nib, Brush.horizontalGradient(listOf(metalLight, metalMid, metalDark)))
                if (selected) {
                    drawPath(nib, tintHighlight)
                }
                drawPath(nib, Color.White.copy(alpha = 0.55f), style = Stroke(width = 1.1f, join = StrokeJoin.Round))
                // Nib slit & breather hole
                drawLine(Color(0xFF1E293B), Offset(cx, h * 0.09f), Offset(cx, h * 0.44f), strokeWidth = 1.4f, cap = StrokeCap.Round)
                drawCircle(Color(0xFF1E293B), radius = w * 0.065f, center = Offset(cx, h * 0.47f))
                // Collar
                drawRoundRect(
                    brush = Brush.horizontalGradient(listOf(metalMid, metalLight, metalDark)),
                    topLeft = Offset(cx - w * 0.20f, h * 0.73f),
                    size = Size(w * 0.40f, h * 0.18f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
            }

            PenVariant.CALLIGRAPHY -> {
                // Broad beveled chisel calligraphy nib
                val chisel = Path().apply {
                    moveTo(cx - w * 0.09f, h * 0.13f)
                    lineTo(cx + w * 0.11f, h * 0.09f)
                    lineTo(cx + w * 0.24f, h * 0.50f)
                    lineTo(cx + w * 0.16f, h * 0.70f)
                    lineTo(cx - w * 0.16f, h * 0.70f)
                    lineTo(cx - w * 0.24f, h * 0.50f)
                    close()
                }
                drawPath(chisel, Brush.horizontalGradient(listOf(metalDark, metalLight, metalMid)))
                if (selected) {
                    drawPath(chisel, tintHighlight)
                }
                drawPath(chisel, Color.White.copy(alpha = 0.50f), style = Stroke(width = 1.1f))
                drawLine(Color(0xFF0F172A), Offset(cx, h * 0.12f), Offset(cx, h * 0.45f), strokeWidth = 1.3f)
                drawCircle(Color(0xFF0F172A), radius = w * 0.055f, center = Offset(cx, h * 0.47f))
                // Double collar rings
                drawRoundRect(
                    color = metalMid,
                    topLeft = Offset(cx - w * 0.20f, h * 0.72f),
                    size = Size(w * 0.40f, h * 0.08f),
                    cornerRadius = CornerRadius(3f, 3f)
                )
                drawRoundRect(
                    color = metalDark,
                    topLeft = Offset(cx - w * 0.22f, h * 0.82f),
                    size = Size(w * 0.44f, h * 0.10f),
                    cornerRadius = CornerRadius(3f, 3f)
                )
            }

            PenVariant.BALLPOINT -> {
                // Tapered brushed-metal cone + fine chrome ball tip
                drawCircle(metalLight, radius = w * 0.055f, center = Offset(cx, h * 0.11f))
                val tipCone = Path().apply {
                    moveTo(cx - w * 0.05f, h * 0.13f)
                    lineTo(cx + w * 0.05f, h * 0.13f)
                    lineTo(cx + w * 0.10f, h * 0.28f)
                    lineTo(cx - w * 0.10f, h * 0.28f)
                    close()
                }
                drawPath(tipCone, metalMid)
                val barrel = Path().apply {
                    moveTo(cx - w * 0.10f, h * 0.28f)
                    lineTo(cx + w * 0.10f, h * 0.28f)
                    lineTo(cx + w * 0.22f, h * 0.54f)
                    lineTo(cx + w * 0.22f, h * 0.92f)
                    lineTo(cx - w * 0.22f, h * 0.92f)
                    lineTo(cx - w * 0.22f, h * 0.54f)
                    close()
                }
                drawPath(barrel, Brush.horizontalGradient(listOf(metalDark, metalLight, metalMid)))
                if (selected) {
                    drawPath(barrel, tintHighlight)
                }
                drawLine(Color.White.copy(alpha = 0.5f), Offset(cx - w * 0.21f, h * 0.55f), Offset(cx + w * 0.21f, h * 0.55f), strokeWidth = 1f)
            }

            PenVariant.PENCIL -> {
                // Graphite lead point
                val lead = Path().apply {
                    moveTo(cx, h * 0.08f)
                    lineTo(cx + w * 0.085f, h * 0.22f)
                    lineTo(cx - w * 0.085f, h * 0.22f)
                    close()
                }
                drawPath(lead, Color(0xFF334155))
                // Sharpened wood collar
                val wood = Path().apply {
                    moveTo(cx - w * 0.085f, h * 0.22f)
                    lineTo(cx + w * 0.085f, h * 0.22f)
                    lineTo(cx + w * 0.21f, h * 0.44f)
                    lineTo(cx - w * 0.21f, h * 0.44f)
                    close()
                }
                drawPath(wood, Brush.horizontalGradient(listOf(Color(0xFFD99B66), Color(0xFFF3C89B), Color(0xFFC2824F))))
                // 3-facet hexagonal pencil body
                drawRect(
                    color = Color(0xFF475569),
                    topLeft = Offset(cx - w * 0.21f, h * 0.44f),
                    size = Size(w * 0.14f, h * 0.48f)
                )
                drawRect(
                    color = Color(0xFF64748B),
                    topLeft = Offset(cx - w * 0.07f, h * 0.44f),
                    size = Size(w * 0.14f, h * 0.48f)
                )
                drawRect(
                    color = Color(0xFF334155),
                    topLeft = Offset(cx + w * 0.07f, h * 0.44f),
                    size = Size(w * 0.14f, h * 0.48f)
                )
                if (selected) {
                    drawRect(
                        color = tintHighlight,
                        topLeft = Offset(cx - w * 0.21f, h * 0.44f),
                        size = Size(w * 0.42f, h * 0.48f)
                    )
                }
            }
        }
    }
}
