package com.example.ui.common

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import com.example.data.model.PaperTemplate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt

fun isPaperColorDark(argb: Long): Boolean {
    val c = Color(argb)
    val lum = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue
    return lum < 0.38f
}

/**
 * Shared scale-independent vector paper pattern renderer used identically on:
 * - Full-screen AnnotationCanvas pages
 * - StyleX Template Studio live thumbnails (reacting instantaneously to paper tint, density 1..10, lineWidth 1..10)
 * - Home screen & Pages Manager thumbnails
 */
fun DrawScope.drawPaperTemplatePattern(
    template: PaperTemplate,
    backgroundColorArgb: Long = 0xFFFFFFFFL,
    marginLeft: Float = 0f,
    marginTop: Float = 0f,
    marginRight: Float = size.width,
    marginBottom: Float = size.height,
    density: Int = 5,
    lineWidth: Float = 1.52f,
    isThumbnail: Boolean = false
) {
    val width = (marginRight - marginLeft).coerceAtLeast(16f)
    val height = (marginBottom - marginTop).coerceAtLeast(16f)
    val isDark = isPaperColorDark(backgroundColorArgb)

    val lineColor = if (isDark) Color(0xFF475569).copy(alpha = 0.62f) else Color(0xFFD2DAEC)
    val majorColor = if (isDark) Color(0xFF64748B).copy(alpha = 0.85f) else Color(0xFF94A3B8)
    val cueLineColor = if (isDark) Color(0xFFFB7185).copy(alpha = 0.68f) else Color(0xFFE11D48).copy(alpha = 0.55f)

    // Higher density -> smaller spacing; 5 -> 1.0x reference
    val densityFactor = (1.55f - density.coerceIn(1, 10) * 0.11f).coerceIn(0.42f, 1.48f)
    val unit = minOf(width, height) / 100f
    val stroke = if (isThumbnail) {
        (lineWidth * (minOf(width, height) / 260f).coerceIn(0.35f, 0.85f)).coerceAtLeast(0.55f)
    } else {
        lineWidth.coerceIn(0.4f, 4.5f)
    }

    val canonical = template.canonical()

    clipRect(left = marginLeft, top = marginTop, right = marginRight, bottom = marginBottom) {
        when (canonical) {
            PaperTemplate.BLANK -> Unit

            PaperTemplate.RULE -> {
                val step = (5.0f * unit * densityFactor).coerceAtLeast(if (isThumbnail) 4f else 18f)
                var y = marginTop + step * 1.1f
                while (y < marginBottom - step * 0.25f) {
                    drawLine(lineColor, Offset(marginLeft, y), Offset(marginRight, y), strokeWidth = stroke)
                    y += step
                }
            }

            PaperTemplate.GRID -> {
                val step = (4.6f * unit * densityFactor).coerceAtLeast(if (isThumbnail) 4f else 16f)
                var x = marginLeft + step
                while (x < marginRight) {
                    drawLine(lineColor, Offset(x, marginTop), Offset(x, marginBottom), strokeWidth = stroke * 0.9f)
                    x += step
                }
                var y = marginTop + step
                while (y < marginBottom) {
                    drawLine(lineColor, Offset(marginLeft, y), Offset(marginRight, y), strokeWidth = stroke * 0.9f)
                    y += step
                }
            }

            PaperTemplate.DOT -> {
                val step = (4.4f * unit * densityFactor).coerceAtLeast(if (isThumbnail) 4f else 14f)
                val radius = (stroke * (if (isThumbnail) 1.35f else 1.55f)).coerceAtLeast(0.75f)
                var x = marginLeft + step
                while (x < marginRight) {
                    var y = marginTop + step
                    while (y < marginBottom) {
                        drawCircle(majorColor, radius = radius, center = Offset(x, y))
                        y += step
                    }
                    x += step
                }
            }

            PaperTemplate.HEXAGONAL_GRID -> {
                val r = (3.4f * unit * densityFactor).coerceAtLeast(if (isThumbnail) 3.8f else 12f)
                val dx = r * 1.5f
                val dy = r * sqrt(3f)
                var col = 0
                var x = marginLeft + r
                while (x < marginRight + r) {
                    var y = marginTop + if (col % 2 == 0) r else r + dy / 2f
                    while (y < marginBottom + r) {
                        val hexPath = Path().apply {
                            for (i in 0 until 6) {
                                val angle = PI / 3.0 * i
                                val hx = x + (r * cos(angle)).toFloat()
                                val hy = y + (r * sin(angle)).toFloat()
                                if (i == 0) moveTo(hx, hy) else lineTo(hx, hy)
                            }
                            close()
                        }
                        drawPath(hexPath, lineColor, style = Stroke(width = stroke * 0.92f))
                        y += dy
                    }
                    x += dx
                    col++
                }
            }

            PaperTemplate.CORNELL_A -> {
                val headerY = marginTop + height * 0.085f
                val cueX = marginLeft + width * 0.30f
                val summaryY = (marginBottom - height * 0.11f).coerceAtLeast(headerY + height * 0.25f)
                val step = (4.6f * unit * densityFactor).coerceAtLeast(if (isThumbnail) 3.8f else 16f)

                var y = headerY + step
                while (y < summaryY) {
                    drawLine(lineColor, Offset(marginLeft, y), Offset(marginRight, y), strokeWidth = stroke)
                    y += step
                }
                drawLine(majorColor, Offset(marginLeft, headerY), Offset(marginRight, headerY), strokeWidth = stroke * 1.45f)
                drawLine(cueLineColor, Offset(cueX, headerY), Offset(cueX, summaryY), strokeWidth = stroke * 1.45f)
                drawLine(majorColor, Offset(marginLeft, summaryY), Offset(marginRight, summaryY), strokeWidth = stroke * 1.45f)
            }

            PaperTemplate.CORNELL_B -> {
                val cueX = marginLeft + width * 0.34f
                val step = (4.6f * unit * densityFactor).coerceAtLeast(if (isThumbnail) 3.8f else 16f)
                var y = marginTop + step
                while (y < marginBottom - step * 0.25f) {
                    drawLine(lineColor, Offset(cueX, y), Offset(marginRight, y), strokeWidth = stroke)
                    y += step
                }
                drawLine(majorColor, Offset(cueX, marginTop), Offset(cueX, marginBottom), strokeWidth = stroke * 1.55f)
            }

            PaperTemplate.LEGAL -> {
                val headerY = marginTop + height * 0.12f
                val marginX = marginLeft + width * 0.14f
                val step = (4.6f * unit * densityFactor).coerceAtLeast(if (isThumbnail) 3.8f else 16f)
                var y = headerY
                while (y < marginBottom - step * 0.2f) {
                    drawLine(lineColor, Offset(marginLeft, y), Offset(marginRight, y), strokeWidth = stroke)
                    y += step
                }
                val doubleOffset = if (isThumbnail) stroke * 2.2f else 5.5f
                drawLine(cueLineColor, Offset(marginX, marginTop), Offset(marginX, marginBottom), strokeWidth = stroke * 1.25f)
                drawLine(cueLineColor, Offset(marginX + doubleOffset, marginTop), Offset(marginX + doubleOffset, marginBottom), strokeWidth = stroke * 1.1f)
            }

            PaperTemplate.ENGINEERING_GRID -> {
                val minor = (2.2f * unit * densityFactor).coerceAtLeast(if (isThumbnail) 2.5f else 9f)
                var col = 1
                var x = marginLeft + minor
                while (x < marginRight) {
                    val isMajor = col % 5 == 0
                    drawLine(
                        color = if (isMajor) majorColor else lineColor,
                        start = Offset(x, marginTop),
                        end = Offset(x, marginBottom),
                        strokeWidth = if (isMajor) stroke * 1.35f else stroke * 0.7f
                    )
                    x += minor
                    col++
                }
                var row = 1
                var y = marginTop + minor
                while (y < marginBottom) {
                    val isMajor = row % 5 == 0
                    drawLine(
                        color = if (isMajor) majorColor else lineColor,
                        start = Offset(marginLeft, y),
                        end = Offset(marginRight, y),
                        strokeWidth = if (isMajor) stroke * 1.35f else stroke * 0.7f
                    )
                    y += minor
                    row++
                }
                if (template == PaperTemplate.MATH) {
                    val cx = (marginLeft + marginRight) / 2f
                    val cy = (marginTop + marginBottom) / 2f
                    drawLine(majorColor, Offset(marginLeft, cy), Offset(marginRight, cy), strokeWidth = stroke * 1.8f)
                    drawLine(majorColor, Offset(cx, marginTop), Offset(cx, marginBottom), strokeWidth = stroke * 1.8f)
                }
            }

            PaperTemplate.MUSIC_SCORE -> {
                val padX = width * 0.045f
                val lineGap = (1.5f * unit * densityFactor).coerceAtLeast(if (isThumbnail) 2.0f else 6.5f)
                val staffHeight = lineGap * 4f
                val staffSpacing = staffHeight + lineGap * 4.8f
                var staffTop = marginTop + height * 0.075f
                while (staffTop + staffHeight < marginBottom - height * 0.04f) {
                    for (i in 0..4) {
                        val y = staffTop + i * lineGap
                        drawLine(majorColor, Offset(marginLeft + padX, y), Offset(marginRight - padX, y), strokeWidth = stroke)
                    }
                    // Left barline + stylized treble clef curve
                    val leftX = marginLeft + padX
                    drawLine(majorColor, Offset(leftX, staffTop), Offset(leftX, staffTop + staffHeight), strokeWidth = stroke * 1.35f)
                    drawClefGlyph(
                        x = leftX + lineGap * 1.15f,
                        top = staffTop,
                        height = staffHeight,
                        color = majorColor,
                        stroke = stroke * 1.1f
                    )
                    staffTop += staffSpacing
                }
            }

            PaperTemplate.GUITAR_TABLATURE -> {
                val padX = width * 0.045f
                val lineGap = (1.35f * unit * densityFactor).coerceAtLeast(if (isThumbnail) 1.8f else 6f)
                val staffHeight = lineGap * 5f
                val staffSpacing = staffHeight + lineGap * 4.5f
                var staffTop = marginTop + height * 0.075f
                while (staffTop + staffHeight < marginBottom - height * 0.04f) {
                    for (i in 0..5) {
                        val y = staffTop + i * lineGap
                        drawLine(majorColor, Offset(marginLeft + padX, y), Offset(marginRight - padX, y), strokeWidth = stroke)
                    }
                    val leftX = marginLeft + padX
                    drawLine(majorColor, Offset(leftX, staffTop), Offset(leftX, staffTop + staffHeight), strokeWidth = stroke * 1.35f)
                    drawTabGlyph(
                        x = leftX + lineGap * 0.9f,
                        top = staffTop + lineGap * 0.6f,
                        height = staffHeight - lineGap * 1.2f,
                        color = majorColor,
                        stroke = stroke
                    )
                    staffTop += staffSpacing
                }
            }

            PaperTemplate.GUITAR_SCORE -> {
                val padX = width * 0.055f
                val lineGap = (1.25f * unit * densityFactor).coerceAtLeast(if (isThumbnail) 1.6f else 5.5f)
                val trebleH = lineGap * 4f
                val interGap = lineGap * 2.4f
                val tabH = lineGap * 5f
                val systemH = trebleH + interGap + tabH
                val systemSpacing = systemH + lineGap * 4.8f
                var systemTop = marginTop + height * 0.07f
                while (systemTop + systemH < marginBottom - height * 0.04f) {
                    val leftX = marginLeft + padX
                    val rightX = marginRight - padX
                    // Upper 5-line notation staff
                    for (i in 0..4) {
                        val y = systemTop + i * lineGap
                        drawLine(majorColor, Offset(leftX, y), Offset(rightX, y), strokeWidth = stroke)
                    }
                    // Lower 6-line TAB staff
                    val tabTop = systemTop + trebleH + interGap
                    for (i in 0..5) {
                        val y = tabTop + i * lineGap
                        drawLine(majorColor, Offset(leftX, y), Offset(rightX, y), strokeWidth = stroke)
                    }
                    // Left unifying brace & barline
                    drawLine(majorColor, Offset(leftX, systemTop), Offset(leftX, tabTop + tabH), strokeWidth = stroke * 1.5f)
                    val bracketHook = lineGap * 1.1f
                    drawLine(majorColor, Offset(leftX - bracketHook * 0.45f, systemTop), Offset(leftX, systemTop), strokeWidth = stroke * 1.4f)
                    drawLine(majorColor, Offset(leftX - bracketHook * 0.45f, tabTop + tabH), Offset(leftX, tabTop + tabH), strokeWidth = stroke * 1.4f)
                    drawClefGlyph(
                        x = leftX + lineGap * 1.1f,
                        top = systemTop,
                        height = trebleH,
                        color = majorColor,
                        stroke = stroke
                    )
                    drawTabGlyph(
                        x = leftX + lineGap * 0.9f,
                        top = tabTop + lineGap * 0.6f,
                        height = tabH - lineGap * 1.2f,
                        color = majorColor,
                        stroke = stroke
                    )
                    systemTop += systemSpacing
                }
            }

            else -> Unit
        }
    }
}

private fun DrawScope.drawClefGlyph(
    x: Float,
    top: Float,
    height: Float,
    color: Color,
    stroke: Float
) {
    val path = Path().apply {
        moveTo(x, top + height * 1.12f)
        lineTo(x, top - height * 0.14f)
        cubicTo(
            x + height * 0.34f, top - height * 0.04f,
            x + height * 0.28f, top + height * 0.42f,
            x - height * 0.08f, top + height * 0.50f
        )
        cubicTo(
            x - height * 0.30f, top + height * 0.58f,
            x - height * 0.26f, top + height * 0.94f,
            x + height * 0.12f, top + height * 0.92f
        )
    }
    drawPath(
        path = path,
        color = color,
        style = Stroke(width = stroke.coerceAtLeast(0.75f), cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
}

private fun DrawScope.drawTabGlyph(
    x: Float,
    top: Float,
    height: Float,
    color: Color,
    stroke: Float
) {
    val segH = height / 3f
    val w = segH * 0.85f
    val s = stroke.coerceAtLeast(0.7f)
    // T
    drawLine(color, Offset(x, top), Offset(x + w, top), strokeWidth = s)
    drawLine(color, Offset(x + w / 2f, top), Offset(x + w / 2f, top + segH * 0.72f), strokeWidth = s)
    // A
    val aTop = top + segH
    drawLine(color, Offset(x + w / 2f, aTop), Offset(x + 0.1f * w, aTop + segH * 0.72f), strokeWidth = s)
    drawLine(color, Offset(x + w / 2f, aTop), Offset(x + 0.9f * w, aTop + segH * 0.72f), strokeWidth = s)
    // B
    val bTop = top + segH * 2f
    drawLine(color, Offset(x + 0.15f * w, bTop), Offset(x + 0.15f * w, bTop + segH * 0.75f), strokeWidth = s)
    drawCircle(color, radius = segH * 0.22f, center = Offset(x + w * 0.5f, bTop + segH * 0.45f), style = Stroke(width = s * 0.9f))
}

fun DrawScope.drawInfinitePaperTemplatePattern(
    template: PaperTemplate,
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    density: Int,
    lineWidth: Float,
    backgroundColorArgb: Long
) {
    val isDark = isPaperColorDark(backgroundColorArgb)
    val densityFactor = (1.55f - density.coerceIn(1, 10) * 0.11f).coerceIn(0.42f, 1.48f)
    val lineColor = if (isDark) Color(0xFF475569).copy(alpha = 0.62f) else Color(0xFFD2DAEC)
    val majorColor = if (isDark) Color(0xFF64748B).copy(alpha = 0.85f) else Color(0xFF94A3B8)
    val cueLineColor = if (isDark) Color(0xFFFB7185).copy(alpha = 0.68f) else Color(0xFFE11D48).copy(alpha = 0.55f)
    val canonical = template.canonical()

    when (canonical) {
        PaperTemplate.BLANK -> Unit
        PaperTemplate.RULE, PaperTemplate.CORNELL_A, PaperTemplate.CORNELL_B, PaperTemplate.LEGAL -> {
            val step = 52f * densityFactor
            var y = floor(top / step) * step
            while (y < bottom) {
                drawLine(lineColor, Offset(left, y), Offset(right, y), strokeWidth = lineWidth)
                y += step
            }
            if (canonical != PaperTemplate.RULE && left <= 88f && right >= 88f) {
                drawLine(cueLineColor, Offset(88f, top), Offset(88f, bottom), strokeWidth = lineWidth * 1.25f)
            }
        }
        PaperTemplate.GRID -> {
            val step = 44f * densityFactor
            var x = floor(left / step) * step
            while (x < right) {
                drawLine(lineColor, Offset(x, top), Offset(x, bottom), strokeWidth = lineWidth)
                x += step
            }
            var y = floor(top / step) * step
            while (y < bottom) {
                drawLine(lineColor, Offset(left, y), Offset(right, y), strokeWidth = lineWidth)
                y += step
            }
        }
        PaperTemplate.DOT -> {
            val step = 40f * densityFactor
            val startX = floor(left / step) * step
            val startY = floor(top / step) * step
            var x = startX
            while (x < right) {
                var y = startY
                while (y < bottom) {
                    drawCircle(majorColor, radius = lineWidth * 1.5f, center = Offset(x, y))
                    y += step
                }
                x += step
            }
        }
        PaperTemplate.ENGINEERING_GRID -> {
            val minor = 24f * densityFactor
            var col = floor(left / minor).toInt()
            var x = col * minor
            while (x < right) {
                val isMajor = col % 5 == 0
                drawLine(
                    if (isMajor) majorColor else lineColor,
                    Offset(x, top),
                    Offset(x, bottom),
                    strokeWidth = if (isMajor) lineWidth * 1.3f else lineWidth * 0.7f
                )
                x += minor
                col++
            }
            var row = floor(top / minor).toInt()
            var y = row * minor
            while (y < bottom) {
                val isMajor = row % 5 == 0
                drawLine(
                    if (isMajor) majorColor else lineColor,
                    Offset(left, y),
                    Offset(right, y),
                    strokeWidth = if (isMajor) lineWidth * 1.3f else lineWidth * 0.7f
                )
                y += minor
                row++
            }
            if (template == PaperTemplate.MATH) {
                if (top <= 0f && bottom >= 0f) drawLine(majorColor, Offset(left, 0f), Offset(right, 0f), strokeWidth = lineWidth * 1.8f)
                if (left <= 0f && right >= 0f) drawLine(majorColor, Offset(0f, top), Offset(0f, bottom), strokeWidth = lineWidth * 1.8f)
            }
        }
        PaperTemplate.HEXAGONAL_GRID -> {
            val r = 28f * densityFactor
            val dx = r * 1.5f
            val dy = r * sqrt(3f)
            var col = floor(left / dx).toInt() - 1
            var x = col * dx
            while (x < right + r) {
                var row = floor(top / dy).toInt() - 1
                var y = row * dy + if (Math.floorMod(col, 2) == 0) 0f else dy / 2f
                while (y < bottom + r) {
                    val hexPath = Path().apply {
                        for (i in 0 until 6) {
                            val angle = PI / 3.0 * i
                            val hx = x + (r * cos(angle)).toFloat()
                            val hy = y + (r * sin(angle)).toFloat()
                            if (i == 0) moveTo(hx, hy) else lineTo(hx, hy)
                        }
                        close()
                    }
                    drawPath(hexPath, lineColor, style = Stroke(width = lineWidth))
                    y += dy
                }
                x += dx
                col++
            }
        }
        PaperTemplate.MUSIC_SCORE, PaperTemplate.GUITAR_TABLATURE, PaperTemplate.GUITAR_SCORE -> {
            val linesCount = if (canonical == PaperTemplate.GUITAR_TABLATURE) 6 else 5
            val staffStep = 144f * densityFactor
            val lineGap = 14f * densityFactor
            var staffTop = floor(top / staffStep) * staffStep
            while (staffTop < bottom) {
                for (i in 0 until linesCount) {
                    val y = staffTop + i * lineGap
                    drawLine(majorColor, Offset(left, y), Offset(right, y), strokeWidth = lineWidth)
                }
                staffTop += staffStep
            }
        }
        else -> Unit
    }
}
