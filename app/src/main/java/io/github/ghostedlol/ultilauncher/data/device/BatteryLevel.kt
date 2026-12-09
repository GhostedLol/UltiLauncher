package io.github.ghostedlol.ultilauncher.data.device

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged

/** Battery percent and whether it's charging, for the home header. */
data class BatteryLevel(val percent: Int, val charging: Boolean)

/**
 * Battery level from the sticky ACTION_BATTERY_CHANGED broadcast. No polling: Android sends it
 * when the level or plug state changes, and only while this flow is collected (home on screen).
 */
fun batteryLevels(context: Context): Flow<BatteryLevel> = callbackFlow {
    fun read(intent: Intent?) {
        intent ?: return
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level < 0 || scale <= 0) return
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        trySend(BatteryLevel((level * 100 / scale).coerceIn(0, 100), charging))
    }
    val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = read(intent)
    }
    read(context.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
    awaitClose { context.unregisterReceiver(receiver) }
}.distinctUntilChanged()
