package ovh.battistella.sillon.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/** [drag] goes on what the finger touches, [shift] on what follows it. */
class Swipe(val drag: Modifier, val shift: Modifier)

/**
 * A swipe that does something once it goes far or fast enough, then springs back. [onBackward] is
 * left or up, [onForward] right or down; a null side resists the finger. Every action also has a
 * button: a swipe is only the shorter way.
 */
@Composable
fun rememberSwipe(
    orientation: Orientation,
    onBackward: (() -> Unit)? = null,
    onForward: (() -> Unit)? = null,
    threshold: Dp = 72.dp,
): Swipe {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val offset = remember { Animatable(0f) }
    val distance = with(density) { threshold.toPx() }
    val fling = with(density) { FLING.toPx() }
    val state = rememberDraggableState { delta ->
        val side = if (offset.value + delta < 0) onBackward else onForward
        scope.launch { offset.snapTo(offset.value + delta * if (side == null) RESISTANCE else 1f) }
    }
    val drag = Modifier.draggable(
        state = state,
        orientation = orientation,
        onDragStopped = { velocity ->
            when (swipeSide(offset.value, velocity, distance, fling)) {
                -1 -> onBackward
                1 -> onForward
                else -> null
            }?.let { action ->
                haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                action()
            }
            scope.launch { offset.animateTo(0f, spring(stiffness = Spring.StiffnessMediumLow)) }
        },
    )
    val shift = Modifier.graphicsLayer {
        if (orientation == Orientation.Horizontal) translationX = offset.value else translationY = offset.value
    }
    return Swipe(drag, shift)
}

/** -1 for a swipe left or up, 1 for right or down, 0 when it was let go too early or thrown back. */
internal fun swipeSide(offset: Float, velocity: Float, distance: Float, fling: Float): Int = when {
    offset < 0 && velocity < fling && (offset <= -distance || velocity <= -fling) -> -1
    offset > 0 && velocity > -fling && (offset >= distance || velocity >= fling) -> 1
    else -> 0
}

private val FLING = 600.dp
private const val RESISTANCE = 0.2f
