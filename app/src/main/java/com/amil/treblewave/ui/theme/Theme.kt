package com.amil.treblewave.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.amil.treblewave.R
import com.amil.treblewave.data.preferences.ThemeMode

/**
 * Reactive 5-color palette supporting Pure Black OLED (#000000) and Dark Grey (#121212) modes.
 * Backed by Compose snapshot state so toggling Theme Mode updates every screen, pill, dialog,
 * and surface instantaneously.
 */
object TrebleWaveColors {
    val PureBlack = Color(0xFF000000)

    var Black by mutableStateOf(Color(0xFF000000))
        private set
    var Gray20 by mutableStateOf(Color(0xFF202020))
        private set
    var Gray40 by mutableStateOf(Color(0xFF404040))
        private set
    var Gray80 by mutableStateOf(Color(0xFF808080))
        private set
    val White = Color(0xFFFFFFFF)

    fun applyThemeMode(mode: ThemeMode) {
        when (mode) {
            ThemeMode.PURE_BLACK -> {
                Black = Color(0xFF000000)
                Gray20 = Color(0xFF202020)
                Gray40 = Color(0xFF404040)
                Gray80 = Color(0xFF808080)
            }
            ThemeMode.DARK_GREY -> {
                Black = Color(0xFF121212)
                Gray20 = Color(0xFF242424)
                Gray40 = Color(0xFF3C3C3C)
                Gray80 = Color(0xFF949494)
            }
        }
    }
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

@Composable
fun YtmClientTheme(
    @Suppress("UNUSED_PARAMETER") darkTheme: Boolean = true,
    themeMode: ThemeMode = ThemeMode.PURE_BLACK,
    content: @Composable () -> Unit
) {
    TrebleWaveColors.applyThemeMode(themeMode)
    val colorScheme = darkColorScheme(
        primary = TrebleWaveColors.White,
        onPrimary = TrebleWaveColors.PureBlack,
        secondary = TrebleWaveColors.Gray80,
        onSecondary = TrebleWaveColors.PureBlack,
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
    MaterialTheme(
        colorScheme = colorScheme,
        typography = TrebleWaveTypography,
        content = content
    )
}
