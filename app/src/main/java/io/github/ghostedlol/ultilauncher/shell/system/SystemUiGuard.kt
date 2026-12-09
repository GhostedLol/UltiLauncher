package io.github.ghostedlol.ultilauncher.shell.system

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import android.os.Parcel
import io.github.ghostedlol.ultilauncher.BuildConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import rikka.shizuku.Shizuku
import javax.inject.Inject
import javax.inject.Singleton

/** Which parts of Android's own navigation to switch off. */
data class SystemUiHides(val shade: Boolean = true, val recents: Boolean = true, val navigationBar: Boolean = true) {
    val any get() = shade || recents || navigationBar
}

enum class GuardState { NotInstalled, NotRunning, NeedsPermission, Ready, Active }

/** Flag values from android.app.StatusBarManager (stable across Android 12 to 16). */
object DisableFlags {
    const val EXPAND = 0x00010000
    const val NOTIFICATION_ICONS = 0x00020000
    const val RECENT = 0x01000000
    const val HOME = 0x00200000
    const val SEARCH = 0x02000000
    const val QS = 0x00000001
    const val SHADE = 0x00000004

    /** (disable, disable2) for what the user chose. The back gesture is deliberately left alone. */
    fun encode(hides: SystemUiHides): Pair<Int, Int> {
        var d1 = 0
        var d2 = 0
        if (hides.shade) { d1 = d1 or EXPAND; d2 = d2 or QS or SHADE }
        if (hides.recents) d1 = d1 or RECENT
        if (hides.navigationBar) d1 = d1 or HOME or RECENT or SEARCH
        return d1 to d2
    }
}

/**
 * Switches off Android's pull-down shade, recents and navigation bar while the launcher is in
 * charge, using Shizuku. Everything is undone when [apply] is called with nothing selected, when
 * the service unbinds, or when Shizuku stops (Android drops the request with the process).
 */
@Singleton
class SystemUiGuard @Inject constructor(@dagger.hilt.android.qualifiers.ApplicationContext private val context: Context) {

    private val _state = MutableStateFlow(compute())
    val state: StateFlow<GuardState> = _state

    private var binder: IBinder? = null

    /** Lives as long as this app process: the Shizuku service clears everything when it dies. */
    private val lifeline = android.os.Binder()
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

    private fun bind() {
        runCatching {
            val args = Shizuku.UserServiceArgs(ComponentName(context.packageName, SystemUiService::class.java.name))
                .processNameSuffix("systemui")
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
            data.writeStrongBinder(lifeline)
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
