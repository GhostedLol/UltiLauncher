package io.github.ghostedlol.ultilauncher.shell.ui

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.telephony.SignalStrength
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import java.text.DateFormat
import java.util.Date

/** What the status row shows besides the time. [signal] is 0..4, or -1 when unknown. */
data class StatusInfo(
    val time: String = "",
    val battery: Int = -1,
    val charging: Boolean = false,
    val signal: Int = -1,
    val wifi: Boolean = false,
)

/**
 * Live time, battery, mobile signal and Wi-Fi, listened to only while the composable that
 * remembers it is on screen. Nothing needs a permission: the signal level comes from
 * `TelephonyManager.getSignalStrength` and Wi-Fi from the default network's capabilities.
 */
@Composable
fun rememberStatusInfo(): State<StatusInfo> {
    val context = LocalContext.current.applicationContext
    val state = remember { mutableStateOf(readStatus(context, StatusInfo(), -1)) }
    DisposableEffect(context) {
        val handler = Handler(Looper.getMainLooper())
        var signal = -1
        fun refresh() {
            state.value = readStatus(context, state.value, signal)
        }
        val telephony = context.getSystemService(TelephonyManager::class.java)
        val signalCallback = object : TelephonyCallback(), TelephonyCallback.SignalStrengthsListener {
            override fun onSignalStrengthsChanged(signalStrength: SignalStrength) {
                signal = signalStrength.level
                refresh()
            }
        }
        try {
            telephony?.registerTelephonyCallback(ContextCompat.getMainExecutor(context), signalCallback)
        } catch (e: Exception) {
            // No telephony (tablet, Wi-Fi only) or the system refused: the signal glyph just stays hidden.
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = refresh()
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_SCREEN_ON)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        val connectivity = context.getSystemService(ConnectivityManager::class.java)
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = refresh()
            override fun onLost(network: Network) = refresh()
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) = refresh()
        }
        runCatching { connectivity.registerDefaultNetworkCallback(callback, handler) }
        refresh()
        onDispose {
            try {
                telephony?.unregisterTelephonyCallback(signalCallback)
            } catch (e: Exception) {
                // Never registered.
            }
            runCatching { context.unregisterReceiver(receiver) }
            runCatching { connectivity.unregisterNetworkCallback(callback) }
        }
    }
    return state
}

private fun readStatus(context: Context, previous: StatusInfo, signal: Int): StatusInfo {
    val battery = runCatching {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        if (level >= 0 && scale > 0) (level * 100 / scale).coerceIn(0, 100) to charging else previous.battery to previous.charging
    }.getOrDefault(previous.battery to previous.charging)
    val wifi = runCatching {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }.getOrDefault(false)
    return StatusInfo(DateFormat.getTimeInstance(DateFormat.SHORT).format(Date()), battery.first, battery.second, signal, wifi)
}

/**
 * The launcher's own status bar: time and notification icons on the left, signal, Wi-Fi and
 * battery on the right, like Android's. Drawn over the system bar (which it replaces) so the tab
 * bar can sit directly under it. [height] should be the system status bar's height, so the row
 * covers it exactly; [notificationPackages] are the apps with notifications, newest first.
 */
@Composable
fun ShellStatusRow(
    notificationPackages: List<String>,
    height: Dp,
    modifier: Modifier = Modifier,
    background: Color = LauncherColors.Background,
) {
    val info by rememberStatusInfo()
    val type = LauncherTheme.type
    val muted = LauncherColors.Text
    Row(
        modifier
            .fillMaxWidth()
            .background(background)
            .height(height)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(info.time, style = type.ui(13.sp, LauncherColors.Text, FontWeight.Medium), maxLines = 1)
        notificationPackages.take(MAX_NOTIFICATION_ICONS).forEach { PackageIcon(it, 14.dp) }
        if (notificationPackages.size > MAX_NOTIFICATION_ICONS) {
            Text("+${notificationPackages.size - MAX_NOTIFICATION_ICONS}", style = type.ui(10.sp, LauncherColors.TextMuted), maxLines = 1)
        }
        Spacer(Modifier.weight(1f))
        if (info.wifi) WifiGlyph(muted)
        if (info.signal >= 0) SignalGlyph(info.signal, muted)
        if (info.battery >= 0) {
            Text("${info.battery}%", style = type.ui(11.sp, muted), maxLines = 1)
            BatteryGlyph(info.battery, info.charging, muted)
        }
    }
}

private const val MAX_NOTIFICATION_ICONS = 4

@Composable
private fun SignalGlyph(level: Int, color: Color) {
    Canvas(Modifier.size(width = 14.dp, height = 11.dp)) {
        val barWidth = size.width / 7f
        for (i in 0 until 4) {
            val h = size.height * (i + 1) / 4f
            drawRoundRect(
                color = if (i < level) color else color.copy(alpha = 0.3f),
                topLeft = Offset(i * barWidth * 2f, size.height - h),
                size = Size(barWidth * 1.3f, h),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
        }
    }
}

@Composable
private fun WifiGlyph(color: Color) {
    Canvas(Modifier.size(width = 14.dp, height = 11.dp)) {
        val centre = Offset(size.width / 2f, size.height)
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
        for (i in 1..3) {
            val r = size.height * i / 3f
            drawArc(
                color = color,
                startAngle = -135f,
                sweepAngle = 90f,
                useCenter = false,
                topLeft = Offset(centre.x - r, centre.y - r),
                size = Size(r * 2f, r * 2f),
                style = stroke,
            )
        }
    }
}

@Composable
private fun BatteryGlyph(percent: Int, charging: Boolean, color: Color) {
    val fill = if (charging) LauncherColors.Online else if (percent <= 15) LauncherColors.Down else color
    Row(verticalAlignment = Alignment.CenterVertically) {
        Canvas(Modifier.size(width = 20.dp, height = 10.dp)) {
            val body = Size(size.width - 2.dp.toPx(), size.height)
            drawRoundRect(color.copy(alpha = 0.5f), Offset.Zero, body, CornerRadius(2.5.dp.toPx()), Stroke(1.dp.toPx()))
            val inner = 2.dp.toPx()
            drawRoundRect(
                fill,
                Offset(inner, inner),
                Size((body.width - inner * 2) * percent / 100f, body.height - inner * 2),
                CornerRadius(1.dp.toPx()),
            )
            drawRoundRect(
                color.copy(alpha = 0.5f),
                Offset(size.width - 2.dp.toPx(), size.height * 0.3f),
                Size(2.dp.toPx(), size.height * 0.4f),
                CornerRadius(1.dp.toPx()),
            )
        }
    }
}
