package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val CyberpunkDarkColorScheme = darkColorScheme(
    primary = NeonCyan,
    onPrimary = CyberObsidian,
    primaryContainer = Color(0xFF003B4D),
    onPrimaryContainer = NeonCyan,
    secondary = NeonGreen,
    onSecondary = CyberObsidian,
    secondaryContainer = Color(0xFF063A2B),
    onSecondaryContainer = NeonGreen,
    tertiary = CyberPurple,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFF2D164E),
    onTertiaryContainer = Color(0xFFE9D5FF),
    background = CyberObsidian,
    onBackground = CyberTextPrimary,
    surface = MidnightNavy,
    onSurface = CyberTextPrimary,
    surfaceVariant = CyberSurfaceVariant,
    onSurfaceVariant = CyberTextSecondary,
    surfaceContainer = CyberSurface,
    surfaceContainerHigh = CyberSurfaceVariant,
    outline = CyberOutline,
    outlineVariant = Color(0xFF1A2B48),
    error = CyberRed,
    onError = Color.White,
    errorContainer = Color(0xFF4C0D1B),
    onErrorContainer = Color(0xFFFFD9DF)
)

private val CyberpunkLightColorScheme = lightColorScheme(
    primary = LightCyanPrimary,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD0EEFF),
    onPrimaryContainer = Color(0xFF00344F),
    secondary = LightEmeraldTertiary,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD1FAE5),
    onSecondaryContainer = Color(0xFF064E3B),
    tertiary = LightBlueSecondary,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDBEAFE),
    onTertiaryContainer = Color(0xFF1E3A8A),
    background = LightSkyBg,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightTextSecondary,
    surfaceContainer = Color(0xFFEAF2FF),
    surfaceContainerHigh = Color(0xFFDCE9FF),
    outline = LightOutline,
    outlineVariant = Color(0xFFD7E4F5),
    error = Color(0xFFDC2626),
    onError = Color.White
)

val CyberShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun JeetAiUltraTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) CyberpunkDarkColorScheme else CyberpunkLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = CyberShapes,
        content = content
    )
}
