package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val BastionDarkColorScheme = darkColorScheme(
    primary = CyberEmerald,
    onPrimary = OnCyberEmerald,
    primaryContainer = CyberEmeraldContainer,
    onPrimaryContainer = OnCyberEmeraldContainer,
    secondary = SteelCyan,
    onSecondary = OnSteelCyan,
    secondaryContainer = SteelCyanContainer,
    onSecondaryContainer = OnSteelCyanContainer,
    tertiary = AmberWarning,
    error = EmberCrimson,
    onError = OnEmberCrimson,
    errorContainer = EmberCrimsonContainer,
    onErrorContainer = OnEmberCrimsonContainer,
    background = ObsidianBg,
    onBackground = CrispAlabaster,
    surface = SlateSurface,
    onSurface = CrispAlabaster,
    surfaceVariant = GraphiteSurfaceVariant,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceHigh,
    surfaceContainerHigh = GraphiteSurfaceVariant,
    outline = GraphiteOutline,
    outlineVariant = SubtleSlate
)

val BastionShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BastionTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = BastionDarkColorScheme,
        typography = Typography,
        shapes = BastionShapes,
        content = content
    )
}
