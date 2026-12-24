package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorAlphaBorder = SlateBorder.copy(alpha = 0.6f)

private val SightlineDarkColorScheme = darkColorScheme(
    primary = OpticalCyan,
    onPrimary = ObsidianVoid,
    primaryContainer = OpticalCyanContainer,
    onPrimaryContainer = OpticalCyan,
    secondary = SafeEmerald,
    onSecondary = ObsidianVoid,
    secondaryContainer = SafeEmeraldContainer,
    onSecondaryContainer = SafeEmerald,
    tertiary = AmberWarning,
    onTertiary = ObsidianVoid,
    tertiaryContainer = AmberContainer,
    onTertiaryContainer = AmberWarning,
    error = TacticalCrimson,
    onError = TextPrimary,
    errorContainer = TacticalCrimsonContainer,
    onErrorContainer = TacticalCrimson,
    background = ObsidianVoid,
    onBackground = TextPrimary,
    surface = ObsidianSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateCard,
    onSurfaceVariant = TextSecondary,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = SlateCard,
    surfaceContainerHigh = SlateElevated,
    surfaceContainerHighest = SlateElevated,
    outline = SlateBorder,
    outlineVariant = ColorAlphaBorder,
)

val SightlineShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SightlineTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = SightlineDarkColorScheme,
        typography = SightlineTypography,
        shapes = SightlineShapes,
        content = content,
    )
}
