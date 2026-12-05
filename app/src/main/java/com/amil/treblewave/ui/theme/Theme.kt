package com.amil.treblewave.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.amil.treblewave.R
import com.amil.treblewave.data.preferences.AppAppearanceMode
import com.amil.treblewave.data.preferences.ThemeMode

val LocalIsDarkTheme = compositionLocalOf { true }

data class ThemePalettePreview(
    val background: Color,
    val surface: Color,
    val accent: Color
)

/**
 * Reactive bridge palette synced directly from the active Material Design 3 [ColorScheme].
 * Every semantic property adapts automatically across Light Mode, Dark Mode, Pure Black OLED,
 * Android 12+ Material You Dynamic Color, and all curated M3 tonal palettes.
 */
object TrebleWaveColors {
    val PureBlack = Color(0xFF000000)
    val PureWhite = Color(0xFFFFFFFF)

    var Black by mutableStateOf(Color(0xFF000000))
        private set
    var Gray20 by mutableStateOf(Color(0xFF1C1C1C))
        private set
    var Gray40 by mutableStateOf(Color(0xFF383838))
        private set
    var Gray80 by mutableStateOf(Color(0xFF8C8C8C))
        private set
    var White by mutableStateOf(Color(0xFFFFFFFF))
        private set
    var Accent by mutableStateOf(Color(0xFFFFFFFF))
        private set
    var OnAccent by mutableStateOf(Color(0xFF000000))
        private set
    var NavIndicator by mutableStateOf(Color(0xFF383838))
        private set
    var NavActiveContent by mutableStateOf(Color(0xFFFFFFFF))
        private set

    fun syncFromColorScheme(scheme: ColorScheme) {
        Black = scheme.background
        Gray20 = scheme.surfaceContainer
        Gray40 = scheme.surfaceContainerHighest
        Gray80 = scheme.onSurfaceVariant
        White = scheme.onSurface
        Accent = scheme.primary
        OnAccent = scheme.onPrimary
        NavIndicator = scheme.secondaryContainer
        NavActiveContent = scheme.onSecondaryContainer
    }

    fun previewFor(mode: ThemeMode, darkTheme: Boolean, dynamicScheme: ColorScheme? = null): ThemePalettePreview {
        val scheme = colorSchemeFor(mode = mode, darkTheme = darkTheme, dynamicScheme = dynamicScheme)
        return ThemePalettePreview(
            background = scheme.background,
            surface = scheme.surfaceContainerHigh,
            accent = scheme.primary
        )
    }
}

fun colorSchemeFor(
    mode: ThemeMode,
    darkTheme: Boolean,
    dynamicScheme: ColorScheme? = null
): ColorScheme {
    if (mode == ThemeMode.DYNAMIC_YOU && dynamicScheme != null) {
        return dynamicScheme
    }
    return if (darkTheme) darkSchemeFor(mode) else lightSchemeFor(mode)
}

private fun darkSchemeFor(mode: ThemeMode): ColorScheme = when (mode) {
    ThemeMode.DYNAMIC_YOU -> darkColorScheme(
        primary = Color(0xFFD0BCFF),
        onPrimary = Color(0xFF381E72),
        primaryContainer = Color(0xFF4F378B),
        onPrimaryContainer = Color(0xFFEADDFF),
        secondary = Color(0xFFCCC2DC),
        onSecondary = Color(0xFF332D41),
        secondaryContainer = Color(0xFF4A4458),
        onSecondaryContainer = Color(0xFFE8DEF8),
        tertiary = Color(0xFFEFB8C8),
        onTertiary = Color(0xFF492532),
        tertiaryContainer = Color(0xFF633B48),
        onTertiaryContainer = Color(0xFFFFD8E4),
        background = Color(0xFF141218),
        onBackground = Color(0xFFE6E0E9),
        surface = Color(0xFF141218),
        onSurface = Color(0xFFE6E0E9),
        surfaceVariant = Color(0xFF49454F),
        onSurfaceVariant = Color(0xFFCAC4D0),
        surfaceDim = Color(0xFF141218),
        surfaceBright = Color(0xFF3B383E),
        surfaceContainerLowest = Color(0xFF0F0D13),
        surfaceContainerLow = Color(0xFF1D1B20),
        surfaceContainer = Color(0xFF211F26),
        surfaceContainerHigh = Color(0xFF2B2930),
        surfaceContainerHighest = Color(0xFF36343B),
        outline = Color(0xFF938F99),
        outlineVariant = Color(0xFF49454F),
        inverseSurface = Color(0xFFE6E0E9),
        inverseOnSurface = Color(0xFF322F35),
        inversePrimary = Color(0xFF6750A4),
        error = Color(0xFFF2B8B5),
        onError = Color(0xFF601410),
        errorContainer = Color(0xFF8C1D18),
        onErrorContainer = Color(0xFFF9DEDC)
    )

    ThemeMode.PURE_BLACK -> darkColorScheme(
        primary = Color(0xFFFFFFFF),
        onPrimary = Color(0xFF000000),
        primaryContainer = Color(0xFF2A2A2A),
        onPrimaryContainer = Color(0xFFFFFFFF),
        secondary = Color(0xFFD0D0D0),
        onSecondary = Color(0xFF111111),
        secondaryContainer = Color(0xFF262626),
        onSecondaryContainer = Color(0xFFFFFFFF),
        tertiary = Color(0xFFB8B8B8),
        onTertiary = Color(0xFF121212),
        tertiaryContainer = Color(0xFF222222),
        onTertiaryContainer = Color(0xFFEAEAEA),
        background = Color(0xFF000000),
        onBackground = Color(0xFFF5F5F5),
        surface = Color(0xFF000000),
        onSurface = Color(0xFFF5F5F5),
        surfaceVariant = Color(0xFF222222),
        onSurfaceVariant = Color(0xFFA0A0A0),
        surfaceDim = Color(0xFF000000),
        surfaceBright = Color(0xFF262626),
        surfaceContainerLowest = Color(0xFF000000),
        surfaceContainerLow = Color(0xFF0D0D0D),
        surfaceContainer = Color(0xFF161616),
        surfaceContainerHigh = Color(0xFF1F1F1F),
        surfaceContainerHighest = Color(0xFF2B2B2B),
        outline = Color(0xFF5C5C5C),
        outlineVariant = Color(0xFF2A2A2A),
        inverseSurface = Color(0xFFF2F2F2),
        inverseOnSurface = Color(0xFF121212),
        inversePrimary = Color(0xFF2E2E2E),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6)
    )

    ThemeMode.DARK_GREY -> darkColorScheme(
        primary = Color(0xFFE5E5EA),
        onPrimary = Color(0xFF141416),
        primaryContainer = Color(0xFF3A3A40),
        onPrimaryContainer = Color(0xFFF5F5F7),
        secondary = Color(0xFFC4C4CC),
        onSecondary = Color(0xFF1E1E22),
        secondaryContainer = Color(0xFF333338),
        onSecondaryContainer = Color(0xFFECECF0),
        tertiary = Color(0xFFA8B4C4),
        onTertiary = Color(0xFF17202A),
        tertiaryContainer = Color(0xFF2B3542),
        onTertiaryContainer = Color(0xFFDDE7F5),
        background = Color(0xFF121214),
        onBackground = Color(0xFFECECEF),
        surface = Color(0xFF121214),
        onSurface = Color(0xFFECECEF),
        surfaceVariant = Color(0xFF2C2C30),
        onSurfaceVariant = Color(0xFFA3A3AD),
        surfaceDim = Color(0xFF101012),
        surfaceBright = Color(0xFF38383E),
        surfaceContainerLowest = Color(0xFF0C0C0E),
        surfaceContainerLow = Color(0xFF1A1A1D),
        surfaceContainer = Color(0xFF202024),
        surfaceContainerHigh = Color(0xFF2A2A2F),
        surfaceContainerHighest = Color(0xFF35353B),
        outline = Color(0xFF686872),
        outlineVariant = Color(0xFF35353D),
        inverseSurface = Color(0xFFECECEF),
        inverseOnSurface = Color(0xFF1C1C1F),
        inversePrimary = Color(0xFF42424A),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6)
    )

    ThemeMode.MIDNIGHT_BLUE -> darkColorScheme(
        primary = Color(0xFF8ECAFF),
        onPrimary = Color(0xFF003258),
        primaryContainer = Color(0xFF00497D),
        onPrimaryContainer = Color(0xFFD1E4FF),
        secondary = Color(0xFFBBC7DB),
        onSecondary = Color(0xFF253140),
        secondaryContainer = Color(0xFF243B5C),
        onSecondaryContainer = Color(0xFFD7E3F7),
        tertiary = Color(0xFFD6BEE4),
        onTertiary = Color(0xFF3B2948),
        tertiaryContainer = Color(0xFF523F5F),
        onTertiaryContainer = Color(0xFFF2DAFF),
        background = Color(0xFF09101C),
        onBackground = Color(0xFFE2E8F4),
        surface = Color(0xFF09101C),
        onSurface = Color(0xFFE2E8F4),
        surfaceVariant = Color(0xFF202D42),
        onSurfaceVariant = Color(0xFF9EB0CC),
        surfaceDim = Color(0xFF080E18),
        surfaceBright = Color(0xFF2D3B52),
        surfaceContainerLowest = Color(0xFF050A12),
        surfaceContainerLow = Color(0xFF101827),
        surfaceContainer = Color(0xFF152033),
        surfaceContainerHigh = Color(0xFF1D2B42),
        surfaceContainerHighest = Color(0xFF263754),
        outline = Color(0xFF5B7091),
        outlineVariant = Color(0xFF293B57),
        inverseSurface = Color(0xFFE2E8F4),
        inverseOnSurface = Color(0xFF1B2433),
        inversePrimary = Color(0xFF0061A4),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6)
    )

    ThemeMode.DEEP_EMERALD -> darkColorScheme(
        primary = Color(0xFF5BE0AC),
        onPrimary = Color(0xFF003825),
        primaryContainer = Color(0xFF005138),
        onPrimaryContainer = Color(0xFF8FFFD0),
        secondary = Color(0xFFB3CCC0),
        onSecondary = Color(0xFF1E352B),
        secondaryContainer = Color(0xFF1D4234),
        onSecondaryContainer = Color(0xFFCFE9DC),
        tertiary = Color(0xFFA5CCE0),
        onTertiary = Color(0xFF063546),
        tertiaryContainer = Color(0xFF244C5D),
        onTertiaryContainer = Color(0xFFC1E8FC),
        background = Color(0xFF081410),
        onBackground = Color(0xFFDFEBE5),
        surface = Color(0xFF081410),
        onSurface = Color(0xFFDFEBE5),
        surfaceVariant = Color(0xFF1F332A),
        onSurfaceVariant = Color(0xFF96B5A7),
        surfaceDim = Color(0xFF06100C),
        surfaceBright = Color(0xFF2B4237),
        surfaceContainerLowest = Color(0xFF040B08),
        surfaceContainerLow = Color(0xFF0E1D17),
        surfaceContainer = Color(0xFF13261F),
        surfaceContainerHigh = Color(0xFF1B332A),
        surfaceContainerHighest = Color(0xFF244035),
        outline = Color(0xFF56786A),
        outlineVariant = Color(0xFF264035),
        inverseSurface = Color(0xFFDFEBE5),
        inverseOnSurface = Color(0xFF182620),
        inversePrimary = Color(0xFF006C4C),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6)
    )

    ThemeMode.ROYAL_AMETHYST -> darkColorScheme(
        primary = Color(0xFFD0B2FF),
        onPrimary = Color(0xFF391473),
        primaryContainer = Color(0xFF502D8B),
        onPrimaryContainer = Color(0xFFEADDFF),
        secondary = Color(0xFFCCC0DE),
        onSecondary = Color(0xFF332B43),
        secondaryContainer = Color(0xFF3B285C),
        onSecondaryContainer = Color(0xFFE8DCF9),
        tertiary = Color(0xFFF3B5CF),
        onTertiary = Color(0xFF4C2337),
        tertiaryContainer = Color(0xFF65394D),
        onTertiaryContainer = Color(0xFFFFD8E7),
        background = Color(0xFF100B18),
        onBackground = Color(0xFFEAE3F5),
        surface = Color(0xFF100B18),
        onSurface = Color(0xFFEAE3F5),
        surfaceVariant = Color(0xFF2C223D),
        onSurfaceVariant = Color(0xFFB1A2C9),
        surfaceDim = Color(0xFF0D0814),
        surfaceBright = Color(0xFF3B2F4F),
        surfaceContainerLowest = Color(0xFF0A0610),
        surfaceContainerLow = Color(0xFF181124),
        surfaceContainer = Color(0xFF1F172E),
        surfaceContainerHigh = Color(0xFF291F3C),
        surfaceContainerHighest = Color(0xFF35284D),
        outline = Color(0xFF72628F),
        outlineVariant = Color(0xFF3A2D52),
        inverseSurface = Color(0xFFEAE3F5),
        inverseOnSurface = Color(0xFF241C30),
        inversePrimary = Color(0xFF6A48A6),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6)
    )

    ThemeMode.CRIMSON_VELVET -> darkColorScheme(
        primary = Color(0xFFFFB2BC),
        onPrimary = Color(0xFF660522),
        primaryContainer = Color(0xFF8B1D39),
        onPrimaryContainer = Color(0xFFFFD9DE),
        secondary = Color(0xFFE6BDC2),
        onSecondary = Color(0xFF44292D),
        secondaryContainer = Color(0xFF522530),
        onSecondaryContainer = Color(0xFFFFD9DE),
        tertiary = Color(0xFFEBBF90),
        onTertiary = Color(0xFF452B08),
        tertiaryContainer = Color(0xFF5F411C),
        onTertiaryContainer = Color(0xFFFFDDB9),
        background = Color(0xFF150A0D),
        onBackground = Color(0xFFF3E2E5),
        surface = Color(0xFF150A0D),
        onSurface = Color(0xFFF3E2E5),
        surfaceVariant = Color(0xFF382026),
        onSurfaceVariant = Color(0xFFC9A0A8),
        surfaceDim = Color(0xFF11070A),
        surfaceBright = Color(0xFF472B32),
        surfaceContainerLowest = Color(0xFF0E0507),
        surfaceContainerLow = Color(0xFF1F1014),
        surfaceContainer = Color(0xFF27151A),
        surfaceContainerHigh = Color(0xFF331C22),
        surfaceContainerHighest = Color(0xFF42242C),
        outline = Color(0xFF855D66),
        outlineVariant = Color(0xFF472931),
        inverseSurface = Color(0xFFF3E2E5),
        inverseOnSurface = Color(0xFF2E1B20),
        inversePrimary = Color(0xFFAB3550),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6)
    )

    ThemeMode.AMBER_ESPRESSO -> darkColorScheme(
        primary = Color(0xFFFFBE64),
        onPrimary = Color(0xFF472A00),
        primaryContainer = Color(0xFF663E00),
        onPrimaryContainer = Color(0xFFFFDDB5),
        secondary = Color(0xFFDDC2A2),
        onSecondary = Color(0xFF3E2D16),
        secondaryContainer = Color(0xFF4F3719),
        onSecondaryContainer = Color(0xFFFBDEBC),
        tertiary = Color(0xFFB8CE9C),
        onTertiary = Color(0xFF253512),
        tertiaryContainer = Color(0xFF3B4C26),
        onTertiaryContainer = Color(0xFFD4EAB6),
        background = Color(0xFF140E09),
        onBackground = Color(0xFFF0E4D8),
        surface = Color(0xFF140E09),
        onSurface = Color(0xFFF0E4D8),
        surfaceVariant = Color(0xFF36281C),
        onSurfaceVariant = Color(0xFFC4AE99),
        surfaceDim = Color(0xFF100A06),
        surfaceBright = Color(0xFF453425),
        surfaceContainerLowest = Color(0xFF0C0804),
        surfaceContainerLow = Color(0xFF1D150E),
        surfaceContainer = Color(0xFF251B12),
        surfaceContainerHigh = Color(0xFF312418),
        surfaceContainerHighest = Color(0xFF3F2F20),
        outline = Color(0xFF826C57),
        outlineVariant = Color(0xFF453424),
        inverseSurface = Color(0xFFF0E4D8),
        inverseOnSurface = Color(0xFF2B2016),
        inversePrimary = Color(0xFF875300),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6)
    )

    ThemeMode.NORD_FROST -> darkColorScheme(
        primary = Color(0xFF88C0D0),
        onPrimary = Color(0xFF0A323D),
        primaryContainer = Color(0xFF204C59),
        onPrimaryContainer = Color(0xFFC6EEF9),
        secondary = Color(0xFFB5C7D9),
        onSecondary = Color(0xFF1F3142),
        secondaryContainer = Color(0xFF2E4257),
        onSecondaryContainer = Color(0xFFD8E8F7),
        tertiary = Color(0xFFA3BE8C),
        onTertiary = Color(0xFF1E3211),
        tertiaryContainer = Color(0xFF334A24),
        onTertiaryContainer = Color(0xFFCBE5B3),
        background = Color(0xFF191E28),
        onBackground = Color(0xFFE5EAF2),
        surface = Color(0xFF191E28),
        onSurface = Color(0xFFE5EAF2),
        surfaceVariant = Color(0xFF2E3647),
        onSurfaceVariant = Color(0xFFA5B2C7),
        surfaceDim = Color(0xFF151A23),
        surfaceBright = Color(0xFF3B4559),
        surfaceContainerLowest = Color(0xFF12161E),
        surfaceContainerLow = Color(0xFF1F2532),
        surfaceContainer = Color(0xFF252C3B),
        surfaceContainerHigh = Color(0xFF2F384A),
        surfaceContainerHighest = Color(0xFF3B465C),
        outline = Color(0xFF687691),
        outlineVariant = Color(0xFF384359),
        inverseSurface = Color(0xFFE5EAF2),
        inverseOnSurface = Color(0xFF232A38),
        inversePrimary = Color(0xFF336778),
        error = Color(0xFFFFB4AB),
        onError = Color(0xFF690005),
        errorContainer = Color(0xFF93000A),
        onErrorContainer = Color(0xFFFFDAD6)
    )
}

private fun lightSchemeFor(mode: ThemeMode): ColorScheme = when (mode) {
    ThemeMode.DYNAMIC_YOU -> lightColorScheme(
        primary = Color(0xFF6750A4),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFEADDFF),
        onPrimaryContainer = Color(0xFF21005D),
        secondary = Color(0xFF625B71),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE8DEF8),
        onSecondaryContainer = Color(0xFF1D192B),
        tertiary = Color(0xFF7D5260),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFD8E4),
        onTertiaryContainer = Color(0xFF31111D),
        background = Color(0xFFFEF7FF),
        onBackground = Color(0xFF1D1B20),
        surface = Color(0xFFFEF7FF),
        onSurface = Color(0xFF1D1B20),
        surfaceVariant = Color(0xFFE7E0EC),
        onSurfaceVariant = Color(0xFF49454F),
        surfaceDim = Color(0xFFDED8E1),
        surfaceBright = Color(0xFFFEF7FF),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF7F2FA),
        surfaceContainer = Color(0xFFF3EDF7),
        surfaceContainerHigh = Color(0xFFECE6F0),
        surfaceContainerHighest = Color(0xFFE6E0E9),
        outline = Color(0xFF79747E),
        outlineVariant = Color(0xFFCAC4D0),
        inverseSurface = Color(0xFF322F35),
        inverseOnSurface = Color(0xFFF5EFF7),
        inversePrimary = Color(0xFFD0BCFF)
    )

    ThemeMode.PURE_BLACK, ThemeMode.DARK_GREY -> lightColorScheme(
        primary = Color(0xFF1A1A1E),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE3E3E8),
        onPrimaryContainer = Color(0xFF141417),
        secondary = Color(0xFF55555E),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE4E4EA),
        onSecondaryContainer = Color(0xFF1A1A1F),
        tertiary = Color(0xFF4A586B),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFDCE5F2),
        onTertiaryContainer = Color(0xFF16202C),
        background = Color(0xFFFAFAFC),
        onBackground = Color(0xFF141418),
        surface = Color(0xFFFAFAFC),
        onSurface = Color(0xFF141418),
        surfaceVariant = Color(0xFFE7E7ED),
        onSurfaceVariant = Color(0xFF545460),
        surfaceDim = Color(0xFFDCDCE2),
        surfaceBright = Color(0xFFFFFFFF),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF4F4F7),
        surfaceContainer = Color(0xFFEEEEF2),
        surfaceContainerHigh = Color(0xFFE7E7EC),
        surfaceContainerHighest = Color(0xFFDFDFE6),
        outline = Color(0xFF787885),
        outlineVariant = Color(0xFFC9C9D4),
        inverseSurface = Color(0xFF28282D),
        inverseOnSurface = Color(0xFFF4F4F7),
        inversePrimary = Color(0xFFD4D4DC)
    )

    ThemeMode.MIDNIGHT_BLUE -> lightColorScheme(
        primary = Color(0xFF0061A4),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFD1E4FF),
        onPrimaryContainer = Color(0xFF001D36),
        secondary = Color(0xFF535F70),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFD7E3F7),
        onSecondaryContainer = Color(0xFF101C2B),
        tertiary = Color(0xFF6B5778),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFF2DAFF),
        onTertiaryContainer = Color(0xFF251431),
        background = Color(0xFFF8F9FF),
        onBackground = Color(0xFF191C20),
        surface = Color(0xFFF8F9FF),
        onSurface = Color(0xFF191C20),
        surfaceVariant = Color(0xFFDFE2EB),
        onSurfaceVariant = Color(0xFF43474E),
        surfaceDim = Color(0xFFD8DAE0),
        surfaceBright = Color(0xFFF8F9FF),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF2F3FA),
        surfaceContainer = Color(0xFFECEEF4),
        surfaceContainerHigh = Color(0xFFE6E8EE),
        surfaceContainerHighest = Color(0xFFE0E2E8),
        outline = Color(0xFF73777F),
        outlineVariant = Color(0xFFC3C7CF),
        inverseSurface = Color(0xFF2E3135),
        inverseOnSurface = Color(0xFFEFF0F7),
        inversePrimary = Color(0xFF8ECAFF)
    )

    ThemeMode.DEEP_EMERALD -> lightColorScheme(
        primary = Color(0xFF006C4C),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFF89F8C7),
        onPrimaryContainer = Color(0xFF002114),
        secondary = Color(0xFF4D6357),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFCFE9D9),
        onSecondaryContainer = Color(0xFF0A1F16),
        tertiary = Color(0xFF3D6373),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFC1E8FB),
        onTertiaryContainer = Color(0xFF001F29),
        background = Color(0xFFF5FBF6),
        onBackground = Color(0xFF171D19),
        surface = Color(0xFFF5FBF6),
        onSurface = Color(0xFF171D19),
        surfaceVariant = Color(0xFFDBE5DD),
        onSurfaceVariant = Color(0xFF404943),
        surfaceDim = Color(0xFFD5DBD7),
        surfaceBright = Color(0xFFF5FBF6),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFEFF5F0),
        surfaceContainer = Color(0xFFE9EFEA),
        surfaceContainerHigh = Color(0xFFE4EAE5),
        surfaceContainerHighest = Color(0xFFDEE4DF),
        outline = Color(0xFF707973),
        outlineVariant = Color(0xFFBFC9C2),
        inverseSurface = Color(0xFF2C322E),
        inverseOnSurface = Color(0xFFECF2ED),
        inversePrimary = Color(0xFF5BE0AC)
    )

    ThemeMode.ROYAL_AMETHYST -> lightColorScheme(
        primary = Color(0xFF6942B3),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFE9DDFF),
        onPrimaryContainer = Color(0xFF22005D),
        secondary = Color(0xFF625B71),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFE8DEF8),
        onSecondaryContainer = Color(0xFF1E192B),
        tertiary = Color(0xFF7E5260),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFD9E3),
        onTertiaryContainer = Color(0xFF31101D),
        background = Color(0xFFFEF7FF),
        onBackground = Color(0xFF1D1B20),
        surface = Color(0xFFFEF7FF),
        onSurface = Color(0xFF1D1B20),
        surfaceVariant = Color(0xFFE7E0EB),
        onSurfaceVariant = Color(0xFF49454E),
        surfaceDim = Color(0xFFDED8E0),
        surfaceBright = Color(0xFFFEF7FF),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF8F1FA),
        surfaceContainer = Color(0xFFF2ECF4),
        surfaceContainerHigh = Color(0xFFECE6EE),
        surfaceContainerHighest = Color(0xFFE6E0E9),
        outline = Color(0xFF7A757F),
        outlineVariant = Color(0xFFCAC4CF),
        inverseSurface = Color(0xFF322F35),
        inverseOnSurface = Color(0xFFF5EFF7),
        inversePrimary = Color(0xFFD0B2FF)
    )

    ThemeMode.CRIMSON_VELVET -> lightColorScheme(
        primary = Color(0xFFA82C4C),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFD9DF),
        onPrimaryContainer = Color(0xFF3F0014),
        secondary = Color(0xFF75565B),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFFFD9DF),
        onSecondaryContainer = Color(0xFF2B1519),
        tertiary = Color(0xFF7A5732),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFFFDDB9),
        onTertiaryContainer = Color(0xFF2C1600),
        background = Color(0xFFFFF8F8),
        onBackground = Color(0xFF22191B),
        surface = Color(0xFFFFF8F8),
        onSurface = Color(0xFF22191B),
        surfaceVariant = Color(0xFFF3DDE0),
        onSurfaceVariant = Color(0xFF524345),
        surfaceDim = Color(0xFFE7D6D8),
        surfaceBright = Color(0xFFFFF8F8),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFFF0F1),
        surfaceContainer = Color(0xFFFBEAEC),
        surfaceContainerHigh = Color(0xFFF5E4E6),
        surfaceContainerHighest = Color(0xFFEFDFE1),
        outline = Color(0xFF847375),
        outlineVariant = Color(0xFFD6C2C4),
        inverseSurface = Color(0xFF382E2F),
        inverseOnSurface = Color(0xFFFEEDEE),
        inversePrimary = Color(0xFFFFB2BC)
    )

    ThemeMode.AMBER_ESPRESSO -> lightColorScheme(
        primary = Color(0xFF885200),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFFFDDB7),
        onPrimaryContainer = Color(0xFF2C1700),
        secondary = Color(0xFF715A41),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFFDDCBD),
        onSecondaryContainer = Color(0xFF281805),
        tertiary = Color(0xFF55643B),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFD8EAB6),
        onTertiaryContainer = Color(0xFF141F02),
        background = Color(0xFFFFF8F3),
        onBackground = Color(0xFF211A14),
        surface = Color(0xFFFFF8F3),
        onSurface = Color(0xFF211A14),
        surfaceVariant = Color(0xFFF1DFD0),
        onSurfaceVariant = Color(0xFF50453A),
        surfaceDim = Color(0xFFE6D7CB),
        surfaceBright = Color(0xFFFFF8F3),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFFFF1E7),
        surfaceContainer = Color(0xFFFAECE0),
        surfaceContainerHigh = Color(0xFFF4E6DA),
        surfaceContainerHighest = Color(0xFFEEE0D4),
        outline = Color(0xFF827568),
        outlineVariant = Color(0xFFD4C4B5),
        inverseSurface = Color(0xFF372F27),
        inverseOnSurface = Color(0xFFFDEEE2),
        inversePrimary = Color(0xFFFFBE64)
    )

    ThemeMode.NORD_FROST -> lightColorScheme(
        primary = Color(0xFF236478),
        onPrimary = Color(0xFFFFFFFF),
        primaryContainer = Color(0xFFC3ECFA),
        onPrimaryContainer = Color(0xFF001F28),
        secondary = Color(0xFF4C616B),
        onSecondary = Color(0xFFFFFFFF),
        secondaryContainer = Color(0xFFCFE6F1),
        onSecondaryContainer = Color(0xFF081E27),
        tertiary = Color(0xFF556347),
        onTertiary = Color(0xFFFFFFFF),
        tertiaryContainer = Color(0xFFD8E8C5),
        onTertiaryContainer = Color(0xFF131F09),
        background = Color(0xFFF6FAFC),
        onBackground = Color(0xFF171C1F),
        surface = Color(0xFFF6FAFC),
        onSurface = Color(0xFF171C1F),
        surfaceVariant = Color(0xFFDCE4E8),
        onSurfaceVariant = Color(0xFF40484C),
        surfaceDim = Color(0xFFD6DADF),
        surfaceBright = Color(0xFFF6FAFC),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF0F4F7),
        surfaceContainer = Color(0xFFEAEFF2),
        surfaceContainerHigh = Color(0xFFE4E9EC),
        surfaceContainerHighest = Color(0xFFDFE3E7),
        outline = Color(0xFF70787D),
        outlineVariant = Color(0xFFC0C8CC),
        inverseSurface = Color(0xFF2C3134),
        inverseOnSurface = Color(0xFFEDF1F4),
        inversePrimary = Color(0xFF88C0D0)
    )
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
 * Complete Material Design 3 Type Scale using Inter.
 */
val TrebleWaveTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.25).sp
    ),
    displayMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 45.sp,
        lineHeight = 52.sp,
        letterSpacing = 0.sp
    ),
    displaySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = 0.sp
    ),
    headlineLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 30.sp,
        lineHeight = 38.sp,
        letterSpacing = 0.sp
    ),
    headlineMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 34.sp,
        letterSpacing = 0.sp
    ),
    headlineSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp
    ),
    titleLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = 0.sp
    ),
    titleMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.5.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.15.sp
    ),
    titleSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.5.sp,
        lineHeight = 21.sp,
        letterSpacing = 0.35.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.25.sp
    ),
    bodySmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.35.sp
    ),
    labelLarge = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.1.sp
    ),
    labelMedium = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        letterSpacing = 0.4.sp
    ),
    labelSmall = TextStyle(
        fontFamily = InterFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.4.sp
    )
)

/**
 * Complete Material Design 3 Shape Scale.
 */
val TrebleWaveShapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun YtmClientTheme(
    appearanceMode: AppAppearanceMode = AppAppearanceMode.SYSTEM,
    themeMode: ThemeMode = ThemeMode.DYNAMIC_YOU,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (appearanceMode) {
        AppAppearanceMode.SYSTEM -> systemDark
        AppAppearanceMode.DARK -> true
        AppAppearanceMode.LIGHT -> false
    }
    val context = LocalContext.current
    val dynamicScheme = if (themeMode == ThemeMode.DYNAMIC_YOU && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else {
        null
    }

    val colorScheme = colorSchemeFor(
        mode = themeMode,
        darkTheme = darkTheme,
        dynamicScheme = dynamicScheme
    )
    TrebleWaveColors.syncFromColorScheme(colorScheme)

    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = TrebleWaveTypography,
            shapes = TrebleWaveShapes,
            content = content
        )
    }
}
