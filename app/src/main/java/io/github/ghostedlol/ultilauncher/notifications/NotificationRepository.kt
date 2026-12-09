package io.github.ghostedlol.ultilauncher.notifications

import dagger.hilt.android.qualifiers.ApplicationContext
import android.content.Context
import io.github.ghostedlol.ultilauncher.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

/** One app's notifications, newest first. */
data class NotificationGroup(val packageName: String, val items: List<NotificationItem>) {
    val count: Int get() = items.size
    val latest: Long get() = items.firstOrNull()?.postTime ?: 0L
}

/** Pure rules for turning raw notifications into the list every consumer shares. */
object NotificationPipeline {
    /** Categories that are live status rather than something to read or act on. */
    private val ignoredCategories = setOf("transport", "progress", "service", "sys", "call", "alarm", "navigation", "stopwatch")

    /**
     * Drops this app's own, ongoing-style (media, progress, call, navigation) and empty notifications,
     * removes duplicates (same app, title and text; the newest wins) and sorts newest first.
     */
    fun clean(items: List<NotificationItem>, ownPackage: String): List<NotificationItem> =
        items.asSequence()
            .filter { it.packageName != ownPackage }
            .filter { it.category == null || it.category !in ignoredCategories }
            .filter { it.title.isNotBlank() || it.text.isNotBlank() }
            .sortedByDescending { it.postTime }
            .distinctBy { Triple(it.packageName, it.title.trim(), it.text.trim()) }
            .toList()

    /** Groups by app; the app with the most recent notification comes first. */
    fun group(items: List<NotificationItem>): List<NotificationGroup> =
        items.groupBy { it.packageName }
            .map { (pkg, list) -> NotificationGroup(pkg, list.sortedByDescending { it.postTime }) }
            .sortedByDescending { it.latest }

    /** Unread (still in the shade) count per package, for tab badges. */
    fun unreadByPackage(items: List<NotificationItem>): Map<String, Int> =
        items.groupingBy { it.packageName }.eachCount()
}

/**
 * The one shared source of current notifications: tiles, shell tab badges and the Claude summary
 * all read from here. Everything stays in memory; nothing is stored or sent.
 */
@Singleton
class NotificationRepository @Inject constructor(
    @ApplicationContext context: Context,
    @ApplicationScope scope: CoroutineScope,
) {
    private val own = context.packageName

    /** Cleaned, deduplicated notifications, newest first. */
    val notifications: StateFlow<List<NotificationItem>> = NotificationStore.items
        .map { NotificationPipeline.clean(it, own) }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    val groups: StateFlow<List<NotificationGroup>> = notifications
        .map(NotificationPipeline::group)
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Package name to number of current notifications; use for the shell tab bar badge. */
    val unreadByPackage: StateFlow<Map<String, Int>> = notifications
        .map(NotificationPipeline::unreadByPackage)
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** True while the system has bound the listener (access granted and running). */
    val connected: StateFlow<Boolean> get() = NotificationStore.connected
}
