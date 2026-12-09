package io.github.ghostedlol.ultilauncher.ui.shade

import io.github.ghostedlol.ultilauncher.ui.theme.Motion
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * How far the shade is pulled down: 0 closed, 1 fully open. The grab handle on home drives it
 * with the finger, then it settles to open or closed; swiping up on the shade or back closes it.
 */
@Stable
class ShadeState {
    var progress by mutableFloatStateOf(0f)
        private set

    /** Height of the screen in px, set by the host. */
    var heightPx by mutableFloatStateOf(1f)

    /**
     * The first stop: the notifications panel's height as a fraction of the screen (set by the
     * host once it has measured the panel). A short pull settles here, a longer one opens fully.
     */
    var peek by mutableFloatStateOf(DEFAULT_PEEK)
        private set

    /** The panel changed height: keep a shade resting at the old stop on the new one. */
    fun updatePeek(value: Float) {
        val next = value.coerceIn(0.1f, 0.8f)
        if (abs(next - peek) < 0.002f) return
        val resting = job?.isActive != true && abs(progress - peek) < 0.002f
        peek = next
        if (resting) progress = next
    }

    /** True while only the notifications panel is showing (not the full shade). */
    val peeking: Boolean get() = progress > 0f && progress <= peek + 0.001f

    private var job: Job? = null

    /** True while any part of the shade is on screen. */
    val visible: Boolean get() = progress > 0f

    val isOpen: Boolean get() = progress >= 1f

    fun dragBy(dyPx: Float) {
        job?.cancel()
        progress = (progress + dyPx / heightPx).coerceIn(0f, 1f)
    }

    /** Finger lifted with [velocity] px/s (positive is down): fling to the nearer end. */
    fun settle(scope: CoroutineScope, velocity: Float) {
        animateTo(scope, settleTarget(progress, peek, velocity), velocity / heightPx)
    }

    /** Opens the whole shade. */
    fun open(scope: CoroutineScope) = animateTo(scope, 1f, 0f)

    /** Opens just the notifications panel. */
    fun openPeek(scope: CoroutineScope) = animateTo(scope, peek, 0f)

    fun close(scope: CoroutineScope) = animateTo(scope, 0f, 0f)

    /** Jumps without animating (state restore, tests). */
    fun snapTo(value: Float) {
        job?.cancel()
        progress = value.coerceIn(0f, 1f)
    }

    private fun animateTo(scope: CoroutineScope, target: Float, velocity: Float) {
        job?.cancel()
        job = scope.launch {
            animate(progress, target, velocity, Motion.shade()) { value, _ -> progress = value }
        }
    }

    companion object {
        private const val FLING = 900f
        const val DEFAULT_PEEK = 0.35f

        /**
         * Where a release at [progress] with [velocity] (px/s, positive down) lands: closed, the
         * notifications stop at [peek], or fully open. Flings go one stop in their direction.
         */
        fun settleTarget(progress: Float, peek: Float, velocity: Float): Float = when {
            progress <= peek -> when {
                velocity > FLING -> peek
                velocity < -FLING -> 0f
                progress > peek * 0.45f -> peek
                else -> 0f
            }
            else -> when {
                velocity > FLING -> 1f
                velocity < -FLING -> 0f
                progress > peek + (1f - peek) * 0.35f -> 1f
                else -> peek
            }
        }
    }
}

@Composable
fun rememberShadeState() = remember { ShadeState() }

/**
 * Vertical drag that reports every delta and the release velocity (px/s, positive is down).
 * Used on home's grab handle to pull the shade down and on the shade's bottom handle to push it up.
 */
fun Modifier.verticalDragWithVelocity(onDelta: (Float) -> Unit, onEnd: (Float) -> Unit): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            val slop = awaitVerticalTouchSlopOrCancellation(down.id) { change, over ->
                change.consume()
                tracker.addPosition(change.uptimeMillis, change.position)
                onDelta(over)
            }
            if (slop != null) {
                val finished = verticalDrag(slop.id) { change ->
                    tracker.addPosition(change.uptimeMillis, change.position)
                    onDelta(change.positionChange().y)
                    change.consume()
                }
                onEnd(if (finished) tracker.calculateVelocity().y else 0f)
            }
        }
    }

/**
 * Swiping up on the shade's content closes it: when the content can't scroll up any further the
 * leftover upward drag pulls the shade up instead. Off while editing, where drags move tiles.
 */
@Composable
fun rememberShadeDismissConnection(state: ShadeState, enabled: Boolean): NestedScrollConnection {
    val scope = rememberCoroutineScope()
    return remember(state, enabled) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // Swiping down while the shade is partly pulled up brings it back first.
                if (enabled && available.y > 0f && state.progress < 1f) {
                    state.dragBy(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (enabled && available.y < 0f) {
                    state.dragBy(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (enabled && state.progress < 1f) {
                    state.settle(scope, available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (enabled && state.progress < 1f) {
                    state.settle(scope, available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }
}
