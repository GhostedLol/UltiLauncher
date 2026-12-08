package io.github.ghostedlol.ultilauncher.data

import io.github.ghostedlol.ultilauncher.data.tiles.TileCodec
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.data.tiles.tileRows
import org.junit.Assert.assertEquals
import org.junit.Test

class TilesTest {

    private fun tile(id: String, size: TileSize, type: TileType = TileType.Notes) = TileConfig(id, type, size)

    @Test
    fun `layout round trips through JSON`() {
        val tiles = listOf(
            TileConfig("a", TileType.Web, TileSize.Large, mapOf(TileDefaults.URL to "https://example.com")),
            TileConfig("b", TileType.Stocks, TileSize.Small, mapOf(TileDefaults.SYMBOLS to "AAPL,^GSPC")),
            TileConfig("c", TileType.AppFolder, TileSize.Wide, mapOf(TileDefaults.APPS to "p/c#0\nq/d#10")),
        )
        assertEquals(tiles, TileCodec.decode(TileCodec.encode(tiles)))
    }

    @Test
    fun `unknown types are dropped and unsupported sizes reset`() {
        val json = """[{"id":"x","type":"Hologram","size":"Small"},{"id":"y","type":"Web","size":"Small"}]"""
        assertEquals(listOf(TileConfig("y", TileType.Web, TileType.Web.defaultSize)), TileCodec.decode(json))
    }

    @Test
    fun `broken JSON falls back to the default layout`() {
        assertEquals(TileDefaults.layout, TileCodec.decode("not json"))
    }

    @Test
    fun `small tiles pair up and full-width tiles stand alone`() {
        val rows = tileRows(
            listOf(
                tile("1", TileSize.Small), tile("2", TileSize.Small), tile("3", TileSize.Medium),
                tile("4", TileSize.Small), tile("5", TileSize.Wide), tile("6", TileSize.Small),
            ),
        )
        assertEquals(listOf(listOf("1", "2"), listOf("3"), listOf("4"), listOf("5"), listOf("6")), rows.map { r -> r.map { it.id } })
    }

    @Test
    fun `default layout only uses sizes each type supports`() {
        TileDefaults.layout.forEach { assert(it.size in it.type.sizes) { it.toString() } }
        TileType.entries.forEach { assert(it.defaultSize in it.sizes) { it.toString() } }
    }
}
