package io.github.ghostedlol.ultilauncher.browser

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Tabs, bookmarks and history as small JSON files in the app's private storage (a few hundred
 * KB at most, so no database). Writes are debounced and atomic. Incognito tabs live in [tabs]
 * but are never written. Nothing here leaves the device.
 */
@Singleton
class BrowserStore @Inject constructor(
    @ApplicationContext context: Context,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val dir = File(context.filesDir, "browser").also { it.mkdirs() }
    private val tabsFile = File(dir, "tabs.json")
    private val bookmarksFile = File(dir, "bookmarks.json")
    private val historyFile = File(dir, "history.json")

    private val restored = tabsFile.readTextOrNull()?.let(BrowserCodec::decodeTabs) ?: TabsSnapshot(emptyList(), null)

    private val _tabs = MutableStateFlow(restored.tabs)
    val tabs: StateFlow<List<BrowserTab>> = _tabs.asStateFlow()

    private val _activeId = MutableStateFlow(restored.activeId)
    val activeId: StateFlow<String?> = _activeId.asStateFlow()

    private val _bookmarks = MutableStateFlow(bookmarksFile.readTextOrNull()?.let(BrowserCodec::decodeBookmarks).orEmpty())
    val bookmarks: StateFlow<List<Bookmark>> = _bookmarks.asStateFlow()

    private val _history = MutableStateFlow(historyFile.readTextOrNull()?.let(BrowserCodec::decodeHistory).orEmpty())
    val history: StateFlow<List<HistoryEntry>> = _history.asStateFlow()

    private val jobs = HashMap<String, Job>()

    // Tabs

    fun updateTabs(transform: (List<BrowserTab>) -> List<BrowserTab>) {
        val before = _tabs.value
        val after = transform(before)
        if (after == before) return
        _tabs.value = after
        if (_activeId.value != null && after.none { it.id == _activeId.value }) _activeId.value = null
        saveTabs()
    }

    fun setActive(id: String?) {
        if (_activeId.value == id) return
        _activeId.value = id
        saveTabs()
    }

    private fun saveTabs() = debounced("tabs", tabsFile) { BrowserCodec.encodeTabs(TabsSnapshot(_tabs.value, _activeId.value)) }

    // Bookmarks

    fun toggleBookmark(url: String, title: String) {
        _bookmarks.update { list ->
            if (list.any { it.url == url }) list.filterNot { it.url == url } else listOf(Bookmark(url, title, System.currentTimeMillis())) + list
        }
        debounced("bookmarks", bookmarksFile) { BrowserCodec.encodeBookmarks(_bookmarks.value) }
    }

    fun removeBookmark(url: String) {
        _bookmarks.update { list -> list.filterNot { it.url == url } }
        debounced("bookmarks", bookmarksFile) { BrowserCodec.encodeBookmarks(_bookmarks.value) }
    }

    // History

    fun addHistory(url: String, title: String) {
        _history.update { BrowserCodec.addHistory(it, HistoryEntry(url, title, System.currentTimeMillis())) }
        debounced("history", historyFile) { BrowserCodec.encodeHistory(_history.value) }
    }

    fun removeHistory(entry: HistoryEntry) {
        _history.update { list -> list - entry }
        debounced("history", historyFile) { BrowserCodec.encodeHistory(_history.value) }
    }

    fun clearHistory() {
        _history.value = emptyList()
        debounced("history", historyFile) { BrowserCodec.encodeHistory(emptyList()) }
    }

    private fun debounced(key: String, file: File, encode: () -> String) {
        jobs[key]?.cancel()
        jobs[key] = scope.launch(Dispatchers.IO) {
            delay(SAVE_DELAY_MS)
            val tmp = File(file.parentFile, file.name + ".tmp")
            runCatching {
                tmp.writeText(encode())
                if (!tmp.renameTo(file)) {
                    file.delete()
                    tmp.renameTo(file)
                }
            }
        }
    }

    private fun File.readTextOrNull(): String? = runCatching { if (exists()) readText() else null }.getOrNull()

    private companion object {
        const val SAVE_DELAY_MS = 600L
    }
}
