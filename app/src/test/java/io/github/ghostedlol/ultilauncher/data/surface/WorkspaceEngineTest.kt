package io.github.ghostedlol.ultilauncher.data.surface

import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkspaceEngineTest {

    private val spec = SurfaceSpec.Workspace

    private fun tile(id: String, type: TileType = TileType.Notes, size: TileSize = TileSize.Small, settings: Map<String, String> = emptyMap()) =
        TileConfig(id, type, size, settings)

    private fun workspace(vararg tiles: TileConfig): List<SurfaceItem> =
        tiles.fold(emptyList()) { items, t -> SurfaceEngine.add(items, t, spec) }

    private fun List<SurfaceItem>.get(id: String) = first { it.id == id }

    private fun List<SurfaceItem>.assertNoOverlap() {
        val live = filterNot { it.placement.minimised }
        for (a in live) for (b in live) if (a.id < b.id) assertFalse("${a.id} overlaps ${b.id}", a.rect.intersects(b.rect))
    }

    private fun web(url: String) = TileConfig.new(TileType.Web).let { it.copy(settings = it.settings + (TileDefaults.URL to url)) }

    @Test
    fun chipsAreInMinimiseOrder() {
        val items = workspace(tile("a"), tile("b"), tile("c"))
        val result = WorkspaceEngine.minimise(WorkspaceEngine.minimise(items, "c"), "a")
        assertEquals(listOf("c", "a"), WorkspaceEngine.chips(result).map { it.id })
        assertEquals(listOf("b"), WorkspaceEngine.windows(result).map { it.id })
    }

    @Test
    fun minimisedTileKeepsItsRect() {
        val items = workspace(tile("a"), tile("b"))
        val rect = items.get("a").rect
        val minimised = WorkspaceEngine.minimise(items, "a")
        assertEquals(rect, minimised.get("a").rect)
        assertTrue(minimised.get("a").placement.minimised)
    }

    @Test
    fun restoreBringsToFrontAndPushesCollisions() {
        var items = workspace(tile("a"), tile("b"))
        items = WorkspaceEngine.minimise(items, "a")
        // b moves onto a's old spot while a is minimised
        items = SurfaceEngine.moveTo(items, "b", items.get("a").rect, spec)
        items = WorkspaceEngine.restore(items, "a")
        assertFalse(items.get("a").placement.minimised)
        assertEquals("a", WorkspaceEngine.windows(items).last().id)
        items.assertNoOverlap()
    }

    @Test
    fun openRestoresRelatedBelowTheOpenedTile() {
        var items = workspace(
            tile("cal", settings = mapOf(TileDefaults.RELATED to "mail,meet")),
            tile("mail"),
            tile("meet"),
            tile("other"),
        )
        items = WorkspaceEngine.minimise(WorkspaceEngine.minimise(WorkspaceEngine.minimise(items, "cal"), "mail"), "meet")
        val opened = WorkspaceEngine.open(items, "cal")
        assertTrue(opened.none { it.placement.minimised })
        val order = WorkspaceEngine.windows(opened).map { it.id }
        assertEquals("cal", order.last())
        assertTrue(order.indexOf("mail") > order.indexOf("other"))
        assertTrue(order.indexOf("meet") > order.indexOf("other"))
        opened.assertNoOverlap()
    }

    @Test
    fun openIgnoresUnknownRelatedIds() {
        val items = WorkspaceEngine.minimise(workspace(tile("a", settings = mapOf(TileDefaults.RELATED to "gone, a")), tile("b")), "a")
        assertEquals(emptyList<String>(), WorkspaceEngine.relatedIds(items.get("a"), items))
        assertFalse(WorkspaceEngine.open(items, "a").get("a").placement.minimised)
    }

    @Test
    fun openOnlyTouchesRelatedTiles() {
        var items = workspace(tile("a"), tile("b"), tile("c"))
        items = WorkspaceEngine.minimise(WorkspaceEngine.minimise(items, "a"), "b")
        val opened = WorkspaceEngine.open(items, "a")
        assertTrue(opened.get("b").placement.minimised)
    }

    @Test
    fun setRelatedAndRemoveCleanLinks() {
        var items = workspace(tile("a"), tile("b"), tile("c"))
        items = WorkspaceEngine.setRelated(items, "a", listOf("b", "c", "a"))
        assertEquals(listOf("b", "c"), WorkspaceEngine.relatedIds(items.get("a"), items))
        items = WorkspaceEngine.remove(items, "b")
        assertEquals(listOf("c"), WorkspaceEngine.relatedIds(items.get("a"), items))
        assertEquals("c", items.get("a").tile.setting(TileDefaults.RELATED))
        assertEquals(2, items.size)
    }

    @Test
    fun calendarTilePullsInMailAndMeetMinimised() {
        val calendar = web("https://calendar.google.com/calendar")
        val items = WorkspaceEngine.addWithPairings(emptyList(), calendar)
        assertEquals(3, items.size)
        val related = WorkspaceEngine.relatedIds(items.get(calendar.id), items)
        assertEquals(2, related.size)
        assertEquals(
            setOf("https://mail.google.com", "https://meet.google.com"),
            related.map { items.get(it).tile.setting(TileDefaults.URL) }.toSet(),
        )
        assertTrue(related.all { items.get(it).placement.minimised })
        assertFalse(items.get(calendar.id).placement.minimised)
        // opening it again after minimising restores all three
        val reopened = WorkspaceEngine.open(WorkspaceEngine.minimise(items, calendar.id), calendar.id)
        assertTrue(reopened.none { it.placement.minimised })
    }

    @Test
    fun existingPartnerIsLinkedNotDuplicated() {
        val mail = web("https://www.mail.google.com/")
        var items = workspace(mail)
        val calendar = web("https://calendar.google.com")
        items = WorkspaceEngine.addWithPairings(items, calendar)
        assertEquals(3, items.size)
        assertTrue(mail.id in WorkspaceEngine.relatedIds(items.get(calendar.id), items))
    }

    @Test
    fun plainTileHasNoPairings() {
        val items = WorkspaceEngine.addWithPairings(emptyList(), tile("a"))
        assertEquals(1, items.size)
        assertNull(items.get("a").tile.setting(TileDefaults.RELATED))
    }

    @Test
    fun layoutSurvivesTheCodec() {
        var items = workspace(tile("a"), tile("b", TileType.Weather), tile("c"))
        items = SurfaceEngine.moveTo(items, "c", GridRect(2, 4, 2, 2), spec)
        items = WorkspaceEngine.minimise(items, "b")
        items = SurfaceEngine.resize(items, "a", TileSize.Wide, spec)
        val decoded = SurfaceCodec.decode(SurfaceCodec.encode(items), spec)!!
        assertEquals(items.map { Triple(it.id, it.rect, it.placement.minimised) }, decoded.map { Triple(it.id, it.rect, it.placement.minimised) })
        assertEquals(items.map { it.placement.z }, decoded.map { it.placement.z })
    }
}
