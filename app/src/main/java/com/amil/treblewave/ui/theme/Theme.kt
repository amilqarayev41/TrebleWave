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

data class ThemePalette(
    val background: Color,
    val surface: Color,
    val elevated: Color,
    val mutedText: Color,
    val accent: Color,
    val onAccent: Color,
    val navIndicator: Color,
    val navActiveContent: Color
)

/**
 * Reactive palette supporting Pure Black OLED, Dark Grey, and 6 curated dark color themes.
 * Backed by Compose snapshot state so switching themes updates every screen, pill, dialog,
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
    var Accent by mutableStateOf(Color(0xFFFFFFFF))
        private set
    var OnAccent by mutableStateOf(Color(0xFF000000))
        private set
    var NavIndicator by mutableStateOf(Color(0xFF808080))
        private set
    var NavActiveContent by mutableStateOf(Color(0xFFFFFFFF))
        private set
    val White = Color(0xFFFFFFFF)

    fun paletteFor(mode: ThemeMode): ThemePalette = when (mode) {
        ThemeMode.PURE_BLACK -> ThemePalette(
            background = Color(0xFF000000),
            surface = Color(0xFF1E1E1E),
            elevated = Color(0xFF3A3A3A),
            mutedText = Color(0xFF888888),
            accent = Color(0xFFFFFFFF),
            onAccent = Color(0xFF000000),
            navIndicator = Color(0xFF808080),
            navActiveContent = Color(0xFFFFFFFF)
        )
        ThemeMode.DARK_GREY -> ThemePalette(
            background = Color(0xFF121212),
            surface = Color(0xFF242424),
            elevated = Color(0xFF3C3C3C),
            mutedText = Color(0xFF949494),
            accent = Color(0xFFFFFFFF),
            onAccent = Color(0xFF121212),
            navIndicator = Color(0xFF7A7A7A),
            navActiveContent = Color(0xFFFFFFFF)
        )
        ThemeMode.MIDNIGHT_BLUE -> ThemePalette(
            background = Color(0xFF070D19),
            surface = Color(0xFF121E33),
            elevated = Color(0xFF213557),
            mutedText = Color(0xFF8FA7CC),
            accent = Color(0xFF5CA8FF),
            onAccent = Color(0xFF041226),
            navIndicator = Color(0xFF1E375C),
            navActiveContent = Color(0xFF8AC3FF)
        )
        ThemeMode.DEEP_EMERALD -> ThemePalette(
            background = Color(0xFF06130E),
            surface = Color(0xFF10241C),
            elevated = Color(0xFF1E4032),
            mutedText = Color(0xFF8AB5A2),
            accent = Color(0xFF34D399),
            onAccent = Color(0xFF03170F),
            navIndicator = Color(0xFF183D2F),
            navActiveContent = Color(0xFF5EE8B5)
        )
        ThemeMode.ROYAL_AMETHYST -> ThemePalette(
            background = Color(0xFF0E0817),
            surface = Color(0xFF1D132E),
            elevated = Color(0xFF352354),
            mutedText = Color(0xFFA895C9),
            accent = Color(0xFFB784FF),
            onAccent = Color(0xFF140724),
            navIndicator = Color(0xFF342154),
            navActiveContent = Color(0xFFD0AEFF)
        )
        ThemeMode.CRIMSON_VELVET -> ThemePalette(
            background = Color(0xFF14070A),
            surface = Color(0xFF261116),
            elevated = Color(0xFF472029),
            mutedText = Color(0xFFC2919B),
            accent = Color(0xFFFF5C77),
            onAccent = Color(0xFF1C0409),
            navIndicator = Color(0xFF4A1D28),
            navActiveContent = Color(0xFFFF8A9E)
        )
        ThemeMode.AMBER_ESPRESSO -> ThemePalette(
            background = Color(0xFF120C07),
            surface = Color(0xFF241A12),
            elevated = Color(0xFF423020),
            mutedText = Color(0xFFBFA68F),
            accent = Color(0xFFF5A623),
            onAccent = Color(0xFF1C1104),
            navIndicator = Color(0xFF47311B),
            navActiveContent = Color(0xFFFFC25C)
        )
        ThemeMode.NORD_FROST -> ThemePalette(
            background = Color(0xFF191E28),
            surface = Color(0xFF242B38),
            elevated = Color(0xFF384357),
            mutedText = Color(0xFF9BA9BF),
            accent = Color(0xFF88C0D0),
            onAccent = Color(0xFF111821),
            navIndicator = Color(0xFF324557),
            navActiveContent = Color(0xFFA6DCEB)
        )
    }

    fun applyThemeMode(mode: ThemeMode) {
        val p = paletteFor(mode)
        Black = p.background
        Gray20 = p.surface
        Gray40 = p.elevated
        Gray80 = p.mutedText
        Accent = p.accent
        OnAccent = p.onAccent
        NavIndicator = p.navIndicator
        NavActiveContent = p.navActiveContent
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
        primary = TrebleWaveColors.Accent,
        onPrimary = TrebleWaveColors.OnAccent,
        secondary = TrebleWaveColors.Gray80,
        onSecondary = TrebleWaveColors.OnAccent,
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
