package io.github.ghostedlol.ultilauncher.data.device

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import javax.inject.Inject
import javax.inject.Singleton

data class DeviceStatus(val batteryPercent: Int, val charging: Boolean, val storageFreeBytes: Long, val storageTotalBytes: Long)

/** Battery (from the sticky battery broadcast) and internal storage. */
@Singleton
class DeviceRepository @Inject constructor(@ApplicationContext private val context: Context) {

    val status: Flow<DeviceStatus> = callbackFlow {
        fun publish(intent: Intent?) {
            intent ?: return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            val stat = runCatching { StatFs(Environment.getDataDirectory().path) }.getOrNull()
            trySend(
                DeviceStatus(
                    batteryPercent = if (level < 0) 0 else level * 100 / scale,
                    charging = plugged,
                    storageFreeBytes = stat?.availableBytes ?: 0,
                    storageTotalBytes = stat?.totalBytes ?: 0,
                ),
            )
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = publish(intent)
        }
        publish(ContextCompat.registerReceiver(context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED))
        awaitClose { context.unregisterReceiver(receiver) }
    }.conflate()
}
