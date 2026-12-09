package io.github.ghostedlol.ultilauncher.data.quick

import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.system.Opener
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads and changes the system settings behind the shade's quick toggles.
 *
 * What stock Android lets a normal app do:
 * - Flashlight: toggled directly (`CameraManager.setTorchMode`, no permission).
 * - Do Not Disturb: toggled once "Do Not Disturb access" is granted (asked on first tap).
 * - Auto-rotate and system brightness: need "Modify system settings" (asked on first tap).
 * - Internet and Bluetooth: apps may not switch them since Android 10 / 13, so the system
 *   panel or settings screen opens instead. Wi-Fi names need location, so only "Wi-Fi" is shown.
 * - Battery saver, hotspot, location, airplane mode and dark theme: no API for apps; the matching
 *   settings screen opens. Sound switches ring/vibrate directly. Battery temp is read-only.
 */
@Singleton
class QuickSettings @Inject constructor(
    @ApplicationContext private val context: Context,
    private val opener: Opener,
) {
    private val connectivity get() = context.getSystemService(ConnectivityManager::class.java)
    private val notifications get() = context.getSystemService(NotificationManager::class.java)
    private val power get() = context.getSystemService(PowerManager::class.java)
    private val camera get() = context.getSystemService(CameraManager::class.java)
    private val bluetooth: BluetoothAdapter? get() = context.getSystemService(BluetoothManager::class.java)?.adapter

    @Volatile private var torchOn = false

    private val torchId: String? by lazy {
        runCatching {
            camera.cameraIdList.firstOrNull { id ->
                val c = camera.getCameraCharacteristics(id)
                c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    c.get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK
            }
        }.getOrNull()
    }

    fun canWriteSettings() = Settings.System.canWrite(context)

    /** Current state, re-emitted whenever the system reports a change. */
    val state: Flow<QuickState> = callbackFlow {
        val handler = Handler(Looper.getMainLooper())
        fun publish() {
            trySend(read())
        }

        val networkCallback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = publish()
            override fun onLost(network: Network) = publish()
            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) = publish()
        }
        runCatching { connectivity.registerDefaultNetworkCallback(networkCallback, handler) }

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = publish()
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter().apply {
                addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
                addAction(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
                addAction(NotificationManager.ACTION_NOTIFICATION_POLICY_ACCESS_GRANTED_CHANGED)
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                addAction(Intent.ACTION_AIRPLANE_MODE_CHANGED)
                addAction(LocationManager.MODE_CHANGED_ACTION)
                addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction("android.net.wifi.WIFI_AP_STATE_CHANGED")
                addAction("android.net.conn.TETHER_STATE_CHANGED")
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = publish()
        }
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, observer)

        val torchCallback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == torchId) {
                    torchOn = enabled
                    publish()
                }
            }
        }
        runCatching { camera.registerTorchCallback(torchCallback, handler) }

        publish()
        awaitClose {
            runCatching { connectivity.unregisterNetworkCallback(networkCallback) }
            runCatching { context.unregisterReceiver(receiver) }
            context.contentResolver.unregisterContentObserver(observer)
            runCatching { camera.unregisterTorchCallback(torchCallback) }
        }
    }.conflate()

    private fun read(): QuickState {
        val toggles = buildMap {
            put(QuickKind.Internet, internetState())
            put(QuickKind.Bluetooth, bluetoothState())
            put(QuickKind.Flashlight, QuickToggleState(torchOn, if (torchId == null) "No flash" else if (torchOn) "On" else "Off"))
            put(QuickKind.Dnd, dndState())
            val rotate = Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
            put(QuickKind.Rotate, QuickToggleState(rotate, if (rotate) "On" else "Off"))
            val saver = power.isPowerSaveMode
            put(QuickKind.Battery, QuickToggleState(saver, if (saver) "On" else "Off"))
            val hotspot = hotspotOn()
            put(QuickKind.Hotspot, QuickToggleState(hotspot, if (hotspot) "On" else "Off"))
            val location = runCatching { context.getSystemService(LocationManager::class.java).isLocationEnabled }.getOrDefault(false)
            put(QuickKind.Location, QuickToggleState(location, if (location) "On" else "Off"))
            val airplane = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
            put(QuickKind.Airplane, QuickToggleState(airplane, if (airplane) "On" else "Off"))
            val ringer = runCatching { context.getSystemService(AudioManager::class.java).ringerMode }.getOrDefault(AudioManager.RINGER_MODE_NORMAL)
            put(
                QuickKind.Sound,
                QuickToggleState(ringer != AudioManager.RINGER_MODE_NORMAL, when (ringer) {
                    AudioManager.RINGER_MODE_VIBRATE -> "Vibrate"
                    AudioManager.RINGER_MODE_SILENT -> "Silent"
                    else -> "Ring"
                }),
            )
            val dark = (context.resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES
            put(QuickKind.DarkTheme, QuickToggleState(dark, if (dark) "On" else "Off"))
            val tenths = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                ?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
            // Warm batteries (40 °C and up) light the tile up.
            put(QuickKind.Temperature, QuickToggleState(tenths != Int.MIN_VALUE && tenths >= 400, if (tenths == Int.MIN_VALUE) "No reading" else "%.1f °C".format(tenths / 10f)))
        }
        val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        return QuickState(toggles, (raw / 255f).coerceIn(0f, 1f), canWriteSettings())
    }

    /** The phone's hotspot is on when its access-point network interface is up (apps can't ask Android directly). */
    private fun hotspotOn(): Boolean = runCatching {
        java.net.NetworkInterface.getNetworkInterfaces().asSequence().any { nif ->
            val name = nif.name.lowercase()
            (name.startsWith("ap") || name.startsWith("swlan")) && nif.isUp && nif.inetAddresses.hasMoreElements()
        }
    }.getOrDefault(false)

    private fun internetState(): QuickToggleState {
        val cm = connectivity
        val caps = cm.activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val online = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        val subtitle = when {
            caps == null -> "Offline"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
        return QuickToggleState(online, subtitle)
    }

    private fun bluetoothState(): QuickToggleState {
        val adapter = bluetooth ?: return QuickToggleState(false, "Not available")
        val on = runCatching { adapter.isEnabled }.getOrDefault(false)
        return QuickToggleState(on, if (on) "On" else "Off")
    }

    private fun dndState(): QuickToggleState {
        val manager = notifications
        val granted = manager.isNotificationPolicyAccessGranted
        val on = manager.currentInterruptionFilter.let { it != NotificationManager.INTERRUPTION_FILTER_ALL && it != NotificationManager.INTERRUPTION_FILTER_UNKNOWN }
        return QuickToggleState(on, if (!granted) "Tap to allow" else if (on) "On" else "Off")
    }

    /** Tapping a toggle: change it if the system lets us, else open the right screen. */
    fun toggle(kind: QuickKind): QuickOutcome = when (kind) {
        QuickKind.Internet -> {
            val opened = opener.start(Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)) ||
                opener.start(Intent(Settings.ACTION_WIRELESS_SETTINGS))
            if (opened) QuickOutcome.OpenedSettings("Android doesn't let apps switch Wi-Fi or mobile data, so its panel opened")
            else QuickOutcome.Unavailable("No settings screen found for internet")
        }
        QuickKind.Bluetooth -> {
            if (opener.start(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))) {
                QuickOutcome.OpenedSettings("Android doesn't let apps switch Bluetooth, so its settings opened")
            } else {
                QuickOutcome.Unavailable("No Bluetooth settings found")
            }
        }
        QuickKind.Flashlight -> {
            val id = torchId
            if (id == null) {
                QuickOutcome.Unavailable("This phone has no flashlight")
            } else {
                try {
                    camera.setTorchMode(id, !torchOn)
                    QuickOutcome.Toggled
                } catch (_: CameraAccessException) {
                    QuickOutcome.Unavailable("The camera is in use, so the flashlight can't switch")
                } catch (_: IllegalArgumentException) {
                    QuickOutcome.Unavailable("The flashlight isn't available right now")
                }
            }
        }
        QuickKind.Dnd -> {
            val manager = notifications
            if (manager.isNotificationPolicyAccessGranted) {
                val on = manager.currentInterruptionFilter != NotificationManager.INTERRUPTION_FILTER_ALL
                manager.setInterruptionFilter(if (on) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY)
                QuickOutcome.Toggled
            } else {
                opener.start(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                QuickOutcome.NeedsGrant("Allow Do Not Disturb access for UltiLauncher so it can switch it, then tap again")
            }
        }
        QuickKind.Rotate -> {
            if (canWriteSettings()) {
                val on = Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
                Settings.System.putInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, if (on) 0 else 1)
                QuickOutcome.Toggled
            } else {
                requestWriteSettings()
                QuickOutcome.NeedsGrant("Allow \"Modify system settings\" for UltiLauncher so it can switch auto-rotate, then tap again")
            }
        }
        QuickKind.Battery -> {
            if (opener.start(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))) {
                QuickOutcome.OpenedSettings("Android has no switch for apps, so battery saver settings opened")
            } else {
                QuickOutcome.Unavailable("No battery saver settings found")
            }
        }
        QuickKind.Hotspot -> openFirst(
            "Android doesn't let apps switch the hotspot, so its settings opened",
            Intent("android.settings.TETHER_SETTINGS"),
            Intent().setClassName("com.android.settings", "com.android.settings.TetherSettings"),
            Intent(Settings.ACTION_WIRELESS_SETTINGS),
        )
        QuickKind.Location -> openFirst("Android doesn't let apps switch location, so its settings opened", Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
        QuickKind.Airplane -> openFirst("Android doesn't let apps switch airplane mode, so its settings opened", Intent(Settings.ACTION_AIRPLANE_MODE_SETTINGS))
        QuickKind.DarkTheme -> openFirst("Android doesn't let apps switch dark theme, so display settings opened", Intent(Settings.ACTION_DISPLAY_SETTINGS))
        QuickKind.Temperature -> openFirst("Battery details opened", Intent(Intent.ACTION_POWER_USAGE_SUMMARY), Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
        QuickKind.Sound -> {
            val audio = context.getSystemService(AudioManager::class.java)
            try {
                audio.ringerMode = if (audio.ringerMode == AudioManager.RINGER_MODE_NORMAL) AudioManager.RINGER_MODE_VIBRATE else AudioManager.RINGER_MODE_NORMAL
                QuickOutcome.Toggled
            } catch (_: SecurityException) {
                opener.start(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                QuickOutcome.NeedsGrant("Allow Do Not Disturb access for UltiLauncher so it can switch sound, then tap again")
            }
        }
    }

    private fun openFirst(message: String, vararg intents: Intent): QuickOutcome =
        if (intents.any { opener.start(it) }) QuickOutcome.OpenedSettings(message) else QuickOutcome.Unavailable("No settings screen found")

    /** Opens the "Modify system settings" screen for this app. */
    fun requestWriteSettings(): Boolean =
        opener.start(Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, "package:${context.packageName}".toUri()))

    /** Sets system brightness (0..1) if allowed; returns false when the grant is missing. */
    fun setSystemBrightness(fraction: Float): Boolean {
        if (!canWriteSettings()) return false
        val value = (fraction.coerceIn(0.01f, 1f) * 255).toInt()
        return runCatching { Settings.System.putInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, value) }.getOrDefault(false)
    }
}
