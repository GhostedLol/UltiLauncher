package io.github.ghostedlol.ultilauncher.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType

/** What happened, not how it feels; [HapticMap] picks the vibration. */
enum class HapticEvent {
    /** Primary actions only (send, confirm), not every click. */
    Tap,
    /** Long-press / menu open. */
    LongPress,
    /** A drag picks something up. */
    DragPickUp,
    /** The dragged item moves to a new grid cell. */
    Snap,
    /** The dragged item is released. */
    Drop,
    ToggleOn,
    ToggleOff,
    /** A page, tab or panel crosses its switch threshold. */
    Switch,
    /** Something was sent or accepted. */
    Confirm,
    /** Something was refused. */
    Reject,
}

object HapticMap {
    /** The [HapticFeedbackConstants] value for [event] on [sdk]; newer constants fall back to older ones. */
    fun constant(event: HapticEvent, sdk: Int): Int = when (event) {
        HapticEvent.Tap -> HapticFeedbackConstants.VIRTUAL_KEY
        HapticEvent.LongPress -> HapticFeedbackConstants.LONG_PRESS
        HapticEvent.DragPickUp -> if (sdk >= 34) HapticFeedbackConstants.DRAG_START else HapticFeedbackConstants.GESTURE_START
        HapticEvent.Snap -> if (sdk >= 34) HapticFeedbackConstants.SEGMENT_FREQUENT_TICK else HapticFeedbackConstants.CLOCK_TICK
        HapticEvent.Drop -> HapticFeedbackConstants.GESTURE_END
        HapticEvent.ToggleOn -> if (sdk >= 34) HapticFeedbackConstants.TOGGLE_ON else HapticFeedbackConstants.CONFIRM
        HapticEvent.ToggleOff -> if (sdk >= 34) HapticFeedbackConstants.TOGGLE_OFF else HapticFeedbackConstants.CLOCK_TICK
        HapticEvent.Switch -> if (sdk >= 34) HapticFeedbackConstants.SEGMENT_TICK else HapticFeedbackConstants.CLOCK_TICK
        HapticEvent.Confirm -> HapticFeedbackConstants.CONFIRM
        HapticEvent.Reject -> HapticFeedbackConstants.REJECT
    }
}

/** Central haptics. Does nothing while [enabled] returns false (the launcher "Haptics" option). */
@Stable
class Haptics(private val view: View?, private val enabled: () -> Boolean) {
    fun perform(event: HapticEvent) {
        if (view == null || !enabled()) return
        view.performHapticFeedback(HapticMap.constant(event, Build.VERSION.SDK_INT))
    }

    fun toggle(on: Boolean) = perform(if (on) HapticEvent.ToggleOn else HapticEvent.ToggleOff)
}

/**
 * Compose's own haptics (long-click on combinedClickable, text handles) go through [Haptics] too,
 * so the launcher option switches them off as well. Unknown types stay silent.
 */
fun Haptics.asComposeFeedback(): HapticFeedback = object : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        when (hapticFeedbackType) {
            HapticFeedbackType.LongPress -> perform(HapticEvent.LongPress)
            HapticFeedbackType.TextHandleMove -> perform(HapticEvent.Snap)
            HapticFeedbackType.ToggleOn -> perform(HapticEvent.ToggleOn)
            HapticFeedbackType.ToggleOff -> perform(HapticEvent.ToggleOff)
            HapticFeedbackType.Confirm -> perform(HapticEvent.Confirm)
            HapticFeedbackType.Reject -> perform(HapticEvent.Reject)
            HapticFeedbackType.SegmentTick -> perform(HapticEvent.Switch)
        }
    }
}

/** Silent until MainActivity provides the real one (other activities and previews stay quiet). */
val LocalHaptics = compositionLocalOf { Haptics(null) { false } }

@Composable
fun rememberHaptics(view: View, enabled: Boolean): Haptics {
    val latest = rememberUpdatedState(enabled)
    return remember(view) { Haptics(view) { latest.value } }
}
