package io.github.ghostedlol.ultilauncher.shell.shizuku

import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.IBinder
import androidx.annotation.Keep
import java.lang.reflect.Method
import kotlin.system.exitProcess

/**
 * Shizuku "user service": runs in its own process with the shell (ADB) user's rights, which
 * may list, focus and remove other apps' tasks. Reaches `IActivityTaskManager` by reflection
 * because it is a hidden API. Method shapes are matched by name and parameter count so a
 * changed signature fails soft (returns false/empty) and the launcher falls back to relaunching.
 *
 * Not verified on a device in this repository's CI.
 */
@Keep
class ShellService : IShellService.Stub {

    constructor() : super()

    /** Shizuku 13 passes a Context when the class has this constructor. */
    @Suppress("UNUSED_PARAMETER")
    constructor(context: Context) : super()

    private val atm: Any? by lazy {
        runCatching {
            val binder = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String::class.java)
                .invoke(null, "activity_task") as IBinder
            Class.forName("android.app.IActivityTaskManager\$Stub")
                .getMethod("asInterface", IBinder::class.java)
                .invoke(null, binder)
        }.getOrNull()
    }

    private fun method(name: String, params: Int): Method? =
        atm?.javaClass?.methods?.firstOrNull { it.name == name && it.parameterTypes.size == params }

    override fun destroy() {
        exitProcess(0)
    }

    /** Null when the call failed, so the launcher never mistakes a failure for "no apps open". */
    override fun recentTasks(max: Int): List<String>? = runCatching {
        val m = method("getRecentTasks", 3) ?: return null
        val slice = m.invoke(atm, max, RECENT_WITH_EXCLUDED or RECENT_IGNORE_UNAVAILABLE, currentUser()) ?: return null
        val list = slice.javaClass.getMethod("getList").invoke(slice) as? List<*> ?: return null
        list.mapNotNull { info -> info?.let(::toTask)?.encode() }
    }.getOrNull()

    override fun moveTaskToFront(taskId: Int): Boolean {
        // moveTaskToFront(IApplicationThread app, String callingPackage, int task, int flags, Bundle options)
        // It returns void: no exception means Android accepted it.
        val move = method("moveTaskToFront", 5)
        val moved = move != null && runCatching { move.invoke(atm, null, SHELL_PACKAGE, taskId, 0, null) }.isSuccess
        if (moved) return true
        // Fallback: startActivityFromRecents(int taskId, Bundle options) returns an ActivityManager result >= 0 on success.
        return runCatching {
            (method("startActivityFromRecents", 2)?.invoke(atm, taskId, null) as? Int ?: -1) >= 0
        }.getOrDefault(false)
    }

    override fun removeTask(taskId: Int): Boolean = runCatching {
        method("removeTask", 1)?.invoke(atm, taskId) as? Boolean ?: false
    }.getOrDefault(false)

    override fun frontPackage(): String? = runCatching {
        val info = (method("getFocusedRootTaskInfo", 0) ?: method("getFocusedStackInfo", 0))?.invoke(atm) ?: return null
        (field(info, "topActivity") as? ComponentName)?.packageName
    }.getOrNull()

    override fun taskThumbnail(taskId: Int): ByteArray? = runCatching {
        val snapshot = method("getTaskSnapshot", 2)?.invoke(atm, taskId, true) ?: return null
        val buffer = snapshot.javaClass.getMethod("getHardwareBuffer").invoke(snapshot) as? android.hardware.HardwareBuffer ?: return null
        val space = snapshot.javaClass.getMethod("getColorSpace").invoke(snapshot) as? android.graphics.ColorSpace
        val hardware = android.graphics.Bitmap.wrapHardwareBuffer(buffer, space) ?: return null
        val soft = hardware.copy(android.graphics.Bitmap.Config.ARGB_8888, false) ?: return null
        val width = 240
        val small = android.graphics.Bitmap.createScaledBitmap(soft, width, (soft.height * width / soft.width.coerceAtLeast(1)).coerceAtLeast(1), true)
        java.io.ByteArrayOutputStream().also { small.compress(android.graphics.Bitmap.CompressFormat.JPEG, 60, it) }.toByteArray()
    }.getOrNull()

    override fun startFreeform(component: String, left: Int, top: Int, right: Int, bottom: Int): Boolean = runCatching {
        if (!COMPONENT.matches(component)) return false
        val start = Runtime.getRuntime().exec(arrayOf("cmd", "activity", "start-activity", "--windowingMode", "5", "-n", component))
        if (start.waitFor() != 0) return false
        Thread.sleep(700)
        val task = recentTasks(1)?.firstOrNull()?.let(ShellTask::decode)
        if (task != null) {
            Runtime.getRuntime().exec(arrayOf("cmd", "activity", "task", "resize", task.taskId.toString(), "$left,$top,$right,$bottom")).waitFor()
        }
        true
    }.getOrDefault(false)

    override fun swapRightBackScale(value: String): String? = runCatching {
        if (!SCALE.matches(value)) return null
        fun settings(vararg args: String): String? {
            val process = Runtime.getRuntime().exec(arrayOf("settings", *args))
            val out = process.inputStream.bufferedReader().readText().trim()
            return out.takeIf { process.waitFor() == 0 }
        }
        val old = settings("get", "secure", BACK_SCALE_RIGHT) ?: return null
        if (value == "null") {
            settings("delete", "secure", BACK_SCALE_RIGHT) ?: return null
        } else {
            settings("put", "secure", BACK_SCALE_RIGHT, value) ?: return null
        }
        old
    }.getOrNull()

    private fun toTask(info: Any): ShellTask? {
        val id = field(info, "taskId") as? Int ?: return null
        val component = (field(info, "baseIntent") as? Intent)?.component
            ?: field(info, "baseActivity") as? ComponentName
            ?: field(info, "realActivity") as? ComponentName
            ?: return null
        return ShellTask(
            taskId = id,
            packageName = component.packageName,
            className = component.className,
            lastActive = field(info, "lastActiveTime") as? Long ?: 0L,
            running = field(info, "isRunning") as? Boolean ?: true,
        )
    }

    private fun field(target: Any, name: String): Any? = runCatching { target.javaClass.getField(name).get(target) }.getOrNull()

    private fun currentUser(): Int = runCatching {
        ActivityManager::class.java.getMethod("getCurrentUser").invoke(null) as Int
    }.getOrDefault(0)

    private companion object {
        val COMPONENT = Regex("[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+")
        const val SHELL_PACKAGE = "com.android.shell"
        const val BACK_SCALE_RIGHT = "back_gesture_inset_scale_right"
        val SCALE = Regex("null|[0-9]+([.][0-9]+)?")
        /** ActivityManager.RECENT_WITH_EXCLUDED */
        const val RECENT_WITH_EXCLUDED = 0x0001

        /** ActivityManager.RECENT_IGNORE_UNAVAILABLE */
        const val RECENT_IGNORE_UNAVAILABLE = 0x0002
    }
}
