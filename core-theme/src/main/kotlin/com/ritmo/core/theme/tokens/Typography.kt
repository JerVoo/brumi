package com.ritmo.core.theme.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** Fonts available to theme packages, by key. Bundled fonts are added here in later phases. */
object FontLibrary {
    fun family(key: String): FontFamily =
        when (key) {
            "sans" -> FontFamily.SansSerif
            "serif" -> FontFamily.Serif
            "mono" -> FontFamily.Monospace
            "cursive" -> FontFamily.Cursive
            else -> FontFamily.Default
        }
}

/** Font choice of a theme. Sizes are fixed by the engine for legibility while driving. */
@Immutable
data class ThemeFonts(
    val displayKey: String,
    val bodyKey: String,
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
) {
    /** Applies the theme's text transform (for example uppercase in pixel themes). */
    fun transform(text: String): String = if (fonts.uppercaseLabels) text.uppercase() else text

    companion object {
        fun from(fonts: ThemeFonts): ThemeTypography {
            val display = FontLibrary.family(fonts.displayKey)
            val body = FontLibrary.family(fonts.bodyKey)
            val heavy = FontWeight(fonts.displayWeight)
            val spacing: TextUnit = fonts.letterSpacingEm.em
            return ThemeTypography(
                fonts = fonts,
                display =
                    TextStyle(
                        fontFamily = display,
                        fontWeight = heavy,
                        fontSize = 30.sp,
                        lineHeight = 32.sp,
                        letterSpacing = spacing,
                    ),
                headline =
                    TextStyle(
                        fontFamily = display,
                        fontWeight = heavy,
                        fontSize = 22.sp,
                        lineHeight = 26.sp,
                        letterSpacing = spacing,
                    ),
                number =
                    TextStyle(
                        fontFamily = display,
                        fontWeight = heavy,
                        fontSize = 24.sp,
                        lineHeight = 26.sp,
                        letterSpacing = spacing,
                    ),
                title =
                    TextStyle(
                        fontFamily = body,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        lineHeight = 20.sp,
                        letterSpacing = spacing,
                    ),
                body =
                    TextStyle(
                        fontFamily = body,
                        fontWeight = FontWeight.Medium,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        letterSpacing = spacing,
                    ),
                label =
                    TextStyle(
                        fontFamily = body,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        lineHeight = 18.sp,
                        letterSpacing = spacing,
                    ),
                caption =
                    TextStyle(
                        fontFamily = body,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        lineHeight = 17.sp,
                        letterSpacing = spacing,
                    ),
            )
        }
    }
}
