package app.brumi.core.theme.tokens

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/**
 * Corner style token. Themes pick one per surface kind; screens never construct shapes themselves.
 */
@Immutable
sealed interface ShapeSpec {
    fun toShape(): Shape

    /** Ordinary rounded corners. */
    data class Rounded(val radius: Dp) : ShapeSpec {
        override fun toShape(): Shape = RoundedCornerShape(radius)
    }

    /** Rounded corners except a sharp top-left one, like a tab or a sign (Brumi). */
    data class Tab(val radius: Dp) : ShapeSpec {
        override fun toShape(): Shape =
            RoundedCornerShape(topStart = 0.dp, topEnd = radius, bottomEnd = radius, bottomStart = radius)
    }

    /** Square corners. */
    data object Straight : ShapeSpec {
        override fun toShape(): Shape = RectangleShape
    }

    /** Fully rounded ends (pills and circles). */
    data object Pill : ShapeSpec {
        override fun toShape(): Shape = CircleShape
    }

    /** Diagonally cut corners. When [onlyBottomEnd] is set only the bottom-right corner is cut (cyberpunk style). */
    data class Cut(val size: Dp, val onlyBottomEnd: Boolean = false) : ShapeSpec {
        override fun toShape(): Shape =
            if (onlyBottomEnd) {
                CutCornerShape(topStart = 0.dp, topEnd = 0.dp, bottomEnd = size, bottomStart = 0.dp)
            } else {
                CutCornerShape(size)
            }
    }

    /** Pixel-art staircase corners: [steps] steps of [step] each. */
    data class Stepped(val step: Dp, val steps: Int = 2) : ShapeSpec {
        override fun toShape(): Shape = SteppedCornerShape(step, steps)
    }
}

/** Rectangle whose corners are drawn as a staircase, like 8-bit game panels. */
class SteppedCornerShape(private val step: Dp, private val steps: Int) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val s = with(density) { step.toPx() }.coerceAtMost(minOf(size.width, size.height) / (2f * steps + 1f))
        val w = size.width
        val h = size.height
        val n = steps
        val path =
            Path().apply {
                // Top edge, left to right.
                moveTo(s * n, 0f)
                lineTo(w - s * n, 0f)
                // Top-right staircase down.
                for (i in 1..n) {
                    lineTo(w - s * (n - i), s * (i - 1))
                    lineTo(w - s * (n - i), s * i)
                }
                lineTo(w, h - s * n)
                // Bottom-right staircase.
                for (i in 1..n) {
                    lineTo(w - s * (i - 1), h - s * (n - i))
                    lineTo(w - s * i, h - s * (n - i))
                }
                lineTo(s * n, h)
                // Bottom-left staircase.
                for (i in 1..n) {
                    lineTo(s * (n - i), h - s * (i - 1))
                    lineTo(s * (n - i), h - s * i)
                }
                lineTo(0f, s * n)
                // Top-left staircase.
                for (i in 1..n) {
                    lineTo(s * (i - 1), s * (n - i))
                    lineTo(s * i, s * (n - i))
                }
                close()
            }
        return Outline.Generic(path)
    }

    override fun equals(other: Any?): Boolean =
        other is SteppedCornerShape && other.step == step && other.steps == steps

    override fun hashCode(): Int = 31 * step.hashCode() + steps
}

/** Shapes used by the components, per kind of surface. */
@Immutable
data class ThemeShapes(
    /** Large surfaces: cards, sheets, banners. */
    val panel: ShapeSpec,
    /** Buttons, list rows, tiles, inputs. */
    val control: ShapeSpec,
    /** Small badges and the lane boxes. */
    val badge: ShapeSpec,
    /** Chips, tags and prominent buttons such as Stop. */
    val chip: ShapeSpec = control,
) {
    val panelShape: Shape = panel.toShape()
    val controlShape: Shape = control.toShape()
    val badgeShape: Shape = badge.toShape()
    val chipShape: Shape = chip.toShape()

    /** Panel shape with only the top corners shaped, for sheets docked to the bottom edge. */
    val sheetShape: Shape =
        when (panel) {
            is ShapeSpec.Rounded -> RoundedCornerShape(topStart = panel.radius + 4.dp, topEnd = panel.radius + 4.dp)
            else -> RectangleShape
        }
}
