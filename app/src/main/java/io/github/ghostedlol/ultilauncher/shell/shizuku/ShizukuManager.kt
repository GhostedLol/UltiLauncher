package io.github.ghostedlol.ultilauncher.shell.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku
import javax.inject.Inject
import javax.inject.Singleton

/** Where Shizuku setup stands, in the order the user goes through it. */
enum class ShizukuState {
    /** The Shizuku app isn't installed. */
    NotInstalled,

    /** Installed but not started (it stops on every reboot). */
    NotRunning,

    /** Running; the user hasn't allowed UltiLauncher yet. */
    NeedsPermission,

    /** Allowed; [ShizukuManager.connected] turns true once the shell service is up. */
    Ready,
}

/**
 * Optional Shizuku link. Shizuku runs a process with ADB (shell) rights, started by the user
 * from Wireless debugging or a computer; no root. When it's ready the launcher starts
 * [ShellService] in that process and uses it for real task tabs (see AppManager). Everything
 * works without it: each call returns null/false and callers fall back.
 */
@Singleton
class ShizukuManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val _state = MutableStateFlow(ShizukuState.NotInstalled)
    val state: StateFlow<ShizukuState> = _state.asStateFlow()

    private val service = MutableStateFlow<IShellService?>(null)
    private val _connected = MutableStateFlow(false)

    /** True while the shell service is bound and usable. */
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    private var bound = false

    private val args by lazy {
        Shizuku.UserServiceArgs(ComponentName(context, ShellService::class.java))
            .daemon(false)
            .processNameSuffix("shell")
            .debuggable(BuildConfig.DEBUG)
            .version(BuildConfig.VERSION_CODE)
    }

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val shell = binder?.takeIf { it.pingBinder() }?.let { IShellService.Stub.asInterface(it) }
            service.value = shell
            _connected.value = shell != null
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service.value = null
            _connected.value = false
            bound = false
        }
    }

    init {
        Shizuku.addBinderReceivedListenerSticky { refresh() }
        Shizuku.addBinderDeadListener {
            service.value = null
            _connected.value = false
            bound = false
            refresh()
        }
        Shizuku.addRequestPermissionResultListener { _, _ -> refresh() }
        refresh()
    }

    /** Re-reads the state; call when the launcher comes to the front (the app may have been installed). */
    fun refresh() {
        val running = runCatching { Shizuku.pingBinder() && !Shizuku.isPreV11() }.getOrDefault(false)
        _state.value = when {
            !running && !installed() -> ShizukuState.NotInstalled
            !running -> ShizukuState.NotRunning
            runCatching { Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false) -> ShizukuState.Ready
            else -> ShizukuState.NeedsPermission
        }
        if (_state.value == ShizukuState.Ready) bind()
    }

    /** The next step for the user, from the options row. */
    fun nextStep() {
        when (_state.value) {
            ShizukuState.NotInstalled -> open(Intent(Intent.ACTION_VIEW, "market://details?id=$PACKAGE".toUri()))
            ShizukuState.NotRunning -> openShizuku()
            ShizukuState.NeedsPermission -> {
                // After "Deny and don't ask again" Shizuku only lets the user change it in its own app.
                val askable = runCatching { !Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(false)
                if (askable) runCatching { Shizuku.requestPermission(REQUEST_CODE) } else openShizuku()
            }
            ShizukuState.Ready -> openShizuku()
        }
    }

    /** Recent tasks, or null when Shizuku isn't connected or the list couldn't be read. */
    suspend fun tasks(): List<ShellTask>? =
        call { shell -> shell.recentTasks(MAX_TASKS)?.mapNotNull(ShellTask::decode) }?.takeIf { it.isNotEmpty() }

    suspend fun moveToFront(taskId: Int): Boolean = call { it.moveTaskToFront(taskId) } ?: false

    suspend fun removeTask(taskId: Int): Boolean = call { it.removeTask(taskId) } ?: false

    /** Small snapshot of the task, or null (no Shizuku, task gone, or Android refused). */
    suspend fun thumbnail(taskId: Int): android.graphics.Bitmap? =
        call { it.taskThumbnail(taskId) }?.let { runCatching { android.graphics.BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }

    /** Starts the app in a freeform window at [bounds] (pixels). False when the phone or Android refuses. */
    suspend fun startFreeform(component: String, bounds: android.graphics.Rect): Boolean =
        call { it.startFreeform(component, bounds.left, bounds.top, bounds.right, bounds.bottom) } ?: false

    suspend fun frontPackage(): String? = call { it.frontPackage() }

    suspend fun swapRightBackScale(value: String): String? = call { it.swapRightBackScale(value) }

    private suspend fun <T> call(block: (IShellService) -> T): T? {
        val shell = service.value ?: return null
        return withContext(Dispatchers.IO) { runCatching { block(shell) }.getOrNull() }
    }

    private fun bind() {
        if (bound) return
        bound = runCatching { Shizuku.bindUserService(args, connection) }.isSuccess
    }

    private fun installed(): Boolean = runCatching { context.packageManager.getPackageInfo(PACKAGE, 0) }.isSuccess

    private fun openShizuku() {
        context.packageManager.getLaunchIntentForPackage(PACKAGE)?.let(::open)
    }

    private fun open(intent: Intent) {
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    companion object {
        const val PACKAGE = "moe.shizuku.privileged.api"
        private const val REQUEST_CODE = 4107
        private const val MAX_TASKS = 32
    }
}
