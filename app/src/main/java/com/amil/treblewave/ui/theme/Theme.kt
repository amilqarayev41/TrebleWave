package com.amil.treblewave.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val TrebleWaveDarkColorScheme = darkColorScheme(
    primary = Color(0xFFFFFFFF),
    onPrimary = Color(0xFF000000),
    secondary = Color(0xFFB3B3B8),
    onSecondary = Color(0xFF000000),
    background = Color(0xFF000000),
    onBackground = Color(0xFFFFFFFF),
    surface = Color(0xFF08080A),
    onSurface = Color(0xFFFFFFFF),
    surfaceVariant = Color(0xFF222225),
    onSurfaceVariant = Color(0xFF9E9EA4),
    surfaceContainer = Color(0xFF1A1A1D),
    surfaceContainerHigh = Color(0xFF232327),
    outline = Color(0xFF3A3A3F)
)

@Composable
fun YtmClientTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TrebleWaveDarkColorScheme,
        content = content
    )
}
