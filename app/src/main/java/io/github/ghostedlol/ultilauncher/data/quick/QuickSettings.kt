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
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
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
 * - Battery saver: no API for apps; its settings screen opens.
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
        }
        val raw = Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
        return QuickState(toggles, (raw / 255f).coerceIn(0f, 1f), canWriteSettings())
    }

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
    }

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
