package com.example.ui.annotation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ColourCollection
import com.example.data.model.ColourIllustrationKind
import com.example.data.model.CuratedColourCollections
import com.example.ui.theme.*
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

object EyedropperController {
    var isActive by mutableStateOf(false)
}

val AnnotationUiState.isEyedropperActive: Boolean
    get() = EyedropperController.isActive

private enum class ChromaticStudioTab {
    PALETTE,
    COLOUR_SETS
}

/**
 * Moderate-Big Ergonomic StyleX Color Palette Popover directly beneath the Color Section on the toolbar.
 * Contains Palette (2D spectrum + Hue slider + Eyedropper + HEX + Saved/Recent) and Colour Sets (18 curated collections).
 */
@Composable
fun StyleXColorPickerDialog(
    initialColorArgb: Long,
    favouriteColors: List<Long>,
    recentColors: List<Long>,
    favouriteCollectionIds: Set<String> = emptySet(),
    activeCollectionIdInitial: String? = null,
    onToggleFavourite: (Long) -> Unit,
    onToggleFavouriteCollection: (String) -> Unit = {},
    onClearRecent: () -> Unit,
    onSelectColor: (Long) -> Unit,
    onSelectCollection: (String, List<Long>, Long) -> Unit = { _, _, swatch -> onSelectColor(swatch) },
    onDismiss: () -> Unit,
    onActivateEyedropper: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    if (EyedropperController.isActive) {
        // Temporarily hidden while sampling canvas pixels
        return
    }

    var activeTab by remember { mutableStateOf(ChromaticStudioTab.PALETTE) }
    var workingArgb by remember(initialColorArgb) { mutableLongStateOf(initialColorArgb) }
    var activeCollectionId by remember(activeCollectionIdInitial) { mutableStateOf(activeCollectionIdInitial) }

    val initialHsv = remember(initialColorArgb) {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(Color(initialColorArgb).toArgb(), hsv)
        hsv
    }
    var hue by remember(initialColorArgb) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(initialColorArgb) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(initialColorArgb) { mutableFloatStateOf(initialHsv[2]) }
    var alphaFraction by remember(initialColorArgb) {
        mutableFloatStateOf(Color(initialColorArgb).alpha.coerceIn(0.15f, 1f))
    }

    fun syncFromHsv() {
        val intColor = android.graphics.Color.HSVToColor(
            (alphaFraction * 255).roundToInt().coerceIn(0, 255),
            floatArrayOf(hue, saturation, value)
        )
        workingArgb = intColor.toLong() and 0xFFFFFFFFL
    }

    fun applyPresetColor(argb: Long) {
        workingArgb = argb
        val c = Color(argb)
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(c.toArgb(), hsv)
        hue = hsv[0]
        saturation = hsv[1]
        value = hsv[2]
        alphaFraction = c.alpha.coerceIn(0.15f, 1f)
    }

    val workingColor = Color(workingArgb)
    val hexString = remember(workingArgb) {
        String.format("#%06X", workingArgb and 0xFFFFFFL)
    }
    var hexDraft by remember(hexString) { mutableStateOf(hexString) }
    val isFav = workingArgb in favouriteColors

    Surface(
        modifier = modifier
            .width(336.dp)
            .heightIn(min = 455.dp, max = 515.dp)
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Main).changes.forEach { it.consume() }
                    }
                }
            }
            .testTag("color_picker_dialog"),
        shape = RoundedCornerShape(20.dp),
        color = Color(0xFF131328),
        border = BorderStroke(1.dp, VioletGlow.copy(alpha = 0.52f)),
        shadowElevation = 20.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(ElectricViolet.copy(alpha = 0.22f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Palette,
                        contentDescription = null,
                        tint = SoftViolet,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Colour Palette",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(28.dp)
                        .testTag("color_picker_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Colour Palette",
                        tint = Color.White.copy(alpha = 0.78f),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Strictly ONLY two tabs: Palette and Colour Sets
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(11.dp),
                color = DeepIndigo,
                border = BorderStroke(1.dp, IndigoBorder)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ChromaticTabButton(
                        label = "Palette",
                        icon = Icons.Rounded.ColorLens,
                        selected = activeTab == ChromaticStudioTab.PALETTE,
                        tag = "color_tab_palette",
                        modifier = Modifier.weight(1f),
                        onClick = { activeTab = ChromaticStudioTab.PALETTE }
                    )
                    ChromaticTabButton(
                        label = "Colour Sets",
                        icon = Icons.Rounded.GridView,
                        selected = activeTab == ChromaticStudioTab.COLOUR_SETS,
                        tag = "color_tab_sets",
                        modifier = Modifier.weight(1f),
                        onClick = { activeTab = ChromaticStudioTab.COLOUR_SETS }
                    )
                }
            }

            // Tab Content Area
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (activeTab) {
                    ChromaticStudioTab.PALETTE -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val pureHueColor = Color.hsv(hue, 1f, 1f)
                            // Generous 2D SV Spectrum (height = 176.dp) + Wide Vertical Hue Bar (width = 30.dp)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(176.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(1.dp, IndigoBorder, RoundedCornerShape(14.dp))
                                        .pointerInput(hue) {
                                            detectTapGestures { offset ->
                                                saturation = (offset.x / size.width).coerceIn(0f, 1f)
                                                value = (1f - offset.y / size.height).coerceIn(0f, 1f)
                                                syncFromHsv()
                                            }
                                        }
                                        .pointerInput(hue) {
                                            detectDragGestures { change, _ ->
                                                change.consume()
                                                saturation = (change.position.x / size.width).coerceIn(0f, 1f)
                                                value = (1f - change.position.y / size.height).coerceIn(0f, 1f)
                                                syncFromHsv()
                                            }
                                        }
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawRect(Brush.horizontalGradient(listOf(Color.White, pureHueColor)))
                                        drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                                        val cx = saturation * size.width
                                        val cy = (1f - value) * size.height
                                        drawCircle(
                                            color = Color.Black,
                                            radius = 8.dp.toPx(),
                                            center = Offset(cx, cy),
                                            style = Stroke(width = 3.5f)
                                        )
                                        drawCircle(
                                            color = Color.White,
                                            radius = 7.dp.toPx(),
                                            center = Offset(cx, cy),
                                            style = Stroke(width = 2.5f)
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .width(30.dp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(14.dp))
                                        .border(1.dp, IndigoBorder, RoundedCornerShape(14.dp))
                                        .pointerInput(Unit) {
                                            detectTapGestures { offset ->
                                                hue = ((offset.y / size.height) * 360f).coerceIn(0f, 360f)
                                                syncFromHsv()
                                            }
                                        }
                                        .pointerInput(Unit) {
                                            detectDragGestures { change, _ ->
                                                change.consume()
                                                hue = ((change.position.y / size.height) * 360f).coerceIn(0f, 360f)
                                                syncFromHsv()
                                            }
                                        }
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val hueStops = listOf(
                                            Color.Red,
                                            Color.Yellow,
                                            Color.Green,
                                            Color.Cyan,
                                            Color.Blue,
                                            Color.Magenta,
                                            Color.Red
                                        )
                                        drawRect(Brush.verticalGradient(hueStops))
                                        val yPos = (hue / 360f) * size.height
                                        drawCircle(
                                            color = Color.Black,
                                            radius = 9f,
                                            center = Offset(size.width / 2f, yPos),
                                            style = Stroke(width = 3.2f)
                                        )
                                        drawCircle(
                                            color = Color.White,
                                            radius = 7.5f,
                                            center = Offset(size.width / 2f, yPos),
                                            style = Stroke(width = 2.2f)
                                        )
                                    }
                                }
                            }

                            // Hex + Eyedropper + Favourite ★ Toggle
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(workingColor)
                                        .border(1.2.dp, Color.White.copy(alpha = 0.55f), RoundedCornerShape(9.dp))
                                )
                                // Sleek Circular Eyedropper Button
                                Surface(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .testTag("color_picker_eyedropper_button")
                                        .clickable {
                                            EyedropperController.isActive = true
                                            onActivateEyedropper()
                                        },
                                    shape = CircleShape,
                                    color = DeepIndigo,
                                    border = BorderStroke(1.2.dp, CyanSpark.copy(alpha = 0.65f))
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Rounded.Colorize,
                                            contentDescription = "Sample color from screen",
                                            tint = CyanSpark,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(34.dp),
                                    shape = RoundedCornerShape(9.dp),
                                    color = DeepIndigo,
                                    border = BorderStroke(1.dp, IndigoBorder)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = 10.dp),
                                        contentAlignment = Alignment.CenterStart
                                    ) {
                                        BasicTextField(
                                            value = hexDraft,
                                            onValueChange = { raw ->
                                                hexDraft = raw.take(7)
                                                val clean = raw.removePrefix("#")
                                                if (clean.length == 6) {
                                                    clean.toLongOrNull(16)?.let { rgb ->
                                                        val a = ((alphaFraction * 255).roundToInt().coerceIn(0, 255).toLong() shl 24)
                                                        applyPresetColor(a or rgb)
                                                    }
                                                }
                                            },
                                            singleLine = true,
                                            textStyle = LocalTextStyle.current.copy(
                                                color = Color.White,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }
                                }
                                Surface(
                                    modifier = Modifier
                                        .height(34.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .testTag("color_picker_fav_toggle")
                                        .clickable { onToggleFavourite(workingArgb) },
                                    shape = RoundedCornerShape(9.dp),
                                    color = if (isFav) AmberHighlighter.copy(alpha = 0.20f) else DeepIndigo,
                                    border = BorderStroke(1.dp, if (isFav) AmberHighlighter else IndigoBorder)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                            contentDescription = if (isFav) "Remove Favourite" else "Save Favourite",
                                            tint = if (isFav) AmberHighlighter else Color.White.copy(alpha = 0.78f),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (isFav) "Saved" else "Save",
                                            color = Color.White,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            // Recently Used Swatches
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Recent",
                                        color = Color.White.copy(alpha = 0.75f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (recentColors.isNotEmpty()) {
                                        Text(
                                            text = "Clear",
                                            color = RosePdf,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.clickable { onClearRecent() }
                                        )
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    recentColors.take(8).forEach { argb ->
                                        val sel = argb == workingArgb
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color(argb))
                                                .border(
                                                    width = if (sel) 2.dp else 1.dp,
                                                    color = if (sel) Color.White else Color.White.copy(alpha = 0.35f),
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    applyPresetColor(argb)
                                                    onSelectColor(argb)
                                                }
                                        )
                                    }
                                }
                            }

                            // My Favourites Swatches
                            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Favourites (${favouriteColors.size})",
                                        color = Color.White.copy(alpha = 0.75f),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    favouriteColors.take(7).forEach { argb ->
                                        val sel = argb == workingArgb
                                        Box(
                                            modifier = Modifier
                                                .size(24.dp)
                                                .clip(CircleShape)
                                                .background(Color(argb))
                                                .border(
                                                    width = if (sel) 2.dp else 1.dp,
                                                    color = if (sel) Color.White else Color.White.copy(alpha = 0.35f),
                                                    shape = CircleShape
                                                )
                                                .clickable {
                                                    applyPresetColor(argb)
                                                    onSelectColor(argb)
                                                }
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(DeepIndigo)
                                            .border(1.dp, SoftViolet, CircleShape)
                                            .clickable { onToggleFavourite(workingArgb) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Save current colour", tint = Color.White, modifier = Modifier.size(14.dp))
                                    }
                                }
                            }
                        }
                    }

                    ChromaticStudioTab.COLOUR_SETS -> {
                        // Strictly NO category filter chips, NO "Explore More Collections", NO pagination.
                        // Full 18 curated collections discovered smoothly by vertical scrolling.
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("colour_sets_list"),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(CuratedColourCollections.all18, key = { it.id }) { collection ->
                                ColourCollectionCard(
                                    collection = collection,
                                    isActiveSet = activeCollectionId == collection.id,
                                    isFavourite = collection.id in favouriteCollectionIds,
                                    selectedColorArgb = workingArgb,
                                    onToggleFavourite = { onToggleFavouriteCollection(collection.id) },
                                    onSelectCollection = {
                                        activeCollectionId = collection.id
                                        val leadColor = collection.colors.firstOrNull() ?: workingArgb
                                        applyPresetColor(leadColor)
                                        onSelectCollection(collection.id, collection.colors, leadColor)
                                    },
                                    onSelectSwatch = { swatch ->
                                        activeCollectionId = collection.id
                                        applyPresetColor(swatch)
                                        onSelectCollection(collection.id, collection.colors, swatch)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Footer Apply Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(26.dp)
                        .clip(CircleShape)
                        .background(workingColor)
                        .border(1.2.dp, Color.White, CircleShape)
                )
                Text(
                    text = hexString,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                TextButton(
                    onClick = onDismiss,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Close", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                }
                Button(
                    onClick = {
                        onSelectColor(workingArgb)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricViolet),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier
                        .height(36.dp)
                        .testTag("color_picker_apply_button")
                ) {
                    Text("Apply", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ChromaticTabButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    tag: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(8.dp))
            .testTag(tag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) ElectricViolet else Color.Transparent
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
fun ColourCollectionCard(
    collection: ColourCollection,
    isActiveSet: Boolean,
    isFavourite: Boolean,
    selectedColorArgb: Long,
    onToggleFavourite: () -> Unit,
    onSelectCollection: () -> Unit,
    onSelectSwatch: (Long) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .testTag("colour_set_card_${collection.id}")
            .clickable(onClick = onSelectCollection),
        shape = RoundedCornerShape(12.dp),
        color = if (isActiveSet) Color(0xFF1F1D3D) else DeepIndigo.copy(alpha = 0.85f),
        border = BorderStroke(
            width = if (isActiveSet) 1.5.dp else 1.dp,
            color = if (isActiveSet) CyanSpark else IndigoBorder
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ColourSetIllustration(
                kind = collection.illustration,
                colors = collection.colors,
                modifier = Modifier
                    .width(52.dp)
                    .height(40.dp)
                    .clip(RoundedCornerShape(9.dp))
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = collection.name,
                    color = Color.White,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    collection.colors.take(5).forEachIndexed { idx, swatchArgb ->
                        val isSwatchSelected = swatchArgb == selectedColorArgb
                        Box(
                            modifier = Modifier
                                .size(17.dp)
                                .clip(CircleShape)
                                .background(Color(swatchArgb))
                                .border(
                                    width = if (isSwatchSelected) 2.dp else 1.dp,
                                    color = if (isSwatchSelected) Color.White else Color.White.copy(alpha = 0.35f),
                                    shape = CircleShape
                                )
                                .testTag("colour_set_swatch_${collection.id}_$idx")
                                .clickable { onSelectSwatch(swatchArgb) }
                        )
                    }
                }
            }

            IconButton(
                onClick = onToggleFavourite,
                modifier = Modifier
                    .size(26.dp)
                    .testTag("colour_set_fav_${collection.id}")
            ) {
                Icon(
                    imageVector = if (isFavourite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = if (isFavourite) "Unfavourite ${collection.name}" else "Favourite ${collection.name}",
                    tint = if (isFavourite) AmberHighlighter else Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
private fun ColourSetIllustration(
    kind: ColourIllustrationKind,
    colors: List<Long>,
    modifier: Modifier = Modifier
) {
    val c0 = Color(colors.getOrElse(0) { 0xFF3B82F6L })
    val c1 = Color(colors.getOrElse(1) { 0xFF60A5FAL })
    val c2 = Color(colors.getOrElse(2) { 0xFF93C5FDL })
    val c3 = Color(colors.getOrElse(3) { 0xFFDBEAFEL })
    val c4 = Color(colors.getOrElse(4) { 0xFFF8FAFFL })

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        drawRect(Brush.linearGradient(listOf(c0, c1, c2)))

        when (kind) {
            ColourIllustrationKind.CLOUDS_SUNLIGHT -> {
                drawCircle(c4.copy(alpha = 0.85f), radius = h * 0.24f, center = Offset(w * 0.72f, h * 0.28f))
                drawCircle(Color.White.copy(alpha = 0.9f), radius = h * 0.28f, center = Offset(w * 0.30f, h * 0.68f))
                drawCircle(Color.White.copy(alpha = 0.9f), radius = h * 0.32f, center = Offset(w * 0.52f, h * 0.64f))
                drawCircle(c3.copy(alpha = 0.85f), radius = h * 0.24f, center = Offset(w * 0.74f, h * 0.72f))
            }
            ColourIllustrationKind.FOREST_LEAVES -> {
                val p = Path().apply {
                    moveTo(w * 0.1f, h)
                    quadraticTo(w * 0.38f, h * 0.25f, w * 0.95f, h * 0.15f)
                    quadraticTo(w * 0.68f, h * 0.85f, w * 0.1f, h)
                    close()
                }
                drawPath(p, c3.copy(alpha = 0.85f))
                drawLine(c4, Offset(w * 0.15f, h * 0.9f), Offset(w * 0.82f, h * 0.24f), strokeWidth = 2.4f)
            }
            ColourIllustrationKind.SUNSET_HORIZON -> {
                drawCircle(c3, radius = h * 0.28f, center = Offset(w * 0.5f, h * 0.52f))
                drawRect(c0.copy(alpha = 0.75f), topLeft = Offset(0f, h * 0.64f), size = Size(w, h * 0.36f))
                drawLine(c4, Offset(w * 0.18f, h * 0.74f), Offset(w * 0.82f, h * 0.74f), strokeWidth = 2.2f)
            }
            ColourIllustrationKind.OCEAN_WAVES -> {
                val wave = Path().apply {
                    moveTo(0f, h * 0.62f)
                    quadraticTo(w * 0.25f, h * 0.34f, w * 0.5f, h * 0.58f)
                    quadraticTo(w * 0.75f, h * 0.82f, w, h * 0.45f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(wave, c4.copy(alpha = 0.78f))
            }
            ColourIllustrationKind.LAVENDER_PETALS -> {
                for (i in 0 until 5) {
                    val a = i * (2 * PI / 5)
                    drawCircle(
                        color = c3.copy(alpha = 0.8f),
                        radius = h * 0.20f,
                        center = Offset(w * 0.5f + cos(a).toFloat() * h * 0.22f, h * 0.5f + sin(a).toFloat() * h * 0.22f)
                    )
                }
                drawCircle(c4, radius = h * 0.12f, center = Offset(w * 0.5f, h * 0.5f))
            }
            ColourIllustrationKind.ZEN_MOUNTAINS -> {
                val m1 = Path().apply {
                    moveTo(0f, h)
                    lineTo(w * 0.35f, h * 0.32f)
                    lineTo(w * 0.72f, h)
                    close()
                }
                val m2 = Path().apply {
                    moveTo(w * 0.32f, h)
                    lineTo(w * 0.68f, h * 0.24f)
                    lineTo(w, h)
                    close()
                }
                drawPath(m1, c0.copy(alpha = 0.82f))
                drawPath(m2, c3.copy(alpha = 0.88f))
            }
            ColourIllustrationKind.ROYAL_CROWN_ORB -> {
                drawCircle(c3.copy(alpha = 0.85f), radius = h * 0.30f, center = Offset(w * 0.5f, h * 0.5f))
                drawCircle(c4, radius = h * 0.16f, center = Offset(w * 0.5f, h * 0.5f))
            }
            ColourIllustrationKind.PEACH_CITRUS -> {
                drawCircle(c4, radius = h * 0.34f, center = Offset(w * 0.5f, h * 0.52f))
                for (i in 0 until 6) {
                    val a = i * PI / 3
                    drawLine(
                        c0,
                        Offset(w * 0.5f, h * 0.52f),
                        Offset(w * 0.5f + cos(a).toFloat() * h * 0.30f, h * 0.52f + sin(a).toFloat() * h * 0.30f),
                        strokeWidth = 2f
                    )
                }
            }
            ColourIllustrationKind.SAGE_BOTANICAL -> {
                drawLine(c4, Offset(w * 0.25f, h * 0.85f), Offset(w * 0.75f, h * 0.20f), strokeWidth = 3f)
                drawOval(c3, topLeft = Offset(w * 0.24f, h * 0.30f), size = Size(w * 0.22f, h * 0.34f))
                drawOval(c4, topLeft = Offset(w * 0.50f, h * 0.42f), size = Size(w * 0.24f, h * 0.32f))
            }
            ColourIllustrationKind.ARCTIC_ICEBERG -> {
                val berg = Path().apply {
                    moveTo(w * 0.18f, h * 0.72f)
                    lineTo(w * 0.44f, h * 0.18f)
                    lineTo(w * 0.62f, h * 0.42f)
                    lineTo(w * 0.84f, h * 0.72f)
                    close()
                }
                drawPath(berg, c4.copy(alpha = 0.92f))
                drawRect(c0.copy(alpha = 0.55f), topLeft = Offset(0f, h * 0.72f), size = Size(w, h * 0.28f))
            }
            ColourIllustrationKind.EARTH_CANYON -> {
                drawRoundRect(c3.copy(alpha = 0.75f), topLeft = Offset(0f, h * 0.45f), size = Size(w * 0.65f, h * 0.55f), cornerRadius = CornerRadius(12f, 12f))
                drawRoundRect(c0.copy(alpha = 0.85f), topLeft = Offset(w * 0.36f, h * 0.60f), size = Size(w * 0.64f, h * 0.40f), cornerRadius = CornerRadius(12f, 12f))
            }
            ColourIllustrationKind.ROSE_CRYSTAL -> {
                val crystal = Path().apply {
                    moveTo(w * 0.5f, h * 0.12f)
                    lineTo(w * 0.74f, h * 0.50f)
                    lineTo(w * 0.5f, h * 0.88f)
                    lineTo(w * 0.26f, h * 0.50f)
                    close()
                }
                drawPath(crystal, c4.copy(alpha = 0.85f))
                drawPath(crystal, c0, style = Stroke(width = 2f))
            }
            ColourIllustrationKind.STUDY_CAP -> {
                val cap = Path().apply {
                    moveTo(w * 0.5f, h * 0.22f)
                    lineTo(w * 0.80f, h * 0.46f)
                    lineTo(w * 0.5f, h * 0.66f)
                    lineTo(w * 0.20f, h * 0.46f)
                    close()
                }
                drawPath(cap, Color.White.copy(alpha = 0.92f))
                drawLine(c2, Offset(w * 0.76f, h * 0.48f), Offset(w * 0.76f, h * 0.80f), strokeWidth = 2.6f)
            }
            ColourIllustrationKind.ATOM_ORBIT -> {
                drawCircle(c4, radius = h * 0.12f, center = Offset(w * 0.5f, h * 0.5f))
                drawOval(c4.copy(alpha = 0.8f), topLeft = Offset(w * 0.18f, h * 0.26f), size = Size(w * 0.64f, h * 0.48f), style = Stroke(2.2f))
                drawOval(c3.copy(alpha = 0.8f), topLeft = Offset(w * 0.30f, h * 0.12f), size = Size(w * 0.40f, h * 0.76f), style = Stroke(2.2f))
            }
            ColourIllustrationKind.MIDNIGHT_MOON -> {
                drawCircle(c4, radius = h * 0.26f, center = Offset(w * 0.54f, h * 0.46f))
                drawCircle(c0, radius = h * 0.22f, center = Offset(w * 0.64f, h * 0.38f))
                drawCircle(Color.White, radius = 2.5f, center = Offset(w * 0.22f, h * 0.24f))
                drawCircle(Color.White, radius = 2f, center = Offset(w * 0.80f, h * 0.70f))
            }
            ColourIllustrationKind.MONOCHROME_ARCH -> {
                drawRoundRect(c4, topLeft = Offset(w * 0.24f, h * 0.22f), size = Size(w * 0.52f, h * 0.78f), cornerRadius = CornerRadius(24f, 24f))
                drawRoundRect(c0, topLeft = Offset(w * 0.36f, h * 0.42f), size = Size(w * 0.28f, h * 0.58f), cornerRadius = CornerRadius(14f, 14f))
            }
            ColourIllustrationKind.GOLDEN_RAYS -> {
                drawCircle(c4, radius = h * 0.25f, center = Offset(w * 0.5f, h * 0.5f))
                for (i in 0 until 8) {
                    val a = i * PI / 4
                    drawLine(
                        c4.copy(alpha = 0.8f),
                        Offset(w * 0.5f + cos(a).toFloat() * h * 0.30f, h * 0.5f + sin(a).toFloat() * h * 0.30f),
                        Offset(w * 0.5f + cos(a).toFloat() * h * 0.44f, h * 0.5f + sin(a).toFloat() * h * 0.44f),
                        strokeWidth = 2f
                    )
                }
            }
            ColourIllustrationKind.NEON_GRID -> {
                drawLine(c4, Offset(w * 0.1f, h * 0.75f), Offset(w * 0.9f, h * 0.75f), strokeWidth = 2f)
                drawLine(c3, Offset(w * 0.2f, h * 0.45f), Offset(w * 0.8f, h * 0.45f), strokeWidth = 2f)
                drawCircle(Color.White, radius = h * 0.16f, center = Offset(w * 0.5f, h * 0.35f))
            }
        }
    }
}
