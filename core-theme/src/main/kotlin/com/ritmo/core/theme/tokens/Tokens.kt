package com.ritmo.core.theme.tokens

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import com.ritmo.core.model.ReportType

/** UI colours of one variant (day or night) of a theme. Names follow the prototype's CSS variables. */
@Immutable
data class ThemeColors(
    /** Background behind full screens (prototype `--land`). */
    val background: Color,
    /** Panels, sheets, cards (`--pn`). */
    val panel: Color,
    /** Secondary surface: buttons, list rows, tiles (`--pn2`). */
    val panelAlt: Color,
    /** Text and icons on panels (`--pnInk`). */
    val onPanel: Color,
    /** Panel borders (`--pnB`). */
    val border: Color,
    /** Primary action and instruction background (`--acc`). */
    val accent: Color,
    val onAccent: Color,
    /** Destructive actions and over-limit speed (`--dan`). */
    val danger: Color,
    val onDanger: Color,
    /** Progress and good news (`--ok`). */
    val positive: Color,
    /** ETA minutes and positive text (`--okInk`). */
    val positiveText: Color,
    /** Warning banner surface and text (`--warn`, `--warnInk`). */
    val warning: Color,
    val onWarning: Color,
    /** Dim layer behind dialogs and sheets. */
    val scrim: Color,
    val isDark: Boolean,
)

/** Map colours. In phase 2 these feed the MapLibre style; until then the placeholder map uses them. */
@Immutable
data class MapPalette(
    val land: Color,
    val field: Color,
    val park: Color,
    val water: Color,
    val block: Color,
    val minorRoad: Color,
    val majorRoad: Color,
    val motorway: Color,
    val motorwayEdge: Color,
    val laneMarking: Color,
    val median: Color,
    val route: Color,
    val routeAlternative: Color,
    val busy: Color,
    val jam: Color,
    val vehicle: Color,
    val vehicleInner: Color,
    val label: Color,
    val tree: Color,
    val gantry: Color,
)

/** Visual effect under a panel: nothing, a soft shadow, a coloured glow, a hard offset shadow or an inner edge. */
@Immutable
sealed interface SurfaceEffect {
    data object None : SurfaceEffect

    data class Shadow(val elevation: Dp, val color: Color) : SurfaceEffect

    data class Glow(val radius: Dp, val color: Color) : SurfaceEffect

    data class HardOffset(val dx: Dp, val dy: Dp, val color: Color) : SurfaceEffect

    data class Inset(val width: Dp, val color: Color) : SurfaceEffect
}

/** Optional pattern drawn over panels. */
@Immutable
sealed interface Texture {
    data class Scanlines(val color: Color, val spacing: Dp) : Texture

    data class Dots(val color: Color, val spacing: Dp) : Texture

    data class Checker(val color: Color, val size: Dp) : Texture
}

/**
 * A colour that can depend on context. Theme packages use `@report`, `@contrast`, `@panel`, `@onPanel`,
 * `@accent` or a literal `#RRGGBB`.
 */
@Immutable
sealed interface ColorRef {
    data class Fixed(val color: Color) : ColorRef

    /** The colour of the report type being drawn. */
    data object Report : ColorRef

    /** Black or white, whichever reads best on the report colour. */
    data object ContrastOnReport : ColorRef

    data object Panel : ColorRef

    data object OnPanel : ColorRef

    data object Accent : ColorRef

    fun resolve(reportColor: Color, colors: ThemeColors): Color =
        when (this) {
            is Fixed -> color
            Report -> reportColor
            ContrastOnReport -> if (reportColor.luminance() > 0.45f) DARK_INK else Color.White
            Panel -> colors.panel
            OnPanel -> colors.onPanel
            Accent -> colors.accent
        }

    private companion object {
        val DARK_INK = Color(0xFF1B1B1B)
    }
}

enum class BadgeShape { Circle, Square, Diamond }

/** How a report icon badge is drawn (map tooltips, warnings, report tiles). */
@Immutable
data class BadgeStyle(
    val shape: BadgeShape,
    val fill: ColorRef,
    val stroke: ColorRef,
    val strokeWidth: Dp,
    val glyph: ColorRef,
    /** Glyph size as a fraction of the badge size. */
    val glyphScale: Float,
)

/** Colours of a report tile on the report screen. */
@Immutable
data class ReportTileStyle(val background: ColorRef, val content: ColorRef, val border: ColorRef)

@Immutable
data class SpeedSignStyle(val fill: Color, val ring: Color, val text: Color)

@Immutable
data class MatrixStyle(val background: Color, val cell: Color, val red: Color, val white: Color, val frame: Color)

/** Everything that differs between the day and the night look of a theme. */
@Immutable
data class ThemeVariant(
    val id: String,
    val colors: ThemeColors,
    val map: MapPalette,
    val reportColors: Map<ReportType, Color>,
    val badge: BadgeStyle,
    val reportTile: ReportTileStyle,
    val speedSign: SpeedSignStyle,
    val matrix: MatrixStyle,
    /** Asset path of the MapLibre style JSON (phase 2). */
    val mapStyleAsset: String?,
) {
    fun reportColor(type: ReportType): Color = reportColors[type] ?: colors.accent
}
