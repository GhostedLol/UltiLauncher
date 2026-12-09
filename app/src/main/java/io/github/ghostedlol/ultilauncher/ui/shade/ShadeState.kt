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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.unit.Velocity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Where the shade rests: hidden, half way (notifications only) or fully open. */
enum class ShadeStage { Closed, Semi, Full }

/**
 * How far the shade is pulled down: 0 closed, 1 fully open, [SEMI_PROGRESS] half way. A short pull
 * rests half way showing the notifications, a longer pull opens it fully, and a short swipe up
 * from either puts it back. The grab handle or status row drives it with the finger; then it
 * settles to a stage.
 */
@Stable
class ShadeState {
    var progress by mutableFloatStateOf(0f)
        private set

    /** The stage the shade rests in (or is animating to). */
    var stage by mutableStateOf(ShadeStage.Closed)
        private set

    /** False when there is nothing worth a half-open shade (no notifications): a pull opens it fully. */
    var semiAvailable by mutableStateOf(true)

    /** Latches true once the shade is pulled past half way, so the full layout stays until it is closed. */
    var showFull by mutableStateOf(false)
        private set

    /** Height of the screen in px, set by the host. */
    var heightPx by mutableFloatStateOf(1f)

    private var job: Job? = null
    private var dragStart: Float? = null
    private var stageAtDragStart = ShadeStage.Closed

    /** True while any part of the shade is on screen. */
    val visible: Boolean get() = progress > 0f

    val isOpen: Boolean get() = progress >= 1f

    /** True from the first drag delta until the finger lifts. */
    val dragging: Boolean get() = dragStart != null

    /** True while only the notifications half shows. */
    val semi: Boolean get() = !showFull

    fun dragBy(dyPx: Float) {
        job?.cancel()
        if (dragStart == null) {
            dragStart = progress
            stageAtDragStart = stage
        }
        progress = (progress + dyPx / heightPx).coerceIn(0f, 1f)
        if (progress > SEMI_PROGRESS + 0.03f) showFull = true
        if (progress <= 0f) showFull = false
    }

    /** Finger lifted with [velocity] px/s (positive is down). */
    fun settle(scope: CoroutineScope, velocity: Float) {
        val start = dragStart ?: progress
        val startStage = if (dragStart == null) stage else stageAtDragStart
        dragStart = null
        val target = settleTarget(progress, start, velocity, startStage, semiAvailable)
        animateTo(scope, target, velocity / heightPx)
    }

    /** A tap on the status row: half open when there are notifications, otherwise fully. */
    fun openHalf(scope: CoroutineScope) {
        dragStart = null
        animateTo(scope, if (semiAvailable) ShadeStage.Semi else ShadeStage.Full, 0f)
    }

    /** Opens fully (commands, double tap, the handle's tap). */
    fun open(scope: CoroutineScope) {
        dragStart = null
        animateTo(scope, ShadeStage.Full, 0f)
    }

    fun close(scope: CoroutineScope) {
        dragStart = null
        animateTo(scope, ShadeStage.Closed, 0f)
    }

    /** Jumps without animating (state restore, tests). */
    fun snapTo(value: Float) {
        job?.cancel()
        dragStart = null
        progress = value.coerceIn(0f, 1f)
        stage = if (progress >= 1f) ShadeStage.Full else if (progress <= 0f) ShadeStage.Closed else ShadeStage.Semi
        showFull = progress > SEMI_PROGRESS
    }

    private fun animateTo(scope: CoroutineScope, target: ShadeStage, velocity: Float) {
        job?.cancel()
        stage = target
        if (target == ShadeStage.Full) showFull = true
        if (target == ShadeStage.Semi && progress <= SEMI_PROGRESS) showFull = false
        val end = when (target) {
            ShadeStage.Closed -> 0f
            ShadeStage.Semi -> SEMI_PROGRESS
            ShadeStage.Full -> 1f
        }
        job = scope.launch {
            animate(progress, end, velocity, Motion.shade()) { value, _ -> progress = value }
            if (target == ShadeStage.Semi) showFull = false
            if (target == ShadeStage.Closed) showFull = false
        }
    }

    companion object {
        /** How far down the half-open shade rests. */
        const val SEMI_PROGRESS = 0.5f

        private const val FAST_DOWN = 2500f
        private const val UP_FLING = 300f

        /**
         * Where a drag ends up. Pulling down: a bit goes half way, past [FULL_PULL] (or a hard fling)
         * opens fully. Swiping up even a little closes; that is the "short swipe back".
         */
        fun settleTarget(progress: Float, start: Float, velocity: Float, startStage: ShadeStage, semiAvailable: Boolean): ShadeStage {
            val delta = progress - start
            val down = velocity > 250f || (velocity >= -250f && delta > 0f)
            return if (down) {
                when {
                    velocity > FAST_DOWN || progress >= FULL_PULL || !semiAvailable -> ShadeStage.Full
                    progress >= 0.06f || velocity > 250f -> if (startStage == ShadeStage.Full) ShadeStage.Full else ShadeStage.Semi
                    else -> startStage
                }
            } else {
                when {
                    delta < -0.04f || velocity < -UP_FLING -> ShadeStage.Closed
                    else -> startStage
                }
            }
        }

        private const val FULL_PULL = 0.6f
    }
}

/**
 * Shows only the top `progress` of the content: a curtain that lowers, so what's inside never moves while it grows.
 * [bottomRadius] rounds the curtain's lower corners (the overlay shade over other apps).
 */
fun Modifier.revealDownTo(bottomRadius: androidx.compose.ui.unit.Dp = 0.dp, progress: () -> Float): Modifier = graphicsLayer {
    clip = true
    val fraction = progress().coerceIn(0f, 1f)
    val radius = bottomRadius.toPx()
    shape = object : Shape {
        override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
            val bottom = size.height * fraction
            return if (radius <= 0f) Outline.Rectangle(Rect(0f, 0f, size.width, bottom))
            else Outline.Rounded(
                androidx.compose.ui.geometry.RoundRect(
                    0f, 0f, size.width, bottom,
                    topLeftCornerRadius = androidx.compose.ui.geometry.CornerRadius.Zero,
                    topRightCornerRadius = androidx.compose.ui.geometry.CornerRadius.Zero,
                    bottomRightCornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                    bottomLeftCornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
                ),
            )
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
                if (enabled && available.y > 0f && state.progress < 1f && (state.stage == ShadeStage.Full || state.dragging)) {
                    state.dragBy(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // Leftover upward drag closes; leftover downward drag on the half-open shade opens it fully.
                if (enabled && (available.y < 0f || (available.y > 0f && state.stage == ShadeStage.Semi))) {
                    state.dragBy(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (enabled && state.dragging) {
                    state.settle(scope, available.y)
                    return available
                }
                return Velocity.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (enabled && state.dragging) {
                    state.settle(scope, available.y)
                    return available
                }
                return Velocity.Zero
            }
        }
    }
}
