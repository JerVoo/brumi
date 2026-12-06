package com.ritmo.core.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import com.ritmo.core.theme.icons.ThemeIcons
import com.ritmo.core.theme.slots.ThemeSlots
import com.ritmo.core.theme.tokens.MapPalette
import com.ritmo.core.theme.tokens.ThemeColors
import com.ritmo.core.theme.tokens.ThemeShapes
import com.ritmo.core.theme.tokens.ThemeTypography
import com.ritmo.core.theme.tokens.ThemeVariant

/** A [ThemeSpec] with the day or night variant chosen: what components actually draw with. */
@Immutable
class ResolvedTheme(val spec: ThemeSpec, val isNight: Boolean) {
    val variant: ThemeVariant = spec.variant(isNight)
    val colors: ThemeColors get() = variant.colors
    val map: MapPalette get() = variant.map
    val shapes: ThemeShapes get() = spec.shapes
    val icons: ThemeIcons get() = spec.icons
    val slots: ThemeSlots get() = spec.slots
    val typography: ThemeTypography = ThemeTypography.from(spec.fonts)
}

val LocalRitmoTheme =
    staticCompositionLocalOf<ResolvedTheme> {
        error("No RitmoTheme provided. Wrap the UI in RitmoTheme(spec, isNight) { ... }.")
    }

/**
 * Provides the theme to everything inside [content]. Material components underneath get a colour scheme
 * derived from the theme tokens, so they follow the theme too.
 */
@Composable
fun RitmoTheme(spec: ThemeSpec, isNight: Boolean, content: @Composable () -> Unit) {
    val resolved = remember(spec, isNight) { ResolvedTheme(spec, isNight) }
    val scheme = remember(resolved) { resolved.colors.toMaterialScheme() }
    CompositionLocalProvider(LocalRitmoTheme provides resolved) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Shorthand accessors: `RitmoTheme.colors.accent`, `RitmoTheme.slots.toast(...)`. */
object RitmoTheme {
    val current: ResolvedTheme
        @Composable @ReadOnlyComposable
        get() = LocalRitmoTheme.current
    val colors: ThemeColors
        @Composable @ReadOnlyComposable
        get() = LocalRitmoTheme.current.colors
    val map: MapPalette
        @Composable @ReadOnlyComposable
        get() = LocalRitmoTheme.current.map
    val shapes: ThemeShapes
        @Composable @ReadOnlyComposable
        get() = LocalRitmoTheme.current.shapes
    val typography: ThemeTypography
        @Composable @ReadOnlyComposable
        get() = LocalRitmoTheme.current.typography
    val slots: ThemeSlots
        @Composable @ReadOnlyComposable
        get() = LocalRitmoTheme.current.slots
}

private fun ThemeColors.toMaterialScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = accent,
        onPrimary = onAccent,
        primaryContainer = accent,
        onPrimaryContainer = onAccent,
        secondary = positive,
        onSecondary = onAccent,
        background = background,
        onBackground = onPanel,
        surface = panel,
        onSurface = onPanel,
        surfaceVariant = panelAlt,
        onSurfaceVariant = onPanel,
        surfaceContainer = panel,
        surfaceContainerHigh = panelAlt,
        surfaceContainerHighest = panelAlt,
        surfaceContainerLow = panel,
        surfaceContainerLowest = panel,
        outline = border,
        outlineVariant = border,
        error = danger,
        onError = onDanger,
        scrim = scrim,
    )
}
