package io.github.ghostedlol.ultilauncher.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.core.content.ContextCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

data class ClockReading(val now: ZonedDateTime, val is24Hour: Boolean)

/**
 * Emits the time immediately and on every system minute tick, time change and time-zone change.
 * Uses ACTION_TIME_TICK rather than a coroutine delay so the clock stays right after deep sleep.
 */
@Singleton
class TimeTicks @Inject constructor(@ApplicationContext private val context: Context) {

    fun readings(): Flow<ClockReading> = callbackFlow {
        fun emit() {
            trySend(ClockReading(ZonedDateTime.now(), DateFormat.is24HourFormat(context)))
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = emit()
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_LOCALE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        emit()
        awaitClose { context.unregisterReceiver(receiver) }
    }.conflate()
}
