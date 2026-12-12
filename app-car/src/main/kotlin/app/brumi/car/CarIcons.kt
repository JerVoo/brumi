package app.brumi.car

import android.graphics.Bitmap
import androidx.car.app.model.CarColor
import androidx.car.app.model.CarIcon
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.graphics.drawable.IconCompat
import app.brumi.core.model.Lane
import app.brumi.core.model.ReportType
import app.brumi.core.theme.ThemeSpec
import app.brumi.core.theme.components.drawGlyph
import app.brumi.core.theme.tokens.BadgeShape

/** Turns the theme's icons into images for the car templates: the car screen uses the same icons as the phone. */
internal class CarIcons(private val spec: ThemeSpec, private val night: Boolean) {
    private val variant = spec.variant(night)

    /** A plain one-colour icon (maneuvers, actions), drawn in [tint]; the car shows it as drawn. */
    fun glyph(key: String, tint: Color = variant.colors.onPanel, px: Int = SIZE): CarIcon? {
        val glyph = spec.icons[key] ?: return null
        return icon(px, px) { drawGlyph(glyph, tint) }
    }

    /** The report icon as a badge in the theme's colours, as on the phone's report tiles. */
    fun report(type: ReportType, px: Int = SIZE): CarIcon {
        val style = variant.badge
        val color = variant.reportColor(type)
        val fill = style.fill.resolve(color, variant.colors)
        val stroke = style.stroke.resolve(color, variant.colors)
        val glyphColor = style.glyph.resolve(color, variant.colors)
        val glyph = spec.icons[type.key]
        return icon(px, px) {
            val sw = px * 0.06f
            val r = size.minDimension / 2 - sw
            when (style.shape) {
                BadgeShape.Square -> drawRect(fill, Offset(center.x - r, center.y - r), Size(r * 2, r * 2))
                else -> drawCircle(fill, r)
            }
            drawCircle(stroke, r, style = Stroke(sw))
            if (glyph != null) {
                val g = size.minDimension * style.glyphScale
                val inset = (size.minDimension - g) / 2
                drawContext.transform.translate(inset, inset)
                scale(style.glyphScale, style.glyphScale, pivot = Offset.Zero) { drawGlyph(glyph, glyphColor) }
                drawContext.transform.translate(-inset, -inset)
            }
        }
    }

    /** The car draws its cards dark: lane arrows use the theme's night text colours. */
    private val onCard = spec.variant(true).colors

    /** Lane arrows side by side; recommended lanes bright, others dimmed. */
    fun lanes(lanes: List<Lane>): CarIcon {
        val cell = LANE_CELL
        return icon(cell * lanes.size, cell) {
            lanes.forEachIndexed { i, lane ->
                val tint = if (lane.recommended) onCard.onPanel else onCard.onPanelMuted
                lane.iconKeys { spec.icons[it] != null }.forEach { key ->
                    val glyph = spec.icons[key] ?: spec.icons["straight"] ?: return@forEach
                    drawContext.transform.translate(i * cell.toFloat(), 0f)
                    scale(cell / size.height, cell / size.height, pivot = Offset.Zero) {
                        drawGlyph(glyph, tint)
                    }
                    drawContext.transform.translate(-i * cell.toFloat(), 0f)
                }
            }
        }
    }

    /** The theme's accent for buttons and the arrival time. */
    val accent: CarColor
        get() =
            CarColor.createCustom(
                spec
                    .variant(false)
                    .colors.accent
                    .toArgb(),
                spec
                    .variant(true)
                    .colors.accent
                    .toArgb(),
            )

    private fun icon(
        w: Int,
        h: Int,
        draw: DrawScope.() -> Unit,
    ): CarIcon {
        // Never tinted: the host would paint every pixel in one colour and lose the theme's colours
        // (a tinted report badge turned into a white blob in the head unit).
        return CarIcon.Builder(IconCompat.createWithBitmap(render(w, h, draw))).build()
    }

    companion object {
        const val SIZE = 96
        const val LANE_CELL = 64

        fun render(
            w: Int,
            h: Int,
            draw: DrawScope.() -> Unit,
        ): Bitmap {
            val image = ImageBitmap(w, h)
            CanvasDrawScope().draw(
                Density(1f),
                LayoutDirection.Ltr,
                Canvas(image),
                Size(w.toFloat(), h.toFloat()),
                draw,
            )
            return image.asAndroidBitmap()
        }
    }
}
