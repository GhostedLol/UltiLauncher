package io.github.ghostedlol.ultilauncher.browser

import org.json.JSONArray
import org.json.JSONObject

/** One browser tab as the launcher knows it; the live page is a WebView in the shared pool. */
data class BrowserTab(
    val id: String,
    val url: String = Urls.BLANK,
    val title: String = "",
    val incognito: Boolean = false,
    val desktop: Boolean = false,
    val lastUsed: Long = 0L,
)

data class Bookmark(val url: String, val title: String, val added: Long)

data class HistoryEntry(val url: String, val title: String, val visited: Long)

/** Open tabs plus which one was in front. */
data class TabsSnapshot(val tabs: List<BrowserTab>, val activeId: String?)

/**
 * JSON for everything the browser keeps on disk. Incognito tabs are never written, and
 * broken input decodes to an empty value instead of throwing.
 */
object BrowserCodec {

    fun encodeTabs(snapshot: TabsSnapshot): String {
        val saved = snapshot.tabs.filterNot { it.incognito }
        val array = JSONArray()
        saved.forEach { tab ->
            array.put(
                JSONObject()
                    .put("id", tab.id)
                    .put("url", tab.url)
                    .put("title", tab.title)
                    .put("desktop", tab.desktop)
                    .put("lastUsed", tab.lastUsed),
            )
        }
        val active = snapshot.activeId?.takeIf { id -> saved.any { it.id == id } }
        return JSONObject().put("tabs", array).put("active", active ?: JSONObject.NULL).toString()
    }

    fun decodeTabs(json: String): TabsSnapshot = runCatching {
        val root = JSONObject(json)
        val array = root.optJSONArray("tabs") ?: JSONArray()
        val tabs = (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val id = o.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            BrowserTab(
                id = id,
                url = o.optString("url"),
                title = o.optString("title"),
                desktop = o.optBoolean("desktop"),
                lastUsed = o.optLong("lastUsed"),
            )
        }.distinctBy { it.id }
        val active = root.optString("active").takeIf { id -> tabs.any { it.id == id } }
        TabsSnapshot(tabs, active)
    }.getOrDefault(TabsSnapshot(emptyList(), null))

    fun encodeBookmarks(list: List<Bookmark>): String = JSONArray().apply {
        list.forEach { put(JSONObject().put("url", it.url).put("title", it.title).put("added", it.added)) }
    }.toString()

    fun decodeBookmarks(json: String): List<Bookmark> = runCatching {
        val array = JSONArray(json)
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val url = o.optString("url").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            Bookmark(url, o.optString("title"), o.optLong("added"))
        }
    }.getOrDefault(emptyList())

    fun encodeHistory(list: List<HistoryEntry>): String = JSONArray().apply {
        list.forEach { put(JSONObject().put("url", it.url).put("title", it.title).put("visited", it.visited)) }
    }.toString()

    fun decodeHistory(json: String): List<HistoryEntry> = runCatching {
        val array = JSONArray(json)
        (0 until array.length()).mapNotNull { i ->
            val o = array.optJSONObject(i) ?: return@mapNotNull null
            val url = o.optString("url").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            HistoryEntry(url, o.optString("title"), o.optLong("visited"))
        }
    }.getOrDefault(emptyList())

    /** History is newest first and capped; a repeat of the newest page only refreshes it. */
    fun addHistory(list: List<HistoryEntry>, entry: HistoryEntry, max: Int = MAX_HISTORY): List<HistoryEntry> {
        val head = list.firstOrNull()
        val rest = if (head != null && head.url == entry.url) list.drop(1) else list
        return (listOf(entry) + rest).take(max)
    }

    const val MAX_HISTORY = 3000
}
