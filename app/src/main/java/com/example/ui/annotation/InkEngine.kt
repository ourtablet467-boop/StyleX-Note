package com.example.ui.annotation

import android.graphics.Bitmap
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import com.example.data.model.CanvasImageItem
import com.example.data.model.CanvasShape
import com.example.data.model.CanvasStroke
import com.example.data.model.CanvasTapeItem
import com.example.data.model.CanvasTextBox
import com.example.data.model.HighlighterTip
import com.example.data.model.LassoConfig
import com.example.data.model.LassoMode
import com.example.data.model.LineHeadType
import com.example.data.model.NotebookPage
import com.example.data.model.PenLineType
import com.example.data.model.PenVariant
import com.example.data.model.PencilHardness
import com.example.data.model.ShapeCategory
import com.example.data.model.ShapeKind
import com.example.data.model.StrokePoint
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricViolet
import java.util.UUID
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToLong
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Critically damped mass-spring nib stroke modeler stepped at fixed dt = 2ms sub-intervals.
 * - Zero entry lag onstrokeDown (nibPosition = pointer, nibVelocity = 0) to prevent start hooks.
 * - Controlled nib taper curve [0.45f..1.25f] from nib velocity and stylus pressure.
 * - 3-point hydrodynamic exit taper on lift-off without altering prior modeled trajectory.
 * - Forward velocity prediction along nibVelocity for zero-latency live ink preview.
 */
class SpringDamperStrokeModeler(
    stabilization: Float = 0.25f,
    private val minWidthFactor: Float = 0.45f,
    private val maxWidthFactor: Float = 1.25f
) {
    companion object {
        const val FIXED_DT_MS = 2f
        const val FIXED_DT_SEC = 0.002f
        const val DAMPING_RATIO = 0.96f
    }

    var nibPosition: Offset = Offset.Zero
        private set
    var nibVelocity: Offset = Offset.Zero
        private set
    var nibPressure: Float = 0.55f
        private set
    var springConstant: Float = computeSpringConstant(stabilization)
        private set

    private var currentStabilization: Float = stabilization.coerceIn(0f, 1f)
    private var dampingCoefficient: Float = 2f * DAMPING_RATIO * sqrt(springConstant)
    private var lastTimeMs: Long = 0L
    private var lastAnchorPos: Offset = Offset.Zero
    private var lastEmittedPos: Offset = Offset.Zero
    private var lastTargetPressure: Float = 0.55f
    private var smoothedWidthFactor: Float = 0.96f
    private var hasPressureVariation: Boolean = false
    private var isActive: Boolean = false
    private val modeledPoints = ArrayList<StrokePoint>(128)

    private fun computeSpringConstant(stab: Float): Float {
        val omega = 165f - stab.coerceIn(0f, 1f) * 127f
        return omega * omega
    }

    fun updateStabilization(stabilization: Float) {
        currentStabilization = stabilization.coerceIn(0f, 1f)
        springConstant = computeSpringConstant(currentStabilization)
        dampingCoefficient = 2f * DAMPING_RATIO * sqrt(springConstant)
    }

    fun currentPoints(): List<StrokePoint> = modeledPoints.toList()

    fun reset() {
        isActive = false
        nibPosition = Offset.Zero
        nibVelocity = Offset.Zero
        nibPressure = 0.55f
        modeledPoints.clear()
    }

    fun onStrokeDown(x: Float, y: Float, pressure: Float, timeMs: Long) {
        val clampedP = pressure.coerceIn(0.15f, 1.0f)
        val pos = Offset(x, y)
        nibPosition = pos
        nibVelocity = Offset.Zero
        nibPressure = clampedP
        lastAnchorPos = pos
        lastEmittedPos = pos
        lastTimeMs = timeMs
        lastTargetPressure = clampedP
        hasPressureVariation = clampedP != 0.55f && clampedP != 0.5f && clampedP < 0.98f
        smoothedWidthFactor = computeTargetWidthFactor(speedPxPerMs = 0f, pressure = clampedP)
        modeledPoints.clear()
        modeledPoints.add(
            StrokePoint(
                x = pos.x,
                y = pos.y,
                pressure = clampedP,
                tilt = smoothedWidthFactor,
                tMs = timeMs
            )
        )
        isActive = true
    }

    fun onStrokeMove(
        x: Float,
        y: Float,
        pressure: Float,
        timeMs: Long,
        stabilization: Float = currentStabilization
    ) {
        if (abs(stabilization.coerceIn(0f, 1f) - currentStabilization) > 0.001f) {
            updateStabilization(stabilization)
        }
        if (!isActive) {
            onStrokeDown(x, y, pressure, timeMs)
            return
        }
        val clampedP = pressure.coerceIn(0.15f, 1.0f)
        if (abs(clampedP - lastTargetPressure) > 0.02f) {
            hasPressureVariation = true
        }

        val nextTarget = Offset(x, y)
        val deltaTarget = nextTarget - lastAnchorPos
        val rawDtMs = (timeMs - lastTimeMs).toFloat()
        if (rawDtMs <= 0f && deltaTarget.getDistance() < 0.4f) {
            return
        }
        val deltaMs = if (rawDtMs > 0f) rawDtMs.coerceIn(1f, 32f) else FIXED_DT_MS
        val steps = ceil(deltaMs / FIXED_DT_MS).toInt().coerceIn(1, 16)
        val subDtSec = (deltaMs / steps) / 1000f

        val startTarget = lastAnchorPos
        val startPressure = lastTargetPressure
        val baseTimeMs = lastTimeMs

        for (step in 1..steps) {
            val frac = step / steps.toFloat()
            val target = Offset(
                startTarget.x + deltaTarget.x * frac,
                startTarget.y + deltaTarget.y * frac
            )
            val stepPressure = startPressure + (clampedP - startPressure) * frac

            val displacement = target - nibPosition
            val acceleration = displacement * springConstant - nibVelocity * dampingCoefficient
            nibVelocity += acceleration * subDtSec
            nibPosition += nibVelocity * subDtSec

            nibPressure = nibPressure * 0.72f + stepPressure * 0.28f
            val speedPxPerMs = nibVelocity.getDistance() / 1000f
            val targetW = computeTargetWidthFactor(speedPxPerMs, nibPressure)
            smoothedWidthFactor = (smoothedWidthFactor * 0.78f + targetW * 0.22f)
                .coerceIn(minWidthFactor, maxWidthFactor)

            if ((nibPosition - lastEmittedPos).getDistance() >= 1.6f) {
                val stepTimeMs = baseTimeMs + (deltaMs * frac).roundToLong().coerceAtLeast(1L)
                modeledPoints.add(
                    StrokePoint(
                        x = nibPosition.x,
                        y = nibPosition.y,
                        pressure = nibPressure,
                        tilt = smoothedWidthFactor,
                        tMs = stepTimeMs
                    )
                )
                lastEmittedPos = nibPosition
            }
        }

        lastAnchorPos = nextTarget
        lastTargetPressure = clampedP
        lastTimeMs = max(lastTimeMs + 1L, timeMs)
    }

    fun onStrokeUp(x: Float, y: Float, pressure: Float, timeMs: Long): List<StrokePoint> {
        if (!isActive) return modeledPoints.toList()

        val releasePos = Offset(x, y)
        if ((releasePos - lastAnchorPos).getDistance() > 0.5f) {
            onStrokeMove(x, y, pressure, max(timeMs, lastTimeMs + 2L))
        }

        // Single-tap dot guard so quick taps remain a crisp minimal dot
        if (modeledPoints.size == 1) {
            val p0 = modeledPoints.first()
            modeledPoints.add(
                p0.copy(
                    x = p0.x + 1.5f,
                    y = p0.y + 1.5f,
                    tMs = p0.tMs + 4L
                )
            )
            isActive = false
            return modeledPoints.toList()
        }

        // Settle residual spring lag cleanly without snapping or altering committed trajectory
        repeat(3) {
            val disp = releasePos - nibPosition
            val accel = disp * springConstant - nibVelocity * dampingCoefficient
            nibVelocity += accel * FIXED_DT_SEC
            nibPosition += nibVelocity * FIXED_DT_SEC
        }

        // Determine exit tangent from velocity or final segment
        val velSpeed = nibVelocity.getDistance()
        val exitDir = if (velSpeed > 24f) {
            nibVelocity / velSpeed
        } else {
            val last = modeledPoints.last()
            val prev = modeledPoints[modeledPoints.lastIndex - 1]
            val seg = Offset(last.x - prev.x, last.y - prev.y)
            val segLen = seg.getDistance().coerceAtLeast(1f)
            seg / segLen
        }

        // Apply natural 3-point hydrodynamic ink taper on lift-off
        val anchor = modeledPoints.last()
        val baseFactor = smoothedWidthFactor.coerceIn(minWidthFactor, maxWidthFactor)
        val stepPx = (velSpeed * 0.0028f).coerceIn(1.2f, 4.4f)
        val taperMultipliers = floatArrayOf(0.80f, 0.62f, 0.45f)
        var cursor = Offset(anchor.x, anchor.y)
        for (i in taperMultipliers.indices) {
            val dist = stepPx * (1f - i * 0.18f)
            cursor += exitDir * dist
            val factor = if (i == taperMultipliers.lastIndex) {
                minWidthFactor
            } else {
                (baseFactor * taperMultipliers[i]).coerceIn(minWidthFactor, maxWidthFactor)
            }
            modeledPoints.add(
                StrokePoint(
                    x = cursor.x,
                    y = cursor.y,
                    pressure = (nibPressure * (0.90f - i * 0.16f)).coerceIn(0.15f, 1.0f),
                    tilt = factor,
                    tMs = anchor.tMs + (i + 1) * 4L
                )
            )
        }

        isActive = false
        return modeledPoints.toList()
    }

    fun predictNextPoints(horizonMs: Float = 14f): List<StrokePoint> {
        if (!isActive || modeledPoints.isEmpty()) return emptyList()
        val speed = nibVelocity.getDistance()
        if (speed < 25f) return emptyList()

        val horizonSec = horizonMs.coerceIn(4f, 32f) / 1000f
        val rawStep = nibVelocity * (horizonSec * 0.5f)
        val stepDist = rawStep.getDistance()
        val clampedStep = if (stepDist > 14f) rawStep * (14f / stepDist) else rawStep
        val p1 = nibPosition + clampedStep
        val p2 = p1 + clampedStep * 0.80f
        val dtStep = (horizonMs * 0.5f).roundToLong().coerceAtLeast(1L)

        return listOf(
            StrokePoint(
                x = p1.x,
                y = p1.y,
                pressure = nibPressure,
                tilt = (smoothedWidthFactor * 0.94f).coerceIn(minWidthFactor, maxWidthFactor),
                tMs = lastTimeMs + dtStep
            ),
            StrokePoint(
                x = p2.x,
                y = p2.y,
                pressure = nibPressure,
                tilt = (smoothedWidthFactor * 0.85f).coerceIn(minWidthFactor, maxWidthFactor),
                tMs = lastTimeMs + dtStep * 2L
            )
        )
    }

    private fun computeTargetWidthFactor(speedPxPerMs: Float, pressure: Float): Float {
        val normSpeed = (speedPxPerMs / 2.6f).coerceIn(0f, 1f)
        val velocityFactor = 1.08f - 0.52f * sqrt(normSpeed)
        val pressureFactor = 0.55f + 0.72f * pressure
        val raw = if (hasPressureVariation) {
            pressureFactor * 0.72f + velocityFactor * 0.28f
        } else {
            velocityFactor * 0.85f + (0.85f + 0.30f * pressure) * 0.15f
        }
        return raw.coerceIn(minWidthFactor, maxWidthFactor)
    }
}

object InkEngine {

    private const val GRAIN_SIZE = 256

    @Volatile
    private var cachedGrainBitmap: ImageBitmap? = null

    @Volatile
    private var cachedGrainBrush: ShaderBrush? = null

    data class RecognizedShapeResult(
        val kind: ShapeKind,
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
        val startX: Float? = null,
        val startY: Float? = null,
        val endX: Float? = null,
        val endY: Float? = null
    )

    /**
     * Deterministic 256x256 seamless tileable procedural graphite paper-tooth alpha mask.
     * Periodic toroidal 2D noise guarantees zero visible seams when repeated via TileMode.Repeated.
     */
    private fun getGraphiteGrainBrush(): ShaderBrush {
        cachedGrainBrush?.let { return it }
        synchronized(this) {
            cachedGrainBrush?.let { return it }
            val pixels = IntArray(GRAIN_SIZE * GRAIN_SIZE)
            for (y in 0 until GRAIN_SIZE) {
                for (x in 0 until GRAIN_SIZE) {
                    val coarse = periodicValueNoise(x, y, cellSize = 12, seed = 1337)
                    val medium = periodicValueNoise(x, y, cellSize = 5, seed = 7919)
                    val fine = hashNoise(x, y, seed = 31337)
                    val tooth = (coarse * 0.42f + medium * 0.36f + fine * 0.22f).coerceIn(0f, 1f)
                    // Pure black RGB with alpha 40..255 so DstIn carves crisp paper grain without white artifacts
                    val alpha = (40 + (tooth * 215f).toInt()).coerceIn(40, 255)
                    pixels[y * GRAIN_SIZE + x] = (alpha shl 24)
                }
            }
            val bmp = Bitmap.createBitmap(pixels, GRAIN_SIZE, GRAIN_SIZE, Bitmap.Config.ARGB_8888)
            val imgBmp = bmp.asImageBitmap()
            cachedGrainBitmap = imgBmp
            val brush = ShaderBrush(
                ImageShader(
                    image = imgBmp,
                    tileModeX = TileMode.Repeated,
                    tileModeY = TileMode.Repeated
                )
            )
            cachedGrainBrush = brush
            return brush
        }
    }

    private fun periodicValueNoise(x: Int, y: Int, cellSize: Int, seed: Int): Float {
        val gridDim = GRAIN_SIZE / cellSize
        val gx = x.toFloat() / cellSize
        val gy = y.toFloat() / cellSize
        val x0 = floor(gx).toInt().mod(gridDim)
        val y0 = floor(gy).toInt().mod(gridDim)
        val x1 = (x0 + 1).mod(gridDim)
        val y1 = (y0 + 1).mod(gridDim)
        val fx = smoothstep(gx - floor(gx))
        val fy = smoothstep(gy - floor(gy))

        val n00 = hashNoise(x0, y0, seed)
        val n10 = hashNoise(x1, y0, seed)
        val n01 = hashNoise(x0, y1, seed)
        val n11 = hashNoise(x1, y1, seed)

        val nx0 = n00 + (n10 - n00) * fx
        val nx1 = n01 + (n11 - n01) * fx
        return nx0 + (nx1 - nx0) * fy
    }

    private fun smoothstep(t: Float): Float = t * t * (3f - 2f * t)

    private fun hashNoise(x: Int, y: Int, seed: Int): Float {
        var h = (x * 374761393) xor (y * 668265263) xor (seed * 1442695041)
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return ((h and 0xFFFF) / 65535f)
    }

    /**
     * Adaptive velocity-aware low-pass + corner-preserving stroke smoother.
     * Excludes entry points (idx 0 & 1) from aggressive lag/relaxation so rapid letter entries
     * ('A', 'g', 'f') stay sharp without start-of-stroke hooks or stray curls.
     */
    fun smoothStrokeAdaptive(
        rawPoints: List<StrokePoint>,
        stabilization: Float
    ): List<StrokePoint> {
        if (rawPoints.size < 3 || stabilization <= 0.03f) return rawPoints
        val stab = stabilization.coerceIn(0f, 1f)

        val filtered = ArrayList<StrokePoint>(rawPoints.size)
        filtered.add(rawPoints.first())

        var prevFiltered = rawPoints.first()
        for (i in 1 until rawPoints.lastIndex) {
            val curr = rawPoints[i]
            val prev = rawPoints[i - 1]
            val next = rawPoints[i + 1]

            // Preserve initial entry point (i == 1) verbatim so entry tangent has zero lag or start hook
            if (i == 1) {
                filtered.add(curr)
                prevFiltered = curr
                continue
            }

            val dx = curr.x - prev.x
            val dy = curr.y - prev.y
            val dist = hypot(dx, dy)
            val dt = ((curr.tMs - prev.tMs).coerceAtLeast(8L)).toFloat()
            val speed = dist / dt

            val v1x = curr.x - prev.x
            val v1y = curr.y - prev.y
            val v2x = next.x - curr.x
            val v2y = next.y - curr.y
            val len1 = hypot(v1x, v1y).coerceAtLeast(0.001f)
            val len2 = hypot(v2x, v2y).coerceAtLeast(0.001f)
            val cosTheta = ((v1x * v2x + v1y * v2y) / (len1 * len2)).coerceIn(-1f, 1f)
            val cornerSharpness = ((1f - cosTheta) * 0.5f).coerceIn(0f, 1f)

            val speedFactor = (speed / 2.2f).coerceIn(0f, 1f)
            val baseCutoff = 1f - stab * 0.72f
            val alpha = (baseCutoff + speedFactor * 0.35f + cornerSharpness * 0.45f).coerceIn(0.24f, 0.96f)

            val nx = prevFiltered.x + alpha * (curr.x - prevFiltered.x)
            val ny = prevFiltered.y + alpha * (curr.y - prevFiltered.y)
            val np = prevFiltered.pressure + alpha * (curr.pressure - prevFiltered.pressure)
            val smoothed = curr.copy(x = nx, y = ny, pressure = np)
            filtered.add(smoothed)
            prevFiltered = smoothed
        }
        filtered.add(rawPoints.last())

        val weight = (stab * 0.26f).coerceIn(0f, 0.26f)
        if (weight <= 0.02f) return filtered

        // Keep indices 0, 1, and lastIndex anchored cleanly to prevent start/end hooks
        return filtered.mapIndexed { idx, p ->
            if (idx <= 1 || idx >= filtered.lastIndex) p
            else {
                val pPrev = filtered[idx - 1]
                val pNext = filtered[idx + 1]
                p.copy(
                    x = p.x * (1f - 2f * weight) + (pPrev.x + pNext.x) * weight,
                    y = p.y * (1f - 2f * weight) + (pPrev.y + pNext.y) * weight
                )
            }
        }
    }

    /**
     * Sub-steps raw points using Catmull-Rom spline interpolation so fast curves and calligraphic
     * sweeps render with silky-smooth sub-pixel precision (<= maxStepPx apart) and zero pinching.
     */
    fun interpolateCatmullRom(
        pts: List<StrokePoint>,
        maxStepPx: Float = 1.25f
    ): List<StrokePoint> {
        if (pts.size <= 2) return pts
        val result = ArrayList<StrokePoint>(pts.size * 4)
        result.add(pts.first())

        for (i in 0 until pts.lastIndex) {
            val p0 = pts[(i - 1).coerceAtLeast(0)]
            val p1 = pts[i]
            val p2 = pts[i + 1]
            val p3 = pts[(i + 2).coerceAtMost(pts.lastIndex)]

            val segLen = hypot(p2.x - p1.x, p2.y - p1.y)
            val steps = ceil(segLen / maxStepPx).toInt().coerceIn(1, 24)
            for (step in 1..steps) {
                val t = step / steps.toFloat()
                val t2 = t * t
                val t3 = t2 * t

                val x = 0.5f * (
                    (2f * p1.x) +
                        (-p0.x + p2.x) * t +
                        (2f * p0.x - 5f * p1.x + 4f * p2.x - p3.x) * t2 +
                        (-p0.x + 3f * p1.x - 3f * p2.x + p3.x) * t3
                    )
                val y = 0.5f * (
                    (2f * p1.y) +
                        (-p0.y + p2.y) * t +
                        (2f * p0.y - 5f * p1.y + 4f * p2.y - p3.y) * t2 +
                        (-p0.y + 3f * p1.y - 3f * p2.y + p3.y) * t3
                    )
                val pressure = p1.pressure + (p2.pressure - p1.pressure) * t
                val tilt = p1.tilt + (p2.tilt - p1.tilt) * t
                val tMs = p1.tMs + ((p2.tMs - p1.tMs) * t).toLong()
                result.add(StrokePoint(x = x, y = y, pressure = pressure, tilt = tilt, tMs = tMs))
            }
        }
        return result
    }

    private const val CALLIGRAPHY_NIB_ANGLE_DEG = 40.0f

    // StarNote preview_point_data_marker_pen.json reference space (128.0 x 80.0)
    private val PREVIEW_CURVE_POINTS: Array<FloatArray> = arrayOf(
        floatArrayOf(21.75f, 60.375f, 0.0686f, 0f),
        floatArrayOf(21.75f, 59.875f, 0.2261f, 26f),
        floatArrayOf(23.625f, 57.5f, 0.2477f, 34f),
        floatArrayOf(26.5f, 54.25f, 0.2630f, 43f),
        floatArrayOf(29.75f, 50.5f, 0.2662f, 51f),
        floatArrayOf(33.25f, 46.875f, 0.2538f, 60f),
        floatArrayOf(36.5f, 44.25f, 0.2443f, 67f),
        floatArrayOf(40.125f, 42.75f, 0.2401f, 76f),
        floatArrayOf(43.5f, 42.125f, 0.2396f, 84f),
        floatArrayOf(46.625f, 42.5f, 0.2333f, 93f),
        floatArrayOf(49.625f, 43.875f, 0.2241f, 101f),
        floatArrayOf(52.875f, 46.25f, 0.2247f, 109f),
        floatArrayOf(56.0f, 48.75f, 0.2291f, 117f),
        floatArrayOf(58.75f, 50.875f, 0.2452f, 126f),
        floatArrayOf(61.5f, 52.5f, 0.2734f, 134f),
        floatArrayOf(64.375f, 53.0f, 0.2888f, 143f),
        floatArrayOf(67.0f, 52.625f, 0.2982f, 151f),
        floatArrayOf(69.875f, 51.125f, 0.3027f, 159f),
        floatArrayOf(73.125f, 48.0f, 0.2982f, 167f),
        floatArrayOf(77.5f, 43.875f, 0.2908f, 176f),
        floatArrayOf(78.75f, 42.625f, 0.2831f, 184f),
        floatArrayOf(84.375f, 37.375f, 0.2290f, 192f),
        floatArrayOf(90.375f, 31.875f, 0.1481f, 200f),
        floatArrayOf(93.25f, 28.5f, 0.0914f, 207f)
    )

    /**
     * Normalizes StarNote's authentic stylus trajectory & pressure curve (previewWidth=128, previewHeight=80)
     * into the Touch-to-Test preview canvas for realistic nib width & taper feedback.
     */
    fun samplePointsForPen(variant: PenVariant, width: Float, height: Float): List<StrokePoint> {
        val w = width.coerceAtLeast(40f)
        val h = height.coerceAtLeast(24f)
        val minX = 21.75f
        val maxX = 93.25f
        val spanX = (maxX - minX).coerceAtLeast(1f)
        val minY = 28.5f
        val maxY = 60.375f
        val spanY = (maxY - minY).coerceAtLeast(1f)

        val targetLeft = w * 0.10f
        val targetWidth = w * 0.80f
        val targetTop = when (variant) {
            PenVariant.BALLPOINT -> h * 0.36f
            PenVariant.PENCIL -> h * 0.34f
            else -> h * 0.32f
        }
        val targetHeight = h * 0.48f

        return PREVIEW_CURVE_POINTS.map { raw ->
            val nx = (raw[0] - minX) / spanX
            val ny = (raw[1] - minY) / spanY
            val normP = (((raw[2] - 0.06f) / 0.25f).coerceIn(0f, 1f) * 0.74f + 0.22f)
            StrokePoint(
                x = targetLeft + nx * targetWidth,
                y = targetTop + ny * targetHeight,
                pressure = normP,
                tilt = 0f,
                tMs = raw[3].toLong()
            )
        }
    }

    /**
     * Computes `(alphaMultiplier, highlightGlowStrength)` for live Audio-to-Ink sync playback:
     * - Future strokes (`audioTimestampMs > currentPlaybackMs`) render at 20% ghost opacity.
     * - Active threshold (`0..180ms` past timestamp) illuminates from 20% to 100% with a Cyan aura pulse.
     */
    fun computeAudioSyncVisuals(
        stroke: CanvasStroke,
        playbackSessionId: String?,
        currentPlaybackMs: Long
    ): Pair<Float, Float> {
        if (playbackSessionId == null || stroke.recordingSessionId != playbackSessionId) {
            return 1f to 0f
        }
        val ts = stroke.audioTimestampMs ?: return 1f to 0f
        val delta = currentPlaybackMs - ts
        if (delta < 0L) {
            return 0.20f to 0f
        }
        if (delta <= 180L) {
            val ramp = (delta / 180f).coerceIn(0f, 1f)
            val alphaMult = 0.20f + 0.80f * ramp
            val pulse = 1f - ramp
            return alphaMult to pulse
        }
        return 1f to 0f
    }

    fun drawStyledCanvasStroke(
        drawScope: DrawScope,
        stroke: CanvasStroke,
        isSelected: Boolean,
        playbackSessionId: String? = null,
        currentPlaybackMs: Long = 0L
    ) {
        val pts = stroke.points
        if (pts.isEmpty()) return

        val (syncAlphaMult, glowPulse) = computeAudioSyncVisuals(
            stroke = stroke,
            playbackSessionId = playbackSessionId,
            currentPlaybackMs = currentPlaybackMs
        )
        val effectiveStroke = if (syncAlphaMult < 0.999f) {
            stroke.copy(opacity = (stroke.opacity * syncAlphaMult).coerceIn(0.03f, 1f))
        } else {
            stroke
        }

        if (isSelected) {
            val minX = pts.minOf { it.x } - 10f
            val minY = pts.minOf { it.y } - 10f
            val maxX = pts.maxOf { it.x } + 10f
            val maxY = pts.maxOf { it.y } + 10f
            drawScope.drawRoundRect(
                color = ElectricViolet.copy(alpha = 0.25f),
                topLeft = Offset(minX, minY),
                size = Size(maxX - minX, maxY - minY),
                cornerRadius = CornerRadius(10f, 10f),
                style = Stroke(width = 2.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
            )
        }

        if (glowPulse > 0.01f) {
            val glowColor = CyanSpark.copy(alpha = (0.44f * glowPulse).coerceIn(0f, 0.5f))
            if (pts.size == 1) {
                drawScope.drawCircle(
                    color = glowColor,
                    radius = (stroke.width * (1.25f + 0.55f * glowPulse)).coerceAtLeast(6f),
                    center = Offset(pts[0].x, pts[0].y)
                )
            } else {
                val glowPath = buildPolylinePath(pts)
                drawScope.drawPath(
                    path = glowPath,
                    color = glowColor,
                    style = Stroke(
                        width = (stroke.width * (1.95f + 0.65f * glowPulse)).coerceAtLeast(9f),
                        cap = StrokeCap.Round,
                        join = StrokeJoin.Round
                    )
                )
            }
        }

        if (effectiveStroke.isHighlighter) {
            drawHighlighterStroke(drawScope, effectiveStroke, pts)
            return
        }

        if (pts.size == 1) {
            val alpha = (effectiveStroke.opacity * effectiveStroke.inkDensity).coerceIn(0.03f, 1f)
            drawScope.drawCircle(
                color = Color(effectiveStroke.colorArgb).copy(alpha = alpha),
                radius = (effectiveStroke.width / 2f).coerceAtLeast(1f),
                center = Offset(pts[0].x, pts[0].y)
            )
            return
        }

        when (effectiveStroke.penVariant) {
            PenVariant.FOUNTAIN -> drawFountainStroke(drawScope, effectiveStroke, pts)
            PenVariant.CALLIGRAPHY -> drawCalligraphyStroke(drawScope, effectiveStroke, pts)
            PenVariant.BALLPOINT -> drawBallpointStroke(drawScope, effectiveStroke, pts)
            PenVariant.PENCIL -> drawPencilStroke(drawScope, effectiveStroke, pts)
        }
    }

    private inline fun withStrokeLayer(
        drawScope: DrawScope,
        pts: List<StrokePoint>,
        padPx: Float,
        layerAlpha: Float,
        forceLayer: Boolean = false,
        block: () -> Unit
    ) {
        val alpha = layerAlpha.coerceIn(0.03f, 1f)
        if (!forceLayer && alpha >= 0.995f) {
            block()
            return
        }
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (p in pts) {
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
        }
        val bounds = Rect(
            left = minX - padPx,
            top = minY - padPx,
            right = maxX + padPx,
            bottom = maxY + padPx
        )
        val layerPaint = Paint().apply { this.alpha = alpha }
        val canvas = drawScope.drawContext.canvas
        canvas.saveLayer(bounds, layerPaint)
        try {
            block()
        } finally {
            canvas.restore()
        }
    }

    private fun drawHighlighterStroke(
        drawScope: DrawScope,
        stroke: CanvasStroke,
        pts: List<StrokePoint>
    ) {
        val opaqueColor = Color(stroke.colorArgb).copy(alpha = 1f)
        val cap = if (stroke.highlighterTip == HighlighterTip.SQUARE) StrokeCap.Butt else StrokeCap.Round
        if (pts.size == 1) {
            drawScope.drawCircle(
                color = opaqueColor.copy(alpha = stroke.opacity.coerceIn(0.03f, 0.85f)),
                radius = stroke.width / 2f,
                center = Offset(pts[0].x, pts[0].y)
            )
            return
        }
        val splinePts = interpolateCatmullRom(pts, maxStepPx = 2.0f)
        val path = buildPolylinePath(splinePts)
        withStrokeLayer(drawScope, splinePts, stroke.width + 8f, stroke.opacity.coerceIn(0.03f, 0.85f)) {
            drawScope.drawPath(
                path = path,
                color = opaqueColor,
                style = Stroke(width = stroke.width, cap = cap, join = StrokeJoin.Round)
            )
        }
    }

    private fun drawFountainStroke(
        drawScope: DrawScope,
        stroke: CanvasStroke,
        pts: List<StrokePoint>
    ) {
        val opaqueColor = Color(stroke.colorArgb).copy(alpha = 1f)
        val splinePts = interpolateCatmullRom(pts, maxStepPx = 1.4f)
        val hasModeledWidth = pts.any { it.tilt >= 0.35f }
        val hasRealPressure = hasMeaningfulPressure(pts)
        val pResp = stroke.pressureResponse.coerceIn(0f, 1f)
        val vResp = stroke.velocityResponse.coerceIn(0f, 1f)

        val radii = FloatArray(splinePts.size)
        var prevWidth = stroke.width * if (hasModeledWidth) splinePts[0].tilt.coerceIn(0.45f, 1.25f) else 0.96f
        for (i in splinePts.indices) {
            val factor = if (hasModeledWidth) {
                val base = splinePts[i].tilt.coerceIn(0.45f, 1.25f)
                (1f + (base - 1f) * (0.45f + 0.65f * pResp)).coerceIn(0.45f, 1.25f)
            } else {
                val p0 = splinePts[(i - 1).coerceAtLeast(0)]
                val p1 = splinePts[i]
                val dist = hypot(p1.x - p0.x, p1.y - p0.y)
                val dt = ((p1.tMs - p0.tMs).takeIf { it > 0L } ?: 12L).toFloat()
                val speed = (dist / dt).coerceIn(0f, 4.5f)
                val pressureFactor = if (hasRealPressure) {
                    (0.55f + 0.70f * p1.pressure.coerceIn(0.15f, 1.0f)) *
                        (1f - 0.14f * vResp * (speed / 2.6f).coerceIn(0f, 1f))
                } else {
                    1.08f - (0.36f + 0.16f * vResp) * sqrt((speed / 2.6f).coerceIn(0f, 1f))
                }
                val tailFactor = if (i >= splinePts.size - 6) {
                    val remain = (splinePts.size - i).toFloat() / 6f
                    0.62f + 0.38f * remain
                } else 1f
                (pressureFactor * tailFactor).coerceIn(0.45f, 1.25f)
            }
            val targetWidth = (stroke.width * factor).coerceAtLeast(1.1f)
            val smoothedWidth = if (i == 0) targetWidth else prevWidth * 0.30f + targetWidth * 0.70f
            prevWidth = smoothedWidth
            radii[i] = (smoothedWidth * 0.5f).coerceAtLeast(0.55f)
        }

        // Force isolated offscreen layer so consecutive outer-tangent hulls and caps composite seamlessly
        withStrokeLayer(drawScope, splinePts, stroke.width * 1.6f + 10f, stroke.opacity, forceLayer = true) {
            drawScope.drawCircle(
                color = opaqueColor,
                radius = radii[0],
                center = Offset(splinePts[0].x, splinePts[0].y)
            )
            val hullPath = Path()
            for (i in 1 until splinePts.size) {
                val p0 = splinePts[i - 1]
                val p1 = splinePts[i]
                val ra = radii[i - 1]
                val rb = radii[i]
                val dx = p1.x - p0.x
                val dy = p1.y - p0.y
                val h = dx * dx + dy * dy
                val b = ra - rb
                // SDF uneven capsule containment check: b^2 >= h means one circle contains the other
                if (b * b >= h || h <= 0.0001f) {
                    if (b < 0f) {
                        drawScope.drawCircle(color = opaqueColor, radius = rb, center = Offset(p1.x, p1.y))
                    }
                    continue
                }

                // Exact SDF uneven-capsule outer common tangent hull: sinA = b / sqrt(h), cosA = sqrt(1 - sinA^2)
                val dist = sqrt(h)
                val ux = dx / dist
                val uy = dy / dist
                val vx = -uy
                val vy = ux
                val sinA = (b / dist).coerceIn(-0.9999f, 0.9999f)
                val cosA = sqrt((1f - sinA * sinA).coerceAtLeast(0f))

                val nPlusX = sinA * ux + cosA * vx
                val nPlusY = sinA * uy + cosA * vy
                val nMinusX = sinA * ux - cosA * vx
                val nMinusY = sinA * uy - cosA * vy

                hullPath.reset()
                hullPath.moveTo(p0.x + ra * nPlusX, p0.y + ra * nPlusY)
                hullPath.lineTo(p1.x + rb * nPlusX, p1.y + rb * nPlusY)
                hullPath.lineTo(p1.x + rb * nMinusX, p1.y + rb * nMinusY)
                hullPath.lineTo(p0.x + ra * nMinusX, p0.y + ra * nMinusY)
                hullPath.close()
                drawScope.drawPath(path = hullPath, color = opaqueColor)
                drawScope.drawCircle(
                    color = opaqueColor,
                    radius = rb,
                    center = Offset(p1.x, p1.y)
                )
            }
        }
    }

    private fun drawCalligraphyStroke(
        drawScope: DrawScope,
        stroke: CanvasStroke,
        pts: List<StrokePoint>
    ) {
        val opaqueColor = Color(stroke.colorArgb).copy(alpha = 1f)
        val rawSpline = interpolateCatmullRom(pts, maxStepPx = 1.15f)
        // Filter duplicate coincident points so curve tangents stay well-defined
        val splinePts = ArrayList<StrokePoint>(rawSpline.size)
        for (p in rawSpline) {
            val prev = splinePts.lastOrNull()
            if (prev == null || hypot(p.x - prev.x, p.y - prev.y) >= 0.08f) {
                splinePts.add(p)
            }
        }
        if (splinePts.isEmpty()) return

        val nibRad = CALLIGRAPHY_NIB_ANGLE_DEG * PI / 180.0
        val ux = cos(nibRad).toFloat()
        val uy = sin(nibRad).toFloat()
        val vx = -uy
        val vy = ux
        val aspectRatio = 0.28f
        val contrast = stroke.strokeContrast.coerceIn(0.15f, 1f)
        val hasRealPressure = hasMeaningfulPressure(pts)
        val pResp = stroke.pressureResponse.coerceIn(0f, 1f)

        withStrokeLayer(drawScope, splinePts, stroke.width * 2.2f + 10f, stroke.opacity, forceLayer = true) {
            if (splinePts.size == 1) {
                val p = splinePts[0]
                val a = (stroke.width * (0.50f + 0.30f * contrast)).coerceAtLeast(1.4f)
                val b = (a * aspectRatio).coerceAtLeast(0.75f)
                val capPath = Path().apply {
                    for (k in 0..15) {
                        val phi = (2.0 * PI * k / 16.0).toFloat()
                        val lx = a * cos(phi)
                        val ly = b * sin(phi)
                        val px = p.x + lx * ux + ly * vx
                        val py = p.y + lx * uy + ly * vy
                        if (k == 0) moveTo(px, py) else lineTo(px, py)
                    }
                    close()
                }
                drawScope.drawPath(path = capPath, color = opaqueColor)
                return@withStrokeLayer
            }

            val n = splinePts.size
            val leftPts = ArrayList<Offset>(n)
            val rightPts = ArrayList<Offset>(n)
            val aVals = FloatArray(n)
            val bVals = FloatArray(n)
            val quVals = FloatArray(n)
            val qvVals = FloatArray(n)
            val dVals = FloatArray(n)
            var lastTx = 1f
            var lastTy = 0f

            // Project oriented chisel ellipse (semi-axes a along nib, b = 0.28a perp) onto curve normals
            for (i in 0 until n) {
                val prev = splinePts[(i - 1).coerceAtLeast(0)]
                val next = splinePts[(i + 1).coerceAtMost(n - 1)]
                val dx = next.x - prev.x
                val dy = next.y - prev.y
                val len = hypot(dx, dy)
                val tx = if (len > 0.001f) (dx / len).also { lastTx = it } else lastTx
                val ty = if (len > 0.001f) (dy / len).also { lastTy = it } else lastTy
                val nx = -ty
                val ny = tx

                val p = splinePts[i]
                val mod = when {
                    p.tilt >= 0.35f -> (0.76f + 0.24f * p.tilt).coerceIn(0.84f, 1.12f)
                    hasRealPressure -> (1f - pResp * 0.22f) + pResp * 0.44f * p.pressure.coerceIn(0.15f, 1f)
                    else -> 1f
                }
                val a = (stroke.width * (0.50f + 0.30f * contrast) * mod).coerceAtLeast(1.4f)
                val b = (a * aspectRatio).coerceAtLeast(0.75f)
                val qu = a * (ux * nx + uy * ny)
                val qv = b * (vx * nx + vy * ny)
                val d = hypot(qu, qv).coerceAtLeast(0.001f)

                val ex = (a * qu / d) * ux + (b * qv / d) * vx
                val ey = (a * qu / d) * uy + (b * qv / d) * vy
                leftPts.add(Offset(p.x + ex, p.y + ey))
                rightPts.add(Offset(p.x - ex, p.y - ey))
                aVals[i] = a
                bVals[i] = b
                quVals[i] = qu
                qvVals[i] = qv
                dVals[i] = d
            }

            fun appendChiselCap(
                path: Path,
                center: StrokePoint,
                idx: Int,
                outTx: Float,
                outTy: Float
            ) {
                val a = aVals[idx]
                val b = bVals[idx]
                val phi0 = atan2(qvVals[idx], quVals[idx])
                val testPhi = phi0 + (PI * 0.5).toFloat()
                val testX = (a * cos(testPhi)) * ux + (b * sin(testPhi)) * vx
                val testY = (a * cos(testPhi)) * uy + (b * sin(testPhi)) * vy
                val sign = if (testX * outTx + testY * outTy >= 0f) 1f else -1f
                for (step in 1..4) {
                    val phi = phi0 + sign * (PI.toFloat() * step / 5f)
                    val cx = center.x + (a * cos(phi)) * ux + (b * sin(phi)) * vx
                    val cy = center.y + (a * cos(phi)) * uy + (b * sin(phi)) * vy
                    path.lineTo(cx, cy)
                }
            }

            val endTx = splinePts.last().x - splinePts[n - 2].x
            val endTy = splinePts.last().y - splinePts[n - 2].y
            val startOutTx = splinePts.first().x - splinePts[1].x
            val startOutTy = splinePts.first().y - splinePts[1].y

            val ribbonPath = Path().apply {
                moveTo(leftPts[0].x, leftPts[0].y)
                for (i in 1 until n) {
                    lineTo(leftPts[i].x, leftPts[i].y)
                }
                appendChiselCap(this, splinePts.last(), n - 1, endTx, endTy)
                for (i in n - 1 downTo 0) {
                    lineTo(rightPts[i].x, rightPts[i].y)
                }
                appendChiselCap(this, splinePts.first(), 0, startOutTx, startOutTy)
                close()
            }
            drawScope.drawPath(path = ribbonPath, color = opaqueColor)
        }
    }

    private fun drawBallpointStroke(
        drawScope: DrawScope,
        stroke: CanvasStroke,
        pts: List<StrokePoint>
    ) {
        val densityAlpha = (stroke.opacity * (0.65f + 0.35f * stroke.inkDensity.coerceIn(0.2f, 1f)))
            .coerceIn(0.03f, 1f)
        val opaqueColor = Color(stroke.colorArgb).copy(alpha = 1f)
        val splinePts = interpolateCatmullRom(pts, maxStepPx = 1.5f)
        val path = buildPolylinePath(splinePts)
        val hasRealPressure = hasMeaningfulPressure(pts)
        val avgP = if (hasRealPressure) {
            pts.map { it.pressure }.average().toFloat().coerceIn(0.2f, 1f)
        } else 0.75f
        val effectiveWidth = (stroke.width * (1f - stroke.pressureResponse * 0.16f + stroke.pressureResponse * 0.20f * avgP))
            .coerceAtLeast(1.1f)

        val dashEffect = when (stroke.lineType) {
            PenLineType.SOLID -> null
            PenLineType.DASHED -> PathEffect.dashPathEffect(
                floatArrayOf(effectiveWidth * 3.4f, effectiveWidth * 2.2f),
                0f
            )
            PenLineType.DOTTED -> PathEffect.dashPathEffect(
                floatArrayOf(0.5f, effectiveWidth * 2.2f),
                0f
            )
        }

        withStrokeLayer(drawScope, splinePts, effectiveWidth + 6f, densityAlpha) {
            drawScope.drawPath(
                path = path,
                color = opaqueColor,
                style = Stroke(
                    width = effectiveWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = dashEffect
                )
            )
        }
    }

    private fun drawPencilStroke(
        drawScope: DrawScope,
        stroke: CanvasStroke,
        pts: List<StrokePoint>
    ) {
        val hardness = stroke.pencilHardness
        val darkness = stroke.inkDensity.coerceIn(0.25f, 1f)
        val softness = stroke.softness.coerceIn(0f, 1f)
        val baseRgb = Color(stroke.colorArgb)
        val splinePts = interpolateCatmullRom(pts, maxStepPx = 1.35f)
        val path = buildPolylinePath(splinePts)
        val grainBrush = getGraphiteGrainBrush()

        val hardnessAlphaScale = when (hardness) {
            PencilHardness.H2 -> 0.64f
            PencilHardness.HB -> 0.80f
            PencilHardness.B4 -> 0.95f
        }
        val finalLayerAlpha = (stroke.opacity * darkness * hardnessAlphaScale).coerceIn(0.03f, 0.96f)
        val coreWidth = (stroke.width * (0.95f + softness * 0.25f)).coerceAtLeast(1.2f)

        // Always force an isolated offscreen layer so BlendMode.DstIn carves paper tooth
        // out of the graphite core cleanly without ever affecting the underlying paper sheet.
        withStrokeLayer(drawScope, splinePts, coreWidth * 1.5f + 8f, finalLayerAlpha, forceLayer = true) {
            // 1. Soft paper-tooth halo under-stroke
            drawScope.drawPath(
                path = path,
                color = baseRgb.copy(alpha = 0.36f),
                style = Stroke(
                    width = coreWidth * 1.24f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // 2. Solid graphite core stroke
            drawScope.drawPath(
                path = path,
                color = baseRgb.copy(alpha = 1f),
                style = Stroke(
                    width = coreWidth,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
            )

            // 3. Apply 256x256 seamless grain mask via DstIn to carve organic paper tooth
            drawScope.drawPath(
                path = path,
                brush = grainBrush,
                alpha = 1f,
                style = Stroke(
                    width = coreWidth * 1.35f,
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                ),
                blendMode = BlendMode.DstIn
            )
        }
    }

    /**
     * Recognizes geometric shapes from a freehand stroke on pointer dwell:
     * Line, Arrow, Triangle, Rectangle/Square, Circle/Ellipse, or 5-point Star.
     */
    fun recognizeGeometricShape(points: List<StrokePoint>): RecognizedShapeResult? {
        if (points.size < 6) return null

        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        var totalLen = 0f
        for (i in points.indices) {
            val p = points[i]
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
            if (i > 0) {
                totalLen += hypot(p.x - points[i - 1].x, p.y - points[i - 1].y)
            }
        }
        val w = maxX - minX
        val h = maxY - minY
        val maxDim = max(w, h)
        if (maxDim < 28f || totalLen < 32f) return null

        val resampled = resampleByArcLength(points, count = 64)
        val first = resampled.first()
        val last = resampled.last()
        val closeDist = hypot(last.x - first.x, last.y - first.y)

        // 1. Check Arrow (open stroke: long linear shaft + shorter angled hook/barb at tip) before plain line/closed shapes
        var tipIdx = resampled.lastIndex
        var maxDistFromStart = -1f
        val minArrowTipIdx = (resampled.size * 5) / 9
        for (i in minArrowTipIdx..resampled.lastIndex) {
            val d = hypot(resampled[i].x - first.x, resampled[i].y - first.y)
            if (d > maxDistFromStart) {
                maxDistFromStart = d
                tipIdx = i
            }
        }
        if (tipIdx in minArrowTipIdx..(resampled.size - 5) &&
            maxDistFromStart >= 36f &&
            closeDist >= maxDistFromStart * 0.45f
        ) {
            val tip = resampled[tipIdx]
            val shaft = resampled.subList(0, tipIdx + 1)
            val tail = resampled.subList(tipIdx, resampled.size)
            val tailLen = polylineLength(tail)
            val shaftMaxDev = maxPerpendicularDistance(shaft, first, tip)
            if (shaftMaxDev <= max(20f, maxDistFromStart * 0.14f) &&
                tailLen in max(16f, maxDistFromStart * 0.09f)..(maxDistFromStart * 0.65f)
            ) {
                val sx = (tip.x - first.x) / maxDistFromStart
                val sy = (tip.y - first.y) / maxDistFromStart
                val tx = tail.last().x - tip.x
                val ty = tail.last().y - tip.y
                val td = hypot(tx, ty).coerceAtLeast(1f)
                val dot = (sx * (tx / td) + sy * (ty / td))
                if (dot < 0.35f) {
                    return RecognizedShapeResult(
                        kind = ShapeKind.ARROW,
                        left = min(first.x, tip.x),
                        top = min(first.y, tip.y),
                        right = max(first.x, tip.x),
                        bottom = max(first.y, tip.y),
                        startX = first.x,
                        startY = first.y,
                        endX = tip.x,
                        endY = tip.y
                    )
                }
            }
        }

        // 2. Check Straight Line (open path with low perpendicular deviation)
        val chordDist = closeDist
        if (chordDist >= max(28f, maxDim * 0.65f) && totalLen / chordDist <= 1.24f) {
            val avgDev = avgPerpendicularDistance(resampled, first, last)
            val maxDev = maxPerpendicularDistance(resampled, first, last)
            if (avgDev <= max(14f, chordDist * 0.07f) && maxDev <= max(24f, chordDist * 0.14f)) {
                return RecognizedShapeResult(
                    kind = ShapeKind.LINE,
                    left = min(first.x, last.x),
                    top = min(first.y, last.y),
                    right = max(first.x, last.x),
                    bottom = max(first.y, last.y),
                    startX = first.x,
                    startY = first.y,
                    endX = last.x,
                    endY = last.y
                )
            }
        }

        // Closed / near-closed 2D shape threshold
        if (closeDist > max(68f, maxDim * 0.48f) || min(w, h) < 20f) {
            return null
        }

        val cx = (minX + maxX) * 0.5f
        val cy = (minY + maxY) * 0.5f

        // 3. Check 5-Point Star via cyclic radial peak-valley modulation
        val radii = FloatArray(resampled.size) { idx ->
            hypot(resampled[idx].x - cx, resampled[idx].y - cy)
        }
        val smoothR = FloatArray(radii.size) { idx ->
            val prev = radii[(idx - 1 + radii.size) % radii.size]
            val curr = radii[idx]
            val next = radii[(idx + 1) % radii.size]
            (prev + curr + next) / 3f
        }
        val rMin = smoothR.minOrNull() ?: 0f
        val rMax = smoothR.maxOrNull() ?: 0f
        if (rMax > rMin && rMin > 4f) {
            val peaks = countCyclicRadialExtrema(smoothR, isPeak = true, minProminence = (rMax - rMin) * 0.22f)
            val valleys = countCyclicRadialExtrema(smoothR, isPeak = false, minProminence = (rMax - rMin) * 0.22f)
            if (peaks.size in 4..6 && valleys.size in 4..6) {
                val avgPeak = peaks.map { smoothR[it] }.average().toFloat()
                val avgValley = valleys.map { smoothR[it] }.average().toFloat().coerceAtLeast(1f)
                if (avgPeak / avgValley >= 1.38f) {
                    val side = maxDim
                    return RecognizedShapeResult(
                        kind = ShapeKind.STAR,
                        left = cx - side * 0.5f,
                        top = cy - side * 0.5f,
                        right = cx + side * 0.5f,
                        bottom = cy + side * 0.5f
                    )
                }
            }
        }

        // 4. Polygon Corner Detection (Triangle / Right Triangle, Diamond, Rect, Parallelogram, Trapezoid, Pentagon, Hexagon)
        val corners = extractClosedPolygonCorners(resampled, maxDim)
        val hasStraightPolygonEdges = corners.size in 3..6 && hasStraightEdgesBetweenCorners(resampled, corners)

        // 5. Check Circle / Ellipse via normalized elliptical radius fit (smooth curves, not straight-edged polygons)
        val rx = (w * 0.5f).coerceAtLeast(1f)
        val ry = (h * 0.5f).coerceAtLeast(1f)
        var sumEllipticalErr = 0f
        var maxEllipticalErr = 0f
        for (p in resampled) {
            val nx = (p.x - cx) / rx
            val ny = (p.y - cy) / ry
            val err = abs(hypot(nx, ny) - 1f)
            sumEllipticalErr += err
            if (err > maxEllipticalErr) maxEllipticalErr = err
        }
        val meanEllipticalErr = sumEllipticalErr / resampled.size.toFloat()

        val preferEllipseOverPolygon = (corners.size !in 3..6 || !hasStraightPolygonEdges ||
            (corners.size >= 5 && meanEllipticalErr < 0.038f))
        if (preferEllipseOverPolygon && meanEllipticalErr < 0.105f && maxEllipticalErr < 0.28f) {
            return if (abs(w - h) / maxDim < 0.20f) {
                val side = (w + h) * 0.5f
                RecognizedShapeResult(
                    kind = ShapeKind.CIRCLE,
                    left = cx - side * 0.5f,
                    top = cy - side * 0.5f,
                    right = cx + side * 0.5f,
                    bottom = cy + side * 0.5f
                )
            } else {
                RecognizedShapeResult(
                    kind = ShapeKind.ELLIPSE,
                    left = minX,
                    top = minY,
                    right = maxX,
                    bottom = maxY
                )
            }
        }

        return when (corners.size) {
            3 -> {
                val isRight = isRightTriangleCorners(corners)
                RecognizedShapeResult(
                    kind = if (isRight) ShapeKind.RIGHT_TRIANGLE else ShapeKind.TRIANGLE,
                    left = minX,
                    top = minY,
                    right = maxX,
                    bottom = maxY
                )
            }
            4 -> classifyFourCornerShape(corners, minX, minY, maxX, maxY, cx, cy, w, h, maxDim)
            5 -> RecognizedShapeResult(
                kind = ShapeKind.PENTAGON,
                left = minX,
                top = minY,
                right = maxX,
                bottom = maxY
            )
            6 -> RecognizedShapeResult(
                kind = ShapeKind.HEXAGON,
                left = minX,
                top = minY,
                right = maxX,
                bottom = maxY
            )
            else -> {
                when {
                    meanEllipticalErr < 0.145f -> RecognizedShapeResult(
                        kind = if (abs(w - h) / maxDim < 0.20f) ShapeKind.CIRCLE else ShapeKind.ELLIPSE,
                        left = minX,
                        top = minY,
                        right = maxX,
                        bottom = maxY
                    )
                    else -> null
                }
            }
        }
    }

    private fun hasStraightEdgesBetweenCorners(resampled: List<Offset>, corners: List<Offset>): Boolean {
        if (corners.size < 3 || resampled.size < 6) return false
        val cornerIndices = corners.map { c ->
            resampled.indices.minByOrNull { hypot(resampled[it].x - c.x, resampled[it].y - c.y) } ?: 0
        }.sorted()
        var totalRatio = 0f
        var edgeCount = 0
        for (i in cornerIndices.indices) {
            val startIdx = cornerIndices[i]
            val endIdx = cornerIndices[(i + 1) % cornerIndices.size]
            val a = resampled[startIdx]
            val b = resampled[endIdx]
            val edgeLen = hypot(b.x - a.x, b.y - a.y)
            if (edgeLen < 8f) continue
            val segPts = mutableListOf<Offset>()
            var idx = startIdx
            var guard = 0
            while (idx != endIdx && guard <= resampled.size) {
                segPts.add(resampled[idx])
                idx = (idx + 1) % resampled.size
                guard++
            }
            segPts.add(b)
            if (segPts.size >= 3) {
                val avgDev = avgPerpendicularDistance(segPts, a, b)
                totalRatio += avgDev / edgeLen
                edgeCount++
            }
        }
        return edgeCount >= corners.size - 1 && (totalRatio / edgeCount.coerceAtLeast(1)) < 0.068f
    }

    private fun isRightTriangleCorners(corners: List<Offset>): Boolean {
        if (corners.size != 3) return false
        for (i in 0 until 3) {
            val prev = corners[(i + 2) % 3]
            val curr = corners[i]
            val next = corners[(i + 1) % 3]
            val v1x = prev.x - curr.x
            val v1y = prev.y - curr.y
            val v2x = next.x - curr.x
            val v2y = next.y - curr.y
            val l1 = hypot(v1x, v1y).coerceAtLeast(1f)
            val l2 = hypot(v2x, v2y).coerceAtLeast(1f)
            val cosA = abs((v1x * v2x + v1y * v2y) / (l1 * l2))
            if (cosA < 0.20f) {
                // Confirm it's genuinely right-angled and not a near-equilateral/isosceles triangle
                val axisAligned1 = abs(v1x) / l1 > 0.88f || abs(v1y) / l1 > 0.88f
                val axisAligned2 = abs(v2x) / l2 > 0.88f || abs(v2y) / l2 > 0.88f
                if (axisAligned1 || axisAligned2 || cosA < 0.12f) return true
            }
        }
        return false
    }

    private fun classifyFourCornerShape(
        corners: List<Offset>,
        minX: Float,
        minY: Float,
        maxX: Float,
        maxY: Float,
        cx: Float,
        cy: Float,
        w: Float,
        h: Float,
        maxDim: Float
    ): RecognizedShapeResult {
        // Order corners clockwise around centroid for consistent edge comparison
        val ordered = corners.sortedBy { atan2(it.y - cy, it.x - cx) }
        val edges = (0 until 4).map { i ->
            val a = ordered[i]
            val b = ordered[(i + 1) % 4]
            Offset(b.x - a.x, b.y - a.y)
        }
        val lens = edges.map { hypot(it.x, it.y).coerceAtLeast(1f) }
        val unit = edges.mapIndexed { idx, e -> Offset(e.x / lens[idx], e.y / lens[idx]) }

        // Check Diamond / Rhombus: vertices sit near midpoints of bounding box edges & edges are slanted
        val edgeMids = listOf(
            Offset(cx, minY),
            Offset(maxX, cy),
            Offset(cx, maxY),
            Offset(minX, cy)
        )
        val nearDiamondMidpoints = ordered.all { v ->
            edgeMids.any { m -> hypot(v.x - m.x, v.y - m.y) <= maxDim * 0.24f }
        }
        val slantedEdges = unit.count { abs(it.x) in 0.28f..0.94f && abs(it.y) in 0.28f..0.94f } >= 3
        if (nearDiamondMidpoints && slantedEdges) {
            return RecognizedShapeResult(
                kind = ShapeKind.DIAMOND,
                left = minX,
                top = minY,
                right = maxX,
                bottom = maxY
            )
        }

        // Internal corner orthogonality & edge axis-alignment
        val cosCorners = (0 until 4).map { i ->
            val uPrev = unit[(i + 3) % 4]
            val uCurr = unit[i]
            abs(uPrev.x * uCurr.x + uPrev.y * uCurr.y)
        }
        val axisAlignedEdges = unit.count { abs(it.x) > 0.90f || abs(it.y) > 0.90f }
        if (cosCorners.all { it < 0.30f } && axisAlignedEdges >= 3) {
            return if (abs(w - h) / maxDim < 0.18f) {
                val side = (w + h) * 0.5f
                RecognizedShapeResult(
                    kind = ShapeKind.SQUARE,
                    left = cx - side * 0.5f,
                    top = cy - side * 0.5f,
                    right = cx + side * 0.5f,
                    bottom = cy + side * 0.5f
                )
            } else {
                RecognizedShapeResult(
                    kind = ShapeKind.RECTANGLE,
                    left = minX,
                    top = minY,
                    right = maxX,
                    bottom = maxY
                )
            }
        }

        // Opposite edge parallelism: (0 vs 2) and (1 vs 3)
        val cross02 = abs(unit[0].x * unit[2].y - unit[0].y * unit[2].x)
        val cross13 = abs(unit[1].x * unit[3].y - unit[1].y * unit[3].x)
        val oppLenRatio02 = min(lens[0], lens[2]) / max(lens[0], lens[2])
        val oppLenRatio13 = min(lens[1], lens[3]) / max(lens[1], lens[3])

        // Parallelogram: both opposite pairs parallel & similar lengths, with skewed angles
        if (cross02 < 0.28f && cross13 < 0.28f && oppLenRatio02 > 0.72f && oppLenRatio13 > 0.72f &&
            cosCorners.any { it > 0.24f }
        ) {
            return RecognizedShapeResult(
                kind = ShapeKind.PARALLELOGRAM,
                left = minX,
                top = minY,
                right = maxX,
                bottom = maxY
            )
        }

        // Trapezoid: one opposite pair parallel, other pair converging (different lengths or non-parallel)
        val pair02Parallel = cross02 < 0.26f
        val pair13Parallel = cross13 < 0.26f
        if ((pair02Parallel && (!pair13Parallel || oppLenRatio02 < 0.85f)) ||
            (pair13Parallel && (!pair02Parallel || oppLenRatio13 < 0.85f))
        ) {
            return RecognizedShapeResult(
                kind = ShapeKind.TRAPEZOID,
                left = minX,
                top = minY,
                right = maxX,
                bottom = maxY
            )
        }

        return if (abs(w - h) / maxDim < 0.18f) {
            val side = (w + h) * 0.5f
            RecognizedShapeResult(
                kind = ShapeKind.SQUARE,
                left = cx - side * 0.5f,
                top = cy - side * 0.5f,
                right = cx + side * 0.5f,
                bottom = cy + side * 0.5f
            )
        } else {
            RecognizedShapeResult(
                kind = ShapeKind.RECTANGLE,
                left = minX,
                top = minY,
                right = maxX,
                bottom = maxY
            )
        }
    }

    private fun resampleByArcLength(points: List<StrokePoint>, count: Int): List<Offset> {
        if (points.size <= 1) return points.map { Offset(it.x, it.y) }
        val total = points.zipWithNext { a, b -> hypot(b.x - a.x, b.y - a.y) }.sum().coerceAtLeast(1f)
        val step = total / (count - 1).coerceAtLeast(1)
        val out = ArrayList<Offset>(count)
        out.add(Offset(points.first().x, points.first().y))
        var accumulated = 0f
        var prev = Offset(points.first().x, points.first().y)
        var i = 1
        while (i < points.size && out.size < count) {
            val curr = Offset(points[i].x, points[i].y)
            val seg = hypot(curr.x - prev.x, curr.y - prev.y)
            if (accumulated + seg >= step && seg > 0.0001f) {
                val t = (step - accumulated) / seg
                val nx = prev.x + t * (curr.x - prev.x)
                val ny = prev.y + t * (curr.y - prev.y)
                val nextPt = Offset(nx, ny)
                out.add(nextPt)
                prev = nextPt
                accumulated = 0f
            } else {
                accumulated += seg
                prev = curr
                i++
            }
        }
        while (out.size < count) {
            out.add(Offset(points.last().x, points.last().y))
        }
        return out
    }

    private fun polylineLength(pts: List<Offset>): Float {
        var len = 0f
        for (i in 1 until pts.size) {
            len += hypot(pts[i].x - pts[i - 1].x, pts[i].y - pts[i - 1].y)
        }
        return len
    }

    private fun pointToLineDistance(p: Offset, a: Offset, b: Offset): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val len = hypot(dx, dy)
        if (len < 0.001f) return hypot(p.x - a.x, p.y - a.y)
        return abs(dy * p.x - dx * p.y + b.x * a.y - b.y * a.x) / len
    }

    private fun maxPerpendicularDistance(pts: List<Offset>, a: Offset, b: Offset): Float {
        var m = 0f
        for (p in pts) {
            val d = pointToLineDistance(p, a, b)
            if (d > m) m = d
        }
        return m
    }

    private fun avgPerpendicularDistance(pts: List<Offset>, a: Offset, b: Offset): Float {
        if (pts.isEmpty()) return 0f
        var sum = 0f
        for (p in pts) sum += pointToLineDistance(p, a, b)
        return sum / pts.size.toFloat()
    }

    private fun countCyclicRadialExtrema(
        radii: FloatArray,
        isPeak: Boolean,
        minProminence: Float
    ): List<Int> {
        val n = radii.size
        val window = max(3, n / 16)
        val hits = mutableListOf<Int>()
        for (i in 0 until n) {
            var extreme = true
            var oppSum = 0f
            var oppCount = 0
            for (d in 1..window) {
                val left = radii[(i - d + n) % n]
                val right = radii[(i + d) % n]
                if (isPeak) {
                    if (left > radii[i] || right > radii[i]) {
                        extreme = false
                        break
                    }
                    oppSum += min(left, right)
                } else {
                    if (left < radii[i] || right < radii[i]) {
                        extreme = false
                        break
                    }
                    oppSum += max(left, right)
                }
                oppCount++
            }
            if (extreme && oppCount > 0) {
                val opp = if (isPeak) radii.minOrNull() ?: 0f else radii.maxOrNull() ?: 0f
                val prominence = abs(radii[i] - opp)
                if (prominence >= minProminence) {
                    if (hits.isEmpty() || (i - hits.last()) >= window) {
                        hits.add(i)
                    }
                }
            }
        }
        if (hits.size >= 2 && (n - hits.last() + hits.first()) < window) {
            hits.removeAt(hits.lastIndex)
        }
        return hits
    }

    private fun extractClosedPolygonCorners(resampled: List<Offset>, maxDim: Float): List<Offset> {
        if (resampled.size < 6) return emptyList()
        val ring = resampled.dropLast(1)
        val cx = ring.map { it.x }.average().toFloat()
        val cy = ring.map { it.y }.average().toFloat()
        // Rotate ring to start at vertex furthest from centroid (strong corner anchor)
        val anchorIdx = ring.indices.maxByOrNull { hypot(ring[it].x - cx, ring[it].y - cy) } ?: 0
        val ordered = ring.subList(anchorIdx, ring.size) + ring.subList(0, anchorIdx) + listOf(ring[anchorIdx])

        val eps = (maxDim * 0.052f).coerceIn(8f, 28f)
        val rdp = ramerDouglasPeucker(ordered, eps).dropLast(1).toMutableList()
        if (rdp.size < 3) return rdp

        // Prune micro-segments and nearly straight (< 21 deg bend) vertices
        val minEdgeLen = maxDim * 0.11f
        var changed = true
        while (changed && rdp.size > 3) {
            changed = false
            for (i in rdp.indices) {
                val prev = rdp[(i - 1 + rdp.size) % rdp.size]
                val curr = rdp[i]
                val next = rdp[(i + 1) % rdp.size]
                val edgePrev = hypot(curr.x - prev.x, curr.y - prev.y)
                val edgeNext = hypot(next.x - curr.x, next.y - curr.y)
                val v1x = curr.x - prev.x
                val v1y = curr.y - prev.y
                val v2x = next.x - curr.x
                val v2y = next.y - curr.y
                val l1 = hypot(v1x, v1y).coerceAtLeast(1f)
                val l2 = hypot(v2x, v2y).coerceAtLeast(1f)
                val cosTurn = ((v1x * v2x + v1y * v2y) / (l1 * l2)).coerceIn(-1f, 1f)
                if (edgePrev < minEdgeLen || edgeNext < minEdgeLen || cosTurn > 0.93f) {
                    rdp.removeAt(i)
                    changed = true
                    break
                }
            }
        }
        return rdp
    }

    private fun ramerDouglasPeucker(pts: List<Offset>, epsilon: Float): List<Offset> {
        if (pts.size < 3) return pts
        val first = pts.first()
        val last = pts.last()
        var maxDist = 0f
        var splitIdx = 0
        for (i in 1 until pts.lastIndex) {
            val d = pointToLineDistance(pts[i], first, last)
            if (d > maxDist) {
                maxDist = d
                splitIdx = i
            }
        }
        return if (maxDist > epsilon) {
            val left = ramerDouglasPeucker(pts.subList(0, splitIdx + 1), epsilon)
            val right = ramerDouglasPeucker(pts.subList(splitIdx, pts.size), epsilon)
            left.dropLast(1) + right
        } else {
            listOf(first, last)
        }
    }

    private fun buildPolylinePath(pts: List<StrokePoint>): Path {
        return Path().apply {
            moveTo(pts.first().x, pts.first().y)
            for (i in 1 until pts.size) {
                lineTo(pts[i].x, pts[i].y)
            }
        }
    }

    /**
     * Spatial AABB quick-reject + segment-level bounding-box & point-to-segment hit testing
     * for instant zero-lag erasing across both slow taps and fast eraser swipes.
     */
    fun doesEraserHitStroke(
        cx: Float,
        cy: Float,
        prevX: Float?,
        prevY: Float?,
        hitRadius: Float,
        stroke: CanvasStroke
    ): Boolean {
        val pts = stroke.points
        if (pts.isEmpty()) return false
        val effRadius = (hitRadius + stroke.width * 0.5f).coerceAtLeast(4f)
        val effRadiusSq = effRadius * effRadius

        val ex0 = prevX ?: cx
        val ey0 = prevY ?: cy
        val eMinX = min(ex0, cx) - effRadius
        val eMaxX = max(ex0, cx) + effRadius
        val eMinY = min(ey0, cy) - effRadius
        val eMaxY = max(ey0, cy) + effRadius

        // 1. Stroke-level spatial AABB quick-reject
        var sMinX = Float.MAX_VALUE
        var sMinY = Float.MAX_VALUE
        var sMaxX = -Float.MAX_VALUE
        var sMaxY = -Float.MAX_VALUE
        for (p in pts) {
            if (p.x < sMinX) sMinX = p.x
            if (p.y < sMinY) sMinY = p.y
            if (p.x > sMaxX) sMaxX = p.x
            if (p.y > sMaxY) sMaxY = p.y
        }
        if (sMaxX < eMinX || sMinX > eMaxX || sMaxY < eMinY || sMinY > eMaxY) {
            return false
        }

        // Single-point stroke check
        if (pts.size == 1) {
            return pointToSegmentDistanceSq(pts[0].x, pts[0].y, ex0, ey0, cx, cy) <= effRadiusSq
        }

        // 2. Segment-level spatial bounding-box + point-to-segment distance check
        val sweepDist = hypot(cx - ex0, cy - ey0)
        val sweepSamples = if (prevX != null && sweepDist > effRadius * 0.75f) {
            ceil(sweepDist / (effRadius * 0.75f)).toInt().coerceIn(2, 8)
        } else 1

        for (i in 0 until pts.lastIndex) {
            val a = pts[i]
            val b = pts[i + 1]
            val segMinX = min(a.x, b.x) - effRadius
            val segMaxX = max(a.x, b.x) + effRadius
            val segMinY = min(a.y, b.y) - effRadius
            val segMaxY = max(a.y, b.y) + effRadius
            if (segMaxX < eMinX || segMinX > eMaxX || segMaxY < eMinY || segMinY > eMaxY) {
                continue
            }
            for (s in 0 until sweepSamples) {
                val frac = if (sweepSamples == 1) 1f else (s + 1) / sweepSamples.toFloat()
                val qx = ex0 + (cx - ex0) * frac
                val qy = ey0 + (cy - ey0) * frac
                if (pointToSegmentDistanceSq(qx, qy, a.x, a.y, b.x, b.y) <= effRadiusSq) {
                    return true
                }
            }
        }
        return false
    }

    /**
     * Precision Pixel Eraser: splits a stroke surgically along exact circle-segment intersection
     * boundaries, interpolating pressure/tilt/timestamp at the cut edges so ends remain smooth.
     */
    fun splitStrokeByEraser(
        cx: Float,
        cy: Float,
        prevX: Float?,
        prevY: Float?,
        hitRadius: Float,
        stroke: CanvasStroke
    ): List<CanvasStroke> {
        val pts = stroke.points
        if (pts.isEmpty()) return emptyList()
        if (!doesEraserHitStroke(cx, cy, prevX, prevY, hitRadius, stroke)) return listOf(stroke)

        val cutRadius = (hitRadius + stroke.width * 0.35f).coerceAtLeast(4f)
        val ex0 = prevX ?: cx
        val ey0 = prevY ?: cy
        val sweepDist = hypot(cx - ex0, cy - ey0)
        val sweepSamples = if (prevX != null && sweepDist > cutRadius * 0.55f) {
            ceil(sweepDist / (cutRadius * 0.55f)).toInt().coerceIn(2, 12)
        } else 1

        var segments = listOf(pts)
        for (s in 0 until sweepSamples) {
            val frac = if (sweepSamples == 1) 1f else (s + 1) / sweepSamples.toFloat()
            val qx = ex0 + (cx - ex0) * frac
            val qy = ey0 + (cy - ey0) * frac
            segments = segments.flatMap { seg ->
                splitPointsByCircle(seg, qx, qy, cutRadius)
            }
            if (segments.isEmpty()) break
        }

        if (segments.size == 1 && segments[0] == pts) return listOf(stroke)
        return segments.mapIndexed { idx, subPts ->
            stroke.copy(
                id = "${stroke.id}_seg_${idx}_${UUID.randomUUID().toString().take(6)}",
                points = subPts
            )
        }
    }

    private fun splitPointsByCircle(
        pts: List<StrokePoint>,
        cx: Float,
        cy: Float,
        radius: Float
    ): List<List<StrokePoint>> {
        if (pts.isEmpty()) return emptyList()
        val rSq = radius * radius

        fun isInside(x: Float, y: Float): Boolean {
            val dx = x - cx
            val dy = y - cy
            return dx * dx + dy * dy <= rSq
        }

        if (pts.size == 1) {
            return if (isInside(pts[0].x, pts[0].y)) emptyList() else listOf(pts)
        }

        fun lerpPt(a: StrokePoint, b: StrokePoint, t: Float): StrokePoint {
            val ct = t.coerceIn(0f, 1f)
            return StrokePoint(
                x = a.x + (b.x - a.x) * ct,
                y = a.y + (b.y - a.y) * ct,
                pressure = a.pressure + (b.pressure - a.pressure) * ct,
                tilt = a.tilt + (b.tilt - a.tilt) * ct,
                tMs = a.tMs + ((b.tMs - a.tMs) * ct).toLong()
            )
        }

        fun circleRoots(a: StrokePoint, b: StrokePoint): Pair<Float, Float>? {
            val dx = b.x - a.x
            val dy = b.y - a.y
            val fx = a.x - cx
            val fy = a.y - cy
            val aCoef = dx * dx + dy * dy
            if (aCoef <= 1e-6f) return null
            val bCoef = 2f * (fx * dx + fy * dy)
            val cCoef = fx * fx + fy * fy - rSq
            val disc = bCoef * bCoef - 4f * aCoef * cCoef
            if (disc <= 0f) return null
            val sqrtDisc = sqrt(disc)
            val t1 = (-bCoef - sqrtDisc) / (2f * aCoef)
            val t2 = (-bCoef + sqrtDisc) / (2f * aCoef)
            return min(t1, t2) to max(t1, t2)
        }

        val out = mutableListOf<List<StrokePoint>>()
        var current = mutableListOf<StrokePoint>()
        if (!isInside(pts[0].x, pts[0].y)) {
            current.add(pts[0])
        }

        for (i in 0 until pts.lastIndex) {
            val a = pts[i]
            val b = pts[i + 1]
            val aIn = isInside(a.x, a.y)
            val bIn = isInside(b.x, b.y)

            when {
                aIn && bIn -> {
                    if (current.size >= 2) out.add(current)
                    current = mutableListOf()
                }
                !aIn && bIn -> {
                    val roots = circleRoots(a, b)
                    val tEnter = roots?.first?.coerceIn(0f, 1f) ?: 1f
                    if (tEnter > 0.002f) {
                        current.add(lerpPt(a, b, tEnter))
                    }
                    if (current.size >= 2) out.add(current)
                    current = mutableListOf()
                }
                aIn && !bIn -> {
                    val roots = circleRoots(a, b)
                    val tExit = roots?.second?.coerceIn(0f, 1f) ?: 0f
                    current = mutableListOf()
                    if (tExit < 0.998f) {
                        current.add(lerpPt(a, b, tExit))
                    }
                    current.add(b)
                }
                else -> {
                    val roots = circleRoots(a, b)
                    if (roots != null && roots.first in 0.002f..0.998f && roots.second in 0.002f..0.998f && roots.second > roots.first + 0.004f) {
                        current.add(lerpPt(a, b, roots.first))
                        if (current.size >= 2) out.add(current)
                        current = mutableListOf(lerpPt(a, b, roots.second), b)
                    } else {
                        if (current.isEmpty()) current.add(a)
                        current.add(b)
                    }
                }
            }
        }

        if (current.size >= 2) {
            out.add(current)
        }
        return out
    }

    fun doesShapeHitEraser(
        cx: Float,
        cy: Float,
        prevX: Float?,
        prevY: Float?,
        hitRadius: Float,
        shape: CanvasShape
    ): Boolean {
        val tol = (hitRadius + shape.strokeWidth * 0.5f).coerceAtLeast(6f)
        val ex0 = prevX ?: cx
        val ey0 = prevY ?: cy
        if (shape.kind.usesEndpoints) {
            val sx = shape.startX ?: shape.left
            val sy = shape.startY ?: shape.top
            val ex = shape.endX ?: shape.right
            val ey = shape.endY ?: shape.bottom
            val sweepDist = hypot(cx - ex0, cy - ey0)
            val samples = if (prevX != null && sweepDist > tol * 0.75f) {
                ceil(sweepDist / (tol * 0.75f)).toInt().coerceIn(2, 8)
            } else 1
            for (s in 0 until samples) {
                val frac = if (samples == 1) 1f else (s + 1) / samples.toFloat()
                val qx = ex0 + (cx - ex0) * frac
                val qy = ey0 + (cy - ey0) * frac
                if (pointToSegmentDistanceSq(qx, qy, sx, sy, ex, ey) <= tol * tol) return true
            }
            return false
        }
        val exMin = min(ex0, cx) - hitRadius
        val exMax = max(ex0, cx) + hitRadius
        val eyMin = min(ey0, cy) - hitRadius
        val eyMax = max(ey0, cy) + hitRadius
        val sRect = shapeBoundingRect(shape)
        return sRect.right >= exMin && sRect.left <= exMax && sRect.bottom >= eyMin && sRect.top <= eyMax
    }

    fun snapTapeEndpoint(start: Offset, end: Offset, snapThresholdDeg: Float = 8f): Offset {
        val dx = end.x - start.x
        val dy = end.y - start.y
        if (hypot(dx, dy) < 4f) return end
        val angleDeg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
        if (abs(angleDeg) <= snapThresholdDeg || abs(abs(angleDeg) - 180f) <= snapThresholdDeg) {
            return Offset(end.x, start.y)
        }
        if (abs(abs(angleDeg) - 90f) <= snapThresholdDeg) {
            return Offset(start.x, end.y)
        }
        return end
    }

    fun doesPointHitTape(
        tape: CanvasTapeItem,
        px: Float,
        py: Float,
        extraTolerance: Float = 8f
    ): Boolean {
        val pts = tape.points
        if (pts.size >= 2) {
            val tol = (tape.height * 0.5f + extraTolerance).coerceAtLeast(14f)
            val tolSq = tol * tol
            for (i in 0 until pts.lastIndex) {
                if (pointToSegmentDistanceSq(px, py, pts[i].x, pts[i].y, pts[i + 1].x, pts[i + 1].y) <= tolSq) {
                    return true
                }
            }
            return false
        }
        val ex = tape.endX
        val ey = tape.endY
        return if (ex != null && ey != null) {
            val tol = (tape.height * 0.5f + extraTolerance).coerceAtLeast(14f)
            pointToSegmentDistanceSq(px, py, tape.x, tape.y, ex, ey) <= tol * tol
        } else {
            px in (tape.x - extraTolerance)..(tape.x + tape.width + extraTolerance) &&
                py in (tape.y - extraTolerance)..(tape.y + tape.height + extraTolerance)
        }
    }

    fun doesTapeHitEraser(
        cx: Float,
        cy: Float,
        prevX: Float?,
        prevY: Float?,
        hitRadius: Float,
        tape: CanvasTapeItem
    ): Boolean {
        val ex0 = prevX ?: cx
        val ey0 = prevY ?: cy
        val sweepDist = hypot(cx - ex0, cy - ey0)
        val samples = if (prevX != null && sweepDist > hitRadius.coerceAtLeast(6f) * 0.7f) {
            ceil(sweepDist / (hitRadius.coerceAtLeast(6f) * 0.7f)).toInt().coerceIn(2, 8)
        } else 1
        for (s in 0 until samples) {
            val frac = if (samples == 1) 1f else (s + 1) / samples.toFloat()
            val qx = ex0 + (cx - ex0) * frac
            val qy = ey0 + (cy - ey0) * frac
            if (doesPointHitTape(tape, qx, qy, extraTolerance = hitRadius)) return true
        }
        return false
    }

    fun tapeBoundingRect(tape: CanvasTapeItem): Rect {
        val pts = tape.points
        if (pts.size >= 2) {
            val halfH = (tape.height * 0.5f).coerceAtLeast(8f)
            val minX = pts.minOf { it.x } - halfH
            val minY = pts.minOf { it.y } - halfH
            val maxX = pts.maxOf { it.x } + halfH
            val maxY = pts.maxOf { it.y } + halfH
            return Rect(minX, minY, maxX, maxY)
        }
        val ex = tape.endX
        val ey = tape.endY
        return if (ex != null && ey != null) {
            val halfH = (tape.height * 0.5f).coerceAtLeast(8f)
            Rect(
                left = min(tape.x, ex) - halfH,
                top = min(tape.y, ey) - halfH,
                right = max(tape.x, ex) + halfH,
                bottom = max(tape.y, ey) + halfH
            )
        } else {
            Rect(tape.x, tape.y, tape.x + tape.width, tape.y + tape.height)
        }
    }

    fun doesTapeMatchLasso(
        tape: CanvasTapeItem,
        mode: LassoMode,
        polygon: List<Offset>,
        rectBounds: Rect,
        fullSelectionOnly: Boolean
    ): Boolean {
        val pts = tape.points
        if (pts.size >= 2) {
            val offsets = pts.map { Offset(it.x, it.y) }
            if (mode == LassoMode.RECTANGLE || polygon.size < 3) {
                if (fullSelectionOnly) {
                    return offsets.all { it.x in rectBounds.left..rectBounds.right && it.y in rectBounds.top..rectBounds.bottom }
                }
                if (offsets.any { it.x in rectBounds.left..rectBounds.right && it.y in rectBounds.top..rectBounds.bottom }) return true
                val edges = rectEdges(rectBounds)
                for (i in 0 until offsets.lastIndex) {
                    if (edges.any { (e1, e2) -> segmentsIntersect(offsets[i], offsets[i + 1], e1, e2) }) return true
                }
                return false
            }
            if (fullSelectionOnly) {
                return offsets.all { pointInPolygon(it.x, it.y, polygon) }
            }
            if (offsets.any { pointInPolygon(it.x, it.y, polygon) }) return true
            for (i in 0 until offsets.lastIndex) {
                val a = offsets[i]
                val b = offsets[i + 1]
                for (j in polygon.indices) {
                    val p1 = polygon[j]
                    val p2 = polygon[(j + 1) % polygon.size]
                    if (segmentsIntersect(a, b, p1, p2)) return true
                }
            }
            return false
        }
        val ex = tape.endX
        val ey = tape.endY
        if (ex == null || ey == null) {
            return doesRectMatchLasso(tapeBoundingRect(tape), mode, polygon, rectBounds, fullSelectionOnly)
        }
        val mid = Offset((tape.x + ex) * 0.5f, (tape.y + ey) * 0.5f)
        val samples = listOf(Offset(tape.x, tape.y), mid, Offset(ex, ey))
        if (mode == LassoMode.RECTANGLE || polygon.size < 3) {
            if (fullSelectionOnly) {
                return samples.all { it.x in rectBounds.left..rectBounds.right && it.y in rectBounds.top..rectBounds.bottom }
            }
            if (samples.any { it.x in rectBounds.left..rectBounds.right && it.y in rectBounds.top..rectBounds.bottom }) return true
            val edges = rectEdges(rectBounds)
            return edges.any { (e1, e2) -> segmentsIntersect(Offset(tape.x, tape.y), Offset(ex, ey), e1, e2) }
        }
        if (fullSelectionOnly) {
            return samples.all { pointInPolygon(it.x, it.y, polygon) }
        }
        if (samples.any { pointInPolygon(it.x, it.y, polygon) }) return true
        for (j in polygon.indices) {
            val p1 = polygon[j]
            val p2 = polygon[(j + 1) % polygon.size]
            if (segmentsIntersect(Offset(tape.x, tape.y), Offset(ex, ey), p1, p2)) return true
        }
        return false
    }

    /**
     * Hit-tests for the closest stroke belonging to an audio recording session (`recordingSessionId == sessionId`)
     * for Tap-Ink-to-Seek during playback.
     */
    fun hitTestSyncedStroke(
        page: NotebookPage,
        x: Float,
        y: Float,
        sessionId: String,
        hitRadius: Float = 28f
    ): CanvasStroke? {
        return page.strokes
            .filter { stroke ->
                stroke.recordingSessionId == sessionId &&
                    stroke.audioTimestampMs != null &&
                    doesEraserHitStroke(
                        cx = x,
                        cy = y,
                        prevX = null,
                        prevY = null,
                        hitRadius = hitRadius,
                        stroke = stroke
                    )
            }
            .minByOrNull { stroke ->
                val pts = stroke.points
                when {
                    pts.isEmpty() -> Float.MAX_VALUE
                    pts.size == 1 -> hypot(x - pts[0].x, y - pts[0].y)
                    else -> {
                        var bestSq = Float.MAX_VALUE
                        for (i in 0 until pts.lastIndex) {
                            val dSq = pointToSegmentDistanceSq(x, y, pts[i].x, pts[i].y, pts[i + 1].x, pts[i + 1].y)
                            if (dSq < bestSq) bestSq = dSq
                        }
                        sqrt(bestSq)
                    }
                }
            }
    }

    private fun pointToSegmentDistanceSq(
        px: Float,
        py: Float,
        ax: Float,
        ay: Float,
        bx: Float,
        by: Float
    ): Float {
        val dx = bx - ax
        val dy = by - ay
        val lenSq = dx * dx + dy * dy
        if (lenSq <= 0.0001f) {
            val ex = px - ax
            val ey = py - ay
            return ex * ex + ey * ey
        }
        val t = (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = ax + t * dx
        val projY = ay + t * dy
        val distX = px - projX
        val distY = py - projY
        return distX * distX + distY * distY
    }

    private fun hasMeaningfulPressure(pts: List<StrokePoint>): Boolean {
        var minP = Float.MAX_VALUE
        var maxP = Float.MIN_VALUE
        for (p in pts) {
            if (p.pressure < minP) minP = p.pressure
            if (p.pressure > maxP) maxP = p.pressure
        }
        return (maxP - minP) > 0.03f || (pts.first().pressure != 0.55f && pts.first().pressure != 0.5f)
    }

    // --- Smart Lasso Geometry & Multi-Object Hit-Testing ---

    sealed class LassoTapHit {
        abstract val id: String
        abstract val groupId: String?

        data class Stroke(override val id: String, override val groupId: String?) : LassoTapHit()
        data class Shape(override val id: String, override val groupId: String?) : LassoTapHit()
        data class TextBox(override val id: String, override val groupId: String?) : LassoTapHit()
        data class Image(override val id: String, override val groupId: String?) : LassoTapHit()
        data class Tape(override val id: String, override val groupId: String?) : LassoTapHit()
    }

    fun strokeBoundingRect(stroke: CanvasStroke): Rect {
        if (stroke.points.isEmpty()) return Rect.Zero
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        val pad = (stroke.width * 0.5f).coerceAtLeast(3f)
        for (p in stroke.points) {
            if (p.x < minX) minX = p.x
            if (p.y < minY) minY = p.y
            if (p.x > maxX) maxX = p.x
            if (p.y > maxY) maxY = p.y
        }
        return Rect(minX - pad, minY - pad, maxX + pad, maxY + pad)
    }

    fun shapeBoundingRect(shape: CanvasShape): Rect {
        return Rect(
            left = min(shape.left, shape.right),
            top = min(shape.top, shape.bottom),
            right = max(shape.left, shape.right),
            bottom = max(shape.top, shape.bottom)
        )
    }

    fun textBoxBoundingRect(tb: CanvasTextBox): Rect {
        val lines = tb.text.lines().ifEmpty { listOf("") }
        val maxLineLen = lines.maxOfOrNull { it.length } ?: 1
        val estW = (maxLineLen * tb.fontSizeSp * 0.62f + 28f).coerceIn(110f, tb.width.coerceAtLeast(140f))
        val estH = (lines.size * tb.fontSizeSp * 1.45f + 22f).coerceAtLeast(44f)
        return Rect(tb.x, tb.y, tb.x + estW, tb.y + estH)
    }

    fun imageBoundingRect(img: CanvasImageItem): Rect {
        return Rect(img.x, img.y, img.x + img.width, img.y + img.height)
    }

    fun pointInPolygon(x: Float, y: Float, polygon: List<Offset>): Boolean {
        if (polygon.size < 3) return false
        var inside = false
        var j = polygon.lastIndex
        for (i in polygon.indices) {
            val xi = polygon[i].x
            val yi = polygon[i].y
            val xj = polygon[j].x
            val yj = polygon[j].y
            val intersect = ((yi > y) != (yj > y)) &&
                (x < (xj - xi) * (y - yi) / ((yj - yi).takeIf { abs(it) > 1e-5f } ?: 1e-5f) + xi)
            if (intersect) inside = !inside
            j = i
        }
        return inside
    }

    private fun orientation(a: Offset, b: Offset, c: Offset): Int {
        val v = (b.y - a.y) * (c.x - b.x) - (b.x - a.x) * (c.y - b.y)
        return when {
            abs(v) < 1e-4f -> 0
            v > 0f -> 1
            else -> 2
        }
    }

    private fun onSegment(a: Offset, b: Offset, c: Offset): Boolean {
        return b.x <= max(a.x, c.x) + 1e-3f && b.x >= min(a.x, c.x) - 1e-3f &&
            b.y <= max(a.y, c.y) + 1e-3f && b.y >= min(a.y, c.y) - 1e-3f
    }

    fun segmentsIntersect(p1: Offset, q1: Offset, p2: Offset, q2: Offset): Boolean {
        val o1 = orientation(p1, q1, p2)
        val o2 = orientation(p1, q1, q2)
        val o3 = orientation(p2, q2, p1)
        val o4 = orientation(p2, q2, q1)
        if (o1 != o2 && o3 != o4) return true
        if (o1 == 0 && onSegment(p1, p2, q1)) return true
        if (o2 == 0 && onSegment(p1, q2, q1)) return true
        if (o3 == 0 && onSegment(p2, p1, q2)) return true
        if (o4 == 0 && onSegment(p2, q1, q2)) return true
        return false
    }

    private fun rectEdges(r: Rect): List<Pair<Offset, Offset>> {
        val tl = Offset(r.left, r.top)
        val tr = Offset(r.right, r.top)
        val br = Offset(r.right, r.bottom)
        val bl = Offset(r.left, r.bottom)
        return listOf(tl to tr, tr to br, br to bl, bl to tl)
    }

    fun doesStrokeMatchLasso(
        stroke: CanvasStroke,
        mode: LassoMode,
        polygon: List<Offset>,
        rectBounds: Rect,
        fullSelectionOnly: Boolean
    ): Boolean {
        val pts = stroke.points
        if (pts.isEmpty()) return false
        val strokeBounds = strokeBoundingRect(stroke)
        if (strokeBounds.right < rectBounds.left || strokeBounds.left > rectBounds.right ||
            strokeBounds.bottom < rectBounds.top || strokeBounds.top > rectBounds.bottom
        ) {
            return false
        }

        if (mode == LassoMode.RECTANGLE || polygon.size < 3) {
            if (fullSelectionOnly) {
                return pts.all { it.x in rectBounds.left..rectBounds.right && it.y in rectBounds.top..rectBounds.bottom }
            }
            if (pts.any { it.x in rectBounds.left..rectBounds.right && it.y in rectBounds.top..rectBounds.bottom }) {
                return true
            }
            val edges = rectEdges(rectBounds)
            for (i in 0 until pts.lastIndex) {
                val a = Offset(pts[i].x, pts[i].y)
                val b = Offset(pts[i + 1].x, pts[i + 1].y)
                if (edges.any { (e1, e2) -> segmentsIntersect(a, b, e1, e2) }) return true
            }
            return false
        }

        if (fullSelectionOnly) {
            return pts.all { pointInPolygon(it.x, it.y, polygon) }
        }
        if (pts.any { pointInPolygon(it.x, it.y, polygon) }) return true

        for (i in 0 until pts.lastIndex) {
            val a = Offset(pts[i].x, pts[i].y)
            val b = Offset(pts[i + 1].x, pts[i + 1].y)
            for (j in polygon.indices) {
                val p1 = polygon[j]
                val p2 = polygon[(j + 1) % polygon.size]
                if (segmentsIntersect(a, b, p1, p2)) return true
            }
        }
        return false
    }

    fun doesRectMatchLasso(
        itemRect: Rect,
        mode: LassoMode,
        polygon: List<Offset>,
        rectBounds: Rect,
        fullSelectionOnly: Boolean
    ): Boolean {
        if (itemRect.right < rectBounds.left || itemRect.left > rectBounds.right ||
            itemRect.bottom < rectBounds.top || itemRect.top > rectBounds.bottom
        ) {
            return false
        }
        val sampleCorners = listOf(
            Offset(itemRect.left, itemRect.top),
            Offset(itemRect.right, itemRect.top),
            Offset(itemRect.right, itemRect.bottom),
            Offset(itemRect.left, itemRect.bottom)
        )
        if (mode == LassoMode.RECTANGLE || polygon.size < 3) {
            return if (fullSelectionOnly) {
                itemRect.left >= rectBounds.left && itemRect.right <= rectBounds.right &&
                    itemRect.top >= rectBounds.top && itemRect.bottom <= rectBounds.bottom
            } else {
                true
            }
        }

        if (fullSelectionOnly) {
            return sampleCorners.all { pointInPolygon(it.x, it.y, polygon) } &&
                pointInPolygon(itemRect.center.x, itemRect.center.y, polygon)
        }
        if (sampleCorners.any { pointInPolygon(it.x, it.y, polygon) } ||
            pointInPolygon(itemRect.center.x, itemRect.center.y, polygon)
        ) {
            return true
        }
        if (polygon.any { it.x in itemRect.left..itemRect.right && it.y in itemRect.top..itemRect.bottom }) {
            return true
        }
        val edges = rectEdges(itemRect)
        for (j in polygon.indices) {
            val p1 = polygon[j]
            val p2 = polygon[(j + 1) % polygon.size]
            if (edges.any { (e1, e2) -> segmentsIntersect(e1, e2, p1, p2) }) return true
        }
        return false
    }

    private data class LassoHitCandidate(
        val hit: LassoTapHit,
        val zOrder: Int,
        val priority: Int,
        val listIndex: Int
    )

    fun hitTestTopObjectForLasso(
        page: NotebookPage,
        x: Float,
        y: Float,
        config: LassoConfig,
        hitRadius: Float = 24f
    ): LassoTapHit? {
        val candidates = mutableListOf<LassoHitCandidate>()
        val pt = Offset(x, y)

        if (config.includeHandwriting) {
            page.strokes.forEachIndexed { idx, stroke ->
                if (!stroke.locked || config.selectLockedObjects) {
                    val effectiveRadius = max(hitRadius, stroke.width * 0.5f + 10f)
                    if (doesEraserHitStroke(
                            cx = x,
                            cy = y,
                            prevX = null,
                            prevY = null,
                            hitRadius = effectiveRadius,
                            stroke = stroke
                        )
                    ) {
                        candidates += LassoHitCandidate(
                            hit = LassoTapHit.Stroke(stroke.id, stroke.groupId),
                            zOrder = stroke.zOrder,
                            priority = 5,
                            listIndex = idx
                        )
                    }
                }
            }
        }

        if (config.includeText) {
            val tbTol = max(12f, hitRadius * 0.65f)
            page.textBoxes.forEachIndexed { idx, tb ->
                if (!tb.locked || config.selectLockedObjects) {
                    val r = textBoxBoundingRect(tb)
                    val localPt = rotatePoint(pt, r.center, -tb.rotationDeg)
                    if (localPt.x in (r.left - tbTol)..(r.right + tbTol) &&
                        localPt.y in (r.top - tbTol)..(r.bottom + tbTol)
                    ) {
                        candidates += LassoHitCandidate(
                            hit = LassoTapHit.TextBox(tb.id, tb.groupId),
                            zOrder = tb.zOrder,
                            priority = 4,
                            listIndex = idx
                        )
                    }
                }
            }
        }

        if (config.includeTapes) {
            val tapeTol = max(8f, hitRadius * 0.55f)
            page.tapes.forEachIndexed { idx, tp ->
                if (!tp.locked || config.selectLockedObjects) {
                    if (doesPointHitTape(tp, x, y, extraTolerance = tapeTol)) {
                        candidates += LassoHitCandidate(
                            hit = LassoTapHit.Tape(tp.id, tp.groupId),
                            zOrder = tp.zOrder,
                            priority = 3,
                            listIndex = idx
                        )
                    }
                }
            }
        }

        if (config.includeShapes) {
            page.shapes.forEachIndexed { idx, sh ->
                if (!sh.locked || config.selectLockedObjects) {
                    val r = shapeBoundingRect(sh)
                    val localPt = transformShapeDocToLocal(pt, sh)
                    val tol = max(hitRadius, sh.strokeWidth + 10f)
                    val isHit = if (sh.kind.usesEndpoints) {
                        isPointNearEndpointsLocal(localPt, sh, r, tol)
                    } else {
                        localPt.x in (r.left - tol)..(r.right + tol) &&
                            localPt.y in (r.top - tol)..(r.bottom + tol)
                    }
                    if (isHit) {
                        candidates += LassoHitCandidate(
                            hit = LassoTapHit.Shape(sh.id, sh.groupId),
                            zOrder = sh.zOrder,
                            priority = 2,
                            listIndex = idx
                        )
                    }
                }
            }
        }

        if (config.includeImages) {
            val imgTol = max(10f, hitRadius * 0.5f)
            page.images.forEachIndexed { idx, img ->
                if (!img.locked || config.selectLockedObjects) {
                    val r = imageBoundingRect(img)
                    val localPt = rotatePoint(pt, r.center, -img.rotationDeg)
                    if (localPt.x in (r.left - imgTol)..(r.right + imgTol) &&
                        localPt.y in (r.top - imgTol)..(r.bottom + imgTol)
                    ) {
                        candidates += LassoHitCandidate(
                            hit = LassoTapHit.Image(img.id, img.groupId),
                            zOrder = img.zOrder,
                            priority = 1,
                            listIndex = idx
                        )
                    }
                }
            }
        }

        return candidates
            .maxWithOrNull(compareBy<LassoHitCandidate> { it.zOrder }.thenBy { it.priority }.thenBy { it.listIndex })
            ?.hit
    }

    private fun isPointNearEndpointsLocal(
        localPt: Offset,
        sh: CanvasShape,
        rect: Rect,
        tol: Float
    ): Boolean {
        val sx = sh.startX ?: rect.left
        val sy = sh.startY ?: rect.bottom
        val ex = sh.endX ?: rect.right
        val ey = sh.endY ?: rect.top
        if (sh.kind.isCurvyArrow) {
            val ctrl = resolveCurvyControlPoint(sh)
            for (i in 0 until 16) {
                val t0 = i / 16f
                val t1 = (i + 1) / 16f
                val omt0 = 1f - t0
                val omt1 = 1f - t1
                val x0 = omt0 * omt0 * sx + 2f * omt0 * t0 * ctrl.x + t0 * t0 * ex
                val y0 = omt0 * omt0 * sy + 2f * omt0 * t0 * ctrl.y + t0 * t0 * ey
                val x1 = omt1 * omt1 * sx + 2f * omt1 * t1 * ctrl.x + t1 * t1 * ex
                val y1 = omt1 * omt1 * sy + 2f * omt1 * t1 * ctrl.y + t1 * t1 * ey
                if (pointToSegmentDistanceSq(localPt.x, localPt.y, x0, y0, x1, y1) <= tol * tol) return true
            }
            return false
        }
        return pointToSegmentDistanceSq(localPt.x, localPt.y, sx, sy, ex, ey) <= tol * tol
    }

    // --- Geometry Helpers for Interactive Shape Handles & Hit Testing ---

    fun rotatePoint(pt: Offset, pivot: Offset, degrees: Float): Offset {
        if (abs(degrees) < 0.01f) return pt
        val rad = degrees * PI / 180.0
        val cosA = cos(rad).toFloat()
        val sinA = sin(rad).toFloat()
        val dx = pt.x - pivot.x
        val dy = pt.y - pivot.y
        return Offset(
            pivot.x + dx * cosA - dy * sinA,
            pivot.y + dx * sinA + dy * cosA
        )
    }

    fun transformShapeLocalToDoc(pt: Offset, shape: CanvasShape): Offset {
        val rect = shapeBoundingRect(shape)
        val cx = rect.center.x
        val cy = rect.center.y
        val fx = if (shape.flipH) 2f * cx - pt.x else pt.x
        val fy = if (shape.flipV) 2f * cy - pt.y else pt.y
        return rotatePoint(Offset(fx, fy), rect.center, shape.rotationDeg)
    }

    fun transformShapeDocToLocal(pt: Offset, shape: CanvasShape): Offset {
        val rect = shapeBoundingRect(shape)
        val unrotated = rotatePoint(pt, rect.center, -shape.rotationDeg)
        val fx = if (shape.flipH) 2f * rect.center.x - unrotated.x else unrotated.x
        val fy = if (shape.flipV) 2f * rect.center.y - unrotated.y else unrotated.y
        return Offset(fx, fy)
    }

    fun resolveStartHead(shape: CanvasShape): LineHeadType = when {
        shape.startHeadType != LineHeadType.NONE -> shape.startHeadType
        shape.startArrowHead ||
            shape.kind == ShapeKind.BIDIRECTIONAL_ARROW ||
            shape.kind == ShapeKind.BIDIRECTIONAL_CURVY_ARROW -> LineHeadType.ARROW
        else -> LineHeadType.NONE
    }

    fun resolveEndHead(shape: CanvasShape): LineHeadType = when {
        shape.endHeadType != LineHeadType.NONE -> shape.endHeadType
        shape.endArrowHead ||
            shape.kind == ShapeKind.ARROW ||
            shape.kind == ShapeKind.BIDIRECTIONAL_ARROW ||
            shape.kind == ShapeKind.CURVY_ARROW ||
            shape.kind == ShapeKind.BIDIRECTIONAL_CURVY_ARROW ||
            shape.kind == ShapeKind.ELBOW_CONNECTOR -> LineHeadType.ARROW
        else -> LineHeadType.NONE
    }

    fun resolveCurvyControlPoint(shape: CanvasShape): Offset {
        if (shape.curveControlX != null && shape.curveControlY != null) {
            return Offset(shape.curveControlX, shape.curveControlY)
        }
        val rect = shapeBoundingRect(shape)
        val pStart = Offset(shape.startX ?: rect.left, shape.startY ?: rect.bottom)
        val pEnd = Offset(shape.endX ?: rect.right, shape.endY ?: rect.top)
        val mid = Offset((pStart.x + pEnd.x) * 0.5f, (pStart.y + pEnd.y) * 0.5f)
        val dx = pEnd.x - pStart.x
        val dy = pEnd.y - pStart.y
        val len = hypot(dx, dy).coerceAtLeast(1f)
        return Offset(
            mid.x - (dy / len) * (len * 0.36f),
            mid.y + (dx / len) * (len * 0.36f)
        )
    }

    fun resolveCurvyMidpointOnCurve(shape: CanvasShape): Offset {
        val rect = shapeBoundingRect(shape)
        val pStart = Offset(shape.startX ?: rect.left, shape.startY ?: rect.bottom)
        val pEnd = Offset(shape.endX ?: rect.right, shape.endY ?: rect.top)
        val ctrl = resolveCurvyControlPoint(shape)
        return Offset(
            0.25f * pStart.x + 0.5f * ctrl.x + 0.25f * pEnd.x,
            0.25f * pStart.y + 0.5f * ctrl.y + 0.25f * pEnd.y
        )
    }

    fun controlFromMidpointOnCurve(pStart: Offset, pEnd: Offset, midOnCurve: Offset): Offset {
        return Offset(
            2f * midOnCurve.x - 0.5f * (pStart.x + pEnd.x),
            2f * midOnCurve.y - 0.5f * (pStart.y + pEnd.y)
        )
    }

    fun resolvePolygonVertices(shape: CanvasShape): List<Offset> {
        if (shape.customVertices.size >= 3) {
            return shape.customVertices.map { Offset(it.x, it.y) }
        }
        val rect = shapeBoundingRect(shape)
        val w = rect.width.coerceAtLeast(4f)
        val h = rect.height.coerceAtLeast(4f)
        return when (shape.kind) {
            ShapeKind.TRIANGLE, ShapeKind.ISOSCELES_TRIANGLE -> listOf(
                Offset(rect.center.x, rect.top),
                Offset(rect.right, rect.bottom),
                Offset(rect.left, rect.bottom)
            )
            ShapeKind.RIGHT_TRIANGLE -> listOf(
                Offset(rect.left, rect.top),
                Offset(rect.right, rect.bottom),
                Offset(rect.left, rect.bottom)
            )
            ShapeKind.DIAMOND -> listOf(
                Offset(rect.center.x, rect.top),
                Offset(rect.right, rect.center.y),
                Offset(rect.center.x, rect.bottom),
                Offset(rect.left, rect.center.y)
            )
            ShapeKind.PARALLELOGRAM -> {
                val skew = w * 0.22f
                listOf(
                    Offset(rect.left + skew, rect.top),
                    Offset(rect.right, rect.top),
                    Offset(rect.right - skew, rect.bottom),
                    Offset(rect.left, rect.bottom)
                )
            }
            ShapeKind.TRAPEZOID -> {
                val inset = w * 0.20f
                listOf(
                    Offset(rect.left + inset, rect.top),
                    Offset(rect.right - inset, rect.top),
                    Offset(rect.right, rect.bottom),
                    Offset(rect.left, rect.bottom)
                )
            }
            ShapeKind.RIGHT_TRAPEZOID -> listOf(
                Offset(rect.left, rect.top),
                Offset(rect.left + w * 0.65f, rect.top),
                Offset(rect.right, rect.bottom),
                Offset(rect.left, rect.bottom)
            )
            ShapeKind.PENTAGON -> regularPolygonVertices(rect.center, w * 0.5f, h * 0.5f, 5)
            ShapeKind.HEXAGON -> regularPolygonVertices(rect.center, w * 0.5f, h * 0.5f, 6)
            ShapeKind.HEPTAGON -> regularPolygonVertices(rect.center, w * 0.5f, h * 0.5f, 7)
            ShapeKind.OCTAGON -> regularPolygonVertices(rect.center, w * 0.5f, h * 0.5f, 8)
            ShapeKind.DECAGON -> regularPolygonVertices(rect.center, w * 0.5f, h * 0.5f, 10)
            ShapeKind.CUSTOM_POLYGON -> regularPolygonVertices(rect.center, w * 0.5f, h * 0.5f, shape.pointCount.coerceIn(3, 72))
            else -> listOf(
                Offset(rect.left, rect.top),
                Offset(rect.right, rect.top),
                Offset(rect.right, rect.bottom),
                Offset(rect.left, rect.bottom)
            )
        }
    }

    fun resolveStarValleyHandle(shape: CanvasShape): Offset {
        val rect = shapeBoundingRect(shape)
        val n = if (shape.kind == ShapeKind.CUSTOM_STAR) shape.pointCount.coerceIn(3, 36) else 5
        val ratio = shape.starInnerRadiusRatio.coerceIn(0.18f, 0.78f)
        val innerRx = rect.width * 0.5f * ratio
        val innerRy = rect.height * 0.5f * ratio
        val a = -PI / 2.0 + PI / n
        val local = Offset(
            rect.center.x + (innerRx * cos(a)).toFloat(),
            rect.center.y + (innerRy * sin(a)).toFloat()
        )
        return transformShapeLocalToDoc(local, shape)
    }

    fun isPointNearShapeSelection(pt: Offset, sh: CanvasShape): Boolean {
        val tol = maxOf(20f, sh.strokeWidth + 14f)
        val rect = shapeBoundingRect(sh)
        val localPt = transformShapeDocToLocal(pt, sh)
        if (sh.kind.usesEndpoints) {
            return isPointNearEndpointsLocal(localPt, sh, rect, tol)
        }
        if (sh.kind == ShapeKind.COORDINATE_AXIS_3D) {
            val w = rect.width.coerceAtLeast(4f)
            val h = rect.height.coerceAtLeast(4f)
            val ox = rect.left + w * sh.originXRatio.coerceIn(0.08f, 0.92f)
            val oy = rect.top + h * sh.originYRatio.coerceIn(0.08f, 0.92f)
            val hitAxis = pointToSegmentDistanceSq(localPt.x, localPt.y, ox, oy, rect.right, oy) <= tol * tol ||
                pointToSegmentDistanceSq(localPt.x, localPt.y, ox, oy, ox, rect.top) <= tol * tol ||
                pointToSegmentDistanceSq(localPt.x, localPt.y, ox, oy, rect.left, rect.bottom) <= tol * tol
            if (hitAxis) return true
        }
        if (sh.kind.supportsVertexHandles) {
            val verts = resolvePolygonVertices(sh)
            if (sh.filled && pointInPolygon(localPt.x, localPt.y, verts)) return true
            for (i in verts.indices) {
                val a = verts[i]
                val b = verts[(i + 1) % verts.size]
                if (pointToSegmentDistanceSq(localPt.x, localPt.y, a.x, a.y, b.x, b.y) <= tol * tol) return true
            }
            return false
        }
        if (sh.filled || sh.kind.category == ShapeCategory.SOLIDS_3D || sh.kind.isCoordinateSystem) {
            return localPt.x in (rect.left - tol)..(rect.right + tol) &&
                localPt.y in (rect.top - tol)..(rect.bottom + tol)
        }
        val inOuter = localPt.x in (rect.left - tol)..(rect.right + tol) &&
            localPt.y in (rect.top - tol)..(rect.bottom + tol)
        val inInner = localPt.x in (rect.left + tol)..(rect.right - tol) &&
            localPt.y in (rect.top + tol)..(rect.bottom - tol)
        return inOuter && !inInner
    }

    // --- 61-Shape Vector Renderer (Basic, Lines, Arrows, Polygons, 3D Solids, Coordinate Axes, Math/Callouts) ---

    fun drawCanvasShape(drawScope: DrawScope, shape: CanvasShape) {
        val alpha = shape.opacity.coerceIn(0.05f, 1f)
        val strokeColor = Color(shape.colorArgb).copy(alpha = Color(shape.colorArgb).alpha * alpha)
        val fillAlpha = (shape.fillOpacity.coerceIn(0.03f, 0.9f) * alpha)
        val fillColor = Color(shape.fillColorArgb.takeIf { (it ushr 24) > 0L } ?: shape.colorArgb)
            .copy(alpha = fillAlpha)
        val sw = shape.strokeWidth.coerceAtLeast(1f)

        val effectiveLineType = when {
            shape.kind == ShapeKind.DASH_LINE && shape.lineType == PenLineType.SOLID -> PenLineType.DASHED
            shape.kind == ShapeKind.DOTTED_LINE && shape.lineType == PenLineType.SOLID -> PenLineType.DOTTED
            else -> shape.lineType
        }
        val pathEffect = when (effectiveLineType) {
            PenLineType.SOLID -> null
            PenLineType.DASHED -> PathEffect.dashPathEffect(floatArrayOf(sw * 3.2f, sw * 2.1f), 0f)
            PenLineType.DOTTED -> PathEffect.dashPathEffect(floatArrayOf(0.5f, sw * 2.1f), 0f)
        }
        val strokeStyle = Stroke(
            width = sw,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = pathEffect
        )
        val hiddenEdgeStyle = Stroke(
            width = (sw * 0.85f).coerceAtLeast(1f),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(sw * 2.1f, sw * 1.9f), 0f)
        )
        val hiddenEdgeColor = strokeColor.copy(alpha = strokeColor.alpha * 0.56f)

        val rect = Rect(
            min(shape.left, shape.right),
            min(shape.top, shape.bottom),
            max(shape.left, shape.right),
            max(shape.top, shape.bottom)
        )
        val w = rect.width.coerceAtLeast(4f)
        val h = rect.height.coerceAtLeast(4f)
        val minDim = min(w, h)
        val cornerRatio = shape.cornerRadiusRatio.coerceIn(0f, 1f)

        fun drawArrowHead(tip: Offset, fromAngleRad: Double) {
            val headLen = (minDim * 0.24f).coerceIn(sw * 2.4f + 6f, sw * 3.4f + 22f)
            val wing = 2.60
            drawScope.drawLine(
                color = strokeColor,
                start = tip,
                end = Offset(
                    tip.x + (cos(fromAngleRad + wing) * headLen).toFloat(),
                    tip.y + (sin(fromAngleRad + wing) * headLen).toFloat()
                ),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
            drawScope.drawLine(
                color = strokeColor,
                start = tip,
                end = Offset(
                    tip.x + (cos(fromAngleRad - wing) * headLen).toFloat(),
                    tip.y + (sin(fromAngleRad - wing) * headLen).toFloat()
                ),
                strokeWidth = sw,
                cap = StrokeCap.Round
            )
        }

        fun drawLineHead(tip: Offset, outwardAngleRad: Double, headType: LineHeadType) {
            when (headType) {
                LineHeadType.NONE -> Unit
                LineHeadType.ARROW -> drawArrowHead(tip, outwardAngleRad)
                LineHeadType.DOUBLE_ARROW -> {
                    val headLen = (minDim * 0.24f).coerceIn(sw * 2.4f + 6f, sw * 3.4f + 22f)
                    drawArrowHead(tip, outwardAngleRad)
                    val offsetTip = Offset(
                        tip.x - (cos(outwardAngleRad) * (headLen * 0.62f)).toFloat(),
                        tip.y - (sin(outwardAngleRad) * (headLen * 0.62f)).toFloat()
                    )
                    drawArrowHead(offsetTip, outwardAngleRad)
                }
                LineHeadType.DOT -> {
                    val dotR = (sw * 1.45f).coerceIn(4f, 14f)
                    drawScope.drawCircle(color = strokeColor, radius = dotR, center = tip)
                }
            }
        }

        fun drawFilledAndStrokedPath(path: Path) {
            if (shape.filled) {
                drawScope.drawPath(path = path, color = fillColor)
            }
            drawScope.drawPath(path = path, color = strokeColor, style = strokeStyle)
        }

        val pStart = Offset(
            shape.startX ?: rect.left,
            shape.startY ?: if (shape.kind == ShapeKind.WAVE_LINE) rect.center.y else rect.bottom
        )
        val pEnd = Offset(
            shape.endX ?: rect.right,
            shape.endY ?: if (shape.kind == ShapeKind.WAVE_LINE) rect.center.y else rect.top
        )
        val startHead = resolveStartHead(shape)
        val endHead = resolveEndHead(shape)

        drawScope.rotate(shape.rotationDeg, pivot = rect.center) {
            drawScope.scale(
                scaleX = if (shape.flipH) -1f else 1f,
                scaleY = if (shape.flipV) -1f else 1f,
                pivot = rect.center
            ) {
            when (shape.kind) {
                // --- 1. BASIC ---
                ShapeKind.CIRCLE, ShapeKind.ELLIPSE -> {
                    if (shape.filled) {
                        drawScope.drawOval(fillColor, topLeft = rect.topLeft, size = rect.size)
                    }
                    drawScope.drawOval(strokeColor, topLeft = rect.topLeft, size = rect.size, style = strokeStyle)
                }
                ShapeKind.RECTANGLE, ShapeKind.SQUARE -> {
                    val cr = minDim * 0.45f * cornerRatio
                    if (cr > 0.5f) {
                        if (shape.filled) {
                            drawScope.drawRoundRect(fillColor, topLeft = rect.topLeft, size = rect.size, cornerRadius = CornerRadius(cr, cr))
                        }
                        drawScope.drawRoundRect(strokeColor, topLeft = rect.topLeft, size = rect.size, cornerRadius = CornerRadius(cr, cr), style = strokeStyle)
                    } else {
                        if (shape.filled) {
                            drawScope.drawRect(fillColor, topLeft = rect.topLeft, size = rect.size)
                        }
                        drawScope.drawRect(strokeColor, topLeft = rect.topLeft, size = rect.size, style = strokeStyle)
                    }
                }
                ShapeKind.ROUND_RECTANGLE -> {
                    val effectiveRatio = cornerRatio.coerceAtLeast(0.24f)
                    val cr = minDim * 0.48f * effectiveRatio
                    if (shape.filled) {
                        drawScope.drawRoundRect(fillColor, topLeft = rect.topLeft, size = rect.size, cornerRadius = CornerRadius(cr, cr))
                    }
                    drawScope.drawRoundRect(strokeColor, topLeft = rect.topLeft, size = rect.size, cornerRadius = CornerRadius(cr, cr), style = strokeStyle)
                }
                ShapeKind.STADIUM -> {
                    val cr = minDim * 0.5f
                    if (shape.filled) {
                        drawScope.drawRoundRect(fillColor, topLeft = rect.topLeft, size = rect.size, cornerRadius = CornerRadius(cr, cr))
                    }
                    drawScope.drawRoundRect(strokeColor, topLeft = rect.topLeft, size = rect.size, cornerRadius = CornerRadius(cr, cr), style = strokeStyle)
                }
                ShapeKind.TRIANGLE,
                ShapeKind.ISOSCELES_TRIANGLE,
                ShapeKind.RIGHT_TRIANGLE,
                ShapeKind.DIAMOND,
                ShapeKind.PARALLELOGRAM,
                ShapeKind.TRAPEZOID,
                ShapeKind.RIGHT_TRAPEZOID,
                ShapeKind.PENTAGON,
                ShapeKind.HEXAGON,
                ShapeKind.HEPTAGON,
                ShapeKind.OCTAGON,
                ShapeKind.DECAGON,
                ShapeKind.CUSTOM_POLYGON -> {
                    val verts = resolvePolygonVertices(shape)
                    drawFilledAndStrokedPath(buildRoundedPolygonPath(verts, cornerRatio))
                }
                ShapeKind.STAR -> {
                    drawFilledAndStrokedPath(
                        starPath(
                            rect.center,
                            w * 0.5f,
                            h * 0.5f,
                            points = 5,
                            innerRatio = shape.starInnerRadiusRatio
                        )
                    )
                }
                ShapeKind.HEART -> {
                    drawFilledAndStrokedPath(heartPath(rect))
                }
                ShapeKind.CROSS -> {
                    val armW = w * 0.34f
                    val armH = h * 0.34f
                    val lx = rect.center.x - armW * 0.5f
                    val rx = rect.center.x + armW * 0.5f
                    val ty = rect.center.y - armH * 0.5f
                    val by = rect.center.y + armH * 0.5f
                    val verts = listOf(
                        Offset(lx, rect.top), Offset(rx, rect.top),
                        Offset(rx, ty), Offset(rect.right, ty),
                        Offset(rect.right, by), Offset(rx, by),
                        Offset(rx, rect.bottom), Offset(lx, rect.bottom),
                        Offset(lx, by), Offset(rect.left, by),
                        Offset(rect.left, ty), Offset(lx, ty)
                    )
                    drawFilledAndStrokedPath(buildRoundedPolygonPath(verts, cornerRatio * 0.6f))
                }

                // --- 2. LINES & CURVES ---
                ShapeKind.LINE, ShapeKind.DASH_LINE, ShapeKind.DOTTED_LINE -> {
                    drawScope.drawPath(
                        path = Path().apply {
                            moveTo(pStart.x, pStart.y)
                            lineTo(pEnd.x, pEnd.y)
                        },
                        color = strokeColor,
                        style = strokeStyle
                    )
                    val angle = atan2((pEnd.y - pStart.y).toDouble(), (pEnd.x - pStart.x).toDouble())
                    drawLineHead(pStart, angle + PI, startHead)
                    drawLineHead(pEnd, angle, endHead)
                }
                ShapeKind.POLYLINE -> {
                    val pts = listOf(
                        Offset(rect.left, rect.bottom),
                        Offset(rect.left + w * 0.33f, rect.top + h * 0.22f),
                        Offset(rect.left + w * 0.66f, rect.bottom - h * 0.22f),
                        Offset(rect.right, rect.top)
                    )
                    val p = Path().apply {
                        moveTo(pts.first().x, pts.first().y)
                        for (i in 1 until pts.size) lineTo(pts[i].x, pts[i].y)
                    }
                    drawScope.drawPath(p, strokeColor, style = strokeStyle)
                }
                ShapeKind.ARC_CURVE -> {
                    val ctrl = resolveCurvyControlPoint(shape)
                    val arc = Path().apply {
                        moveTo(pStart.x, pStart.y)
                        quadraticTo(ctrl.x, ctrl.y, pEnd.x, pEnd.y)
                    }
                    drawScope.drawPath(arc, strokeColor, style = strokeStyle)
                    val endAng = atan2((pEnd.y - ctrl.y).toDouble(), (pEnd.x - ctrl.x).toDouble())
                    val startAng = atan2((pStart.y - ctrl.y).toDouble(), (pStart.x - ctrl.x).toDouble())
                    drawLineHead(pStart, startAng, startHead)
                    drawLineHead(pEnd, endAng, endHead)
                }
                ShapeKind.WAVE_LINE -> {
                    val dx = pEnd.x - pStart.x
                    val dy = pEnd.y - pStart.y
                    val len = hypot(dx, dy).coerceAtLeast(1f)
                    val ux = dx / len
                    val uy = dy / len
                    val nx = -uy
                    val ny = ux
                    val amp = (len * 0.14f).coerceIn(4f, 28f)
                    val wave = Path().apply {
                        val steps = 36
                        for (i in 0..steps) {
                            val t = i / steps.toFloat()
                            val waveY = sin(t * PI * 4.0).toFloat() * amp
                            val px = pStart.x + ux * (t * len) + nx * waveY
                            val py = pStart.y + uy * (t * len) + ny * waveY
                            if (i == 0) moveTo(px, py) else lineTo(px, py)
                        }
                    }
                    drawScope.drawPath(wave, strokeColor, style = strokeStyle)
                }
                ShapeKind.ANGLE_ARC -> {
                    val vtx = Offset(rect.left + w * 0.14f, rect.bottom - h * 0.14f)
                    val legR = Offset(rect.right, vtx.y)
                    val legT = Offset(rect.left + w * 0.72f, rect.top)
                    drawScope.drawLine(strokeColor, vtx, legR, strokeWidth = sw, cap = StrokeCap.Round)
                    drawScope.drawLine(strokeColor, vtx, legT, strokeWidth = sw, cap = StrokeCap.Round)
                    val arcR = minDim * 0.36f
                    val sweep = (atan2((legT.y - vtx.y).toDouble(), (legT.x - vtx.x).toDouble()) * 180.0 / PI).toFloat()
                    drawScope.drawArc(
                        color = strokeColor,
                        startAngle = 0f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = Offset(vtx.x - arcR, vtx.y - arcR),
                        size = Size(arcR * 2f, arcR * 2f),
                        style = strokeStyle
                    )
                }

                // --- 3. ARROWS & CONNECTORS ---
                ShapeKind.ARROW, ShapeKind.BIDIRECTIONAL_ARROW -> {
                    val shaft = Path().apply {
                        moveTo(pStart.x, pStart.y)
                        lineTo(pEnd.x, pEnd.y)
                    }
                    drawScope.drawPath(shaft, strokeColor, style = strokeStyle)
                    val angle = atan2((pEnd.y - pStart.y).toDouble(), (pEnd.x - pStart.x).toDouble())
                    drawLineHead(pStart, angle + PI, startHead)
                    drawLineHead(pEnd, angle, endHead)
                }
                ShapeKind.CURVY_ARROW, ShapeKind.BIDIRECTIONAL_CURVY_ARROW -> {
                    val ctrl = resolveCurvyControlPoint(shape)
                    val arc = Path().apply {
                        moveTo(pStart.x, pStart.y)
                        quadraticTo(ctrl.x, ctrl.y, pEnd.x, pEnd.y)
                    }
                    drawScope.drawPath(arc, strokeColor, style = strokeStyle)
                    val endAng = atan2((pEnd.y - ctrl.y).toDouble(), (pEnd.x - ctrl.x).toDouble())
                    val startAng = atan2((pStart.y - ctrl.y).toDouble(), (pStart.x - ctrl.x).toDouble())
                    drawLineHead(pStart, startAng, startHead)
                    drawLineHead(pEnd, endAng, endHead)
                }
                ShapeKind.ELBOW_CONNECTOR -> {
                    val midX = (pStart.x + pEnd.x) * 0.5f
                    val elbow = Path().apply {
                        moveTo(pStart.x, pStart.y)
                        lineTo(midX, pStart.y)
                        lineTo(midX, pEnd.y)
                        lineTo(pEnd.x, pEnd.y)
                    }
                    drawScope.drawPath(elbow, strokeColor, style = strokeStyle)
                    val endAng = if (pEnd.x >= midX) 0.0 else PI
                    drawLineHead(pEnd, endAng, endHead)
                    drawLineHead(pStart, if (midX >= pStart.x) PI else 0.0, startHead)
                }
                ShapeKind.DOUBLE_HEAD_BLOCK_ARROW -> {
                    val cy = rect.center.y
                    val headW = (w * 0.24f).coerceAtMost(h * 0.65f)
                    val halfShaft = h * 0.22f
                    val block = Path().apply {
                        moveTo(rect.left, cy)
                        lineTo(rect.left + headW, rect.top)
                        lineTo(rect.left + headW, cy - halfShaft)
                        lineTo(rect.right - headW, cy - halfShaft)
                        lineTo(rect.right - headW, rect.top)
                        lineTo(rect.right, cy)
                        lineTo(rect.right - headW, rect.bottom)
                        lineTo(rect.right - headW, cy + halfShaft)
                        lineTo(rect.left + headW, cy + halfShaft)
                        lineTo(rect.left + headW, rect.bottom)
                        close()
                    }
                    drawFilledAndStrokedPath(block)
                }

                // --- 4. POLYGONS (CUSTOM_STAR) ---
                ShapeKind.CUSTOM_STAR -> {
                    val pts = shape.pointCount.coerceIn(3, 36)
                    drawFilledAndStrokedPath(
                        starPath(
                            rect.center,
                            w * 0.5f,
                            h * 0.5f,
                            points = pts,
                            innerRatio = shape.starInnerRadiusRatio
                        )
                    )
                }

                // --- 5. 3D SOLIDS ---
                ShapeKind.CUBE, ShapeKind.CUBOID -> {
                    val dx = w * 0.25f
                    val dy = h * 0.22f
                    val fw = w - dx
                    val fh = h - dy
                    val fTL = Offset(rect.left, rect.top + dy)
                    val fTR = Offset(rect.left + fw, rect.top + dy)
                    val fBR = Offset(rect.left + fw, rect.bottom)
                    val fBL = Offset(rect.left, rect.bottom)
                    val bTL = Offset(rect.left + dx, rect.top)
                    val bTR = Offset(rect.right, rect.top)
                    val bBR = Offset(rect.right, rect.bottom - dy)
                    val bBL = Offset(rect.left + dx, rect.bottom - dy)

                    if (shape.filled) {
                        val hull = Path().apply {
                            moveTo(fTL.x, fTL.y); lineTo(bTL.x, bTL.y); lineTo(bTR.x, bTR.y)
                            lineTo(bBR.x, bBR.y); lineTo(fBR.x, fBR.y); lineTo(fBL.x, fBL.y); close()
                        }
                        drawScope.drawPath(hull, fillColor)
                    }
                    if (shape.show3dHiddenEdges) {
                        drawScope.drawLine(hiddenEdgeColor, fBL, bBL, strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                        drawScope.drawLine(hiddenEdgeColor, bTL, bBL, strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                        drawScope.drawLine(hiddenEdgeColor, bBL, bBR, strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                    }
                    val visible = Path().apply {
                        moveTo(fTL.x, fTL.y); lineTo(fTR.x, fTR.y); lineTo(fBR.x, fBR.y); lineTo(fBL.x, fBL.y); close()
                        moveTo(fTL.x, fTL.y); lineTo(bTL.x, bTL.y); lineTo(bTR.x, bTR.y); lineTo(bBR.x, bBR.y); lineTo(fBR.x, fBR.y)
                        moveTo(fTR.x, fTR.y); lineTo(bTR.x, bTR.y)
                    }
                    drawScope.drawPath(visible, strokeColor, style = strokeStyle)
                }
                ShapeKind.CYLINDER -> {
                    val ry = (h * 0.16f).coerceAtLeast(4f)
                    val botTop = rect.bottom - ry * 2f
                    if (shape.filled) {
                        val hull = Path().apply {
                            addOval(Rect(rect.left, rect.top, rect.right, rect.top + ry * 2f))
                            moveTo(rect.left, rect.top + ry)
                            lineTo(rect.left, rect.bottom - ry)
                            arcTo(Rect(rect.left, botTop, rect.right, rect.bottom), 180f, -180f, false)
                            lineTo(rect.right, rect.top + ry)
                        }
                        drawScope.drawPath(hull, fillColor)
                    }
                    drawScope.drawOval(strokeColor, topLeft = rect.topLeft, size = Size(w, ry * 2f), style = strokeStyle)
                    drawScope.drawLine(strokeColor, Offset(rect.left, rect.top + ry), Offset(rect.left, rect.bottom - ry), strokeWidth = sw)
                    drawScope.drawLine(strokeColor, Offset(rect.right, rect.top + ry), Offset(rect.right, rect.bottom - ry), strokeWidth = sw)
                    drawScope.drawArc(
                        color = strokeColor,
                        startAngle = 0f,
                        sweepAngle = 180f,
                        useCenter = false,
                        topLeft = Offset(rect.left, botTop),
                        size = Size(w, ry * 2f),
                        style = strokeStyle
                    )
                    if (shape.show3dHiddenEdges) {
                        drawScope.drawArc(
                            color = hiddenEdgeColor,
                            startAngle = 180f,
                            sweepAngle = 180f,
                            useCenter = false,
                            topLeft = Offset(rect.left, botTop),
                            size = Size(w, ry * 2f),
                            style = hiddenEdgeStyle
                        )
                    }
                }
                ShapeKind.ANNULAR_CYLINDER -> {
                    val ry = (h * 0.16f).coerceAtLeast(4f)
                    val botTop = rect.bottom - ry * 2f
                    val inInsetX = w * 0.24f
                    val inInsetY = ry * 0.48f
                    if (shape.filled) {
                        drawScope.drawRoundRect(fillColor, topLeft = rect.topLeft, size = rect.size, cornerRadius = CornerRadius(w * 0.25f, ry))
                    }
                    drawScope.drawOval(strokeColor, topLeft = rect.topLeft, size = Size(w, ry * 2f), style = strokeStyle)
                    drawScope.drawOval(
                        color = strokeColor,
                        topLeft = Offset(rect.left + inInsetX, rect.top + ry - inInsetY),
                        size = Size(w - inInsetX * 2f, inInsetY * 2f),
                        style = strokeStyle
                    )
                    drawScope.drawLine(strokeColor, Offset(rect.left, rect.top + ry), Offset(rect.left, rect.bottom - ry), strokeWidth = sw)
                    drawScope.drawLine(strokeColor, Offset(rect.right, rect.top + ry), Offset(rect.right, rect.bottom - ry), strokeWidth = sw)
                    drawScope.drawArc(strokeColor, 0f, 180f, false, Offset(rect.left, botTop), Size(w, ry * 2f), style = strokeStyle)
                    if (shape.show3dHiddenEdges) {
                        drawScope.drawArc(hiddenEdgeColor, 180f, 180f, false, Offset(rect.left, botTop), Size(w, ry * 2f), style = hiddenEdgeStyle)
                        drawScope.drawLine(hiddenEdgeColor, Offset(rect.left + inInsetX, rect.top + ry), Offset(rect.left + inInsetX, rect.bottom - ry), strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                        drawScope.drawLine(hiddenEdgeColor, Offset(rect.right - inInsetX, rect.top + ry), Offset(rect.right - inInsetX, rect.bottom - ry), strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                        drawScope.drawOval(
                            color = hiddenEdgeColor,
                            topLeft = Offset(rect.left + inInsetX, rect.bottom - ry - inInsetY),
                            size = Size(w - inInsetX * 2f, inInsetY * 2f),
                            style = hiddenEdgeStyle
                        )
                    }
                }
                ShapeKind.CONE -> {
                    val ry = (h * 0.16f).coerceAtLeast(4f)
                    val apex = Offset(rect.center.x, rect.top)
                    val botTop = rect.bottom - ry * 2f
                    if (shape.filled) {
                        val hull = Path().apply {
                            moveTo(apex.x, apex.y)
                            lineTo(rect.left, rect.bottom - ry)
                            arcTo(Rect(rect.left, botTop, rect.right, rect.bottom), 180f, -180f, false)
                            close()
                        }
                        drawScope.drawPath(hull, fillColor)
                    }
                    drawScope.drawLine(strokeColor, apex, Offset(rect.left, rect.bottom - ry), strokeWidth = sw)
                    drawScope.drawLine(strokeColor, apex, Offset(rect.right, rect.bottom - ry), strokeWidth = sw)
                    drawScope.drawArc(strokeColor, 0f, 180f, false, Offset(rect.left, botTop), Size(w, ry * 2f), style = strokeStyle)
                    if (shape.show3dHiddenEdges) {
                        drawScope.drawArc(hiddenEdgeColor, 180f, 180f, false, Offset(rect.left, botTop), Size(w, ry * 2f), style = hiddenEdgeStyle)
                    }
                }
                ShapeKind.CONE_FRUSTUM -> {
                    val topInset = w * 0.22f
                    val ryBot = (h * 0.15f).coerceAtLeast(4f)
                    val ryTop = (ryBot * 0.65f).coerceAtLeast(3f)
                    val botTop = rect.bottom - ryBot * 2f
                    if (shape.filled) {
                        val hull = Path().apply {
                            moveTo(rect.left + topInset, rect.top + ryTop)
                            lineTo(rect.right - topInset, rect.top + ryTop)
                            lineTo(rect.right, rect.bottom - ryBot)
                            arcTo(Rect(rect.left, botTop, rect.right, rect.bottom), 0f, 180f, false)
                            close()
                        }
                        drawScope.drawPath(hull, fillColor)
                    }
                    drawScope.drawOval(strokeColor, Offset(rect.left + topInset, rect.top), Size(w - topInset * 2f, ryTop * 2f), style = strokeStyle)
                    drawScope.drawLine(strokeColor, Offset(rect.left + topInset, rect.top + ryTop), Offset(rect.left, rect.bottom - ryBot), strokeWidth = sw)
                    drawScope.drawLine(strokeColor, Offset(rect.right - topInset, rect.top + ryTop), Offset(rect.right, rect.bottom - ryBot), strokeWidth = sw)
                    drawScope.drawArc(strokeColor, 0f, 180f, false, Offset(rect.left, botTop), Size(w, ryBot * 2f), style = strokeStyle)
                    if (shape.show3dHiddenEdges) {
                        drawScope.drawArc(hiddenEdgeColor, 180f, 180f, false, Offset(rect.left, botTop), Size(w, ryBot * 2f), style = hiddenEdgeStyle)
                    }
                }
                ShapeKind.SPHERE -> {
                    if (shape.filled) {
                        drawScope.drawOval(fillColor, rect.topLeft, rect.size)
                    }
                    drawScope.drawOval(strokeColor, rect.topLeft, rect.size, style = strokeStyle)
                    val eqH = h * 0.34f
                    val eqRect = Rect(rect.left, rect.center.y - eqH * 0.5f, rect.right, rect.center.y + eqH * 0.5f)
                    drawScope.drawArc(strokeColor, 0f, 180f, false, eqRect.topLeft, eqRect.size, style = strokeStyle)
                    if (shape.show3dHiddenEdges) {
                        drawScope.drawArc(hiddenEdgeColor, 180f, 180f, false, eqRect.topLeft, eqRect.size, style = hiddenEdgeStyle)
                    }
                }
                ShapeKind.HEMISPHERE -> {
                    val baseRy = (h * 0.22f).coerceAtLeast(4f)
                    val baseTop = rect.bottom - baseRy * 2f
                    val domeHeight = (h - baseRy).coerceAtLeast(4f) * 2f
                    val domeRect = Rect(rect.left, rect.top, rect.right, rect.top + domeHeight)
                    if (shape.filled) {
                        val domePath = Path().apply {
                            addArc(domeRect, 180f, 180f)
                            arcTo(Rect(rect.left, baseTop, rect.right, rect.bottom), 0f, 180f, false)
                            close()
                        }
                        drawScope.drawPath(domePath, fillColor)
                    }
                    drawScope.drawArc(strokeColor, 180f, 180f, false, domeRect.topLeft, domeRect.size, style = strokeStyle)
                    drawScope.drawArc(strokeColor, 0f, 180f, false, Offset(rect.left, baseTop), Size(w, baseRy * 2f), style = strokeStyle)
                    if (shape.show3dHiddenEdges) {
                        drawScope.drawArc(hiddenEdgeColor, 180f, 180f, false, Offset(rect.left, baseTop), Size(w, baseRy * 2f), style = hiddenEdgeStyle)
                    }
                }
                ShapeKind.TRIANGULAR_PRISM -> {
                    val dx = w * 0.28f
                    val dy = h * 0.20f
                    val f1 = Offset(rect.left + (w - dx) * 0.5f, rect.top + dy)
                    val f2 = Offset(rect.left + w - dx, rect.bottom)
                    val f3 = Offset(rect.left, rect.bottom)
                    val b1 = Offset(f1.x + dx, rect.top)
                    val b2 = Offset(rect.right, rect.bottom - dy)
                    val b3 = Offset(rect.left + dx, rect.bottom - dy)
                    if (shape.filled) {
                        val hull = Path().apply {
                            moveTo(f3.x, f3.y); lineTo(f1.x, f1.y); lineTo(b1.x, b1.y)
                            lineTo(b2.x, b2.y); lineTo(f2.x, f2.y); close()
                        }
                        drawScope.drawPath(hull, fillColor)
                    }
                    if (shape.show3dHiddenEdges) {
                        drawScope.drawLine(hiddenEdgeColor, f3, b3, strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                        drawScope.drawLine(hiddenEdgeColor, b1, b3, strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                        drawScope.drawLine(hiddenEdgeColor, b3, b2, strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                    }
                    val front = Path().apply {
                        moveTo(f1.x, f1.y); lineTo(f2.x, f2.y); lineTo(f3.x, f3.y); close()
                        moveTo(f1.x, f1.y); lineTo(b1.x, b1.y); lineTo(b2.x, b2.y); lineTo(f2.x, f2.y)
                    }
                    drawScope.drawPath(front, strokeColor, style = strokeStyle)
                }
                ShapeKind.PENTAGONAL_PRISM, ShapeKind.HEXAGONAL_PRISM -> {
                    val sides = if (shape.kind == ShapeKind.PENTAGONAL_PRISM) 5 else 6
                    val capRy = h * 0.17f
                    val topCenter = Offset(rect.center.x, rect.top + capRy)
                    val botCenter = Offset(rect.center.x, rect.bottom - capRy)
                    val topVerts = regularPolygonVertices(topCenter, w * 0.48f, capRy, sides)
                    val botVerts = regularPolygonVertices(botCenter, w * 0.48f, capRy, sides)
                    if (shape.filled) {
                        drawScope.drawRoundRect(fillColor, rect.topLeft, rect.size, CornerRadius(w * 0.2f, capRy))
                    }
                    drawScope.drawPath(buildRoundedPolygonPath(topVerts, 0f), strokeColor, style = strokeStyle)
                    for (i in 0 until sides) {
                        val isFront = topVerts[i].y >= topCenter.y - capRy * 0.15f
                        if (isFront) {
                            drawScope.drawLine(strokeColor, topVerts[i], botVerts[i], strokeWidth = sw)
                        } else if (shape.show3dHiddenEdges) {
                            drawScope.drawLine(hiddenEdgeColor, topVerts[i], botVerts[i], strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                        }
                    }
                    for (i in 0 until sides) {
                        val next = (i + 1) % sides
                        val frontEdge = botVerts[i].y >= botCenter.y - capRy * 0.15f && botVerts[next].y >= botCenter.y - capRy * 0.15f
                        if (frontEdge) {
                            drawScope.drawLine(strokeColor, botVerts[i], botVerts[next], strokeWidth = sw)
                        } else if (shape.show3dHiddenEdges) {
                            drawScope.drawLine(hiddenEdgeColor, botVerts[i], botVerts[next], strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                        }
                    }
                }
                ShapeKind.TRIANGULAR_PYRAMID -> {
                    val apex = Offset(rect.center.x, rect.top)
                    val bL = Offset(rect.left, rect.bottom - h * 0.10f)
                    val bM = Offset(rect.left + w * 0.54f, rect.bottom)
                    val bR = Offset(rect.right, rect.bottom - h * 0.24f)
                    if (shape.filled) {
                        drawScope.drawPath(Path().apply {
                            moveTo(apex.x, apex.y); lineTo(bL.x, bL.y); lineTo(bM.x, bM.y); lineTo(bR.x, bR.y); close()
                        }, fillColor)
                    }
                    if (shape.show3dHiddenEdges) {
                        drawScope.drawLine(hiddenEdgeColor, bL, bR, strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                    }
                    val vis = Path().apply {
                        moveTo(apex.x, apex.y); lineTo(bL.x, bL.y); lineTo(bM.x, bM.y); lineTo(apex.x, apex.y)
                        moveTo(bM.x, bM.y); lineTo(bR.x, bR.y); lineTo(apex.x, apex.y)
                    }
                    drawScope.drawPath(vis, strokeColor, style = strokeStyle)
                }
                ShapeKind.SQUARE_PYRAMID -> {
                    val apex = Offset(rect.center.x, rect.top)
                    val bFL = Offset(rect.left, rect.bottom)
                    val bFR = Offset(rect.left + w * 0.72f, rect.bottom)
                    val bBR = Offset(rect.right, rect.bottom - h * 0.24f)
                    val bBL = Offset(rect.left + w * 0.28f, rect.bottom - h * 0.24f)
                    if (shape.filled) {
                        drawScope.drawPath(Path().apply {
                            moveTo(apex.x, apex.y); lineTo(bFL.x, bFL.y); lineTo(bFR.x, bFR.y); lineTo(bBR.x, bBR.y); close()
                        }, fillColor)
                    }
                    if (shape.show3dHiddenEdges) {
                        drawScope.drawLine(hiddenEdgeColor, apex, bBL, strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                        drawScope.drawLine(hiddenEdgeColor, bBL, bFL, strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                        drawScope.drawLine(hiddenEdgeColor, bBL, bBR, strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                    }
                    val vis = Path().apply {
                        moveTo(apex.x, apex.y); lineTo(bFL.x, bFL.y); lineTo(bFR.x, bFR.y); lineTo(apex.x, apex.y)
                        moveTo(bFR.x, bFR.y); lineTo(bBR.x, bBR.y); lineTo(apex.x, apex.y)
                    }
                    drawScope.drawPath(vis, strokeColor, style = strokeStyle)
                }
                ShapeKind.PYRAMID_FRUSTUM -> {
                    val tFL = Offset(rect.left + w * 0.22f, rect.top + h * 0.14f)
                    val tFR = Offset(rect.left + w * 0.64f, rect.top + h * 0.14f)
                    val tBR = Offset(rect.left + w * 0.78f, rect.top)
                    val tBL = Offset(rect.left + w * 0.36f, rect.top)
                    val bFL = Offset(rect.left, rect.bottom)
                    val bFR = Offset(rect.left + w * 0.72f, rect.bottom)
                    val bBR = Offset(rect.right, rect.bottom - h * 0.22f)
                    val bBL = Offset(rect.left + w * 0.28f, rect.bottom - h * 0.22f)
                    if (shape.filled) {
                        drawScope.drawPath(Path().apply {
                            moveTo(tFL.x, tFL.y); lineTo(tBL.x, tBL.y); lineTo(tBR.x, tBR.y)
                            lineTo(bBR.x, bBR.y); lineTo(bFR.x, bFR.y); lineTo(bFL.x, bFL.y); close()
                        }, fillColor)
                    }
                    if (shape.show3dHiddenEdges) {
                        drawScope.drawLine(hiddenEdgeColor, tBL, bBL, strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                        drawScope.drawLine(hiddenEdgeColor, bBL, bFL, strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                        drawScope.drawLine(hiddenEdgeColor, bBL, bBR, strokeWidth = hiddenEdgeStyle.width, pathEffect = hiddenEdgeStyle.pathEffect)
                    }
                    val vis = Path().apply {
                        moveTo(tFL.x, tFL.y); lineTo(tFR.x, tFR.y); lineTo(tBR.x, tBR.y); lineTo(tBL.x, tBL.y); close()
                        moveTo(tFL.x, tFL.y); lineTo(bFL.x, bFL.y); lineTo(bFR.x, bFR.y); lineTo(tFR.x, tFR.y)
                        moveTo(tBR.x, tBR.y); lineTo(bBR.x, bBR.y); lineTo(bFR.x, bFR.y)
                    }
                    drawScope.drawPath(vis, strokeColor, style = strokeStyle)
                }

                // --- 6. COORDINATE SYSTEMS ---
                ShapeKind.COORDINATE_AXIS_2D, ShapeKind.RECTANGULAR_COORDINATE -> {
                    val ox = rect.left + w * shape.originXRatio.coerceIn(0.1f, 0.9f)
                    val oy = rect.top + h * shape.originYRatio.coerceIn(0.1f, 0.9f)
                    if (shape.kind == ShapeKind.RECTANGULAR_COORDINATE) {
                        val gridColor = strokeColor.copy(alpha = strokeColor.alpha * 0.24f)
                        val stepX = (w / 6f).coerceAtLeast(8f)
                        val stepY = (h / 6f).coerceAtLeast(8f)
                        var gx = ox
                        while (gx <= rect.right - 2f) {
                            drawScope.drawLine(gridColor, Offset(gx, rect.top), Offset(gx, rect.bottom), strokeWidth = 1f)
                            gx += stepX
                        }
                        gx = ox - stepX
                        while (gx >= rect.left + 2f) {
                            drawScope.drawLine(gridColor, Offset(gx, rect.top), Offset(gx, rect.bottom), strokeWidth = 1f)
                            gx -= stepX
                        }
                        var gy = oy
                        while (gy <= rect.bottom - 2f) {
                            drawScope.drawLine(gridColor, Offset(rect.left, gy), Offset(rect.right, gy), strokeWidth = 1f)
                            gy += stepY
                        }
                        gy = oy - stepY
                        while (gy >= rect.top + 2f) {
                            drawScope.drawLine(gridColor, Offset(rect.left, gy), Offset(rect.right, gy), strokeWidth = 1f)
                            gy -= stepY
                        }
                    }
                    drawScope.drawLine(strokeColor, Offset(rect.left, oy), Offset(rect.right, oy), strokeWidth = sw, cap = StrokeCap.Round)
                    drawScope.drawLine(strokeColor, Offset(ox, rect.bottom), Offset(ox, rect.top), strokeWidth = sw, cap = StrokeCap.Round)
                    drawArrowHead(Offset(rect.right, oy), 0.0)
                    drawArrowHead(Offset(ox, rect.top), -PI / 2.0)
                    val tickHalf = (minDim * 0.045f).coerceIn(3f, 8f)
                    val xStep = (w / 6f).coerceAtLeast(10f)
                    val yStep = (h / 6f).coerceAtLeast(10f)
                    var tx = ox + xStep
                    while (tx < rect.right - 12f) {
                        drawScope.drawLine(strokeColor, Offset(tx, oy - tickHalf), Offset(tx, oy + tickHalf), strokeWidth = (sw * 0.75f).coerceAtLeast(1f))
                        tx += xStep
                    }
                    tx = ox - xStep
                    while (tx > rect.left + 8f) {
                        drawScope.drawLine(strokeColor, Offset(tx, oy - tickHalf), Offset(tx, oy + tickHalf), strokeWidth = (sw * 0.75f).coerceAtLeast(1f))
                        tx -= xStep
                    }
                    var ty = oy - yStep
                    while (ty > rect.top + 12f) {
                        drawScope.drawLine(strokeColor, Offset(ox - tickHalf, ty), Offset(ox + tickHalf, ty), strokeWidth = (sw * 0.75f).coerceAtLeast(1f))
                        ty -= yStep
                    }
                    ty = oy + yStep
                    while (ty < rect.bottom - 8f) {
                        drawScope.drawLine(strokeColor, Offset(ox - tickHalf, ty), Offset(ox + tickHalf, ty), strokeWidth = (sw * 0.75f).coerceAtLeast(1f))
                        ty += yStep
                    }
                }
                ShapeKind.LEFT_HAND_COORDINATE -> {
                    val ox = rect.left + w * shape.originXRatio.coerceIn(0.08f, 0.85f)
                    val oy = rect.top + h * shape.originYRatio.coerceIn(0.15f, 0.92f)
                    drawScope.drawLine(strokeColor, Offset(ox, oy), Offset(rect.right, oy), strokeWidth = sw, cap = StrokeCap.Round)
                    drawScope.drawLine(strokeColor, Offset(ox, oy), Offset(ox, rect.top), strokeWidth = sw, cap = StrokeCap.Round)
                    drawArrowHead(Offset(rect.right, oy), 0.0)
                    drawArrowHead(Offset(ox, rect.top), -PI / 2.0)
                    val tickLen = (minDim * 0.055f).coerceIn(3f, 8f)
                    val steps = 5
                    val availW = (rect.right - ox - 12f).coerceAtLeast(10f)
                    val availH = (oy - rect.top - 12f).coerceAtLeast(10f)
                    for (k in 1 until steps) {
                        val tx = ox + availW * (k / steps.toFloat())
                        val ty = oy - availH * (k / steps.toFloat())
                        drawScope.drawLine(strokeColor, Offset(tx, oy - tickLen * 0.5f), Offset(tx, oy + tickLen * 0.5f), strokeWidth = (sw * 0.75f).coerceAtLeast(1f))
                        drawScope.drawLine(strokeColor, Offset(ox - tickLen * 0.5f, ty), Offset(ox + tickLen * 0.5f, ty), strokeWidth = (sw * 0.75f).coerceAtLeast(1f))
                    }
                }
                ShapeKind.COORDINATE_AXIS_3D -> {
                    val ox = rect.left + w * shape.originXRatio.coerceIn(0.08f, 0.92f)
                    val oy = rect.top + h * shape.originYRatio.coerceIn(0.08f, 0.92f)
                    val origin = Offset(ox, oy)
                    val xTip = Offset(rect.right, oy)
                    val yTip = Offset(ox, rect.top)
                    val zTip = Offset(rect.left, rect.bottom)

                    if (shape.show3dHiddenEdges) {
                        drawScope.drawLine(
                            color = hiddenEdgeColor,
                            start = origin,
                            end = Offset(rect.left, oy),
                            strokeWidth = hiddenEdgeStyle.width,
                            pathEffect = hiddenEdgeStyle.pathEffect
                        )
                        drawScope.drawLine(
                            color = hiddenEdgeColor,
                            start = origin,
                            end = Offset(ox, rect.bottom),
                            strokeWidth = hiddenEdgeStyle.width,
                            pathEffect = hiddenEdgeStyle.pathEffect
                        )
                        val vx = rect.left - ox
                        val vy = rect.bottom - oy
                        val negXScale = if (vx < -1f) (rect.right - ox) / (-vx) else 0.5f
                        val negYScale = if (vy > 1f) (oy - rect.top) / vy else 0.5f
                        val negT = min(negXScale, negYScale).coerceIn(0.15f, 1f)
                        val negZTip = Offset(ox - vx * negT, oy - vy * negT)
                        drawScope.drawLine(
                            color = hiddenEdgeColor,
                            start = origin,
                            end = negZTip,
                            strokeWidth = hiddenEdgeStyle.width,
                            pathEffect = hiddenEdgeStyle.pathEffect
                        )
                    }

                    // Primary X, Y, Z rays matching three_dimensional_coordinate_geojson
                    drawScope.drawLine(strokeColor, origin, xTip, strokeWidth = sw, cap = StrokeCap.Round)
                    drawScope.drawLine(strokeColor, origin, yTip, strokeWidth = sw, cap = StrokeCap.Round)
                    drawScope.drawLine(strokeColor, origin, zTip, strokeWidth = sw, cap = StrokeCap.Round)

                    drawArrowHead(xTip, 0.0)
                    drawArrowHead(yTip, -PI / 2.0)
                    val zAngle = atan2((zTip.y - origin.y).toDouble(), (zTip.x - origin.x).toDouble())
                    drawArrowHead(zTip, zAngle)

                    // Subtle tick marks along +X, +Y, +Z
                    val tickHalf = (minDim * 0.036f).coerceIn(2.5f, 6.5f)
                    val tickStroke = (sw * 0.72f).coerceAtLeast(1f)
                    val xLen = (xTip.x - ox).coerceAtLeast(1f)
                    val yLen = (oy - yTip.y).coerceAtLeast(1f)
                    val zDx = zTip.x - ox
                    val zDy = zTip.y - oy
                    val zLen = hypot(zDx, zDy).coerceAtLeast(1f)
                    val zNx = -zDy / zLen
                    val zNy = zDx / zLen
                    for (k in 1..3) {
                        val frac = k / 4f
                        val tx = ox + xLen * frac
                        if (xLen > 28f) {
                            drawScope.drawLine(strokeColor, Offset(tx, oy - tickHalf), Offset(tx, oy + tickHalf), strokeWidth = tickStroke)
                        }
                        val ty = oy - yLen * frac
                        if (yLen > 28f) {
                            drawScope.drawLine(strokeColor, Offset(ox - tickHalf, ty), Offset(ox + tickHalf, ty), strokeWidth = tickStroke)
                        }
                        if (zLen > 28f) {
                            val zx = ox + zDx * frac
                            val zy = oy + zDy * frac
                            drawScope.drawLine(
                                strokeColor,
                                Offset(zx - zNx * tickHalf, zy - zNy * tickHalf),
                                Offset(zx + zNx * tickHalf, zy + zNy * tickHalf),
                                strokeWidth = tickStroke
                            )
                        }
                    }
                }
                ShapeKind.NUMBER_LINE -> {
                    val oy = rect.top + h * shape.originYRatio.coerceIn(0.15f, 0.85f)
                    val ox = rect.left + w * shape.originXRatio.coerceIn(0.15f, 0.85f)
                    drawScope.drawLine(strokeColor, Offset(rect.left, oy), Offset(rect.right, oy), strokeWidth = sw, cap = StrokeCap.Round)
                    drawArrowHead(Offset(rect.right, oy), 0.0)
                    drawArrowHead(Offset(rect.left, oy), PI)
                    val minorTick = (h * 0.16f).coerceIn(4f, 12f)
                    val majorTick = minorTick * 1.55f
                    drawScope.drawLine(strokeColor, Offset(ox, oy - majorTick), Offset(ox, oy + majorTick), strokeWidth = (sw * 1.15f))
                    val step = (w / 8f).coerceAtLeast(10f)
                    var tx = ox + step
                    while (tx < rect.right - 14f) {
                        drawScope.drawLine(strokeColor, Offset(tx, oy - minorTick), Offset(tx, oy + minorTick), strokeWidth = (sw * 0.8f).coerceAtLeast(1f))
                        tx += step
                    }
                    tx = ox - step
                    while (tx > rect.left + 14f) {
                        drawScope.drawLine(strokeColor, Offset(tx, oy - minorTick), Offset(tx, oy + minorTick), strokeWidth = (sw * 0.8f).coerceAtLeast(1f))
                        tx -= step
                    }
                }

                // --- 7. MATH & CALLOUTS ---
                ShapeKind.CURLY_BRACKET -> {
                    val xR = rect.right - w * 0.16f
                    val xM = rect.left + w * 0.45f
                    val xL = rect.left + w * 0.08f
                    val brace = Path().apply {
                        moveTo(xR, rect.top)
                        cubicTo(xM, rect.top, xM, rect.center.y - h * 0.16f, xM, rect.center.y - h * 0.08f)
                        quadraticTo(xM, rect.center.y, xL, rect.center.y)
                        quadraticTo(xM, rect.center.y, xM, rect.center.y + h * 0.08f)
                        cubicTo(xM, rect.center.y + h * 0.16f, xM, rect.bottom, xR, rect.bottom)
                    }
                    drawScope.drawPath(brace, strokeColor, style = strokeStyle)
                }
                ShapeKind.SQUARE_BRACKET -> {
                    val arm = (w * 0.22f).coerceIn(6f, 28f)
                    val leftBracket = Path().apply {
                        moveTo(rect.left + arm, rect.top)
                        lineTo(rect.left, rect.top)
                        lineTo(rect.left, rect.bottom)
                        lineTo(rect.left + arm, rect.bottom)
                    }
                    drawScope.drawPath(leftBracket, strokeColor, style = strokeStyle)
                    if (w >= h * 0.55f) {
                        val rightBracket = Path().apply {
                            moveTo(rect.right - arm, rect.top)
                            lineTo(rect.right, rect.top)
                            lineTo(rect.right, rect.bottom)
                            lineTo(rect.right - arm, rect.bottom)
                        }
                        drawScope.drawPath(rightBracket, strokeColor, style = strokeStyle)
                    }
                }
                ShapeKind.SPEECH_BUBBLE -> {
                    val bodyH = h * 0.78f
                    val tailH = h - bodyH
                    val cr = (min(w, bodyH) * 0.28f * cornerRatio.coerceAtLeast(0.45f)).coerceAtLeast(6f)
                    val bubble = Path().apply {
                        moveTo(rect.left + cr, rect.top)
                        lineTo(rect.right - cr, rect.top)
                        quadraticTo(rect.right, rect.top, rect.right, rect.top + cr)
                        lineTo(rect.right, rect.top + bodyH - cr)
                        quadraticTo(rect.right, rect.top + bodyH, rect.right - cr, rect.top + bodyH)
                        lineTo(rect.left + w * 0.40f, rect.top + bodyH)
                        lineTo(rect.left + w * 0.16f, rect.bottom)
                        lineTo(rect.left + w * 0.22f, rect.top + bodyH)
                        lineTo(rect.left + cr, rect.top + bodyH)
                        quadraticTo(rect.left, rect.top + bodyH, rect.left, rect.top + bodyH - cr)
                        lineTo(rect.left, rect.top + cr)
                        quadraticTo(rect.left, rect.top, rect.left + cr, rect.top)
                        close()
                    }
                    if (tailH > 0f) drawFilledAndStrokedPath(bubble)
                }
                ShapeKind.THOUGHT_CLOUD -> {
                    val cloudRect = Rect(rect.left, rect.top, rect.right, rect.top + h * 0.78f)
                    val cw = cloudRect.width
                    val ch = cloudRect.height
                    val cloud = Path().apply {
                        moveTo(cloudRect.left + cw * 0.24f, cloudRect.bottom - ch * 0.12f)
                        cubicTo(cloudRect.left - cw * 0.04f, cloudRect.bottom - ch * 0.15f, cloudRect.left, cloudRect.top + ch * 0.38f, cloudRect.left + cw * 0.22f, cloudRect.top + ch * 0.34f)
                        cubicTo(cloudRect.left + cw * 0.26f, cloudRect.top, cloudRect.left + cw * 0.68f, cloudRect.top, cloudRect.left + cw * 0.74f, cloudRect.top + ch * 0.30f)
                        cubicTo(cloudRect.right + cw * 0.04f, cloudRect.top + ch * 0.32f, cloudRect.right + cw * 0.02f, cloudRect.bottom - ch * 0.10f, cloudRect.left + cw * 0.74f, cloudRect.bottom - ch * 0.10f)
                        quadraticTo(cloudRect.center.x, cloudRect.bottom + ch * 0.06f, cloudRect.left + cw * 0.24f, cloudRect.bottom - ch * 0.12f)
                        close()
                    }
                    drawFilledAndStrokedPath(cloud)
                    val dot1R = (minDim * 0.06f).coerceIn(2f, 8f)
                    val dot2R = (dot1R * 0.65f).coerceAtLeast(1.5f)
                    val d1 = Offset(rect.left + w * 0.22f, rect.top + h * 0.86f)
                    val d2 = Offset(rect.left + w * 0.12f, rect.bottom - dot2R)
                    if (shape.filled) {
                        drawScope.drawCircle(fillColor, dot1R, d1)
                        drawScope.drawCircle(fillColor, dot2R, d2)
                    }
                    drawScope.drawCircle(strokeColor, dot1R, d1, style = strokeStyle)
                    drawScope.drawCircle(strokeColor, dot2R, d2, style = strokeStyle)
                }
                ShapeKind.CALLOUT_BOX -> {
                    val boxLeft = rect.left + w * 0.28f
                    val boxRect = Rect(boxLeft, rect.top, rect.right, rect.top + h * 0.78f)
                    val cr = (min(boxRect.width, boxRect.height) * 0.35f * cornerRatio.coerceAtLeast(0.28f)).coerceAtLeast(4f)
                    if (shape.filled) {
                        drawScope.drawRoundRect(fillColor, boxRect.topLeft, boxRect.size, CornerRadius(cr, cr))
                    }
                    drawScope.drawRoundRect(strokeColor, boxRect.topLeft, boxRect.size, CornerRadius(cr, cr), style = strokeStyle)
                    val anchor = Offset(boxLeft, boxRect.center.y)
                    val elbow = Offset(rect.left + w * 0.14f, boxRect.center.y)
                    val tip = Offset(rect.left + w * 0.04f, rect.bottom - h * 0.06f)
                    drawScope.drawPath(
                        Path().apply { moveTo(anchor.x, anchor.y); lineTo(elbow.x, elbow.y); lineTo(tip.x, tip.y) },
                        strokeColor,
                        style = strokeStyle
                    )
                    drawScope.drawCircle(strokeColor, radius = (sw * 0.9f).coerceAtLeast(2.5f), center = tip)
                }
                ShapeKind.HEX_RING_BENZENE -> {
                    val verts = regularPolygonVertices(rect.center, w * 0.5f, h * 0.5f, 6)
                    drawFilledAndStrokedPath(buildRoundedPolygonPath(verts, cornerRatio))
                    val innerR = minDim * 0.28f
                    drawScope.drawOval(
                        color = strokeColor,
                        topLeft = Offset(rect.center.x - innerR * (w / minDim).coerceAtMost(1.25f), rect.center.y - innerR * (h / minDim).coerceAtMost(1.25f)),
                        size = Size(innerR * 2f * (w / minDim).coerceAtMost(1.25f), innerR * 2f * (h / minDim).coerceAtMost(1.25f)),
                        style = Stroke(width = (sw * 0.85f).coerceAtLeast(1f))
                    )
                }
            }
            }
        }
    }

    private fun regularPolygonVertices(center: Offset, rx: Float, ry: Float, sides: Int): List<Offset> {
        val n = sides.coerceIn(3, 72)
        return (0 until n).map { i ->
            val a = -PI / 2.0 + 2.0 * PI * i / n
            Offset(
                center.x + (rx * cos(a)).toFloat(),
                center.y + (ry * sin(a)).toFloat()
            )
        }
    }

    private fun buildRoundedPolygonPath(vertices: List<Offset>, radiusRatio: Float): Path {
        if (vertices.size < 3) return Path()
        val rRatio = radiusRatio.coerceIn(0f, 1f)
        if (rRatio <= 0.01f) {
            return Path().apply {
                moveTo(vertices.first().x, vertices.first().y)
                for (i in 1 until vertices.size) lineTo(vertices[i].x, vertices[i].y)
                close()
            }
        }
        return Path().apply {
            val n = vertices.size
            for (i in 0 until n) {
                val prev = vertices[(i - 1 + n) % n]
                val curr = vertices[i]
                val next = vertices[(i + 1) % n]
                val d1 = hypot(curr.x - prev.x, curr.y - prev.y).coerceAtLeast(1f)
                val d2 = hypot(next.x - curr.x, next.y - curr.y).coerceAtLeast(1f)
                val cut = min(d1, d2) * 0.45f * rRatio
                val pIn = Offset(curr.x + (prev.x - curr.x) * (cut / d1), curr.y + (prev.y - curr.y) * (cut / d1))
                val pOut = Offset(curr.x + (next.x - curr.x) * (cut / d2), curr.y + (next.y - curr.y) * (cut / d2))
                if (i == 0) moveTo(pIn.x, pIn.y) else lineTo(pIn.x, pIn.y)
                quadraticTo(curr.x, curr.y, pOut.x, pOut.y)
            }
            close()
        }
    }

    private fun starPath(
        center: Offset,
        outerRx: Float,
        outerRy: Float,
        points: Int = 5,
        innerRatio: Float = 0.42f
    ): Path {
        val n = points.coerceIn(3, 36)
        val r = innerRatio.coerceIn(0.18f, 0.78f)
        val innerRx = outerRx * r
        val innerRy = outerRy * r
        return Path().apply {
            for (i in 0 until (n * 2)) {
                val rx = if (i % 2 == 0) outerRx else innerRx
                val ry = if (i % 2 == 0) outerRy else innerRy
                val a = -PI / 2.0 + PI * i / n
                val x = center.x + (rx * cos(a)).toFloat()
                val y = center.y + (ry * sin(a)).toFloat()
                if (i == 0) moveTo(x, y) else lineTo(x, y)
            }
            close()
        }
    }

    private fun heartPath(r: Rect): Path {
        val w = r.width
        val h = r.height
        return Path().apply {
            moveTo(r.center.x, r.top + h * 0.28f)
            cubicTo(r.center.x - w * 0.14f, r.top, r.left, r.top + h * 0.04f, r.left, r.top + h * 0.34f)
            cubicTo(r.left, r.top + h * 0.64f, r.center.x - w * 0.14f, r.top + h * 0.80f, r.center.x, r.bottom)
            cubicTo(r.center.x + w * 0.14f, r.top + h * 0.80f, r.right, r.top + h * 0.64f, r.right, r.top + h * 0.34f)
            cubicTo(r.right, r.top + h * 0.04f, r.center.x + w * 0.14f, r.top, r.center.x, r.top + h * 0.28f)
            close()
        }
    }
}
