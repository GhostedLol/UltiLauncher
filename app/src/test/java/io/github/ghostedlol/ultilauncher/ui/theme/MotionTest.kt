package io.github.ghostedlol.ultilauncher.ui.theme

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    @Test
    fun `animator scale zero means reduced motion`() {
        assertTrue(Motion.reduceMotion(0f))
        assertFalse(Motion.reduceMotion(0.5f))
        assertFalse(Motion.reduceMotion(1f))
        assertFalse(Motion.reduceMotion(2f))
    }
}
