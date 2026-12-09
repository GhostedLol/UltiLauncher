package io.github.ghostedlol.ultilauncher.data.device

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [powerWatts] is the smoothed battery power (|current| x voltage): drawn while on battery, charge rate while
 * [charging]. Null when the phone does not report it. [timeToFullMs] is null when unknown.
 */
data class DeviceStatus(
    val batteryPercent: Int,
    val charging: Boolean,
    val storageFreeBytes: Long,
    val storageTotalBytes: Long,
    val chargerType: ChargerType? = null,
    val powerWatts: Double? = null,
    val timeToFullMs: Long? = null,
    val full: Boolean = false,
)

/** Battery (sticky broadcast plus BatteryManager properties) and internal storage, sampled every few seconds while collected. */
@Singleton
class DeviceRepository @Inject constructor(@ApplicationContext private val context: Context) {

    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager

    /** Collect only while home is visible: it polls every [SAMPLE_INTERVAL_MS]. */
    val status: Flow<DeviceStatus> = flow {
        val average = MovingAverage(SMOOTHING_SAMPLES)
        var lastKey: Pair<Boolean, ChargerType?>? = null
        while (true) {
            val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            if (intent != null) {
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                val percent = if (level < 0) 0 else level * 100 / scale
                val charger = ChargerType.fromPlugged(intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0))
                val charging = charger != null
                val full = charging && intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1) == BatteryManager.BATTERY_STATUS_FULL
                val key = charging to charger
                if (key != lastKey) average.reset()
                lastKey = key

                val rawCurrent = batteryManager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
                val voltage = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
                val watts = average.add(PowerMath.watts(rawCurrent, voltage))

                var timeToFull: Long? = null
                if (charging && !full) {
                    timeToFull = PowerMath.systemTimeToFullMs(batteryManager.computeChargeTimeRemaining())
                        ?: PowerMath.estimateTimeToFullMs(
                            batteryManager.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER),
                            percent,
                            rawCurrent,
                        )
                }
                val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
                emit(
                    DeviceStatus(
                        batteryPercent = percent,
                        charging = charging,
                        storageFreeBytes = stat?.availableBytes ?: 0,
                        storageTotalBytes = stat?.totalBytes ?: 0,
                        chargerType = charger,
                        powerWatts = watts,
                        timeToFullMs = timeToFull,
                        full = full,
                    ),
                )
            }
            delay(SAMPLE_INTERVAL_MS)
        }
    }.flowOn(Dispatchers.IO).distinctUntilChanged()

    private companion object {
        const val SAMPLE_INTERVAL_MS = 3_000L
        const val SMOOTHING_SAMPLES = 4
    }
}
