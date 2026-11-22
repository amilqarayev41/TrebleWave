package com.amil.treblewave.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.amil.treblewave.R

/**
 * Exact 5-color palette from the TrebleWave design system:
 * #000000, #202020, #404040, #808080, #FFFFFF
 */
object TrebleWaveColors {
    val Black = Color(0xFF000000)
    val Gray20 = Color(0xFF202020)
    val Gray40 = Color(0xFF404040)
    val Gray80 = Color(0xFF808080)
    val White = Color(0xFFFFFFFF)
}

/**
 * Inter font family (Regular & Bold weights).
 */
val InterFontFamily = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_bold, FontWeight.Medium),
    Font(R.font.inter_bold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold)
)

/**
 * Design typography scale mapped from the 5 canvas pixel sizes:
 * - 64px -> 32.sp (Brand title "TrebleWave")
 * - 48px -> 24.sp (Section headers: "Recents", "Top picks for you", "Songs", "Artists", "Albums")
 * - 32px -> 16.sp (Song title, Artist name, Album title, Playlist name, Search input)
 * - 28px -> 14.sp (Subtitles, monthly audience, filter pill labels)
 * - 24px -> 12.sp ("More" button, bottom navigation labels)
 */
val TrebleWaveTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 32.sp,
        lineHeight = 38.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        lineHeight = 20.sp
    ),
    titleSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 20.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

private val TrebleWaveDarkColorScheme = darkColorScheme(
    primary = TrebleWaveColors.White,
    onPrimary = TrebleWaveColors.Black,
    secondary = TrebleWaveColors.Gray80,
    onSecondary = TrebleWaveColors.Black,
    background = TrebleWaveColors.Black,
    onBackground = TrebleWaveColors.White,
    surface = TrebleWaveColors.Black,
    onSurface = TrebleWaveColors.White,
    surfaceVariant = TrebleWaveColors.Gray20,
    onSurfaceVariant = TrebleWaveColors.Gray80,
    surfaceContainer = TrebleWaveColors.Gray20,
    surfaceContainerHigh = TrebleWaveColors.Gray40,
    outline = TrebleWaveColors.Gray40
)

@Composable
fun YtmClientTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = TrebleWaveDarkColorScheme,
        typography = TrebleWaveTypography,
        content = content
    )
}
