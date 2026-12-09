package io.github.ghostedlol.ultilauncher.shell

import android.content.Context
import android.content.Intent
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.di.ApplicationScope
import io.github.ghostedlol.ultilauncher.notifications.NotificationRepository
import io.github.ghostedlol.ultilauncher.shell.apps.AppManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** A tab the user pinned: an app ([packageName]) and/or a link or shortcut ([uri], an intent URI or a web address). */
data class PinnedTab(val id: String, val title: String, val packageName: String?, val uri: String?)

/**
 * Pinned tabs: permanent entries in the bar with their own name. Tapping one switches to the app if
 * it is already open, otherwise opens it (or the link). Closing a pinned tab unpins it.
 */
@Singleton
class PinnedTabsSource @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: ShellStore,
    private val apps: AppManager,
    notifications: NotificationRepository,
    @ApplicationScope private val scope: CoroutineScope,
) : ShellTabSource {

    override val id = SOURCE_ID

    val pinned: Flow<List<PinnedTab>> = store.pinned

    override val tabs: Flow<List<ShellTab>> = combine(store.pinned, notifications.unreadByPackage) { list, unread ->
        list.map { tab ->
            ShellTab(
                id = "$SOURCE_ID:${tab.id}",
                sourceId = SOURCE_ID,
                title = tab.title,
                packageName = tab.packageName,
                icon = if (tab.packageName == null) io.github.ghostedlol.ultilauncher.ui.components.LineIcons.GLOBE else null,
                badge = tab.packageName?.let { unread[it] } ?: 0,
            )
        }
    }

    /** Pins an app (and optionally a deep link inside it) under [title]. */
    fun pin(title: String, packageName: String?, uri: String? = null) {
        scope.launch {
            val current = store.pinned.first()
            if (current.any { it.packageName == packageName && it.uri == uri }) return@launch
            store.setPinned(current + PinnedTab(UUID.randomUUID().toString().take(8), title.ifBlank { packageName.orEmpty() }, packageName, uri))
        }
    }

    fun rename(tabId: String, title: String) {
        scope.launch { store.setPinned(store.pinned.first().map { if (it.id == tabId) it.copy(title = title) else it }) }
    }

    override fun activate(tabId: String) {
        scope.launch {
            val tab = store.pinned.first().firstOrNull { "$SOURCE_ID:${it.id}" == tabId } ?: return@launch
            val pkg = tab.packageName
            if (tab.uri == null && pkg != null) {
                // Already open: switch to its task. Otherwise launch it.
                if (apps.open.first().any { it.packageName == pkg && it.taskKey == null }) {
                    apps.activate("${AppManager.SOURCE_ID}:$pkg#0")
                    return@launch
                }
                context.packageManager.getLaunchIntentForPackage(pkg)?.let {
                    if (runCatching { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) apps.recordLaunch(pkg)
                }
                return@launch
            }
            val uri = tab.uri ?: return@launch
            val intent = runCatching { if (uri.startsWith("intent:")) Intent.parseUri(uri, Intent.URI_INTENT_SCHEME) else Intent(Intent.ACTION_VIEW, uri.toUri()) }
                .getOrNull() ?: return@launch
            if (pkg != null && intent.`package` == null) intent.setPackage(pkg)
            runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    override fun close(tabId: String) {
        scope.launch { store.setPinned(store.pinned.first().filterNot { "$SOURCE_ID:${it.id}" == tabId }) }
    }

    companion object {
        const val SOURCE_ID = "pinned"
    }
}
