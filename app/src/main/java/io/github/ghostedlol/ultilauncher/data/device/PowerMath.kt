package io.github.ghostedlol.ultilauncher.data.device

import java.util.Locale
import kotlin.math.abs

/** Where the charger is plugged in, from BatteryManager.EXTRA_PLUGGED. */
enum class ChargerType(val label: String) {
    Ac("AC"),
    Usb("USB"),
    Wireless("Wireless"),
    Dock("Dock"),
    Unknown("Charger"),
    ;

    companion object {
        // BatteryManager.BATTERY_PLUGGED_AC / USB / WIRELESS / DOCK. Literals keep this pure JVM.
        fun fromPlugged(plugged: Int): ChargerType? = when {
            plugged <= 0 -> null
            plugged and 1 != 0 -> Ac
            plugged and 2 != 0 -> Usb
            plugged and 4 != 0 -> Wireless
            plugged and 8 != 0 -> Dock
            else -> Unknown
        }
    }
}

/** Pure power maths and formatting for the Device tile. */
object PowerMath {
    const val DEFAULT_THRESHOLD_WATTS = 15.0
    private const val MAX_PLAUSIBLE_WATTS = 150.0
    private const val MIN_VOLTAGE_MV = 2_500
    private const val MAX_VOLTAGE_MV = 20_000
    private const val MAX_TIME_MS = 24L * 3_600_000

    /** Readings below this magnitude are taken to be mA, not µA (a phone never idles under 20 mA). */
    private const val MA_CUTOFF = 20_000L

    /**
     * BATTERY_PROPERTY_CURRENT_NOW is µA on most phones but mA on some, and its sign differs between devices.
     * Returns the magnitude in µA; direction comes from the charging state instead.
     */
    fun currentMicroAmps(raw: Long): Long {
        if (raw == Long.MIN_VALUE || raw == Int.MIN_VALUE.toLong()) return 0 // "unsupported" markers
        val magnitude = abs(raw)
        return if (magnitude in 1 until MA_CUTOFF) magnitude * 1_000 else magnitude
    }

    /** Watts from a raw current reading and a voltage in mV, or null when either is missing or implausible. */
    fun watts(rawCurrent: Long, voltageMilliVolts: Int): Double? {
        if (voltageMilliVolts !in MIN_VOLTAGE_MV..MAX_VOLTAGE_MV) return null
        val micro = currentMicroAmps(rawCurrent)
        if (micro <= 0) return null
        val watts = micro / 1_000_000.0 * (voltageMilliVolts / 1_000.0)
        return watts.takeIf { it <= MAX_PLAUSIBLE_WATTS }
    }

    /**
     * Fallback time to full from the coulomb counter. Full capacity is inferred from the counter and the level,
     * so this is only offered between 1% and 99% with a positive counter and current.
     */
    fun estimateTimeToFullMs(chargeCounterMicroAmpHours: Long, percent: Int, rawCurrent: Long): Long? {
        if (percent !in 1..99 || chargeCounterMicroAmpHours <= 0) return null
        val micro = currentMicroAmps(rawCurrent)
        if (micro <= 0) return null
        val remainingUah = chargeCounterMicroAmpHours.toDouble() * (100 - percent) / percent
        val ms = (remainingUah / micro * 3_600_000).toLong()
        return ms.takeIf { it in 1..MAX_TIME_MS }
    }

    /** BatteryManager.computeChargeTimeRemaining(): -1 means unknown; anything non-positive or absurd is dropped. */
    fun systemTimeToFullMs(reported: Long): Long? = reported.takeIf { it in 1..MAX_TIME_MS }

    /** "Fast" from 15 W up, "Slow" at 5 W or less, otherwise nothing worth saying. */
    fun speedLabel(watts: Double?): String? = when {
        watts == null -> null
        watts >= 15.0 -> "Fast"
        watts <= 5.0 -> "Slow"
        else -> null
    }

    fun isProminent(watts: Double?, thresholdWatts: Double): Boolean = watts != null && watts > thresholdWatts

    /** Threshold from a tile setting; blank, junk or out-of-range falls back to the default. */
    fun parseThreshold(setting: String?): Double {
        val value = setting?.trim()?.replace(',', '.')?.toDoubleOrNull() ?: return DEFAULT_THRESHOLD_WATTS
        return if (value in 1.0..200.0) value else DEFAULT_THRESHOLD_WATTS
    }

    /** "0.8 W" under 10 W, "18 W" above. */
    fun formatWatts(watts: Double): String =
        if (watts < 10) String.format(Locale.US, "%.1f W", watts) else String.format(Locale.US, "%.0f W", watts)

    /** "45m", "1h 05m" or "2h"; null when there is nothing to show. */
    fun formatDuration(ms: Long?): String? {
        if (ms == null || ms <= 0) return null
        val totalMinutes = (ms + 59_999) / 60_000
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours == 0L -> "${minutes}m"
            minutes == 0L -> "${hours}h"
            else -> "${hours}h ${minutes.toString().padStart(2, '0')}m"
        }
    }
}

/** Moving average over the last [window] samples, so the readout does not jitter. */
class MovingAverage(private val window: Int) {
    private val samples = ArrayDeque<Double>()

    init {
        require(window >= 1)
    }

    /** Adds a sample (null is ignored) and returns the current average. */
    fun add(value: Double?): Double? {
        if (value != null) {
            samples.addLast(value)
            while (samples.size > window) samples.removeFirst()
        }
        return average()
    }

    fun average(): Double? = if (samples.isEmpty()) null else samples.sum() / samples.size

    fun reset() = samples.clear()
}
