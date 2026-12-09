package io.github.ghostedlol.ultilauncher.ui.components

import android.view.HapticFeedbackConstants
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class HapticsTest {
    @Test
    fun `every event maps to a constant on every supported sdk`() {
        for (sdk in listOf(31, 33, 34, 36)) {
            HapticEvent.entries.forEach { assertNotEquals("$it on $sdk", HapticFeedbackConstants.NO_HAPTICS, HapticMap.constant(it, sdk)) }
        }
    }

    @Test
    fun `api 34 uses the richer constants`() {
        assertEquals(HapticFeedbackConstants.DRAG_START, HapticMap.constant(HapticEvent.DragPickUp, 34))
        assertEquals(HapticFeedbackConstants.TOGGLE_ON, HapticMap.constant(HapticEvent.ToggleOn, 34))
        assertEquals(HapticFeedbackConstants.TOGGLE_OFF, HapticMap.constant(HapticEvent.ToggleOff, 35))
        assertEquals(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK, HapticMap.constant(HapticEvent.Snap, 34))
    }

    @Test
    fun `older sdks fall back to api 30 constants`() {
        assertEquals(HapticFeedbackConstants.GESTURE_START, HapticMap.constant(HapticEvent.DragPickUp, 31))
        assertEquals(HapticFeedbackConstants.CLOCK_TICK, HapticMap.constant(HapticEvent.Snap, 33))
        assertEquals(HapticFeedbackConstants.CONFIRM, HapticMap.constant(HapticEvent.ToggleOn, 31))
    }

    @Test
    fun `fixed mappings`() {
        assertEquals(HapticFeedbackConstants.LONG_PRESS, HapticMap.constant(HapticEvent.LongPress, 31))
        assertEquals(HapticFeedbackConstants.GESTURE_END, HapticMap.constant(HapticEvent.Drop, 31))
        assertEquals(HapticFeedbackConstants.REJECT, HapticMap.constant(HapticEvent.Reject, 31))
        assertEquals(HapticFeedbackConstants.CONFIRM, HapticMap.constant(HapticEvent.Confirm, 31))
    }

    @Test
    fun `does nothing without a view or when disabled`() {
        Haptics(null) { true }.perform(HapticEvent.Tap)
        Haptics(null) { false }.toggle(true)
    }
}
