package app.brumi.core.theme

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
import app.brumi.core.theme.icons.ThemeIcons
import app.brumi.core.theme.slots.ThemeSlots
import app.brumi.core.theme.tokens.MapPalette
import app.brumi.core.theme.tokens.ThemeColors
import app.brumi.core.theme.tokens.ThemeShapes
import app.brumi.core.theme.tokens.ThemeTypography
import app.brumi.core.theme.tokens.ThemeVariant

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

val LocalBrumiTheme =
    staticCompositionLocalOf<ResolvedTheme> {
        error("No BrumiTheme provided. Wrap the UI in BrumiTheme(spec, isNight) { ... }.")
    }

/**
 * Provides the theme to everything inside [content]. Material components underneath get a colour scheme
 * derived from the theme tokens, so they follow the theme too.
 */
@Composable
fun BrumiTheme(spec: ThemeSpec, isNight: Boolean, content: @Composable () -> Unit) {
    val resolved = remember(spec, isNight) { ResolvedTheme(spec, isNight) }
    val scheme = remember(resolved) { resolved.colors.toMaterialScheme() }
    CompositionLocalProvider(LocalBrumiTheme provides resolved) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Shorthand accessors: `BrumiTheme.colors.accent`, `BrumiTheme.slots.toast(...)`. */
object BrumiTheme {
    val current: ResolvedTheme
        @Composable @ReadOnlyComposable
        get() = LocalBrumiTheme.current
    val colors: ThemeColors
        @Composable @ReadOnlyComposable
        get() = LocalBrumiTheme.current.colors
    val map: MapPalette
        @Composable @ReadOnlyComposable
        get() = LocalBrumiTheme.current.map
    val shapes: ThemeShapes
        @Composable @ReadOnlyComposable
        get() = LocalBrumiTheme.current.shapes
    val typography: ThemeTypography
        @Composable @ReadOnlyComposable
        get() = LocalBrumiTheme.current.typography
    val slots: ThemeSlots
        @Composable @ReadOnlyComposable
        get() = LocalBrumiTheme.current.slots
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
