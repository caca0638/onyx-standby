package com.standby.amoled.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val AmoledColorScheme = darkColorScheme(
    primary = AccentPreset.AMBER.color,
    secondary = AccentPreset.ICE_BLUE.color,
    background = AmoledBlack,
    surface = SurfaceDark,
    surfaceVariant = SurfaceCard,
    onPrimary = AmoledBlack,
    onBackground = TextPrimary,
    onSurface = TextPrimary,
    onSurfaceVariant = TextSecondary,
    outline = SurfaceCardBorder
)

@Composable
fun AMOLEDStandByTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = AmoledColorScheme,
        typography = Typography,
        content = content
    )
}
