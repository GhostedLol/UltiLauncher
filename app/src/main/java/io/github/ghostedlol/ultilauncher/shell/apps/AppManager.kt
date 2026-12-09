package io.github.ghostedlol.ultilauncher.shell.apps

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserManager
import android.provider.Settings
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.di.ApplicationScope
import io.github.ghostedlol.ultilauncher.notifications.NotificationRepository
import io.github.ghostedlol.ultilauncher.shell.shizuku.ShizukuManager
import io.github.ghostedlol.ultilauncher.shell.ShellStore
import io.github.ghostedlol.ultilauncher.shell.ShellTab
import io.github.ghostedlol.ultilauncher.shell.ShellTabSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The launcher's own record of open apps (it does not read Android's recents).
 *
 * What stock Android allows, and what this does about it:
 * - Launches the launcher makes itself are recorded exactly ([recordLaunch], called from
 *   `AppRepository.launch` and `Opener.openApp`).
 * - Apps opened elsewhere (notification, another app, a shortcut) are only seen through
 *   usage access (`PACKAGE_USAGE_STATS`, granted by the user in Settings) or, optionally, the
 *   accessibility service ([onForeground]). Both tell us which package came to the front.
 * - Switching relaunches the app's launcher activity with `LauncherApps.startMainActivity`
 *   (or the launch intent plus `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_RESET_TASK_IF_NEEDED`).
 *   Android then brings that app's existing task to the front. A normal app cannot name or
 *   pull another app's task id, so [OpenApp.taskId] stays null; `ActivityManager.AppTask`
 *   only covers the launcher's own tasks.
 * - Closing only removes the entry. A normal app cannot end another app's task, and
 *   `killBackgroundProcesses` would need an extra permission and only affects cached
 *   processes, so we don't pretend: the app keeps running until Android stops it, and it
 *   reappears in the bar the next time it comes to the front.
 * - No thumbnails: screenshots of other apps need MediaProjection. Tabs show the app icon
 *   and name.
 * - With Shizuku connected ([ShizukuManager]) the list follows Android's real tasks: each app
 *   carries its task id, switching focuses that task, closing ends it, and apps swiped away in
 *   recents leave the bar. Any Shizuku failure falls back to the behaviour above.
 */
@Singleton
class AppManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: ShellStore,
    private val notifications: NotificationRepository,
    val shizuku: ShizukuManager,
    @ApplicationScope private val scope: CoroutineScope,
) : ShellTabSource {

    override val id = SOURCE_ID

    private val pm = context.packageManager
    private val ready = CompletableDeferred<Unit>()
    private val apps = MutableStateFlow<List<OpenApp>>(emptyList())

    /** Where the next usage-events query starts. */
    private var lastSync = System.currentTimeMillis() - FIRST_LOOKBACK_MS

    /** Package to last time it was in front; outlives closing its tab. */
    private val history = MutableStateFlow<Map<String, Long>>(emptyMap())

    /** Apps you used, newest first (at most [RECENT_KEEP]). Feeds the drawer's Recent card. */
    val recent: StateFlow<List<String>> = history
        .map { map -> map.entries.sortedByDescending { it.value }.map { it.key } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    init {
        scope.launch {
            val saved = store.openApps().filter { isInstalled(it.packageName) }
            history.value = store.recentApps()
            apps.update { current -> (saved + current).distinctBy { it.id } }
            ready.complete(Unit)
            launch { apps.collect { list -> history.update { mergeRecent(it, list) } } }
            launch { history.drop(1).collect { store.setRecentApps(it) } }
            launch { shizuku.connected.collect { if (it) syncTasks() } }
            // Extra per-window tabs are rebuilt from Android's task list, never saved.
            apps.drop(1).collect { list -> store.setOpenApps(list.filter { it.taskKey == null }) }
        }
    }

    /** Fills task ids from Shizuku and drops apps whose task is gone. No-op without Shizuku. */
    fun syncTasks() {
        if (!shizuku.connected.value) return
        scope.launch {
            val tasks = shizuku.tasks() ?: return@launch
            ready.await()
            apps.update { it.withTasks(tasks) }
        }
    }

    val open: Flow<List<OpenApp>> get() = apps

    /** Live snapshots by task id (Shizuku only), for the tab preview. */
    private val thumbnails = MutableStateFlow<Map<Int, android.graphics.Bitmap>>(emptyMap())

    override val tabs: Flow<List<ShellTab>> = combine(apps, notifications.unreadByPackage, thumbnails) { list, unread, thumbs ->
        list.map { app ->
            ShellTab(
                id = "$SOURCE_ID:${app.id}",
                sourceId = SOURCE_ID,
                title = app.label,
                packageName = app.packageName,
                lastUsed = app.lastUsed,
                badge = unread[app.packageName] ?: 0,
                thumbnail = app.taskId?.let { thumbs[it] },
            )
        }
    }

    /** Refreshes the snapshots of every open window. No-op without Shizuku. */
    fun refreshThumbnails() {
        if (!shizuku.connected.value) return
        scope.launch {
            val ids = apps.value.mapNotNull { it.taskId }.distinct()
            val fresh = ids.mapNotNull { id -> shizuku.thumbnail(id)?.let { id to it } }.toMap()
            if (fresh.isNotEmpty()) thumbnails.value = fresh
        }
    }

    /**
     * Opens [packageName] in a freeform window at [bounds] (screen pixels) when Shizuku and the phone
     * allow it; otherwise as a normal launch (with the bounds as a hint some Android builds honour).
     */
    fun launchWindowed(packageName: String, bounds: android.graphics.Rect) {
        if (!trackable(packageName)) return
        scope.launch {
            val component = pm.getLaunchIntentForPackage(packageName)?.component
            if (component != null && shizuku.connected.value && shizuku.startFreeform(component.flattenToString(), bounds)) {
                recordLaunch(packageName)
                return@launch
            }
            val intent = pm.getLaunchIntentForPackage(packageName) ?: return@launch
            val options = android.app.ActivityOptions.makeBasic().setLaunchBounds(bounds)
            if (runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), options.toBundle()) }.isSuccess) {
                recordLaunch(packageName)
            }
        }
    }

    /** A launch the launcher made itself. Pass what is known; [label] defaults to the app's name. */
    fun recordLaunch(packageName: String, className: String? = null, userSerial: Long = 0L, label: String? = null) {
        if (!trackable(packageName)) return
        val app = OpenApp(
            packageName = packageName,
            className = className,
            userSerial = userSerial,
            label = label ?: labelOf(packageName),
            lastUsed = System.currentTimeMillis(),
        )
        update { it.recordOpen(app) }
    }

    /** The accessibility service saw [packageName] come to the front. */
    fun onForeground(packageName: String) {
        if (!trackable(packageName)) return
        val now = System.currentTimeMillis()
        update { it.applyUsage(listOf(UsageEvt(packageName, UsageEvt.Type.Resumed, now)), ::trackable, ::labelOf) }
        // A newly seen app needs its task id for exact switching.
        if (apps.value.none { it.packageName == packageName && it.taskId != null }) syncTasks()
    }

    /** Whether the user has granted usage access in system settings. */
    fun hasUsageAccess(): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        return ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) ==
            AppOpsManager.MODE_ALLOWED
    }

    /** Settings page where the user turns usage access on for this app. */
    fun usageAccessIntent(): Intent =
        Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, "package:${context.packageName}".toUri())

    /** Reads foreground events since the last call. Cheap; call when the launcher comes to the front. */
    fun syncUsage() {
        shizuku.refresh()
        if (!hasUsageAccess()) {
            syncTasks()
            return
        }
        val from = lastSync
        val to = System.currentTimeMillis()
        lastSync = to
        scope.launch {
            val events = runCatching { queryEvents(from, to) }.getOrDefault(emptyList())
            if (events.isNotEmpty()) {
                ready.await()
                apps.update { it.applyUsage(events, ::trackable, ::labelOf) }
            }
            syncTasks()
            refreshThumbnails()
        }
    }

    private fun queryEvents(from: Long, to: Long): List<UsageEvt> {
        val stats = context.getSystemService(UsageStatsManager::class.java)
        val events = stats.queryEvents(from, to)
        val event = UsageEvents.Event()
        val found = mutableListOf<UsageEvt>()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val type = when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> UsageEvt.Type.Resumed
                UsageEvents.Event.ACTIVITY_PAUSED -> UsageEvt.Type.Paused
                UsageEvents.Event.ACTIVITY_STOPPED -> UsageEvt.Type.Stopped
                else -> continue
            }
            found += UsageEvt(event.packageName, type, event.timeStamp)
        }
        return found
    }

    override fun activate(tabId: String) {
        val app = apps.value.firstOrNull { "$SOURCE_ID:${it.id}" == tabId } ?: return
        val taskId = app.taskId
        if (taskId == null || !shizuku.connected.value) {
            switchTo(app)
            return
        }
        scope.launch {
            // Shizuku: focus the exact task; relaunch if Android refuses or the task is gone.
            if (shizuku.moveToFront(taskId)) touch(app) else switchTo(app)
        }
    }

    /** Switch again by relaunching the app's launcher entry (used when a task switch did not bring it up). */
    fun relaunch(tabId: String) {
        val app = apps.value.firstOrNull { "$SOURCE_ID:${it.id}" == tabId } ?: return
        switchTo(app)
    }

    private fun switchTo(app: OpenApp) {
        if (!bringToFront(app)) {
            // Only forget the app when it is really gone; a failed launch keeps its tab.
            if (!isInstalled(app.packageName)) update { it.closed(app.id) }
            return
        }
        touch(app)
    }

    private fun touch(app: OpenApp) {
        update { list -> list.map { if (it.id == app.id) it.copy(lastUsed = System.currentTimeMillis()) else it } }
    }

    override fun close(tabId: String) {
        val app = apps.value.firstOrNull { "$SOURCE_ID:${it.id}" == tabId }
        update { list -> list.filterNot { "$SOURCE_ID:${it.id}" == tabId } }
        // With Shizuku the app's task really ends, like swiping it away in recents.
        val taskId = app?.taskId ?: return
        if (shizuku.connected.value) scope.launch { shizuku.removeTask(taskId) }
    }

    private fun bringToFront(app: OpenApp): Boolean {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        val user = context.getSystemService(UserManager::class.java).getUserForSerialNumber(app.userSerial)
        if (user != null) {
            // The launcher entry point works from the background, unlike a plain startActivity.
            val component = app.className?.let { ComponentName(app.packageName, it) }
                ?: runCatching { launcherApps.getActivityList(app.packageName, user).firstOrNull()?.componentName }.getOrNull()
            if (component != null) {
                val started = runCatching { launcherApps.startMainActivity(component, user, null, null) }.isSuccess
                if (started) return true
            }
        }
        val intent = pm.getLaunchIntentForPackage(app.packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** Real apps with a launcher icon; not us, system UI, keyboards or dialogs. */
    fun trackable(packageName: String): Boolean =
        packageName != context.packageName &&
            packageName !in IGNORED &&
            pm.getLaunchIntentForPackage(packageName) != null

    private fun isInstalled(packageName: String) = runCatching { pm.getApplicationInfo(packageName, 0) }.isSuccess

    private fun labelOf(packageName: String): String = runCatching {
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    }.getOrDefault(packageName)

    private fun update(change: (List<OpenApp>) -> List<OpenApp>) {
        scope.launch {
            ready.await()
            apps.update(change)
        }
    }

    companion object {
        const val RECENT_KEEP = 30

        /** Keeps the newest use of each package, trimmed to [RECENT_KEEP]. */
        fun mergeRecent(history: Map<String, Long>, open: List<OpenApp>): Map<String, Long> {
            val merged = history.toMutableMap()
            open.forEach { app -> if (app.lastUsed > (merged[app.packageName] ?: 0L)) merged[app.packageName] = app.lastUsed }
            return merged.entries.sortedByDescending { it.value }.take(RECENT_KEEP).associate { it.key to it.value }
        }

        const val SOURCE_ID = "apps"
        private const val FIRST_LOOKBACK_MS = 30 * 60_000L
        private val IGNORED = setOf("com.android.systemui", "android")
    }
}
