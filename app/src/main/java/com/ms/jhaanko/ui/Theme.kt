package com.ms.jhaanko.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ms.jhaanko.R
import com.ms.jhaanko.peek.CharacterId
import com.ms.jhaanko.peek.Festival

val Ink = Color(0xFF1D1838)
val BatteryGreen = Color(0xFF2ED573)

/** Every character brings its own colours; the whole home screen follows the chosen one. */
@Immutable
data class Palette(
    /** Behind the character, and the lighter disc in it. */
    val stage: Color,
    val disc: Color,
    /** Buttons and selections. White text is readable on it. */
    val deep: Color,
    /** Small text on [stage]. */
    val onStage: Color = Color.White,
) {
    companion object {
        private val Billu = Palette(Color(0xFF3F2FD0), Color(0xFF5344E4), Color(0xFF3B2BC0))

        /** During a festival its colours replace those of the character. */
        fun of(characterKey: String, festival: Festival?): Palette = when (festival) {
            Festival.CHRISTMAS -> Palette(Color(0xFF0C5C44), Color(0xFF14755A), Color(0xFFC3202B))
            Festival.NEW_YEAR -> Palette(Color(0xFF17124A), Color(0xFF2A2273), Color(0xFF5B3FD6))
            null -> of(characterKey)
        }

        /** Photo characters are keyed differently and use the default. */
        fun of(characterKey: String): Palette = when (CharacterId.entries.find { it.name == characterKey }) {
            CharacterId.BILLU, null -> Billu
            CharacterId.PANDA -> Palette(Color(0xFFFF7BA5), Color(0xFFFF97B9), Color(0xFFC22C62), onStage = Ink)
            CharacterId.MENDU -> Palette(Color(0xFF08795A), Color(0xFF138F6C), Color(0xFF07724D))
            CharacterId.MIRCHI -> Palette(Color(0xFFFFB01F), Color(0xFFFFC34F), Color(0xFFC4271F), onStage = Ink)
            CharacterId.BHOOTU -> Palette(Color(0xFF3A2A78), Color(0xFF4E3B97), Color(0xFF5A3FC0))
            CharacterId.CHAI -> Palette(Color(0xFF1597A8), Color(0xFF33ACBC), Color(0xFF0B6A78), onStage = Ink)
            CharacterId.SAMOSA -> Palette(Color(0xFFE8503A), Color(0xFFF26C55), Color(0xFFB2301D), onStage = Ink)
            CharacterId.ROBO -> Palette(Color(0xFF2468F2), Color(0xFF4682FA), Color(0xFF1348BC))
        }
    }
}

private val DarkSheet = Color(0xFF1B1730)

private fun lightColors(deep: Color) = lightColorScheme(
    primary = deep,
    onPrimary = Color.White,
    primaryContainer = lerp(Color.White, deep, 0.12f),
    onPrimaryContainer = Ink,
    secondaryContainer = Color(0xFFDDF7E6),
    onSecondaryContainer = Ink,
    secondary = Color(0xFF0B6B3A),
    onSecondary = Color.White,
    tertiaryContainer = Color(0xFFFFE9A8),
    onTertiaryContainer = Ink,
    background = Color.White,
    onBackground = Ink,
    surface = Color.White,
    onSurface = Ink,
    onSurfaceVariant = Color(0xFF5C5777),
    surfaceContainerLow = Color.White,
    surfaceContainerHigh = Color(0xFFEFEEF7),
    surfaceContainerHighest = Color(0xFFE4E2F0),
    outline = Color(0xFF85809F),
    outlineVariant = Color(0xFFC9C6DA),
)

private fun darkColors(deep: Color): ColorScheme {
    val accent = lerp(deep, Color.White, 0.62f)
    return darkColorScheme(
        primary = accent,
        onPrimary = Ink,
        primaryContainer = lerp(DarkSheet, accent, 0.25f),
        onPrimaryContainer = Color.White,
        secondaryContainer = Color(0xFF123F2A),
        onSecondaryContainer = Color(0xFFDDF7E6),
        secondary = Color(0xFF8FE8B4),
        onSecondary = Ink,
        tertiaryContainer = Color(0xFF574613),
        onTertiaryContainer = Color(0xFFFFE9A8),
        background = DarkSheet,
        onBackground = Color(0xFFF1EFFF),
        surface = DarkSheet,
        onSurface = Color(0xFFF1EFFF),
        onSurfaceVariant = Color(0xFFB9B4D6),
        surfaceContainerLow = DarkSheet,
        surfaceContainerHigh = Color(0xFF2C2748),
        surfaceContainerHighest = Color(0xFF3A3459),
        outline = Color(0xFF8F89AF),
        outlineVariant = Color(0xFF4A4468),
    )
}

/** The one place to change the typeface of the app. */
@OptIn(ExperimentalTextApi::class)
private val AppFont: FontFamily = FontFamily(
    // One variable file holds every weight.
    listOf(FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold).map { weight ->
        Font(R.font.baloo2, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))
    },
)

private fun TextStyle.app(weight: FontWeight) = copy(fontFamily = AppFont, fontWeight = weight, letterSpacing = 0.sp)

private val AppTypography = Typography().run {
    copy(
        headlineLarge = headlineLarge.app(FontWeight.ExtraBold),
        headlineSmall = headlineSmall.app(FontWeight.ExtraBold),
        titleLarge = titleLarge.app(FontWeight.ExtraBold),
        titleMedium = titleMedium.app(FontWeight.Bold),
        titleSmall = titleSmall.app(FontWeight.SemiBold),
        bodyLarge = bodyLarge.app(FontWeight.Medium),
        bodyMedium = bodyMedium.app(FontWeight.Medium),
        bodySmall = bodySmall.app(FontWeight.Medium),
        labelLarge = labelLarge.app(FontWeight.Bold),
    )
}

@Composable
fun JhaankoTheme(palette: Palette = Palette.of(""), content: @Composable () -> Unit) {
    val colors = if (isSystemInDarkTheme()) darkColors(palette.deep) else lightColors(palette.deep)
    MaterialTheme(colorScheme = colors, typography = AppTypography, content = content)
}
