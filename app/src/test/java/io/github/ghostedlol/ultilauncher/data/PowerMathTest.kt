package io.github.ghostedlol.ultilauncher.data

import io.github.ghostedlol.ultilauncher.data.device.ChargerType
import io.github.ghostedlol.ultilauncher.data.device.DeviceStatus
import io.github.ghostedlol.ultilauncher.data.device.MovingAverage
import io.github.ghostedlol.ultilauncher.data.device.PowerMath
import io.github.ghostedlol.ultilauncher.ui.home.tiles.deviceTileText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerMathTest {

    @Test
    fun `microamps and milliamps both give watts`() {
        assertEquals(10.0, PowerMath.watts(2_500_000, 4_000)!!, 0.001) // 2.5 A x 4 V, uA
        assertEquals(10.0, PowerMath.watts(2_500, 4_000)!!, 0.001) // same in mA
    }

    @Test
    fun `sign does not matter`() {
        assertEquals(PowerMath.watts(1_000_000, 3_800), PowerMath.watts(-1_000_000, 3_800))
    }

    @Test
    fun `junk is rejected`() {
        assertNull(PowerMath.watts(0, 4_000))
        assertNull(PowerMath.watts(Long.MIN_VALUE, 4_000))
        assertNull(PowerMath.watts(1_000_000, 0))
        assertNull(PowerMath.watts(1_000_000, 100_000))
        assertNull(PowerMath.watts(90_000_000, 4_000)) // 360 W is not a phone
    }

    @Test
    fun `time to full from system, estimate or nothing`() {
        assertNull(PowerMath.systemTimeToFullMs(-1))
        assertNull(PowerMath.systemTimeToFullMs(0))
        assertEquals(600_000L, PowerMath.systemTimeToFullMs(600_000))
        // 2000 mAh at 50% leaves 2000 mAh; at 2 A that is one hour.
        assertEquals(3_600_000L, PowerMath.estimateTimeToFullMs(2_000_000, 50, 2_000_000))
        assertNull(PowerMath.estimateTimeToFullMs(2_000_000, 100, 2_000_000))
        assertNull(PowerMath.estimateTimeToFullMs(0, 50, 2_000_000))
        assertNull(PowerMath.estimateTimeToFullMs(2_000_000, 50, 0))
    }

    @Test
    fun `duration formatting`() {
        assertNull(PowerMath.formatDuration(null))
        assertNull(PowerMath.formatDuration(0))
        assertEquals("1m", PowerMath.formatDuration(1_000))
        assertEquals("45m", PowerMath.formatDuration(45 * 60_000L))
        assertEquals("1h 05m", PowerMath.formatDuration(65 * 60_000L))
        assertEquals("2h", PowerMath.formatDuration(120 * 60_000L))
    }

    @Test
    fun `watt formatting and speed`() {
        assertEquals("0.8 W", PowerMath.formatWatts(0.83))
        assertEquals("18 W", PowerMath.formatWatts(18.4))
        assertEquals("Fast", PowerMath.speedLabel(20.0))
        assertEquals("Slow", PowerMath.speedLabel(2.5))
        assertNull(PowerMath.speedLabel(10.0))
        assertNull(PowerMath.speedLabel(null))
    }

    @Test
    fun `threshold setting and prominence`() {
        assertEquals(15.0, PowerMath.parseThreshold(null), 0.0)
        assertEquals(15.0, PowerMath.parseThreshold("abc"), 0.0)
        assertEquals(15.0, PowerMath.parseThreshold("0"), 0.0)
        assertEquals(20.5, PowerMath.parseThreshold(" 20,5 "), 0.0)
        assertTrue(PowerMath.isProminent(15.1, 15.0))
        assertFalse(PowerMath.isProminent(15.0, 15.0))
        assertFalse(PowerMath.isProminent(null, 15.0))
    }

    @Test
    fun `moving average keeps the last window`() {
        val avg = MovingAverage(3)
        assertNull(avg.add(null))
        assertEquals(10.0, avg.add(10.0)!!, 0.0)
        assertEquals(15.0, avg.add(20.0)!!, 0.0)
        avg.add(30.0)
        assertEquals(30.0, avg.add(40.0)!!, 0.0) // 20, 30, 40
        assertEquals(30.0, avg.add(null)!!, 0.0)
        avg.reset()
        assertNull(avg.average())
    }

    @Test
    fun `charger types`() {
        assertNull(ChargerType.fromPlugged(0))
        assertEquals(ChargerType.Ac, ChargerType.fromPlugged(1))
        assertEquals(ChargerType.Usb, ChargerType.fromPlugged(2))
        assertEquals(ChargerType.Wireless, ChargerType.fromPlugged(4))
        assertEquals(ChargerType.Dock, ChargerType.fromPlugged(8))
    }

    @Test
    fun `tile text never invents values`() {
        val base = DeviceStatus(50, charging = true, storageFreeBytes = 0, storageTotalBytes = 0, chargerType = ChargerType.Usb)
        val noData = deviceTileText(base, 15.0)
        assertNull(noData.power)
        assertEquals("USB", noData.detail)
        assertFalse(noData.powerProminent)

        val fast = deviceTileText(base.copy(powerWatts = 20.0, timeToFullMs = 30 * 60_000L), 15.0)
        assertEquals("20 W", fast.power)
        assertTrue(fast.powerProminent)
        assertEquals("USB · Fast · 30m to full", fast.detail)

        val onBattery = deviceTileText(base.copy(charging = false, chargerType = null, powerWatts = 3.2), 15.0)
        assertEquals("Battery", onBattery.state)
        assertFalse(onBattery.powerProminent)
    }
}
