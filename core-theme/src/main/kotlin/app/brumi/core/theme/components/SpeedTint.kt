package app.brumi.core.theme.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import app.brumi.core.model.SpeedInfo
import app.brumi.core.theme.BrumiTheme

/** Colours of the current speed box: from its own colours towards the theme's danger colours. */
data class SpeedTint(val background: Color, val border: Color, val ink: Color, val muted: Color)

/**
 * Within the margin the box takes a step towards danger for every km/h over the limit; past the margin it is
 * fully danger. The in-between steps stay light enough for the normal ink, so the number stays readable.
 */
@Composable
fun speedTint(
    speed: SpeedInfo,
    background: Color,
    border: Color,
    ink: Color,
    muted: Color,
): SpeedTint {
    val c = BrumiTheme.current.colors
    val share = speed.overShare
    return when {
        share >= 1f -> SpeedTint(c.danger, c.danger, c.onDanger, c.onDanger)
        share <= 0f -> SpeedTint(background, border, ink, muted)
        else -> SpeedTint(lerp(background, c.danger, share * MAX_STEP), lerp(border, c.danger, share), ink, muted)
    }
}

/** How far the last step before "too fast" goes towards the danger colour. */
private const val MAX_STEP = 0.6f
