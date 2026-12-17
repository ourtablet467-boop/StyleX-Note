package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.data.model.AppThemeMode

private val StyleXNavyVioletColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = Color.White,
    primaryContainer = DeepIndigo,
    onPrimaryContainer = SoftViolet,
    secondary = CyanSpark,
    onSecondary = MidnightNavy,
    secondaryContainer = Color(0xFF142A4F),
    onSecondaryContainer = CyanSpark,
    tertiary = AmberHighlighter,
    background = MidnightNavy,
    onBackground = DarkOnSurface,
    surface = MidnightNavyElevated,
    onSurface = DarkOnSurface,
    surfaceVariant = DeepIndigo,
    onSurfaceVariant = DarkOnSurfaceVariant,
    outline = IndigoBorder
)

private val StyleXDarkColorScheme = darkColorScheme(
    primary = ElectricViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF232733),
    onPrimaryContainer = SoftViolet,
    secondary = CyanSpark,
    onSecondary = Color(0xFF0B0E14),
    secondaryContainer = Color(0xFF1A2433),
    onSecondaryContainer = CyanSpark,
    tertiary = AmberHighlighter,
    background = Color(0xFF0C0E13),
    onBackground = Color(0xFFF3F4F6),
    surface = Color(0xFF161922),
    onSurface = Color(0xFFF3F4F6),
    surfaceVariant = Color(0xFF212532),
    onSurfaceVariant = Color(0xFF9CA3AF),
    outline = Color(0xFF2E3446)
)

private val StyleXLightColorScheme = lightColorScheme(
    primary = ElectricViolet,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFEDE9FE),
    onPrimaryContainer = Color(0xFF3B0764),
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = Color(0xFFD97706),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    outline = Color(0xFFD0D5EA)
)

@Composable
fun StyleXTheme(
    themeMode: AppThemeMode = AppThemeMode.NAVY_VIOLET,
    darkTheme: Boolean = themeMode != AppThemeMode.LIGHT,
    content: @Composable () -> Unit
) {
    val resolvedMode = when {
        !darkTheme -> AppThemeMode.LIGHT
        else -> themeMode
    }
    val colorScheme = when (resolvedMode) {
        AppThemeMode.NAVY_VIOLET -> StyleXNavyVioletColorScheme
        AppThemeMode.DARK -> StyleXDarkColorScheme
        AppThemeMode.LIGHT -> StyleXLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
