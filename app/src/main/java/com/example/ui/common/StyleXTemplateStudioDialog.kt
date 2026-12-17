package com.example.ui.common

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import coil.compose.AsyncImage
import com.example.data.model.*
import com.example.ui.theme.CyanSpark
import com.example.ui.theme.ElectricViolet
import com.example.ui.theme.IndigoBorder
import com.example.ui.theme.SoftViolet
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToInt

enum class TemplateStudioMode {
    CREATE_NOTE,
    WORKSPACE
}

data class TemplateStudioSelection(
    val title: String,
    val template: PaperTemplate,
    val sizePreset: PageSizePreset,
    val isLandscape: Boolean,
    val paperColorArgb: Long,
    val density: Int,
    val lineWidth: Float,
    val customTemplate: CustomTemplateEntry? = null,
    val applyToAllPages: Boolean = false,
    val setAsDefault: Boolean = false
)

private val StudioObsidianBg = Color(0xFF0F1123)
private val StudioSurfaceBg = Color(0xFF171A31)
private val StudioElevatedBg = Color(0xFF1D2140)
private val StudioViolet = Color(0xFF8B5CF6)
private val StudioCyan = Color(0xFF06B6D4)

@Composable
fun StyleXTemplateStudioDialog(
    mode: TemplateStudioMode,
    initialTitle: String = "",
    initialTemplate: PaperTemplate,
    initialSizePreset: PageSizePreset,
    initialIsLandscape: Boolean,
    initialPaperColorArgb: Long,
    initialDensity: Int,
    initialLineWidth: Float,
    savedCustomTemplates: List<CustomTemplateEntry>,
    onDismiss: () -> Unit,
    onImportCustomTemplatePdf: suspend (Uri) -> CustomTemplateEntry?,
    onImportCustomTemplateImage: suspend (Uri) -> CustomTemplateEntry?,
    onDeleteCustomTemplate: (String) -> Unit,
    onConfirm: (TemplateStudioSelection) -> Unit
) {
    val scope = rememberCoroutineScope()

    var activeTab by remember { mutableIntStateOf(0) } // 0 = Built-in, 1 = Custom
    var titleDraft by remember(initialTitle) { mutableStateOf(initialTitle) }
    var selectedTemplate by remember { mutableStateOf(initialTemplate.canonical()) }
    var selectedSize by remember { mutableStateOf(initialSizePreset.canonical()) }
    var isLandscape by remember { mutableStateOf(initialIsLandscape) }
    var selectedBgArgb by remember { mutableLongStateOf(initialPaperColorArgb) }
    var density by remember { mutableIntStateOf(initialDensity.coerceIn(1, 10)) }
    var lineWidthLevel by remember { mutableIntStateOf(templateLineLevelFromWidth(initialLineWidth)) }
    var selectedCustomTemplate by remember { mutableStateOf<CustomTemplateEntry?>(null) }

    var showSizePopover by remember { mutableStateOf(false) }
    var showApplyMenu by remember { mutableStateOf(false) }
    var setAsDefault by remember { mutableStateOf(false) }
    var showCustomImportMenu by remember { mutableStateOf(savedCustomTemplates.isEmpty()) }
    var isImportingCustom by remember { mutableStateOf(false) }

    var expandedBasic by remember { mutableStateOf(true) }
    var expandedEducation by remember { mutableStateOf(true) }
    var expandedMusic by remember { mutableStateOf(true) }

    val resolvedLineWidth = remember(lineWidthLevel) { templateLineWidthFromLevel(lineWidthLevel) }

    val customPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isImportingCustom = true
                val imported = onImportCustomTemplatePdf(uri)
                isImportingCustom = false
                if (imported != null) {
                    selectedCustomTemplate = imported
                    showCustomImportMenu = false
                }
            }
        }
    }

    val customImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isImportingCustom = true
                val imported = onImportCustomTemplateImage(uri)
                isImportingCustom = false
                if (imported != null) {
                    selectedCustomTemplate = imported
                    showCustomImportMenu = false
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .widthIn(max = 560.dp)
                .heightIn(min = 420.dp, max = 740.dp)
                .testTag("stylex_template_studio_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = StudioObsidianBg,
            border = BorderStroke(1.2.dp, Color(0xFF2E3468)),
            shadowElevation = 20.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    // 1. Top Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "StyleX Template Studio",
                            color = Color.White,
                            fontSize = 19.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Surface(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .testTag("template_studio_close")
                                .clickable(onClick = onDismiss),
                            shape = CircleShape,
                            color = StudioElevatedBg,
                            border = BorderStroke(1.dp, Color(0xFF39417A))
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Close Template Studio",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    if (mode == TemplateStudioMode.CREATE_NOTE) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = titleDraft,
                            onValueChange = { titleDraft = it },
                            placeholder = {
                                Text(
                                    text = "Notebook Title (default: ${selectedTemplate.label} Notebook)",
                                    color = Color.White.copy(alpha = 0.45f),
                                    fontSize = 13.sp
                                )
                            },
                            singleLine = true,
                            textStyle = LocalTextStyle.current.copy(color = Color.White, fontSize = 14.sp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedContainerColor = StudioSurfaceBg,
                                unfocusedContainerColor = StudioSurfaceBg,
                                focusedBorderColor = StudioViolet,
                                unfocusedBorderColor = IndigoBorder,
                                cursorColor = StudioCyan
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("studio_notebook_title_input")
                        )
                    }

                    Spacer(Modifier.height(12.dp))

                    // 2. Segmented Switcher (Built-in | Custom) + Size Selector Pill
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Surface(
                            shape = RoundedCornerShape(22.dp),
                            color = StudioSurfaceBg,
                            border = BorderStroke(1.dp, IndigoBorder)
                        ) {
                            Row(modifier = Modifier.padding(3.dp)) {
                                val builtInSel = activeTab == 0
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(18.dp))
                                        .then(
                                            if (builtInSel) {
                                                Modifier.background(
                                                    Brush.horizontalGradient(listOf(StudioViolet, ElectricViolet))
                                                )
                                            } else Modifier
                                        )
                                        .testTag("studio_tab_builtin")
                                        .clickable {
                                            activeTab = 0
                                            selectedCustomTemplate = null
                                        }
                                        .padding(horizontal = 16.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Built-in",
                                        color = if (builtInSel) Color.White else Color.White.copy(alpha = 0.65f),
                                        fontSize = 12.5.sp,
                                        fontWeight = if (builtInSel) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }

                                val customSel = activeTab == 1
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(18.dp))
                                        .then(
                                            if (customSel) {
                                                Modifier.background(
                                                    Brush.horizontalGradient(listOf(StudioViolet, ElectricViolet))
                                                )
                                            } else Modifier
                                        )
                                        .testTag("studio_tab_custom")
                                        .clickable { activeTab = 1 }
                                        .padding(horizontal = 16.dp, vertical = 7.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "Custom",
                                        color = if (customSel) Color.White else Color.White.copy(alpha = 0.65f),
                                        fontSize = 12.5.sp,
                                        fontWeight = if (customSel) FontWeight.SemiBold else FontWeight.Medium
                                    )
                                }
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .testTag("studio_size_selector")
                                .clickable { showSizePopover = !showSizePopover },
                            shape = RoundedCornerShape(20.dp),
                            color = StudioSurfaceBg,
                            border = BorderStroke(
                                width = 1.dp,
                                color = if (showSizePopover) StudioViolet else Color(0xFF39417A)
                            )
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Size: ${selectedSize.label} (${selectedSize.dimensionLabel(isLandscape)})",
                                    color = Color.White.copy(alpha = 0.92f),
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1
                                )
                                Icon(
                                    imageVector = Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = "Select page size",
                                    tint = Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))

                    // 3. Scrollable Main Area
                    Box(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .fillMaxWidth()
                    ) {
                        if (activeTab == 0) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState()),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Paper Color Swatches (6 options)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    TemplateStudioPaperTints.forEach { tint ->
                                        val isSelected = selectedBgArgb == tint.argb
                                        Column(
                                            modifier = Modifier
                                                .weight(1f)
                                                .clip(RoundedCornerShape(10.dp))
                                                .testTag("template_bg_${tint.label.lowercase().replace(" ", "_")}")
                                                .clickable { selectedBgArgb = tint.argb }
                                                .padding(vertical = 2.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(42.dp)
                                                    .clip(CircleShape)
                                                    .then(
                                                        if (isSelected) {
                                                            Modifier
                                                                .border(2.5.dp, StudioViolet, CircleShape)
                                                                .padding(3.dp)
                                                        } else {
                                                            Modifier.padding(2.dp)
                                                        }
                                                    )
                                                    .clip(CircleShape)
                                                    .background(Color(tint.argb))
                                                    .border(
                                                        width = 1.dp,
                                                        color = if (isSelected) Color.White.copy(alpha = 0.55f) else Color(0xFF475569),
                                                        shape = CircleShape
                                                    )
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            Text(
                                                text = tint.label,
                                                color = if (isSelected) Color.White else Color.White.copy(alpha = 0.72f),
                                                fontSize = 9.5.sp,
                                                lineHeight = 11.sp,
                                                textAlign = TextAlign.Center,
                                                maxLines = 2
                                            )
                                        }
                                    }
                                }

                                // Density Stepped Slider (1 to 10)
                                StudioSteppedSlider(
                                    label = "Density: $density",
                                    value = density,
                                    sliderTag = "studio_density_slider",
                                    onValueChange = { density = it }
                                )

                                // Line Width Stepped Slider (1 to 10)
                                StudioSteppedSlider(
                                    label = "Line Width: $lineWidthLevel",
                                    value = lineWidthLevel,
                                    sliderTag = "studio_linewidth_slider",
                                    onValueChange = { lineWidthLevel = it }
                                )

                                // 3 Collapsible Template Categories (4-Column Grid)
                                TemplateCategorySection(
                                    category = TemplateCategory.BASIC,
                                    expanded = expandedBasic,
                                    onToggleExpand = { expandedBasic = !expandedBasic },
                                    selectedTemplate = selectedTemplate,
                                    paperColorArgb = selectedBgArgb,
                                    density = density,
                                    lineWidth = resolvedLineWidth,
                                    onSelectTemplate = { selectedTemplate = it }
                                )

                                TemplateCategorySection(
                                    category = TemplateCategory.EDUCATION,
                                    expanded = expandedEducation,
                                    onToggleExpand = { expandedEducation = !expandedEducation },
                                    selectedTemplate = selectedTemplate,
                                    paperColorArgb = selectedBgArgb,
                                    density = density,
                                    lineWidth = resolvedLineWidth,
                                    onSelectTemplate = { selectedTemplate = it }
                                )

                                TemplateCategorySection(
                                    category = TemplateCategory.MUSIC,
                                    expanded = expandedMusic,
                                    onToggleExpand = { expandedMusic = !expandedMusic },
                                    selectedTemplate = selectedTemplate,
                                    paperColorArgb = selectedBgArgb,
                                    density = density,
                                    lineWidth = resolvedLineWidth,
                                    onSelectTemplate = { selectedTemplate = it }
                                )

                                Spacer(Modifier.height(4.dp))
                            }
                        } else {
                            // Custom Templates Tab
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(vertical = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(176.dp)
                                        .height(114.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(StudioSurfaceBg.copy(alpha = 0.85f))
                                        .drawBehind {
                                            drawRoundRect(
                                                color = StudioViolet.copy(alpha = 0.78f),
                                                cornerRadius = CornerRadius(14.dp.toPx(), 14.dp.toPx()),
                                                style = Stroke(
                                                    width = 1.6.dp.toPx(),
                                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f), 0f)
                                                )
                                            )
                                        }
                                        .testTag("studio_import_custom_card")
                                        .clickable { showCustomImportMenu = !showCustomImportMenu },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Add,
                                            contentDescription = "Import Custom Template",
                                            tint = SoftViolet,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Text(
                                            text = "Import Custom\nTemplate",
                                            color = Color.White,
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Medium,
                                            textAlign = TextAlign.Center,
                                            lineHeight = 16.sp
                                        )
                                    }
                                }

                                AnimatedVisibility(visible = showCustomImportMenu) {
                                    Surface(
                                        modifier = Modifier
                                            .padding(top = 10.dp)
                                            .width(176.dp)
                                            .testTag("studio_custom_import_menu"),
                                        shape = RoundedCornerShape(14.dp),
                                        color = StudioElevatedBg,
                                        border = BorderStroke(1.dp, Color(0xFF39417A)),
                                        shadowElevation = 8.dp
                                    ) {
                                        Column {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("studio_custom_import_pdf")
                                                    .clickable {
                                                        customPdfLauncher.launch(arrayOf("application/pdf"))
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.PictureAsPdf,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "Import PDF",
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            HorizontalDivider(color = IndigoBorder)
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .defaultMinSize(minHeight = 48.dp)
                                                    .testTag("studio_custom_import_image")
                                                    .clickable {
                                                        customImageLauncher.launch(
                                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                        )
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Image,
                                                    contentDescription = null,
                                                    tint = Color.White,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = "Import Images",
                                                    color = Color.White,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                    }
                                }

                                if (isImportingCustom) {
                                    Spacer(Modifier.height(10.dp))
                                    LinearProgressIndicator(
                                        modifier = Modifier.width(176.dp),
                                        color = StudioCyan,
                                        trackColor = StudioSurfaceBg
                                    )
                                }

                                if (savedCustomTemplates.isNotEmpty()) {
                                    Spacer(Modifier.height(14.dp))
                                    Text(
                                        text = "Saved Custom Templates",
                                        color = SoftViolet,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    savedCustomTemplates.chunked(3).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(bottom = 10.dp),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            rowItems.forEach { entry ->
                                                val isSel = selectedCustomTemplate?.id == entry.id
                                                Column(
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { selectedCustomTemplate = entry },
                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .aspectRatio(0.78f)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(Color.White)
                                                            .border(
                                                                width = if (isSel) 2.2.dp else 1.dp,
                                                                color = if (isSel) StudioCyan else IndigoBorder,
                                                                shape = RoundedCornerShape(8.dp)
                                                            )
                                                    ) {
                                                        if (File(entry.previewImagePath).exists()) {
                                                            AsyncImage(
                                                                model = File(entry.previewImagePath),
                                                                contentDescription = entry.name,
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxSize()
                                                            )
                                                        }
                                                        IconButton(
                                                            onClick = {
                                                                if (selectedCustomTemplate?.id == entry.id) {
                                                                    selectedCustomTemplate = null
                                                                }
                                                                onDeleteCustomTemplate(entry.id)
                                                            },
                                                            modifier = Modifier
                                                                .align(Alignment.TopEnd)
                                                                .size(22.dp)
                                                                .padding(2.dp)
                                                                .clip(CircleShape)
                                                                .background(StudioObsidianBg.copy(alpha = 0.78f))
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Rounded.Close,
                                                                contentDescription = "Delete custom template",
                                                                tint = Color.White,
                                                                modifier = Modifier.size(12.dp)
                                                            )
                                                        }
                                                    }
                                                    Spacer(Modifier.height(4.dp))
                                                    Text(
                                                        text = entry.name,
                                                        color = if (isSel) StudioCyan else Color.White.copy(alpha = 0.85f),
                                                        fontSize = 10.sp,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            repeat(3 - rowItems.size) {
                                                Spacer(Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Floating Page Size & Orientation Popover anchored TopEnd inside Studio body
                        if (showSizePopover) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zIndex(9f)
                                    .clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) { showSizePopover = false }
                            )
                            Surface(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .zIndex(10f)
                                    .widthIn(min = 276.dp, max = 310.dp)
                                    .testTag("studio_size_popover"),
                                shape = RoundedCornerShape(16.dp),
                                color = StudioSurfaceBg,
                                border = BorderStroke(1.2.dp, Color(0xFF454C86)),
                                shadowElevation = 16.dp
                            ) {
                                Row(
                                    modifier = Modifier
                                        .verticalScroll(rememberScrollState())
                                        .padding(10.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Left: Live aspect ratio preview + Portrait / Horizontal Landscape toggle
                                    Column(
                                        modifier = Modifier.width(102.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(74.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(StudioObsidianBg.copy(alpha = 0.65f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            val previewRatio = selectedSize.effectiveAspectRatio(isLandscape)
                                            val cardMod = if (previewRatio >= 1f) {
                                                Modifier
                                                    .fillMaxWidth(0.84f)
                                                    .aspectRatio(previewRatio)
                                            } else {
                                                Modifier
                                                    .fillMaxHeight(0.84f)
                                                    .aspectRatio(previewRatio)
                                            }
                                            Surface(
                                                modifier = cardMod,
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(selectedBgArgb),
                                                border = BorderStroke(1.dp, SoftViolet.copy(alpha = 0.55f))
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(
                                                        imageVector = Icons.Rounded.Link,
                                                        contentDescription = null,
                                                        tint = if (isPaperColorDark(selectedBgArgb)) Color.White else StudioObsidianBg,
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }

                                        OrientationButton(
                                            icon = Icons.Rounded.StayCurrentPortrait,
                                            label = "Portrait",
                                            selected = !isLandscape,
                                            tag = "studio_orient_portrait",
                                            onClick = { isLandscape = false }
                                        )
                                        OrientationButton(
                                            icon = Icons.Rounded.StayCurrentLandscape,
                                            label = "Horizontal\nLandscape",
                                            selected = isLandscape,
                                            tag = "studio_orient_landscape",
                                            onClick = { isLandscape = true }
                                        )
                                    }

                                    // Vertical divider
                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(190.dp)
                                            .background(IndigoBorder)
                                    )

                                    // Right: A3, A4, A5, A6, A7 (Phone Optimized)
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        PageSizePreset.studioSizes.forEach { preset ->
                                            val isSel = selectedSize == preset
                                            Surface(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .defaultMinSize(minHeight = 34.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .testTag("studio_size_${preset.name.lowercase()}")
                                                    .clickable {
                                                        selectedSize = preset
                                                        showSizePopover = false
                                                    },
                                                shape = RoundedCornerShape(10.dp),
                                                color = if (isSel) StudioElevatedBg else Color.Transparent,
                                                border = if (isSel) BorderStroke(1.3.dp, StudioViolet) else null
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = preset.label,
                                                            color = Color.White,
                                                            fontSize = 13.sp,
                                                            fontWeight = if (isSel) FontWeight.Bold else FontWeight.Medium
                                                        )
                                                        preset.subtitle?.let { sub ->
                                                            Text(
                                                                text = "($sub)",
                                                                color = Color.White.copy(alpha = 0.6f),
                                                                fontSize = 9.5.sp,
                                                                maxLines = 1
                                                            )
                                                        }
                                                    }
                                                    if (isSel) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.Check,
                                                            contentDescription = "Selected size",
                                                            tint = StudioCyan,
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
                    }

                    Spacer(Modifier.height(10.dp))

                    // 4. Footer Split Action Button & Optional Upward Menu
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.align(Alignment.CenterEnd),
                            horizontalAlignment = Alignment.End
                        ) {
                            AnimatedVisibility(visible = showApplyMenu) {
                                Surface(
                                    modifier = Modifier
                                        .padding(bottom = 8.dp)
                                        .widthIn(min = 216.dp)
                                        .testTag("template_apply_menu"),
                                    shape = RoundedCornerShape(14.dp),
                                    color = StudioSurfaceBg,
                                    border = BorderStroke(1.dp, Color(0xFF454C86)),
                                    shadowElevation = 12.dp
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        if (mode == TemplateStudioMode.WORKSPACE) {
                                            Surface(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .defaultMinSize(minHeight = 40.dp)
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .testTag("template_apply_all")
                                                    .clickable {
                                                        showApplyMenu = false
                                                        onConfirm(
                                                            TemplateStudioSelection(
                                                                title = titleDraft,
                                                                template = selectedTemplate,
                                                                sizePreset = selectedSize,
                                                                isLandscape = isLandscape,
                                                                paperColorArgb = selectedBgArgb,
                                                                density = density,
                                                                lineWidth = resolvedLineWidth,
                                                                customTemplate = if (activeTab == 1) selectedCustomTemplate else null,
                                                                applyToAllPages = true,
                                                                setAsDefault = setAsDefault
                                                            )
                                                        )
                                                    },
                                                shape = RoundedCornerShape(10.dp),
                                                color = StudioElevatedBg,
                                                border = BorderStroke(1.dp, StudioCyan.copy(alpha = 0.7f))
                                            ) {
                                                Box(
                                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Text(
                                                        text = "Apply to all pages",
                                                        color = StudioCyan,
                                                        fontSize = 13.sp,
                                                        fontWeight = FontWeight.SemiBold
                                                    )
                                                }
                                            }
                                        }

                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .testTag("template_set_default_checkbox")
                                                .clickable { setAsDefault = !setAsDefault }
                                                .padding(horizontal = 4.dp, vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Checkbox(
                                                checked = setAsDefault,
                                                onCheckedChange = { setAsDefault = it },
                                                colors = CheckboxDefaults.colors(
                                                    checkedColor = StudioCyan,
                                                    checkmarkColor = StudioObsidianBg,
                                                    uncheckedColor = SoftViolet
                                                ),
                                                modifier = Modifier.size(20.dp)
                                            )
                                            Text(
                                                text = "Set as default template",
                                                color = Color.White,
                                                fontSize = 12.5.sp
                                            )
                                        }
                                    }
                                }
                            }

                            val primaryTag = if (mode == TemplateStudioMode.WORKSPACE) {
                                "template_apply_page"
                            } else {
                                "studio_create_open_button"
                            }
                            val primaryLabel = if (mode == TemplateStudioMode.WORKSPACE) {
                                "Apply to current page"
                            } else {
                                "Create & Open"
                            }

                            Surface(
                                shape = RoundedCornerShape(24.dp),
                                color = Color.Transparent,
                                shadowElevation = 10.dp,
                                modifier = Modifier.background(
                                    brush = Brush.horizontalGradient(listOf(StudioViolet, StudioCyan)),
                                    shape = RoundedCornerShape(24.dp)
                                )
                            ) {
                                Row(
                                    modifier = Modifier.defaultMinSize(minHeight = 44.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .testTag(primaryTag)
                                            .clickable {
                                                onConfirm(
                                                    TemplateStudioSelection(
                                                        title = titleDraft,
                                                        template = selectedTemplate,
                                                        sizePreset = selectedSize,
                                                        isLandscape = isLandscape,
                                                        paperColorArgb = selectedBgArgb,
                                                        density = density,
                                                        lineWidth = resolvedLineWidth,
                                                        customTemplate = if (activeTab == 1) selectedCustomTemplate else null,
                                                        applyToAllPages = false,
                                                        setAsDefault = setAsDefault
                                                    )
                                                )
                                            }
                                            .padding(start = 18.dp, end = 12.dp, top = 11.dp, bottom = 11.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = primaryLabel,
                                            color = Color.White,
                                            fontSize = 13.5.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }

                                    Box(
                                        modifier = Modifier
                                            .width(1.dp)
                                            .height(22.dp)
                                            .background(Color.White.copy(alpha = 0.38f))
                                    )

                                    Box(
                                        modifier = Modifier
                                            .testTag("template_apply_options_chevron")
                                            .clickable { showApplyMenu = !showApplyMenu }
                                            .padding(start = 10.dp, end = 14.dp, top = 10.dp, bottom = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = if (showApplyMenu) {
                                                Icons.Rounded.KeyboardArrowDown
                                            } else {
                                                Icons.Rounded.KeyboardArrowUp
                                            },
                                            contentDescription = "Template apply options",
                                            tint = Color.White,
                                            modifier = Modifier.size(20.dp)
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

@Composable
private fun OrientationButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .testTag(tag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(10.dp),
        color = if (selected) StudioElevatedBg else StudioObsidianBg.copy(alpha = 0.45f),
        border = BorderStroke(
            width = if (selected) 1.3.dp else 1.dp,
            color = if (selected) StudioViolet else IndigoBorder
        )
    ) {
        Column(
            modifier = Modifier.padding(vertical = 7.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) Color.White else Color.White.copy(alpha = 0.68f),
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                color = if (selected) Color.White else Color.White.copy(alpha = 0.68f),
                fontSize = 10.sp,
                lineHeight = 12.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun StudioSteppedSlider(
    label: String,
    value: Int,
    sliderTag: String,
    onValueChange: (Int) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.height(2.dp))
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            val fraction = ((value - 1).coerceIn(0, 9)) / 9f
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF232744))
            ) {
                if (fraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fraction)
                            .fillMaxHeight()
                            .background(
                                Brush.horizontalGradient(listOf(StudioCyan, StudioViolet))
                            )
                    )
                }
            }
            Slider(
                value = value.toFloat(),
                onValueChange = { onValueChange(it.roundToInt().coerceIn(1, 10)) },
                valueRange = 1f..10f,
                steps = 8,
                colors = SliderDefaults.colors(
                    thumbColor = Color.White,
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                    activeTickColor = Color.Transparent,
                    inactiveTickColor = Color.Transparent
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(28.dp)
                    .testTag(sliderTag)
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            for (stepNum in 1..10) {
                Text(
                    text = stepNum.toString(),
                    color = if (stepNum == value) StudioCyan else Color.White.copy(alpha = 0.55f),
                    fontSize = 10.5.sp,
                    fontWeight = if (stepNum == value) FontWeight.Bold else FontWeight.Normal,
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { onValueChange(stepNum) }
                        .padding(horizontal = 4.dp, vertical = 1.dp)
                )
            }
        }
    }
}

@Composable
private fun TemplateCategorySection(
    category: TemplateCategory,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    selectedTemplate: PaperTemplate,
    paperColorArgb: Long,
    density: Int,
    lineWidth: Float,
    onSelectTemplate: (PaperTemplate) -> Unit
) {
    val templates = remember(category) { PaperTemplate.forCategory(category) }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .testTag("studio_cat_${category.name.lowercase()}")
                .clickable(onClick = onToggleExpand)
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = category.label,
                color = Color.White,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowDown else Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = if (expanded) "Collapse ${category.label}" else "Expand ${category.label}",
                tint = SoftViolet,
                modifier = Modifier.size(18.dp)
            )
        }

        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier.padding(top = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                templates.chunked(4).forEach { rowTemplates ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowTemplates.forEach { tmpl ->
                            val isSelected = selectedTemplate == tmpl
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .testTag("template_opt_${tmpl.name.lowercase()}")
                                    .clickable { onSelectTemplate(tmpl) },
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1.26f)
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(Color(paperColorArgb))
                                        .border(
                                            width = if (isSelected) 2.2.dp else 1.dp,
                                            brush = if (isSelected) {
                                                Brush.linearGradient(listOf(StudioViolet, StudioCyan))
                                            } else {
                                                Brush.linearGradient(listOf(Color(0xFF333B6B), Color(0xFF333B6B)))
                                            },
                                            shape = RoundedCornerShape(7.dp)
                                        )
                                ) {
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawPaperTemplatePattern(
                                            template = tmpl,
                                            backgroundColorArgb = paperColorArgb,
                                            density = density,
                                            lineWidth = lineWidth,
                                            isThumbnail = true
                                        )
                                    }
                                    if (isSelected) {
                                        Box(
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(3.dp)
                                                .size(14.dp)
                                                .clip(CircleShape)
                                                .background(StudioCyan),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Check,
                                                contentDescription = "Selected template",
                                                tint = StudioObsidianBg,
                                                modifier = Modifier.size(10.dp)
                                            )
                                        }
                                    }
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = tmpl.label,
                                    color = if (isSelected) StudioCyan else Color.White.copy(alpha = 0.85f),
                                    fontSize = 10.sp,
                                    lineHeight = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        repeat(4 - rowTemplates.size) {
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
