package app.brumi.core.theme.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier

/** Short, calm motion for everything that appears: long enough to follow, short enough not to wait for. */
object Motion {
    const val MILLIS = 260

    fun <T> spec() = tween<T>(MILLIS, easing = FastOutSlowInEasing)

    // Movement only, no fading: a fade shows what is behind (white, or the map) and looks muddy in dark themes.
    val enterFromTop: EnterTransition get() = slideInVertically(spec()) { -it }
    val exitToTop: ExitTransition get() = slideOutVertically(spec()) { -it }
    val enterFromBottom: EnterTransition get() = slideInVertically(spec()) { it }
    val exitToBottom: ExitTransition get() = slideOutVertically(spec()) { it }

    /** A part that grows in place in a column (warnings, lanes), pushing the rest aside smoothly. */
    val grow: EnterTransition get() = expandVertically(spec())
    val shrink: ExitTransition get() = shrinkVertically(spec())

    /** A deeper page pushes the one before out to the left; back pushes the other way. No gap in between. */
    fun pageEnter(forward: Boolean): EnterTransition = slideInHorizontally(spec()) { if (forward) it else -it }

    fun pageExit(forward: Boolean): ExitTransition = slideOutHorizontally(spec()) { if (forward) -it else it }
}

/** Which side something slides in from. */
enum class Edge { TOP, BOTTOM, NONE }

/**
 * Shows [content] for [value] while it is not null, sliding in from [from] and back out again. The last value
 * stays drawn while it leaves.
 */
@Composable
fun <T : Any> SlideIn(
    value: T?,
    from: Edge,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    var last by remember { mutableStateOf(value) }
    if (value != null) last = value
    AnimatedVisibility(
        visible = value != null,
        modifier = modifier,
        enter =
            when (from) {
                Edge.TOP -> Motion.enterFromTop
                Edge.BOTTOM -> Motion.enterFromBottom
                Edge.NONE -> Motion.grow
            },
        exit =
            when (from) {
                Edge.TOP -> Motion.exitToTop
                Edge.BOTTOM -> Motion.exitToBottom
                Edge.NONE -> Motion.shrink
            },
    ) { last?.let { content(it) } }
}

/** Shows [content] while [visible], sliding in from [from]. */
@Composable
fun SlideIn(
    visible: Boolean,
    from: Edge,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) = SlideIn(if (visible) Unit else null, from, modifier) { content() }

/**
 * [content] for [value]; when [key] changes (a new maneuver, not a new distance), the new one comes down from the
 * top while the old one leaves upwards.
 */
@Composable
fun <T> ChangeFromTop(
    value: T,
    key: (T) -> Any?,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    AnimatedContent(
        targetState = value,
        modifier = modifier,
        contentKey = key,
        transitionSpec = {
            (Motion.enterFromTop togetherWith Motion.exitToTop).using(SizeTransform(clip = false))
        },
        label = "change",
    ) { content(it) }
}
