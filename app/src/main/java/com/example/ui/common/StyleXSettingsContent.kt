package com.example.ui.common

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.WorkspaceSettingsState
import com.example.data.model.*
import com.example.ui.theme.*

enum class SettingsTabSection(val label: String, val icon: ImageVector) {
    THEME("Theme settings", Icons.Rounded.Palette),
    STYLUS("Stylus settings", Icons.Rounded.Edit),
    GESTURE("Gesture settings", Icons.Rounded.TouchApp),
    GENERAL("General", Icons.Rounded.Tune)
}

@Composable
fun StyleXSettingsBody(
    settings: WorkspaceSettingsState,
    onSelectTheme: (AppThemeMode) -> Unit,
    onSelectDefaultInputMode: (InputMode) -> Unit,
    onSelectDefaultTemplate: (PaperTemplate) -> Unit,
    onSetPressureSensitivity: (Boolean) -> Unit,
    onSetPalmRejection: (Boolean) -> Unit,
    onSetTwoFingerTap: (GestureAction) -> Unit,
    onSetThreeFingerTap: (GestureAction) -> Unit,
    onSetDoubleTap: (GestureAction) -> Unit,
    onSetStylusDoubleClick: (StylusButtonAction) -> Unit,
    onSetStylusHold: (StylusButtonAction) -> Unit,
    onSetStylusPrimary: (StylusButtonAction) -> Unit,
    onSetStylusSqueeze: (StylusButtonAction) -> Unit,
    onSetAutoHideToolbar: ((Boolean) -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    var activeSection by remember { mutableStateOf(SettingsTabSection.THEME) }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Section Selector Chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SettingsTabSection.entries.forEach { sec ->
                val selected = activeSection == sec
                Surface(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .testTag("settings_tab_${sec.name.lowercase()}")
                        .clickable { activeSection = sec },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) ElectricViolet else DeepIndigo,
                    border = BorderStroke(1.dp, if (selected) VioletGlow else IndigoBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(sec.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Text(
                            text = sec.label,
                            color = Color.White,
                            fontSize = 11.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 310.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            when (activeSection) {
                SettingsTabSection.THEME -> {
                    Text(
                        text = "Display Theme",
                        color = SoftViolet,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    AppThemeMode.entries.forEach { mode ->
                        val selected = settings.themeMode == mode
                        val previewColors = when (mode) {
                            AppThemeMode.NAVY_VIOLET -> listOf(MidnightNavy, ElectricViolet)
                            AppThemeMode.DARK -> listOf(Color(0xFF0C0E13), Color(0xFF374151))
                            AppThemeMode.LIGHT -> listOf(Color(0xFFF6F7FB), Color(0xFF7C3AED))
                        }
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .testTag("theme_option_${mode.name.lowercase()}")
                                .clickable { onSelectTheme(mode) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) ElectricViolet.copy(alpha = 0.25f) else DeepIndigo,
                            border = BorderStroke(1.dp, if (selected) ElectricViolet else IndigoBorder)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    previewColors.forEach { swatch ->
                                        Box(
                                            modifier = Modifier
                                                .size(18.dp)
                                                .clip(CircleShape)
                                                .background(swatch)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(12.dp))
                                Text(
                                    text = mode.label,
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = "Selected", tint = CyanSpark, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }

                SettingsTabSection.STYLUS -> {
                    SettingsToggleRow(
                        title = "Pressure Sensitivity",
                        subtitle = "Dynamic stroke width from nib pressure",
                        checked = settings.pressureSensitivityEnabled,
                        onCheckedChange = onSetPressureSensitivity
                    )
                    StylusActionDropdownRow(
                        label = "Stylus pen (Double click)",
                        current = settings.stylusDoubleClickAction,
                        onSelect = onSetStylusDoubleClick
                    )
                    StylusActionDropdownRow(
                        label = "Button (Press and hold)",
                        current = settings.stylusHoldAction,
                        onSelect = onSetStylusHold
                    )
                    StylusActionDropdownRow(
                        label = "Primary key (Single click)",
                        current = settings.stylusPrimaryClickAction,
                        onSelect = onSetStylusPrimary
                    )
                    StylusActionDropdownRow(
                        label = "Squeeze shortcut",
                        current = settings.stylusSqueezeAction,
                        onSelect = onSetStylusSqueeze
                    )
                }

                SettingsTabSection.GESTURE -> {
                    SettingsToggleRow(
                        title = "Palm Rejection",
                        subtitle = "Prevent accidental marks from resting palm in Stylus mode",
                        checked = settings.palmRejectionEnabled,
                        onCheckedChange = onSetPalmRejection
                    )
                    GestureActionDropdownRow(
                        label = "Two-finger click",
                        current = settings.twoFingerTapAction,
                        onSelect = onSetTwoFingerTap
                    )
                    GestureActionDropdownRow(
                        label = "Three-finger click",
                        current = settings.threeFingerTapAction,
                        onSelect = onSetThreeFingerTap
                    )
                    GestureActionDropdownRow(
                        label = "Single-finger double click",
                        current = settings.singleFingerDoubleTapAction,
                        onSelect = onSetDoubleTap
                    )
                }

                SettingsTabSection.GENERAL -> {
                    Text(
                        text = "Default Input Mode",
                        color = SoftViolet,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        InputMode.entries.forEach { mode ->
                            FilterChip(
                                selected = settings.defaultInputMode == mode,
                                onClick = { onSelectDefaultInputMode(mode) },
                                label = { Text(mode.label, fontSize = 12.sp) }
                            )
                        }
                    }
                    Text(
                        text = "Default Paper Template",
                        color = SoftViolet,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PaperTemplate.studioEntries.forEach { tmpl ->
                            FilterChip(
                                selected = settings.defaultTemplate.canonical() == tmpl,
                                onClick = { onSelectDefaultTemplate(tmpl) },
                                label = { Text(tmpl.label, fontSize = 11.sp) }
                            )
                        }
                    }
                    if (onSetAutoHideToolbar != null) {
                        SettingsToggleRow(
                            title = "Auto-collapse toolbar on write",
                            subtitle = "Hide upper toolbar automatically while drawing",
                            checked = settings.autoHideToolbarOnWrite,
                            onCheckedChange = onSetAutoHideToolbar
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = DeepIndigo,
        border = BorderStroke(1.dp, IndigoBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Text(subtitle, color = Color.White.copy(alpha = 0.62f), fontSize = 11.sp)
            }
            Switch(checked = checked, onCheckedChange = onCheckedChange)
        }
    }
}

@Composable
private fun StylusActionDropdownRow(
    label: String,
    current: StylusButtonAction,
    onSelect: (StylusButtonAction) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { expanded = true },
            shape = RoundedCornerShape(12.dp),
            color = DeepIndigo,
            border = BorderStroke(1.dp, IndigoBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Text(current.label, color = CyanSpark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            StylusButtonAction.entries.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label) },
                    trailingIcon = {
                        if (action == current) Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        expanded = false
                        onSelect(action)
                    }
                )
            }
        }
    }
}

@Composable
private fun GestureActionDropdownRow(
    label: String,
    current: GestureAction,
    onSelect: (GestureAction) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { expanded = true },
            shape = RoundedCornerShape(12.dp),
            color = DeepIndigo,
            border = BorderStroke(1.dp, IndigoBorder)
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                Text(current.label, color = CyanSpark, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(16.dp))
            }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            GestureAction.entries.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.label) },
                    trailingIcon = {
                        if (action == current) Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                    },
                    onClick = {
                        expanded = false
                        onSelect(action)
                    }
                )
            }
        }
    }
}
