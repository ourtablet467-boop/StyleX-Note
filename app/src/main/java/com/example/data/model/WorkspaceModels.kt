package com.example.data.model

import com.squareup.moshi.JsonClass

enum class TemplateCategory(val label: String) {
    BASIC("Basic"),
    EDUCATION("Education"),
    MUSIC("Music")
}

enum class PaperTemplate(
    val label: String,
    val category: TemplateCategory = TemplateCategory.BASIC,
    val isLegacyAlias: Boolean = false
) {
    // 12 Canonical StyleX Studio Templates (3 Categories)
    BLANK("Blank", TemplateCategory.BASIC),
    RULE("Rule", TemplateCategory.BASIC),
    GRID("Grid", TemplateCategory.BASIC),
    DOT("Dot", TemplateCategory.BASIC),
    HEXAGONAL_GRID("Hexagonal Grid", TemplateCategory.EDUCATION),
    CORNELL_A("Cornell A", TemplateCategory.EDUCATION),
    CORNELL_B("Cornell B", TemplateCategory.EDUCATION),
    LEGAL("Legal", TemplateCategory.EDUCATION),
    ENGINEERING_GRID("Engineering Grid", TemplateCategory.EDUCATION),
    MUSIC_SCORE("Music Score", TemplateCategory.MUSIC),
    GUITAR_TABLATURE("Guitar Tablature", TemplateCategory.MUSIC),
    GUITAR_SCORE("Guitar Score", TemplateCategory.MUSIC),

    // Backward-compatible legacy constants for stored notebooks & existing callers
    RULED("Rule", TemplateCategory.BASIC, isLegacyAlias = true),
    DOTTED("Dot", TemplateCategory.BASIC, isLegacyAlias = true),
    GRAPH("Engineering Grid", TemplateCategory.EDUCATION, isLegacyAlias = true),
    MATH("Math Axis", TemplateCategory.EDUCATION, isLegacyAlias = true),
    HEXAGONAL("Hexagonal Grid", TemplateCategory.EDUCATION, isLegacyAlias = true),
    CORNELL("Cornell A", TemplateCategory.EDUCATION, isLegacyAlias = true),
    MUSIC("Music Score", TemplateCategory.MUSIC, isLegacyAlias = true);

    fun canonical(): PaperTemplate = when (this) {
        RULED -> RULE
        DOTTED -> DOT
        GRAPH, MATH -> ENGINEERING_GRID
        HEXAGONAL -> HEXAGONAL_GRID
        CORNELL -> CORNELL_A
        MUSIC -> MUSIC_SCORE
        else -> this
    }

    companion object {
        val studioEntries: List<PaperTemplate>
            get() = entries.filter { !it.isLegacyAlias }

        fun forCategory(cat: TemplateCategory): List<PaperTemplate> =
            studioEntries.filter { it.category == cat }
    }
}

enum class MarginStyle(val label: String) {
    NONE("None"),
    STANDARD("Standard"),
    CORNELL_LEFT("Cornell Left"),
    CORNELL_RIGHT("Cornell Right"),
    TOKYO_UNIVERSITY_LEFT("Tokyo Left"),
    TOKYO_UNIVERSITY_RIGHT("Tokyo Right")
}

enum class MarginPattern(val label: String) {
    EMPTY("Empty"),
    HORIZONTAL_LINE("Ruled"),
    GRID("Grid"),
    DOTTED("Dotted")
}

enum class PageSizePreset(
    val label: String,
    val aspectRatio: Float,
    val widthPx: Int = 2480,
    val heightPx: Int = 3508,
    val subtitle: String? = null,
    val isLegacyAlias: Boolean = false
) {
    A3("A3", 3508f / 4961f, 3508, 4961),
    A4("A4", 2480f / 3508f, 2480, 3508),
    A5("A5", 1748f / 2480f, 1748, 2480),
    A6("A6", 1240f / 1748f, 1240, 1748),
    A7("A7", 874f / 1240f, 874, 1240, subtitle = "Phone Optimized"),
    LETTER("Letter", 8.5f / 11f, 2550, 3300, isLegacyAlias = true),
    PHONE("A7 (Phone)", 874f / 1240f, 874, 1240, subtitle = "Phone Optimized", isLegacyAlias = true);

    fun effectiveAspectRatio(isLandscape: Boolean): Float =
        if (isLandscape) (1f / aspectRatio) else aspectRatio

    fun dimensionLabel(isLandscape: Boolean): String =
        if (isLandscape) "$heightPx × $widthPx" else "$widthPx × $heightPx"

    fun canonical(): PageSizePreset = when (this) {
        PHONE -> A7
        else -> this
    }

    companion object {
        val studioSizes: List<PageSizePreset> = listOf(A3, A4, A5, A6, A7)
    }
}

data class PaperTintOption(
    val argb: Long,
    val label: String
)

val TemplateStudioPaperTints = listOf(
    PaperTintOption(0xFFFFFFFFL, "Pure White"),
    PaperTintOption(0xFFFAF6EBL, "Warm Cream"),
    PaperTintOption(0xFFF3E5D0L, "Soft Peach"),
    PaperTintOption(0xFFEDE9FEL, "Lavender Mist"),
    PaperTintOption(0xFF26293AL, "Slate Dark"),
    PaperTintOption(0xFF121420L, "Obsidian Black")
)

fun templateLineWidthFromLevel(level: Int): Float =
    0.4f + (level.coerceIn(1, 10) - 1) * 0.28f

fun templateLineLevelFromWidth(width: Float): Int =
    kotlin.math.round(((width - 0.4f) / 0.28f) + 1f).toInt().coerceIn(1, 10)

@JsonClass(generateAdapter = true)
data class CustomTemplateEntry(
    val id: String,
    val name: String,
    val previewImagePath: String,
    val sourcePdfPath: String? = null,
    val pdfPageIndex: Int = -1,
    val aspectRatio: Float = PageSizePreset.A4.aspectRatio,
    val createdAtMs: Long = System.currentTimeMillis()
)

enum class AppThemeMode(val label: String) {
    NAVY_VIOLET("Navy & Violet"),
    DARK("Dark Mode"),
    LIGHT("Light Mode")
}

enum class StylusButtonAction(val label: String) {
    NONE("Off"),
    SWITCH_ERASER("Switch Eraser"),
    SWITCH_HIGHLIGHTER("Switch Highlighter"),
    SWITCH_TAPE("Switch Tape"),
    LAST_TOOL("Switch to Last Tool"),
    SWITCH_COLOR("Switch Color"),
    SWITCH_LASSO("Switch Lasso"),
    UNDO("Undo"),
    REDO("Redo")
}

enum class GestureAction(val label: String) {
    NONE("Off"),
    UNDO("Undo"),
    REDO("Redo"),
    ZOOM_RESET("Reset 100% Zoom"),
    TOGGLE_TOOLBAR("Toggle Toolbar")
}

enum class ToolType {
    PEN,
    HIGHLIGHTER,
    TAPE,
    ERASER,
    LASSO,
    SHAPES,
    TEXT,
    LASER
}

enum class PenVariant(val label: String) {
    FOUNTAIN("Fountain Pen"),
    CALLIGRAPHY("Calligraphy"),
    BALLPOINT("Ballpoint"),
    PENCIL("Graphite Pencil")
}

enum class PenLineType(val label: String) {
    SOLID("Solid"),
    DASHED("Dashed"),
    DOTTED("Dotted")
}

enum class PencilHardness(
    val label: String,
    val softness: Float,
    val darkness: Float,
    val textureIntensity: Float
) {
    H2("2H", softness = 0.22f, darkness = 0.56f, textureIntensity = 0.42f),
    HB("HB", softness = 0.45f, darkness = 0.74f, textureIntensity = 0.58f),
    B4("4B", softness = 0.76f, darkness = 0.94f, textureIntensity = 0.78f)
}

enum class HighlighterTip(val label: String) {
    ROUND("Round Tip"),
    SQUARE("Chisel Square")
}

enum class HighlighterStraightMode(val label: String) {
    HOLD_TO_DRAW("Hold to draw"),
    ALWAYS_STRAIGHT("Always straight"),
    NEVER("Never")
}

enum class EraserMode(val label: String) {
    STROKE("Stroke"),
    PIXEL("Pixel"),
    CIRCLE("Area")
}

enum class LassoMode(val label: String) {
    FREEHAND("Freehand"),
    RECTANGLE("Rectangle"),
    SCREENSHOT("Screenshot")
}

data class LassoConfig(
    val mode: LassoMode = LassoMode.FREEHAND,
    val fullSelectionOnly: Boolean = false,
    val selectLockedObjects: Boolean = false,
    val includeHandwriting: Boolean = true,
    val includeShapes: Boolean = true,
    val includeText: Boolean = true,
    val includeImages: Boolean = true,
    val includeTapes: Boolean = true
)

enum class ShapeCategory(val label: String) {
    FAVORITES("⭐ Saved"),
    BASIC("Basic"),
    LINES("Lines"),
    ARROWS("Arrows"),
    POLYGONS("Polygons"),
    SOLIDS_3D("3D Solids"),
    COORDINATES("Graphs"),
    MATH_CALLOUTS("Math")
}

enum class ShapeKind(
    val label: String,
    val category: ShapeCategory
) {
    // 1. Basic (16)
    CIRCLE("Circle", ShapeCategory.BASIC),
    ELLIPSE("Oval", ShapeCategory.BASIC),
    RECTANGLE("Rectangle", ShapeCategory.BASIC),
    SQUARE("Square", ShapeCategory.BASIC),
    ROUND_RECTANGLE("Rounded Rect", ShapeCategory.BASIC),
    STADIUM("Stadium", ShapeCategory.BASIC),
    TRIANGLE("Triangle", ShapeCategory.BASIC),
    ISOSCELES_TRIANGLE("Isosceles", ShapeCategory.BASIC),
    RIGHT_TRIANGLE("Right Tri", ShapeCategory.BASIC),
    DIAMOND("Rhombus", ShapeCategory.BASIC),
    PARALLELOGRAM("Parallelogram", ShapeCategory.BASIC),
    TRAPEZOID("Trapezoid", ShapeCategory.BASIC),
    RIGHT_TRAPEZOID("Right Trap", ShapeCategory.BASIC),
    STAR("Star", ShapeCategory.BASIC),
    HEART("Heart", ShapeCategory.BASIC),
    CROSS("Cross", ShapeCategory.BASIC),

    // 2. Lines & Curves (7)
    LINE("Line", ShapeCategory.LINES),
    DASH_LINE("Dash Line", ShapeCategory.LINES),
    DOTTED_LINE("Dotted Line", ShapeCategory.LINES),
    POLYLINE("Polyline", ShapeCategory.LINES),
    ARC_CURVE("Arc Curve", ShapeCategory.LINES),
    WAVE_LINE("Wave Line", ShapeCategory.LINES),
    ANGLE_ARC("Angle Arc", ShapeCategory.LINES),

    // 3. Arrows & Connectors (6)
    ARROW("Arrow", ShapeCategory.ARROWS),
    BIDIRECTIONAL_ARROW("2-Way Arrow", ShapeCategory.ARROWS),
    CURVY_ARROW("Curvy Arrow", ShapeCategory.ARROWS),
    BIDIRECTIONAL_CURVY_ARROW("2-Way Curve", ShapeCategory.ARROWS),
    ELBOW_CONNECTOR("Elbow", ShapeCategory.ARROWS),
    DOUBLE_HEAD_BLOCK_ARROW("Block Arrow", ShapeCategory.ARROWS),

    // 4. Polygons (7)
    PENTAGON("Pentagon", ShapeCategory.POLYGONS),
    HEXAGON("Hexagon", ShapeCategory.POLYGONS),
    HEPTAGON("Heptagon", ShapeCategory.POLYGONS),
    OCTAGON("Octagon", ShapeCategory.POLYGONS),
    DECAGON("Decagon", ShapeCategory.POLYGONS),
    CUSTOM_POLYGON("N-Polygon", ShapeCategory.POLYGONS),
    CUSTOM_STAR("N-Star", ShapeCategory.POLYGONS),

    // 5. 3D Solids (14)
    CUBE("Cube", ShapeCategory.SOLIDS_3D),
    CUBOID("Cuboid", ShapeCategory.SOLIDS_3D),
    CYLINDER("Cylinder", ShapeCategory.SOLIDS_3D),
    ANNULAR_CYLINDER("Hollow Cyl", ShapeCategory.SOLIDS_3D),
    CONE("Cone", ShapeCategory.SOLIDS_3D),
    CONE_FRUSTUM("Cone Frustum", ShapeCategory.SOLIDS_3D),
    SPHERE("Sphere", ShapeCategory.SOLIDS_3D),
    HEMISPHERE("Hemisphere", ShapeCategory.SOLIDS_3D),
    TRIANGULAR_PRISM("Tri Prism", ShapeCategory.SOLIDS_3D),
    PENTAGONAL_PRISM("Pent Prism", ShapeCategory.SOLIDS_3D),
    HEXAGONAL_PRISM("Hex Prism", ShapeCategory.SOLIDS_3D),
    TRIANGULAR_PYRAMID("Tri Pyramid", ShapeCategory.SOLIDS_3D),
    SQUARE_PYRAMID("Sq Pyramid", ShapeCategory.SOLIDS_3D),
    PYRAMID_FRUSTUM("Pyr Frustum", ShapeCategory.SOLIDS_3D),

    // 6. Coordinate Systems (5)
    COORDINATE_AXIS_2D("2D Axes", ShapeCategory.COORDINATES),
    RECTANGULAR_COORDINATE("Quad Grid", ShapeCategory.COORDINATES),
    LEFT_HAND_COORDINATE("L-H Coord", ShapeCategory.COORDINATES),
    COORDINATE_AXIS_3D("3D Axes", ShapeCategory.COORDINATES),
    NUMBER_LINE("Number Line", ShapeCategory.COORDINATES),

    // 7. Math & Callouts (6)
    CURLY_BRACKET("Curly Brace", ShapeCategory.MATH_CALLOUTS),
    SQUARE_BRACKET("Sq Bracket", ShapeCategory.MATH_CALLOUTS),
    SPEECH_BUBBLE("Speech", ShapeCategory.MATH_CALLOUTS),
    THOUGHT_CLOUD("Thought", ShapeCategory.MATH_CALLOUTS),
    CALLOUT_BOX("Callout", ShapeCategory.MATH_CALLOUTS),
    HEX_RING_BENZENE("Benzene Ring", ShapeCategory.MATH_CALLOUTS);

    val usesEndpoints: Boolean
        get() = this == LINE ||
            this == DASH_LINE ||
            this == DOTTED_LINE ||
            this == ARC_CURVE ||
            this == WAVE_LINE ||
            this == ARROW ||
            this == BIDIRECTIONAL_ARROW ||
            this == CURVY_ARROW ||
            this == BIDIRECTIONAL_CURVY_ARROW ||
            this == ELBOW_CONNECTOR

    val supportsCustomPoints: Boolean
        get() = this == PENTAGON ||
            this == HEXAGON ||
            this == HEPTAGON ||
            this == OCTAGON ||
            this == DECAGON ||
            this == CUSTOM_POLYGON ||
            this == STAR ||
            this == CUSTOM_STAR

    val supportsCornerRadius: Boolean
        get() = this == RECTANGLE ||
            this == SQUARE ||
            this == ROUND_RECTANGLE ||
            this == TRIANGLE ||
            this == ISOSCELES_TRIANGLE ||
            this == RIGHT_TRIANGLE ||
            this == DIAMOND ||
            this == PARALLELOGRAM ||
            this == TRAPEZOID ||
            this == RIGHT_TRAPEZOID ||
            this == PENTAGON ||
            this == HEXAGON ||
            this == HEPTAGON ||
            this == OCTAGON ||
            this == DECAGON ||
            this == CUSTOM_POLYGON ||
            this == CALLOUT_BOX ||
            this == SPEECH_BUBBLE

    val isCurvyArrow: Boolean
        get() = this == CURVY_ARROW || this == BIDIRECTIONAL_CURVY_ARROW

    val isStraightLineOrArrow: Boolean
        get() = usesEndpoints && !isCurvyArrow

    val supportsLineHeads: Boolean
        get() = this == LINE ||
            this == DASH_LINE ||
            this == DOTTED_LINE ||
            this == ARC_CURVE ||
            this == ARROW ||
            this == BIDIRECTIONAL_ARROW ||
            this == CURVY_ARROW ||
            this == BIDIRECTIONAL_CURVY_ARROW ||
            this == ELBOW_CONNECTOR

    val supportsVertexHandles: Boolean
        get() = this == TRIANGLE ||
            this == ISOSCELES_TRIANGLE ||
            this == RIGHT_TRIANGLE ||
            this == DIAMOND ||
            this == PARALLELOGRAM ||
            this == TRAPEZOID ||
            this == RIGHT_TRAPEZOID ||
            this == PENTAGON ||
            this == HEXAGON ||
            this == HEPTAGON ||
            this == OCTAGON ||
            this == DECAGON ||
            this == CUSTOM_POLYGON

    val isRectangleLike: Boolean
        get() = this == RECTANGLE ||
            this == SQUARE ||
            this == ROUND_RECTANGLE ||
            this == STADIUM

    val isStarShape: Boolean
        get() = this == STAR || this == CUSTOM_STAR

    val isCoordinateSystem: Boolean
        get() = category == ShapeCategory.COORDINATES
}

enum class LineHeadType(val label: String) {
    NONE("None"),
    ARROW("Arrow"),
    DOUBLE_ARROW("Double Arrow"),
    DOT("Dot")
}

enum class LaserMode(val label: String) {
    POINTER("Pointer"),
    INKER("Inker")
}

enum class InputMode(val label: String) {
    STYLUS("Stylus"),
    FINGER("Finger")
}

enum class GeometryInstrument(val label: String) {
    NONE("Off"),
    RULER("Ruler"),
    PROTRACTOR("Protractor"),
    COMPASS("Compass"),
    SET_SQUARE("Set Square")
}

enum class TextAlignMode(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right")
}

enum class TextFontChoice(val label: String) {
    SANS("Sans"),
    SERIF("Serif"),
    MONO("Mono")
}

@JsonClass(generateAdapter = true)
data class PenInstrumentConfig(
    val size: Float = 8.0f,
    val opacity: Float = 1f,
    val stabilization: Float = 0.35f,
    val pressureResponse: Float = 0.55f,
    val velocityResponse: Float = 0.35f,
    val nibAngleDeg: Float = 40f,
    val strokeContrast: Float = 0.70f,
    val inkDensity: Float = 0.94f,
    val graphiteDarkness: Float = 0.74f,
    val textureIntensity: Float = 0.58f,
    val softness: Float = 0.45f,
    val lineType: PenLineType = PenLineType.SOLID,
    val pencilHardness: PencilHardness = PencilHardness.HB,
    val colorArgb: Long = 0xFF111827L
) {
    companion object {
        fun defaultFor(variant: PenVariant): PenInstrumentConfig = when (variant) {
            PenVariant.FOUNTAIN -> PenInstrumentConfig(
                size = 8.0f,
                opacity = 1.0f,
                stabilization = 0.25f,
                pressureResponse = 0.60f,
                velocityResponse = 0.32f,
                colorArgb = 0xFF111827L
            )
            PenVariant.CALLIGRAPHY -> PenInstrumentConfig(
                size = 8.5f,
                opacity = 1.0f,
                stabilization = 0.32f,
                pressureResponse = 0.35f,
                nibAngleDeg = 40f,
                strokeContrast = 0.72f,
                colorArgb = 0xFF7C3AEDL
            )
            PenVariant.BALLPOINT -> PenInstrumentConfig(
                size = 4.5f,
                opacity = 0.96f,
                stabilization = 0.25f,
                pressureResponse = 0.22f,
                inkDensity = 0.96f,
                lineType = PenLineType.SOLID,
                colorArgb = 0xFF2563EBL
            )
            PenVariant.PENCIL -> PenInstrumentConfig(
                size = 6.0f,
                opacity = 0.85f,
                stabilization = 0.20f,
                pressureResponse = 0.55f,
                graphiteDarkness = PencilHardness.HB.darkness,
                textureIntensity = PencilHardness.HB.textureIntensity,
                softness = PencilHardness.HB.softness,
                pencilHardness = PencilHardness.HB,
                colorArgb = 0xFF334155L
            )
        }
    }
}

@JsonClass(generateAdapter = true)
data class StrokePoint(
    val x: Float,
    val y: Float,
    val pressure: Float = 0.5f,
    val tilt: Float = 0f,
    val tMs: Long = 0L
)

@JsonClass(generateAdapter = true)
data class CanvasStroke(
    val id: String,
    val points: List<StrokePoint>,
    val colorArgb: Long,
    val width: Float,
    val opacity: Float = 1f,
    val isHighlighter: Boolean = false,
    val highlighterTip: HighlighterTip = HighlighterTip.ROUND,
    val penVariant: PenVariant = PenVariant.FOUNTAIN,
    val locked: Boolean = false,
    val nibAngleDeg: Float = 40f,
    val strokeContrast: Float = 0.70f,
    val inkDensity: Float = 0.94f,
    val textureIntensity: Float = 0.55f,
    val softness: Float = 0.45f,
    val velocityResponse: Float = 0.32f,
    val pressureResponse: Float = 0.55f,
    val lineType: PenLineType = PenLineType.SOLID,
    val pencilHardness: PencilHardness = PencilHardness.HB,
    val recordingSessionId: String? = null,
    val audioTimestampMs: Long? = null,
    val groupId: String? = null,
    val zOrder: Int = 0
)

@JsonClass(generateAdapter = true)
data class CanvasShape(
    val id: String,
    val kind: ShapeKind,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val rotationDeg: Float = 0f,
    val colorArgb: Long,
    val fillColorArgb: Long = 0x00000000L,
    val strokeWidth: Float = 4f,
    val opacity: Float = 1f,
    val filled: Boolean = false,
    val locked: Boolean = false,
    val startX: Float? = null,
    val startY: Float? = null,
    val endX: Float? = null,
    val endY: Float? = null,
    val groupId: String? = null,
    val zOrder: Int = 0,
    val lineType: PenLineType = PenLineType.SOLID,
    val cornerRadiusRatio: Float = 0f,
    val pointCount: Int = 5,
    val originXRatio: Float = 0.5f,
    val originYRatio: Float = 0.5f,
    val show3dHiddenEdges: Boolean = true,
    val startArrowHead: Boolean = false,
    val endArrowHead: Boolean = false,
    val fillOpacity: Float = 0.22f,
    val startHeadType: LineHeadType = LineHeadType.NONE,
    val endHeadType: LineHeadType = LineHeadType.NONE,
    val starInnerRadiusRatio: Float = 0.42f,
    val curveControlX: Float? = null,
    val curveControlY: Float? = null,
    val customVertices: List<StrokePoint> = emptyList(),
    val flipH: Boolean = false,
    val flipV: Boolean = false
)

@JsonClass(generateAdapter = true)
data class SavedShapePreset(
    val id: String,
    val name: String,
    val kind: ShapeKind,
    val colorArgb: Long,
    val fillColorArgb: Long,
    val filled: Boolean,
    val strokeWidth: Float,
    val lineType: PenLineType,
    val cornerRadiusRatio: Float,
    val pointCount: Int,
    val fillOpacity: Float = 0.22f,
    val originXRatio: Float = 0.5f,
    val originYRatio: Float = 0.5f,
    val show3dHiddenEdges: Boolean = true,
    val startHeadType: LineHeadType = LineHeadType.NONE,
    val endHeadType: LineHeadType = LineHeadType.NONE,
    val starInnerRadiusRatio: Float = 0.42f
)

@JsonClass(generateAdapter = true)
data class CanvasTextBox(
    val id: String,
    val x: Float,
    val y: Float,
    val width: Float = 340f,
    val text: String,
    val fontSizeSp: Float = 18f,
    val colorArgb: Long = 0xFF111827L,
    val opacity: Float = 1f,
    val fontChoice: TextFontChoice = TextFontChoice.SANS,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val alignment: TextAlignMode = TextAlignMode.LEFT,
    val rotationDeg: Float = 0f,
    val locked: Boolean = false,
    val groupId: String? = null,
    val zOrder: Int = 0
)

@JsonClass(generateAdapter = true)
data class CanvasImageItem(
    val id: String,
    val uriString: String,
    val x: Float,
    val y: Float,
    val width: Float = 320f,
    val height: Float = 240f,
    val rotationDeg: Float = 0f,
    val cropInsetFraction: Float = 0f,
    val zOrder: Int = 0,
    val locked: Boolean = false,
    val groupId: String? = null,
    val flipH: Boolean = false,
    val flipV: Boolean = false
)

@JsonClass(generateAdapter = true)
data class CanvasTableItem(
    val id: String,
    val x: Float,
    val y: Float,
    val colWidths: List<Float> = listOf(130f, 130f, 130f),
    val rowHeights: List<Float> = listOf(52f, 52f, 52f),
    val cells: List<List<String>> = listOf(
        listOf("Topic", "Formula", "Notes"),
        listOf("", "", ""),
        listOf("", "", "")
    ),
    val hasBorders: Boolean = true,
    val cellBgArgb: Long = 0xFFF8FAFFL,
    val alignment: TextAlignMode = TextAlignMode.LEFT,
    val locked: Boolean = false
)

enum class TapeDrawMode(val label: String) {
    FREE_STRIP("Custom Strip"),
    BOX("Area Box")
}

enum class TapePattern(val label: String) {
    SOLID("Solid"),
    STRIPES("Stripes"),
    DOTS("Dots"),
    GRID("Grid")
}

@JsonClass(generateAdapter = true)
data class CanvasTapeItem(
    val id: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float = 36f,
    val colorArgb: Long = 0xFF38BDF8L,
    val isRevealed: Boolean = false,
    val locked: Boolean = false,
    val endX: Float? = null,
    val endY: Float? = null,
    val pattern: TapePattern = TapePattern.SOLID,
    val points: List<StrokePoint> = emptyList(),
    val zOrder: Int = 0,
    val groupId: String? = null
)

@JsonClass(generateAdapter = true)
data class ClipboardSnippet(
    val id: String,
    val text: String,
    val imageUri: String? = null,
    val isPinned: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
)

@JsonClass(generateAdapter = true)
data class VideoBookmark(
    val id: String,
    val title: String,
    val videoSource: String,
    val timestampSeconds: Int,
    val endTimestampSeconds: Int? = null,
    val note: String = ""
)

@JsonClass(generateAdapter = true)
data class CanvasVideoItem(
    val id: String,
    val title: String,
    val sourceUri: String,
    val startSeconds: Int = 0,
    val endSeconds: Int? = null,
    val x: Float = 100f,
    val y: Float = 160f,
    val width: Float = 360f,
    val height: Float = 220f
)

@JsonClass(generateAdapter = true)
data class AudioBookmark(
    val id: String,
    val label: String,
    val timestampMs: Long,
    val pageIndex: Int
)

@JsonClass(generateAdapter = true)
data class AudioRecordingItem(
    val id: String,
    val filePath: String,
    val title: String,
    val durationMs: Long,
    val createdAtMs: Long,
    val bookmarks: List<AudioBookmark> = emptyList()
)

@JsonClass(generateAdapter = true)
data class NotebookPage(
    val id: String,
    val index: Int,
    val template: PaperTemplate = PaperTemplate.BLANK,
    val backgroundImagePath: String? = null,
    val sourcePdfPath: String? = null,
    val pdfPageIndex: Int = -1,
    val backgroundColorArgb: Long = 0xFFFFFFFFL,
    val sizePreset: PageSizePreset = PageSizePreset.A4,
    val isLandscape: Boolean = false,
    val aspectRatioOverride: Float? = null,
    val marginTopRatio: Float = 0f,
    val marginBottomRatio: Float = 0f,
    val marginLeftRatio: Float = 0f,
    val marginRightRatio: Float = 0f,
    val marginStyle: MarginStyle = MarginStyle.NONE,
    val marginPattern: MarginPattern = MarginPattern.EMPTY,
    val marginSpaceDp: Float = 32.88f,
    val templateDensity: Int = 5,
    val templateLineWidth: Float = 1.2f,
    val strokes: List<CanvasStroke> = emptyList(),
    val shapes: List<CanvasShape> = emptyList(),
    val textBoxes: List<CanvasTextBox> = emptyList(),
    val images: List<CanvasImageItem> = emptyList(),
    val tables: List<CanvasTableItem> = emptyList(),
    val tapes: List<CanvasTapeItem> = emptyList(),
    val videos: List<CanvasVideoItem> = emptyList()
)

enum class DocumentCategory {
    NOTE,
    BOOK_NOTEBOOK
}

@JsonClass(generateAdapter = true)
data class NotebookFolder(
    val id: String,
    val name: String,
    val subject: String = "NOTES",
    val accentHex: Long = 0xFF7C3AEDL,
    val isFavourite: Boolean = false,
    val isTrashed: Boolean = false,
    val updatedAtMs: Long = 0L
)

@JsonClass(generateAdapter = true)
data class NotebookDocument(
    val id: String,
    val title: String,
    val updatedAtMs: Long,
    val createdAtMs: Long,
    val lastOpenedAtMs: Long = 0L,
    val isCloudSynced: Boolean = false,
    val isShared: Boolean = false,
    val shareCode: String? = null,
    val pages: List<NotebookPage>,
    val videoBookmarks: List<VideoBookmark> = emptyList(),
    val audioRecordings: List<AudioRecordingItem> = emptyList(),
    val subjectTag: String = "NOTES",
    val isFavourite: Boolean = false,
    val isTrashed: Boolean = false,
    val folderId: String? = null,
    val isInfiniteCanvas: Boolean = false,
    val category: DocumentCategory = DocumentCategory.NOTE,
    val pageAspectRatio: Float = PageSizePreset.A4.aspectRatio
)

data class BookstoreListing(
    val id: String,
    val title: String,
    val author: String,
    val subject: String,
    val listingType: String, // Buy, Rent, Donate
    val priceLabel: String,
    val pagesCount: Int,
    val description: String,
    val sampleTemplate: PaperTemplate
)

data class ClassroomItem(
    val id: String,
    val courseName: String,
    val instructor: String,
    val schedule: String,
    val activeWhiteboardTitle: String,
    val lectureRecordingDuration: String,
    val studentsCount: Int
)

enum class MarketplaceCategory(val label: String) {
    PREMIUM_TOOLS("Premium Tools"),
    SPECIAL_TEMPLATES("Special Templates"),
    CREATIVE_FEATURES("Additional Creative Features")
}

enum class MarketplaceAccessModel(val badge: String) {
    TEMPORARY_24H("24h Rewarded Pass"),
    PERMANENT_OWNERSHIP("Permanent Unlock"),
    COMING_SOON("In Development")
}

data class MarketplaceOfferItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: MarketplaceCategory,
    val accessModel: MarketplaceAccessModel,
    val isFeatureImplemented: Boolean = true
)

enum class ColorPickerTarget {
    ACTIVE_TOOL,
    SHAPE_BORDER,
    SHAPE_FILL,
    LASER_COLOR
}
