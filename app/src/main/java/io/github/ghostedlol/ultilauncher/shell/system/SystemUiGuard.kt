package io.github.ghostedlol.ultilauncher.shell.system

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Parcel
import io.github.ghostedlol.ultilauncher.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku
import javax.inject.Inject
import javax.inject.Singleton

/** Which parts of Android's own navigation to switch off. */
data class SystemUiHides(
    val shade: Boolean = true,
    val recents: Boolean = true,
    val navigationBar: Boolean = true,
    /** Empties the status bar (clock, icons) so the launcher can keep it shown without anything popping in. */
    val statusIcons: Boolean = true,
) {
    val any get() = shade || recents || navigationBar || statusIcons
}

enum class GuardState { NotInstalled, NotRunning, NeedsPermission, Ready, Active }

/** Flag values from android.app.StatusBarManager (stable across Android 12 to 16). */
object DisableFlags {
    const val EXPAND = 0x00010000
    const val NOTIFICATION_ICONS = 0x00020000
    const val RECENT = 0x01000000
    const val HOME = 0x00200000
    const val SEARCH = 0x02000000
    const val NOTIFICATION_TICKER = 0x00080000
    const val SYSTEM_INFO = 0x00100000
    const val CLOCK = 0x00800000
    const val QS = 0x00000001
    const val SYSTEM_ICONS = 0x00000002
    const val SHADE = 0x00000004

    /** (disable, disable2) for what the user chose. The back gesture is deliberately left alone. */
    fun encode(hides: SystemUiHides): Pair<Int, Int> {
        var d1 = 0
        var d2 = 0
        if (hides.shade) { d1 = d1 or EXPAND; d2 = d2 or QS or SHADE }
        if (hides.recents) d1 = d1 or RECENT
        if (hides.navigationBar) d1 = d1 or HOME or RECENT or SEARCH
        if (hides.statusIcons) {
            d1 = d1 or NOTIFICATION_ICONS or NOTIFICATION_TICKER or SYSTEM_INFO or CLOCK
            d2 = d2 or SYSTEM_ICONS
        }
        return d1 to d2
    }
}

/**
 * Switches off Android's pull-down shade, recents and navigation bar while the launcher is on
 * screen (never in other apps), using Shizuku. Everything is undone when [apply] is called with nothing selected, when
 * the service unbinds, or when Shizuku stops (Android drops the request with the process).
 */
@Singleton
class SystemUiGuard @Inject constructor(@dagger.hilt.android.qualifiers.ApplicationContext private val context: Context) {

    private val _state = MutableStateFlow(compute())
    val state: StateFlow<GuardState> = _state

    @Volatile private var binder: IBinder? = null
    private var wanted = SystemUiHides(shade = false, recents = false, navigationBar = false)

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName, service: IBinder) {
            binder = service
            push()
        }

        override fun onServiceDisconnected(name: ComponentName) {
            binder = null
            _state.value = compute()
        }
    }

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, _ -> refresh() }
    private val binderListener = Shizuku.OnBinderReceivedListener { refresh() }
    private val deadListener = Shizuku.OnBinderDeadListener { binder = null; refresh() }

    init {
        runCatching {
            Shizuku.addRequestPermissionResultListener(permissionListener)
            Shizuku.addBinderReceivedListener(binderListener)
            Shizuku.addBinderDeadListener(deadListener)
        }
    }

    private fun installed(): Boolean = runCatching {
        context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0)
    }.isSuccess

    private fun compute(): GuardState = when {
        !runCatching { Shizuku.pingBinder() }.getOrDefault(false) -> if (installed()) GuardState.NotRunning else GuardState.NotInstalled
        runCatching { Shizuku.isPreV11() }.getOrDefault(true) -> GuardState.NotRunning
        Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED -> GuardState.NeedsPermission
        binder != null && wanted.any -> GuardState.Active
        else -> GuardState.Ready
    }

    fun refresh() {
        _state.value = compute()
        if (_state.value == GuardState.Ready && wanted.any) bind()
    }

    fun requestPermission() {
        runCatching { Shizuku.requestPermission(REQUEST_CODE) }
    }

    /** Applies (or clears, when nothing is selected) the restrictions. Safe to call repeatedly. */
    fun apply(hides: SystemUiHides) {
        wanted = hides
        if (_state.value == GuardState.NotInstalled || _state.value == GuardState.NotRunning || _state.value == GuardState.NeedsPermission) {
            _state.value = compute()
            if (_state.value != GuardState.Ready && _state.value != GuardState.Active) return
        }
        if (binder == null) {
            if (hides.any) bind()
        } else {
            push()
        }
    }

    /** True when Shizuku is running and granted, so [shell] can switch settings directly. */
    val canRunShell: Boolean
        get() = compute().let { it == GuardState.Ready || it == GuardState.Active }

    /**
     * Runs one of [SystemUiService.ALLOWED]'s commands through Shizuku. Returns false when Shizuku
     * isn't available or the command failed, so the caller can open the settings screen instead.
     */
    suspend fun shell(command: String): Boolean {
        if (!canRunShell) return false
        if (binder == null) bind()
        val remote = withTimeoutOrNull(4_000) {
            while (binder == null) delay(50)
            binder
        } ?: return false
        return withContext(Dispatchers.IO) {
            val data = Parcel.obtain()
            val reply = Parcel.obtain()
            try {
                data.writeString(command)
                remote.transact(SystemUiService.CODE_SHELL, data, reply, 0)
                reply.readException()
                reply.readInt() == 0
            } catch (_: Exception) {
                false
            } finally {
                data.recycle()
                reply.recycle()
            }
        }
    }

    private fun bind() {
        runCatching {
            val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, SystemUiService::class.java.name))
                .processNameSuffix("systemui")
                // Dies with the launcher, so a crash or force-stop can never leave navigation off.
                .daemon(false)
                .debuggable(BuildConfig.DEBUG)
                .version(2)
            Shizuku.bindUserService(args, connection)
        }
    }

    private fun push() {
        val remote = binder ?: return
        val (d1, d2) = DisableFlags.encode(wanted)
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInt(d1)
            data.writeInt(d2)
            remote.transact(SystemUiService.CODE_SET, data, reply, 0)
            reply.readException()
            reply.readInt()
        } catch (_: Exception) {
            // The service went away; the next refresh rebinds.
        } finally {
            data.recycle()
            reply.recycle()
        }
        _state.value = compute()
    }

    private companion object {
        const val REQUEST_CODE = 7421
    }
}
