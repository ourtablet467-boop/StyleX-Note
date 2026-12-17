package com.example.ui.annotation

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

/**
 * Floating More Menu panel following exact updated layout:
 * Row 1: Quick Switch | Pages | Templates
 * Row 2: Import Files | Page Margin | Settings
 * Divider
 * Upgrade to Premium Promotional Banner (LOWEST ITEM, NO Import Photo, NO About item)
 */
@Composable
fun MoreMenuPanel(
    onQuickSwitch: () -> Unit,
    onPages: () -> Unit,
    onTemplates: () -> Unit,
    onImportFiles: () -> Unit,
    onPageMargins: () -> Unit,
    onSettings: () -> Unit,
    onUpgradePremium: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .width(304.dp)
            .shadow(
                elevation = 20.dp,
                shape = RoundedCornerShape(22.dp),
                ambientColor = ElectricViolet,
                spotColor = ElectricViolet
            )
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Main).changes.forEach { it.consume() }
                    }
                }
            }
            .testTag("more_menu_panel"),
        shape = RoundedCornerShape(22.dp),
        color = MidnightNavyElevated,
        border = BorderStroke(1.dp, VioletGlow.copy(alpha = 0.45f))
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // ROW 1: Quick Switch | Pages | Templates
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MoreMenuTile(
                    icon = Icons.Rounded.Bolt,
                    label = "Quick Switch",
                    iconTint = SoftViolet,
                    tag = "more_quick_switch",
                    onClick = onQuickSwitch,
                    modifier = Modifier.weight(1f)
                )
                MoreMenuTile(
                    icon = Icons.Rounded.Layers,
                    label = "Pages",
                    iconTint = SoftViolet,
                    tag = "more_pages",
                    onClick = onPages,
                    modifier = Modifier.weight(1f)
                )
                MoreMenuTile(
                    icon = Icons.Rounded.GridView,
                    label = "Templates",
                    iconTint = SoftViolet,
                    tag = "more_templates",
                    onClick = onTemplates,
                    modifier = Modifier.weight(1f)
                )
            }

            // ROW 2: Import Files (merged PDF+Doc) | Page Margin | Settings (removed Import Photo)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MoreMenuTile(
                    icon = Icons.Rounded.UploadFile,
                    label = "Import Files",
                    iconTint = RosePdf,
                    tag = "more_import_files",
                    onClick = onImportFiles,
                    modifier = Modifier.weight(1f)
                )
                MoreMenuTile(
                    icon = Icons.Rounded.AspectRatio,
                    label = "Page Margin",
                    iconTint = CyanSpark,
                    tag = "more_page_margin",
                    onClick = onPageMargins,
                    modifier = Modifier.weight(1f)
                )
                MoreMenuTile(
                    icon = Icons.Rounded.Settings,
                    label = "Settings",
                    iconTint = SoftViolet,
                    tag = "more_settings_button",
                    onClick = onSettings,
                    modifier = Modifier.weight(1f)
                )
            }

            HorizontalDivider(color = IndigoBorder, thickness = 1.dp)

            // PREMIUM PROMOTIONAL BANNER (LOWEST SECTION IN THE MENU, NO About item)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 56.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color(0xFF4C1D95), ElectricViolet, ElectricVioletBright)
                        )
                    )
                    .testTag("more_premium_banner")
                    .clickable(onClick = onUpgradePremium)
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WorkspacePremium,
                        contentDescription = null,
                        tint = AmberHighlighter,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Upgrade to Premium",
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Cloud sync & uninterrupted study tools",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun MoreMenuTile(
    icon: ImageVector,
    label: String,
    iconTint: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 72.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(DeepIndigo.copy(alpha = 0.65f))
            .testTag(tag)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = 0.92f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
