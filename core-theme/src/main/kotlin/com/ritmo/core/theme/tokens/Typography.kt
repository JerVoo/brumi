package com.ritmo.core.theme.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.ritmo.core.theme.R

/**
 * Fonts available to theme packages, by key. All bundled fonts are open-licence Google Fonts; their licence
 * texts are in assets/licenses/fonts.
 */
object FontLibrary {
    private val weights = listOf(400, 500, 600, 700, 800, 900)

    /** A variable font file, instantiated at the usual weights. */
    private fun variable(res: Int, min: Int = 400, max: Int = 900): FontFamily =
        FontFamily(
            weights.map { w ->
                val clamped = w.coerceIn(min, max)
                Font(
                    res,
                    FontWeight(w),
                    variationSettings = FontVariation.Settings(FontVariation.weight(clamped)),
                )
            },
        )

    private val families: Map<String, FontFamily> by lazy {
        mapOf(
            "inter" to variable(R.font.inter),
            "pixelify" to variable(R.font.pixelify_sans, max = 700),
            "silkscreen" to
                FontFamily(
                    Font(R.font.silkscreen_regular, FontWeight.Normal),
                    Font(R.font.silkscreen_bold, FontWeight.Bold),
                ),
            "courier-prime" to
                FontFamily(
                    Font(R.font.courier_prime_regular, FontWeight.Normal),
                    Font(R.font.courier_prime_bold, FontWeight.Bold),
                ),
            "vt323" to FontFamily(Font(R.font.vt323, FontWeight.Normal)),
            "cinzel" to variable(R.font.cinzel),
            "special-elite" to FontFamily(Font(R.font.special_elite, FontWeight.Normal)),
            "orbitron" to variable(R.font.orbitron),
            "rajdhani" to
                FontFamily(
                    Font(R.font.rajdhani_medium, FontWeight.Medium),
                    Font(R.font.rajdhani_bold, FontWeight.Bold),
                ),
            "sans" to FontFamily.SansSerif,
            "serif" to FontFamily.Serif,
            "mono" to FontFamily.Monospace,
        )
    }

    val keys: Set<String> get() = families.keys

    fun family(key: String): FontFamily = families[key] ?: FontFamily.Default
}

/** Font choice of a theme. Sizes are fixed by the engine for legibility while driving. */
@Immutable
data class ThemeFonts(
    /** Distances, headings. */
    val displayKey: String,
    /** Running text, labels. */
    val bodyKey: String,
    /** Speed, minutes, clock times. Defaults to the display font. */
    val numberKey: String = displayKey,
    /** Small tags and badges (arcade terminal text, cyberpunk tags). Defaults to the body font. */
    val accentKey: String = bodyKey,
    val displayWeight: Int = 800,
    val uppercaseLabels: Boolean = false,
    val letterSpacingEm: Float = 0f,
)

/** Resolved text styles used by all components. */
@Immutable
data class ThemeTypography(
    val fonts: ThemeFonts,
    /** Large numbers: distance in the instruction banner. */
    val display: TextStyle,
    /** Screen and dialog titles. */
    val headline: TextStyle,
    /** Bold numbers such as speed and ETA minutes. */
    val number: TextStyle,
    val title: TextStyle,
    val body: TextStyle,
    val label: TextStyle,
    val caption: TextStyle,
    /** Tags and terminal-style text. */
    val accent: TextStyle,
) {
    /** Applies the theme's text transform (for example uppercase in pixel themes). */
    fun transform(text: String): String = if (fonts.uppercaseLabels) text.uppercase() else text

    companion object {
        fun from(fonts: ThemeFonts): ThemeTypography {
            val display = FontLibrary.family(fonts.displayKey)
            val body = FontLibrary.family(fonts.bodyKey)
            val number = FontLibrary.family(fonts.numberKey)
            val accent = FontLibrary.family(fonts.accentKey)
            val heavy = FontWeight(fonts.displayWeight)
            val spacing: TextUnit = fonts.letterSpacingEm.em

            fun style(family: FontFamily, weight: FontWeight, size: Int, line: Int) =
                TextStyle(
                    fontFamily = family,
                    fontWeight = weight,
                    fontSize = size.sp,
                    lineHeight = line.sp,
                    letterSpacing = spacing,
                )
            return ThemeTypography(
                fonts = fonts,
                display = style(display, heavy, 30, 34),
                headline = style(display, heavy, 22, 26),
                number = style(number, heavy, 24, 26),
                title = style(body, FontWeight.Bold, 17, 21),
                body = style(body, FontWeight.Medium, 15, 20),
                label = style(body, FontWeight.Bold, 15, 19),
                caption = style(body, FontWeight.Medium, 13, 17),
                accent = style(accent, FontWeight.Bold, 15, 19),
            )
        }
    }
}
