package com.prismforge.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val PrismForgeColorScheme = darkColorScheme(
    primary = Primary,
    onPrimary = OnPrimary,
    primaryContainer = PrimaryContainer,
    onPrimaryContainer = OnPrimaryContainer,
    secondary = Secondary,
    onSecondary = OnSecondary,
    secondaryContainer = SecondaryContainer,
    onSecondaryContainer = OnSecondaryContainer,
    background = ObsidianBg,
    onBackground = OnSurface,
    surface = ObsidianBg,
    onSurface = OnSurface,
    surfaceVariant = CardSurface,
    onSurfaceVariant = OnSurfaceVariant,
    surfaceContainerLowest = SurfaceLowest,
    surfaceContainerLow = SurfaceLow,
    surfaceContainer = SurfaceDefault,
    surfaceContainerHigh = SurfaceHigh,
    surfaceContainerHighest = SurfaceHighest,
    outline = OutlineColor,
    outlineVariant = OutlineVariant,
    error = ErrorColor,
    onError = OnErrorColor,
    scrim = ScrimColor
)

@Composable
fun PrismForgeTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = PrismForgeColorScheme,
        typography = PrismForgeTypography,
        shapes = PrismForgeShapes,
        content = content
    )
}
