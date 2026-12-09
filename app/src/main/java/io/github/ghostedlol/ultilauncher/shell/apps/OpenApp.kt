package io.github.ghostedlol.ultilauncher.shell.apps

import io.github.ghostedlol.ultilauncher.shell.shizuku.ShellTask

/** Most apps the manager keeps; the least recently used drops first. */
const val MAX_OPEN_APPS = 12

/**
 * One app the manager believes is open. [taskId] is filled only when Shizuku is connected
 * (a normal app can't see other apps' tasks); otherwise it is null and switching relaunches
 * the app's launcher intent instead.
 * There is no thumbnail: stock Android gives a launcher no way to screenshot other apps.
 */
data class OpenApp(
    val packageName: String,
    val className: String? = null,
    val userSerial: Long = 0L,
    val label: String = packageName,
    val taskId: Int? = null,
    val lastUsed: Long = 0L,
    /** Set on the extra tabs of an app that has several windows (Shizuku): the task this tab stands for. */
    val taskKey: Int? = null,
) {
    val id: String get() = if (taskKey != null) "$packageName#$userSerial#$taskKey" else "$packageName#$userSerial"
}

/** One foreground-related event from UsageStatsManager. */
data class UsageEvt(val packageName: String, val type: Type, val time: Long) {
    enum class Type { Resumed, Paused, Stopped }
}

/** The app was launched by the launcher itself: add it, or refresh it. */
fun List<OpenApp>.recordOpen(app: OpenApp, max: Int = MAX_OPEN_APPS): List<OpenApp> {
    val existing = firstOrNull { it.id == app.id }
    val merged = app.copy(
        className = app.className ?: existing?.className,
        label = if (app.label == app.packageName) existing?.label ?: app.label else app.label,
        taskId = app.taskId ?: existing?.taskId,
    )
    // Keep the slot of an app that is already in the bar so it doesn't jump around.
    val list = if (existing == null) this + merged else map { if (it.id == app.id) merged else it }
    return list.trimTo(max)
}

/**
 * Folds usage events into the list. A resume adds or refreshes an app; pause and stop only
 * refresh an app already tracked, and never close it (a stopped app is still in Android's
 * recents). [trackable] drops system UI, keyboards and the launcher itself; [labelOf] names a
 * newly seen package.
 */
fun List<OpenApp>.applyUsage(
    events: List<UsageEvt>,
    trackable: (String) -> Boolean,
    labelOf: (String) -> String,
    max: Int = MAX_OPEN_APPS,
): List<OpenApp> {
    var result = this
    for (event in events.sortedBy { it.time }) {
        if (!trackable(event.packageName)) continue
        val existing = result.firstOrNull { it.packageName == event.packageName }
        result = when {
            existing != null && event.time > existing.lastUsed ->
                result.map { if (it === existing) it.copy(lastUsed = event.time) else it }
            existing == null && event.type == UsageEvt.Type.Resumed ->
                result + OpenApp(event.packageName, label = labelOf(event.packageName), lastUsed = event.time)
            else -> result
        }
    }
    return result.trimTo(max)
}

/**
 * Folds Shizuku's real task list in: each app gets the id of its newest task (so switching
 * focuses that exact task) and apps of the main user whose task is gone (swiped away in
 * recents, or ended) leave the bar. Apps of other profiles are kept: their tasks aren't listed.
 */
fun List<OpenApp>.withTasks(tasks: List<ShellTask>): List<OpenApp> {
    val byPackage = tasks.groupBy { it.packageName }
    val newest = byPackage.mapValues { (_, list) -> list.maxBy { it.lastActive } }
    return filter { it.taskKey == null }.flatMap { app ->
        val task = newest[app.packageName]
        val kept = when {
            task != null -> app.copy(taskId = task.taskId, className = app.className ?: task.className)
            // A just-launched app may not show in the task list yet: give it a moment before dropping it.
            app.userSerial == 0L && System.currentTimeMillis() - app.lastUsed > 15_000 -> null
            else -> app
        } ?: return@flatMap emptyList()
        // One extra tab for every other window of the same app.
        val extras = if (app.userSerial == 0L) {
            byPackage[app.packageName].orEmpty()
                .filter { it.taskId != task?.taskId }
                .sortedByDescending { it.lastActive }
                .map { t -> kept.copy(taskId = t.taskId, taskKey = t.taskId, className = t.className ?: kept.className) }
        } else {
            emptyList()
        }
        listOf(kept) + extras
    }
}

/** Removes the app from the bar. Without Shizuku Android keeps the app running; see [AppManager.close]. */
fun List<OpenApp>.closed(id: String): List<OpenApp> = filterNot { it.id == id }

private fun List<OpenApp>.trimTo(max: Int): List<OpenApp> {
    if (size <= max) return this
    val keep = sortedByDescending { it.lastUsed }.take(max).toSet()
    return filter { it in keep }
}
