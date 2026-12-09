package io.github.ghostedlol.ultilauncher.shell

import io.github.ghostedlol.ultilauncher.shell.apps.OpenApp
import io.github.ghostedlol.ultilauncher.shell.apps.UsageEvt
import io.github.ghostedlol.ultilauncher.shell.apps.applyUsage
import io.github.ghostedlol.ultilauncher.shell.apps.closed
import io.github.ghostedlol.ultilauncher.shell.apps.recordOpen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShellTest {

    private fun tab(id: String, lastUsed: Long = 0, order: Int? = null) =
        ShellTab(id = id, sourceId = id.substringBefore(':'), title = id, lastUsed = lastUsed, order = order)

    @Test
    fun `saved order wins, new tabs follow oldest first`() {
        val tabs = listOf(tab("apps:a", 5), tab("browser:b", 9), tab("apps:c", 1), tab("claude:main", 3))
        val merged = mergeShellTabs(tabs, savedOrder = listOf("browser:b", "apps:a"))
        assertEquals(listOf("browser:b", "apps:a", "apps:c", "claude:main"), merged.map { it.id })
    }

    @Test
    fun `order hint places unsaved tabs before plain ones`() {
        val tabs = listOf(tab("x:1", 1), tab("x:2", 2, order = 1), tab("x:3", 3, order = 0))
        assertEquals(listOf("x:3", "x:2", "x:1"), mergeShellTabs(tabs, emptyList()).map { it.id })
    }

    @Test
    fun `duplicates keep the first and missing saved ids are ignored`() {
        val merged = mergeShellTabs(listOf(tab("a:1", 1), tab("a:1", 2)), listOf("gone", "a:1"))
        assertEquals(listOf("a:1"), merged.map { it.id })
        assertEquals(1L, merged.single().lastUsed)
    }

    @Test
    fun `no sources gives an empty bar`() {
        assertEquals(emptyList<ShellTab>(), mergeShellTabs(emptyList(), listOf("a")))
    }

    @Test
    fun `moved clamps and ignores bad indices`() {
        val list = listOf("a", "b", "c")
        assertEquals(listOf("b", "c", "a"), list.moved(0, 5))
        assertEquals(listOf("c", "a", "b"), list.moved(2, 0))
        assertEquals(list, list.moved(1, 1))
        assertEquals(list, list.moved(9, 0))
    }

    @Test
    fun `saved order keeps closed tabs behind the visible ones`() {
        assertEquals(listOf("b", "a", "z"), nextSavedOrder(listOf("b", "a"), listOf("a", "z", "b")))
    }

    @Test
    fun `saved order is capped`() {
        val many = (0 until 500).map { "t$it" }
        assertEquals(MAX_SAVED_ORDER, nextSavedOrder(many, emptyList()).size)
    }

    @Test
    fun `order codec round trips and survives garbage`() {
        val ids = listOf("apps:com.x#0", "browser:1", "claude:main")
        assertEquals(ids, ShellCodec.decodeOrder(ShellCodec.encodeOrder(ids)))
        assertEquals(emptyList<String>(), ShellCodec.decodeOrder("not json"))
        assertEquals(emptyList<String>(), ShellCodec.decodeOrder(null))
    }

    @Test
    fun `open apps codec round trips optional fields`() {
        val apps = listOf(
            OpenApp("com.a", "com.a.Main", 10L, "A", taskId = 7, lastUsed = 123L),
            OpenApp("com.b", label = "B", lastUsed = 5L),
        )
        val decoded = ShellCodec.decodeApps(ShellCodec.encodeApps(apps))
        assertEquals(apps, decoded)
        assertNull(decoded[1].className)
        assertNull(decoded[1].taskId)
    }

    @Test
    fun `open apps codec drops broken entries`() {
        val text = """[{"p":"com.a","t":1},{"s":3},"x",{"p":""}]"""
        assertEquals(listOf("com.a"), ShellCodec.decodeApps(text).map { it.packageName })
        assertEquals(emptyList<OpenApp>(), ShellCodec.decodeApps("{"))
    }

    @Test
    fun `launching again keeps the slot and the class name`() {
        val first = emptyList<OpenApp>()
            .recordOpen(OpenApp("a", "a.Main", label = "A", lastUsed = 1))
            .recordOpen(OpenApp("b", label = "B", lastUsed = 2))
            .recordOpen(OpenApp("a", label = "a", lastUsed = 3))
        assertEquals(listOf("a", "b"), first.map { it.packageName })
        assertEquals("a.Main", first[0].className)
        assertEquals("A", first[0].label)
        assertEquals(3L, first[0].lastUsed)
    }

    @Test
    fun `least recently used app drops past the limit`() {
        var list = emptyList<OpenApp>()
        for (i in 1..5) list = list.recordOpen(OpenApp("p$i", lastUsed = i.toLong()), max = 3)
        assertEquals(listOf("p3", "p4", "p5"), list.map { it.packageName })
    }

    @Test
    fun `usage events add resumed apps and refresh known ones`() {
        val start = listOf(OpenApp("a", label = "A", lastUsed = 10))
        val events = listOf(
            UsageEvt("b", UsageEvt.Type.Resumed, 30),
            UsageEvt("a", UsageEvt.Type.Stopped, 20),
            UsageEvt("c", UsageEvt.Type.Paused, 25), // never resumed: not added
            UsageEvt("sys", UsageEvt.Type.Resumed, 40), // not trackable
        )
        val result = start.applyUsage(events, trackable = { it != "sys" }, labelOf = { it.uppercase() })
        assertEquals(listOf("a", "b"), result.map { it.packageName })
        assertEquals(20L, result[0].lastUsed)
        assertEquals("B", result[1].label)
    }

    @Test
    fun `stopped events never close an app and old events do not rewind it`() {
        val start = listOf(OpenApp("a", lastUsed = 50))
        val result = start.applyUsage(listOf(UsageEvt("a", UsageEvt.Type.Stopped, 10)), { true }, { it })
        assertEquals(50L, result.single().lastUsed)
    }

    @Test
    fun `closing removes only that entry`() {
        val list = listOf(OpenApp("a", userSerial = 0), OpenApp("a", userSerial = 10), OpenApp("b"))
        assertEquals(listOf("a#10", "b#0"), list.closed("a#0").map { it.id })
    }
}
