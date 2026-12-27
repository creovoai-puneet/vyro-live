package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val VyroDarkColorScheme = darkColorScheme(
    primary = VyroCrimson,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF420A17),
    onPrimaryContainer = VyroCrimsonSoft,
    secondary = VyroPurple,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFF28194A),
    onSecondaryContainer = VyroPurpleSoft,
    tertiary = VyroCyan,
    onTertiary = Color(0xFF04262C),
    background = ObsidianBg,
    onBackground = ObsidianText,
    surface = ObsidianSurface,
    onSurface = ObsidianText,
    surfaceVariant = ObsidianCard,
    onSurfaceVariant = ObsidianTextMuted,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianCard,
    surfaceContainerHigh = ObsidianElevated,
    surfaceContainerHighest = Color(0xFF2B2B3D),
    outline = ObsidianOutline,
    outlineVariant = Color(0xFF212130),
    error = Color(0xFFFF5C75),
    onError = Color(0xFF37000D),
)

private val VyroLightColorScheme = lightColorScheme(
    primary = VyroCrimsonDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE1E7),
    onPrimaryContainer = Color(0xFF4D0011),
    secondary = VyroPurpleDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFEDE9FE),
    onSecondaryContainer = Color(0xFF2E1065),
    tertiary = Color(0xFF0891B2),
    onTertiary = Color.White,
    background = LightBg,
    onBackground = LightText,
    surface = LightSurface,
    onSurface = LightText,
    surfaceVariant = LightElevated,
    onSurfaceVariant = LightTextMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = LightBg,
    surfaceContainer = LightSurface,
    surfaceContainerHigh = LightElevated,
    surfaceContainerHighest = Color(0xFFE1E1EE),
    outline = LightOutline,
    outlineVariant = Color(0xFFE6E6F2),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
)

val VyroShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun VyroTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) VyroDarkColorScheme else VyroLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = VyroTypography,
        shapes = VyroShapes,
        content = content,
    )
}
