package io.github.ghostedlol.ultilauncher.data.surface

import io.github.ghostedlol.ultilauncher.data.tiles.TileCodec
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SurfaceCodecTest {

    private val home = SurfaceSpec.Home

    /** A home layout an existing user could have: every size, settings, a duplicate type and a web tile. */
    private val legacyTiles = listOf(
        TileConfig("claude", TileType.Claude, TileSize.Large),
        TileConfig("a1", TileType.Web, TileSize.Medium, mapOf(TileDefaults.URL to "https://example.com/a?b=c&d=e")),
        TileConfig("a2", TileType.Stocks, TileSize.Small, mapOf(TileDefaults.SYMBOLS to "AAPL,^GSPC")),
        TileConfig("a3", TileType.Weather, TileSize.Small),
        TileConfig("a4", TileType.AppFolder, TileSize.Wide, mapOf(TileDefaults.TITLE to "Games", TileDefaults.APPS to "p/c#0\nq/d#10")),
        TileConfig("a5", TileType.Notes, TileSize.Medium, mapOf(TileDefaults.NOTE to "buy milk\n\"quoted\"")),
        TileConfig("a6", TileType.Notes, TileSize.Small),
        TileConfig("a7", TileType.Device, TileSize.Wide),
    )

    @Test
    fun `a home layout saved before the engine migrates losslessly`() {
        // This is exactly what the previous version wrote to the "home_tiles" key.
        val legacyJson = TileCodec.encode(legacyTiles)
        val items = SurfaceCodec.decode(legacyJson, home)!!
        assertEquals(legacyTiles, items.map { it.tile })
        // Rendered sizes match what was stored.
        assertEquals(legacyTiles.map { it.size }, items.map { TileSize.fromFootprint(it.rect.colSpan, it.rect.rowSpan) })
        // And the positions are the ones the old home page drew.
        assertEquals(SurfaceEngine.fromTiles(legacyTiles, home), items)
        // Saving writes the new format, which reads back identically.
        val saved = SurfaceCodec.encode(items)
        assertTrue(saved.startsWith("{"))
        assertEquals(items, SurfaceCodec.decode(saved, home))
    }

    @Test
    fun `the first-run layout and its json survive the migration`() {
        val json = TileCodec.encode(TileDefaults.layout)
        assertEquals(SurfaceDefaults.items(SurfaceId.HOME), SurfaceCodec.decode(json, home))
    }

    @Test
    fun `legacy rules still apply during migration`() {
        val json = """[{"id":"x","type":"Hologram","size":"Small"},{"id":"y","type":"Web","size":"Small"},{"id":"z","type":"Notes","size":"Wide"}]"""
        val items = SurfaceCodec.decode(json, home)!!
        assertEquals(listOf("y", "z"), items.map { it.id })
        assertEquals(TileType.Web.defaultSize, items.first().tile.size)
    }

    @Test
    fun `an empty legacy list is an empty home not the defaults`() {
        assertEquals(emptyList<SurfaceItem>(), SurfaceCodec.decode("[]", home))
    }

    @Test
    fun `garbage decodes to null so the caller uses defaults`() {
        assertNull(SurfaceCodec.decode("not json", home))
        assertNull(SurfaceCodec.decode("", home))
        assertNull(SurfaceCodec.decode("{\"v\":2}", home))
        assertNull(SurfaceCodec.decode("[1,2", home))
    }

    @Test
    fun `free surfaces round trip with positions z order and minimised flags`() {
        val items = listOf(
            SurfaceItem(TileConfig("a", TileType.Notes, TileSize.Small, mapOf(TileDefaults.NOTE to "x")), Placement(GridRect(0, 0, 2, 2), z = 3)),
            SurfaceItem(TileConfig("b", TileType.Stocks, TileSize.Wide), Placement(GridRect(0, 4, 4, 2), minimised = true, z = 1)),
            SurfaceItem(TileConfig("c", TileType.Weather, TileSize.Small), Placement(GridRect(2, 0, 2, 2), z = 2)),
        )
        val spec = SurfaceSpec.Workspace
        assertEquals(items, SurfaceCodec.decode(SurfaceCodec.encode(items), spec))
    }

    @Test
    fun `decode fixes overlaps and out-of-range values`() {
        val json = """{"v":2,"tiles":[
            {"id":"a","type":"Notes","settings":{},"col":9,"row":-3,"cs":2,"rs":2,"min":false,"z":0},
            {"id":"b","type":"Notes","settings":{},"col":0,"row":0,"cs":2,"rs":2,"min":false,"z":1},
            {"id":"c","type":"Hologram","settings":{},"col":0,"row":0,"cs":2,"rs":2},
            {"id":"d","type":"Notes","settings":{},"col":0,"row":0,"cs":3,"rs":7}
        ]}"""
        val items = SurfaceCodec.decode(json, SurfaceSpec.Workspace)!!
        assertEquals(listOf("a", "b", "d"), items.map { it.id })
        // Any footprint is allowed now: d keeps its 3 x 7.
        assertEquals(3, items.first { it.id == "d" }.rect.colSpan)
        assertEquals(7, items.first { it.id == "d" }.rect.rowSpan)
        for (i in items.indices) for (j in i + 1 until items.size) {
            assertTrue(!items[i].rect.intersects(items[j].rect))
        }
        items.forEach { assertTrue(it.rect.col >= 0 && it.rect.right <= 4 && it.rect.row >= 0) }
    }

    @Test
    fun `a newer version is still read for the fields we know`() {
        val json = """{"v":3,"extra":true,"tiles":[{"id":"a","type":"Weather","settings":{},"col":0,"row":0,"cs":2,"rs":2,"future":1}]}"""
        assertEquals(listOf("a"), SurfaceCodec.decode(json, home)!!.map { it.id })
    }
}
