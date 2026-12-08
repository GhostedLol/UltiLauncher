package io.github.ghostedlol.ultilauncher.browser

import io.github.ghostedlol.ultilauncher.ui.web.WebTab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlsTest {

    @Test
    fun `full urls stay as typed`() {
        assertEquals("https://example.com/a?b=c", Urls.normalize("  https://example.com/a?b=c "))
        assertEquals("http://example.com", Urls.normalize("http://example.com"))
    }

    @Test
    fun `bare hosts get a scheme`() {
        assertEquals("https://example.com", Urls.normalize("example.com"))
        assertEquals("https://www.example.co.uk/path", Urls.normalize("www.example.co.uk/path"))
        assertEquals("http://localhost:8080/x", Urls.normalize("localhost:8080/x"))
        assertEquals("http://192.168.1.1", Urls.normalize("192.168.1.1"))
    }

    @Test
    fun `other text is searched`() {
        assertEquals("https://www.google.com/search?q=hello+world", Urls.normalize("hello world"))
        assertEquals("https://www.google.com/search?q=weather", Urls.normalize("weather"))
        assertEquals("https://duckduckgo.com/?q=a%26b", Urls.normalize("a&b", SearchEngine.DuckDuckGo))
        assertTrue(Urls.normalize("javascript:alert(1)").startsWith("https://www.google.com/search"))
        assertTrue(Urls.normalize("file:///etc/passwd").startsWith("https://www.google.com/search"))
        assertEquals("", Urls.normalize("   "))
    }

    @Test
    fun `custom template is used only when valid`() {
        assertEquals("https://s.example/?q=x+y", Urls.normalize("x y", template = "https://s.example/?q=%s"))
        assertEquals("https://www.google.com/search?q=x+y", Urls.normalize("x y", template = "no placeholder"))
        assertEquals("https://www.google.com/search?q=x+y", Urls.normalize("x y", template = "javascript:%s"))
    }

    @Test
    fun `host extraction`() {
        assertEquals("example.com", Urls.host("https://user:pw@Example.com:8443/a?b"))
        assertEquals("a.test", Urls.host("http://a.test"))
        assertNull(Urls.host("about:blank"))
        assertEquals("example.com", Urls.display("https://www.example.com/x"))
        assertEquals("New tab", Urls.display(""))
        assertEquals("Title", Urls.title("Title", "https://a.test"))
        assertEquals("a.test", Urls.title("", "https://a.test/x"))
    }

    @Test
    fun `web tab normalisation delegates to Urls`() {
        assertEquals("https://claude.ai/new?q=hi%20there", WebTab.normalizeUrl("https://claude.ai/new?q=hi%20there"))
    }

    @Test
    fun `desktop user agent drops android and mobile`() {
        val mobile = "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Version/4.0 Chrome/130.0.0.0 Mobile Safari/537.36"
        val desktop = WebTab.desktopUserAgent(mobile)
        assertEquals("Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36", desktop)
        assertFalse(desktop.contains("Android"))
    }
}

class BrowserCodecTest {

    private val a = BrowserTab("a", "https://a.test", "A", lastUsed = 5, desktop = true)
    private val b = BrowserTab("b", "https://b.test", "B", lastUsed = 7)
    private val secret = BrowserTab("p", "https://private.test", "P", incognito = true)

    @Test
    fun `tabs round trip and incognito is never written`() {
        val json = BrowserCodec.encodeTabs(TabsSnapshot(listOf(a, secret, b), "b"))
        assertFalse(json.contains("private.test"))
        assertEquals(TabsSnapshot(listOf(a, b), "b"), BrowserCodec.decodeTabs(json))
    }

    @Test
    fun `active incognito tab is not restored as active`() {
        val json = BrowserCodec.encodeTabs(TabsSnapshot(listOf(a, secret), "p"))
        assertNull(BrowserCodec.decodeTabs(json).activeId)
    }

    @Test
    fun `broken or odd tab json decodes safely`() {
        assertEquals(TabsSnapshot(emptyList(), null), BrowserCodec.decodeTabs("not json"))
        val odd = """{"tabs":[{"url":"no id"},{"id":"x"},{"id":"x","url":"dup"}],"active":"missing"}"""
        val decoded = BrowserCodec.decodeTabs(odd)
        assertEquals(listOf("x"), decoded.tabs.map { it.id })
        assertNull(decoded.activeId)
    }

    @Test
    fun `bookmarks and history round trip`() {
        val bookmarks = listOf(Bookmark("https://a.test", "A", 1), Bookmark("https://b.test", "", 2))
        assertEquals(bookmarks, BrowserCodec.decodeBookmarks(BrowserCodec.encodeBookmarks(bookmarks)))
        val history = listOf(HistoryEntry("https://a.test", "A", 9))
        assertEquals(history, BrowserCodec.decodeHistory(BrowserCodec.encodeHistory(history)))
        assertEquals(emptyList<Bookmark>(), BrowserCodec.decodeBookmarks("{"))
    }

    @Test
    fun `history is newest first, deduped against the newest and capped`() {
        var list = emptyList<HistoryEntry>()
        list = BrowserCodec.addHistory(list, HistoryEntry("https://a.test", "A", 1))
        list = BrowserCodec.addHistory(list, HistoryEntry("https://a.test", "A2", 2))
        assertEquals(1, list.size)
        assertEquals("A2", list[0].title)
        list = BrowserCodec.addHistory(list, HistoryEntry("https://b.test", "B", 3))
        assertEquals(listOf("https://b.test", "https://a.test"), list.map { it.url })
        val capped = (0 until 10).fold(emptyList<HistoryEntry>()) { acc, i -> BrowserCodec.addHistory(acc, HistoryEntry("https://x$i.test", "", i.toLong()), max = 4) }
        assertEquals(4, capped.size)
        assertEquals("https://x9.test", capped.first().url)
    }
}
