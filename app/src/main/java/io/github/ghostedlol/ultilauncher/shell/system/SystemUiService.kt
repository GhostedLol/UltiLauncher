package io.github.ghostedlol.ultilauncher.shell.system

import android.os.Binder
import android.os.IBinder
import android.os.Parcel
import java.util.concurrent.TimeUnit

/**
 * Runs inside the Shizuku "user service" process (shell identity, not the app's). It asks Android's
 * status bar service to disable the pull-down shade, recents and the navigation bar/gestures.
 *
 * The disable request is tied to [token]: if this process dies (Shizuku stopped, phone reboot,
 * service unbound) Android clears the restrictions by itself, so a crash can never leave the
 * phone without navigation.
 *
 * Hidden APIs are reached by reflection; the shell process is not subject to the app hidden-API
 * blocklist. Not verified on a device from this repository's CI.
 */
class SystemUiService : Binder() {

    private val token: IBinder = Binder()

    private val statusBar: Any? by lazy {
        runCatching {
            val serviceManager = Class.forName("android.os.ServiceManager")
            val binder = serviceManager.getMethod("getService", String::class.java).invoke(null, "statusbar") as IBinder
            Class.forName("com.android.internal.statusbar.IStatusBarService\$Stub")
                .getMethod("asInterface", IBinder::class.java).invoke(null, binder)
        }.getOrNull()
    }

    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        if (code == CODE_SHELL) {
            val exit = run(data.readString().orEmpty())
            reply?.writeNoException()
            reply?.writeInt(exit)
            return true
        }
        if (code != CODE_SET) return super.onTransact(code, data, reply, flags)
        val disable1 = data.readInt()
        val disable2 = data.readInt()
        val ok = apply(disable1, disable2)
        reply?.writeNoException()
        reply?.writeInt(if (ok) 1 else 0)
        return true
    }

    private fun apply(disable1: Int, disable2: Int): Boolean {
        val service = statusBar ?: return false
        val type = Class.forName("com.android.internal.statusbar.IStatusBarService")
        val int = Int::class.javaPrimitiveType
        // Android checks the package name against the caller's uid: shell for adb-level Shizuku,
        // "android" is not valid for uid 0, so try the shell package first and root's second.
        for (pkg in listOf("com.android.shell", "root")) {
            val done = runCatching {
                type.getMethod("disable", int, IBinder::class.java, String::class.java).invoke(service, disable1, token, pkg)
                type.getMethod("disable2", int, IBinder::class.java, String::class.java).invoke(service, disable2, token, pkg)
            }.isSuccess
            if (done) return true
        }
        return false
    }

    /**
     * Runs one of the launcher's fixed quick-toggle commands (e.g. `svc data enable`) with the
     * shell identity and returns its exit code, or -1 if it couldn't run or took over 5 seconds.
     * Only commands in [ALLOWED] run, so nothing else can be passed through this binder.
     */
    private fun run(command: String): Int {
        if (ALLOWED.none { command.startsWith(it) } || command.any { it in ";|&`$<>\n" }) return -1
        return runCatching {
            val process = ProcessBuilder(command.split(" ").filter { it.isNotEmpty() }).redirectErrorStream(true).start()
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroy()
                -1
            } else {
                process.exitValue()
            }
        }.getOrDefault(-1)
    }

    companion object {
        const val CODE_SET = IBinder.FIRST_CALL_TRANSACTION
        const val CODE_SHELL = IBinder.FIRST_CALL_TRANSACTION + 1

        /** Command prefixes the quick toggles use. */
        val ALLOWED = listOf(
            "svc data ", "svc nfc ", "cmd connectivity airplane-mode ", "cmd location set-location-enabled ",
            "cmd bluetooth_manager ", "cmd uimode night ", "cmd power set-mode ",
        )
    }
}
