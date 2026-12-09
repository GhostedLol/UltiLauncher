package io.github.ghostedlol.ultilauncher.ui.display

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RefreshRateTest {
    private val m60 = ModeInfo(1, 1344, 2992, 60f)
    private val m120 = ModeInfo(2, 1344, 2992, 120f)
    private val m90 = ModeInfo(3, 1344, 2992, 90f)
    private val low120 = ModeInfo(4, 998, 2224, 120f)

    @Test
    fun `picks the fastest mode at the same resolution`() {
        assertEquals(2, RefreshRate.pickHighest(m60, listOf(m60, m90, m120)))
    }

    @Test
    fun `never switches resolution`() {
        assertNull(RefreshRate.pickHighest(m60, listOf(m60, low120)))
    }

    @Test
    fun `nothing to request when already fastest`() {
        assertNull(RefreshRate.pickHighest(m120, listOf(m60, m90, m120)))
        assertNull(RefreshRate.pickHighest(m60, listOf(m60, m60.copy(id = 9, refreshRate = 60.2f))))
        assertNull(RefreshRate.pickHighest(m60, emptyList()))
    }
}
