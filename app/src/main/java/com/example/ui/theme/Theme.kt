package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val CrownDarkColorScheme = darkColorScheme(
    primary = CrownGold,
    onPrimary = Color(0xFF1A1200),
    primaryContainer = CrownGoldContainer,
    onPrimaryContainer = CrownGoldLight,
    secondary = EmeraldAccent,
    onSecondary = Color(0xFF042110),
    secondaryContainer = EmeraldContainer,
    onSecondaryContainer = Color(0xFFB8F7CE),
    tertiary = CrownGoldLight,
    background = ObsidianBg,
    onBackground = SlateTextPrimary,
    surface = ObsidianSurface,
    onSurface = SlateTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = SlateTextSecondary,
    surfaceContainerHigh = ObsidianSurfaceHigh,
    surfaceContainerHighest = ObsidianSurfaceElevated,
    outline = SlateOutline,
    error = CrimsonCheck,
    onError = Color.White,
    errorContainer = CrimsonContainer,
    onErrorContainer = Color(0xFFFCA5A5)
)

private val CrownLightColorScheme = lightColorScheme(
    primary = Color(0xFFB47812),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE7B8),
    onPrimaryContainer = Color(0xFF3A2400),
    secondary = Color(0xFF15803D),
    onSecondary = Color.White,
    background = LightBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceHigh,
    onSurfaceVariant = LightTextSecondary,
    outline = LightOutline,
    error = CrimsonCheck,
    onError = Color.White
)

val AppShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun CrownChessTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) CrownDarkColorScheme else CrownLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
