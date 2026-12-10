package io.github.ghostedlol.ultilauncher.ui.home

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * A leftward swipe from the right edge of the launcher. Watched in the Initial pass, and consumed
 * as soon as it is clearly sideways so the page pager underneath doesn't take it; taps and
 * scrolling near the edge keep working. The bottom edge is left to Android's own gestures.
 */
fun Modifier.rightEdgeSwipe(onSwipe: (() -> Unit)?): Modifier = pointerInput(onSwipe) {
    if (onSwipe == null) return@pointerInput
    val edge = 24.dp.toPx()
    val travel = 40.dp.toPx()
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (down.position.x <= size.width - edge) return@awaitEachGesture
        var total = Offset.Zero
        var fired = false
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            total += change.positionChange()
            val leftward = -total.x > viewConfiguration.touchSlop / 2 && -total.x > abs(total.y)
            if (!fired && leftward && -total.x > travel) {
                fired = true
                onSwipe()
            }
            if (fired || leftward) change.consume()
        }
    }
}
