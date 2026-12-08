package io.github.ghostedlol.ultilauncher.browser

import android.content.Context
import android.graphics.Bitmap
import android.webkit.CookieManager
import android.webkit.WebStorage
import android.webkit.WebView
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.shell.ShellSurface
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single owner of "what browser tabs exist and is the browser in front". UI, the BrowserActivity
 * intent handler, universal search and the shell's tab source all go through here.
 *
 * The WebViews themselves live in the shared `WebTabs` pool; this class only knows tab models.
 */
@Singleton
class BrowserController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val store: BrowserStore,
    val settings: BrowserSettings,
) {
    val tabs: StateFlow<List<BrowserTab>> = store.tabs
    val activeId: StateFlow<String?> = store.activeId
    val bookmarks: StateFlow<List<Bookmark>> = store.bookmarks
    val history: StateFlow<List<HistoryEntry>> = store.history

    private val _visible = MutableStateFlow(false)

    /** True while the browser is drawn in front of the home pages. */
    val visible: StateFlow<Boolean> = _visible.asStateFlow()

    private val _settingsOpen = MutableStateFlow(false)
    val settingsOpen: StateFlow<Boolean> = _settingsOpen.asStateFlow()

    private val _thumbnails = MutableStateFlow<Map<String, Bitmap>>(emptyMap())
    val thumbnails: StateFlow<Map<String, Bitmap>> = _thumbnails.asStateFlow()

    /** The shell-facing view of "the browser is in front": [ShellSurface.InLauncher] for the active tab. */
    val surface: ShellSurface
        get() = activeId.value?.takeIf { _visible.value }?.let { ShellSurface.InLauncher("$SOURCE_ID:$it") } ?: ShellSurface.Home

    private val prefs get() = settings.prefs.value

    /** Opens [input] (a URL, host or search words) in a new tab and brings the browser forward. */
    fun open(input: String, incognito: Boolean = false, background: Boolean = false): String {
        val url = Urls.normalize(input, prefs.engine, prefs.searchTemplate)
        return create(url, incognito, background)
    }

    /** "Search the web": always a search, even when the text looks like a host name. */
    fun search(text: String): String = create(Urls.searchUrl(text, prefs.engine, prefs.searchTemplate), incognito = false, background = false)

    fun newTab(incognito: Boolean = false): String = create(Urls.BLANK, incognito, background = false)

    private fun create(url: String, incognito: Boolean, background: Boolean): String {
        val now = System.currentTimeMillis()
        // A private profile left behind by a killed process is wiped before the first private tab.
        if (incognito && incognitoCount() == 0) IncognitoProfile.deleteWhenUnused()
        val tab = BrowserTab(
            id = UUID.randomUUID().toString().take(12),
            url = url,
            incognito = incognito,
            desktop = prefs.desktopByDefault,
            lastUsed = now,
        )
        store.updateTabs { it + tab }
        if (!background) {
            store.setActive(tab.id)
            _visible.value = true
        }
        return tab.id
    }

    /** Brings the browser forward on the active tab, or a new one when nothing is open. */
    fun show() {
        val current = activeId.value?.takeIf { id -> tabs.value.any { it.id == id } } ?: tabs.value.maxByOrNull { it.lastUsed }?.id
        if (current == null) newTab() else select(current)
    }

    fun hide() {
        _visible.value = false
    }

    fun select(id: String) {
        if (tabs.value.none { it.id == id }) return
        store.updateTabs { list -> list.map { if (it.id == id) it.copy(lastUsed = System.currentTimeMillis()) else it } }
        store.setActive(id)
        _visible.value = true
    }

    fun close(id: String) {
        val remaining = tabs.value.filterNot { it.id == id }
        val wasActive = activeId.value == id
        store.updateTabs { list -> list.filterNot { it.id == id } }
        _thumbnails.update { it - id }
        if (wasActive) {
            val next = remaining.maxByOrNull { it.lastUsed }
            store.setActive(next?.id)
            if (next == null) _visible.value = false
        }
    }

    fun closeAllIncognito() = tabs.value.filter { it.incognito }.forEach { close(it.id) }

    fun incognitoCount(): Int = tabs.value.count { it.incognito }

    /** Records navigation from a live page. Cheap when nothing changed. */
    fun updateTab(id: String, url: String, title: String) {
        val clean = if (url == "about:blank") Urls.BLANK else url
        store.updateTabs { list ->
            list.map { if (it.id == id && (it.url != clean || it.title != title)) it.copy(url = clean, title = title) else it }
        }
    }

    fun setDesktop(id: String, on: Boolean) {
        store.updateTabs { list -> list.map { if (it.id == id) it.copy(desktop = on) else it } }
    }

    fun setThumbnail(id: String, bitmap: Bitmap) {
        _thumbnails.update { it + (id to bitmap) }
    }

    // Bookmarks and history

    fun toggleBookmark(url: String, title: String) {
        if (Urls.isWeb(url)) store.toggleBookmark(url, title)
    }

    fun removeBookmark(url: String) = store.removeBookmark(url)

    fun recordVisit(url: String, title: String) {
        if (Urls.isWeb(url)) store.addHistory(url, title)
    }

    fun removeHistory(entry: HistoryEntry) = store.removeHistory(entry)

    fun clearHistory() = store.clearHistory()

    /**
     * Clears cookies, site storage and the HTTP cache. These stores are shared by every WebView in
     * the launcher (mini Claude and web tiles included), so this signs you out of those too.
     */
    fun clearSiteData() {
        CookieManager.getInstance().removeAllCookies(null)
        CookieManager.getInstance().flush()
        WebStorage.getInstance().deleteAllData()
        runCatching {
            val view = WebView(context)
            view.clearCache(true)
            view.destroy()
        }
    }

    fun openSettings() {
        _settingsOpen.value = true
    }

    fun closeSettings() {
        _settingsOpen.value = false
    }

    companion object {
        const val SOURCE_ID = "browser"
    }
}
