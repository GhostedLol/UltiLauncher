package io.github.ghostedlol.ultilauncher.data.surface

import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.data.tiles.tileRows
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class SurfaceEngineTest {

    private val home = SurfaceSpec.Home
    private val free = SurfaceSpec.Workspace

    private fun tile(id: String, size: TileSize, type: TileType = TileType.Notes, settings: Map<String, String> = emptyMap()) =
        TileConfig(id, type, size, settings)

    private fun item(id: String, size: TileSize, col: Int, row: Int, z: Int = 0, type: TileType = TileType.Notes) =
        SurfaceItem(tile(id, size, type), Placement(GridRect(col, row, size.cols, size.rows), z = z))

    private fun List<SurfaceItem>.rect(id: String) = first { it.id == id }.rect

    private fun List<SurfaceItem>.assertNoOverlap() {
        val live = filterNot { it.placement.minimised }
        for (i in live.indices) for (j in i + 1 until live.size) {
            assertFalse("${live[i].id} overlaps ${live[j].id}: ${live[i].rect} ${live[j].rect}", live[i].rect.intersects(live[j].rect))
        }
        live.forEach { assertTrue("${it.id} outside grid", it.rect.col >= 0 && it.rect.right <= 4 && it.rect.row >= 0) }
    }

    // Geometry

    @Test
    fun `home grid reproduces the home tile heights`() {
        val grid = GridSpec.Default
        assertEquals(128, grid.heightDp(TileSize.Small.rows))
        assertEquals(128, grid.heightDp(TileSize.Wide.rows))
        assertEquals(198, grid.heightDp(TileSize.Medium.rows))
        assertEquals(268, grid.heightDp(TileSize.Large.rows))
        assertEquals(58, grid.heightDp(1))
        assertEquals(0, grid.heightDp(0))
    }

    @Test
    fun `tile sizes map to footprints and back`() {
        TileSize.entries.forEach { assertEquals(it, TileSize.fromFootprint(it.cols, it.rows)) }
        // A footprint nobody defined picks the closest size.
        assertEquals(TileSize.Large, TileSize.fromFootprint(4, 5))
        assertEquals(TileSize.Toggle, TileSize.fromFootprint(1, 1))
    }

    // Flow

    @Test
    fun `flow places the first run default home layout row by row`() {
        val items = SurfaceEngine.fromTiles(TileDefaults.layout, home)
        assertEquals(GridRect(0, 0, 4, 2), items.rect("claude"))
        assertEquals(GridRect(0, 2, 4, 4), items.rect("google"))
        assertEquals(GridRect(0, 6, 2, 2), items.rect("microsoft"))
        assertEquals(GridRect(2, 6, 2, 2), items.rect("pc"))
        assertEquals(GridRect(0, 8, 4, 3), items.rect("messages"))
        assertEquals(GridRect(0, 11, 4, 2), items.rect("video"))
        assertEquals(GridRect(0, 13, 2, 2), items.rect("notifications"))
        assertEquals(GridRect(2, 13, 2, 2), items.rect("playing"))
        items.assertNoOverlap()
    }

    @Test
    fun `flow leaves the rest of a row empty before a full-width tile`() {
        val items = SurfaceEngine.fromTiles(listOf(tile("a", TileSize.Small), tile("b", TileSize.Wide), tile("c", TileSize.Small)), home)
        assertEquals(GridRect(0, 0, 2, 2), items.rect("a"))
        assertEquals(GridRect(0, 2, 4, 2), items.rect("b"))
        assertEquals(GridRect(0, 4, 2, 2), items.rect("c"))
    }

    @Test
    fun `flow stacks one-row tiles beside a taller tile`() {
        val items = SurfaceEngine.fromTiles(
            listOf(tile("big", TileSize.Small), tile("t1", TileSize.Toggle, TileType.Toggle), tile("t2", TileSize.Toggle, TileType.Toggle), tile("t3", TileSize.Toggle, TileType.Toggle)),
            home,
        )
        assertEquals(GridRect(0, 0, 2, 2), items.rect("big"))
        assertEquals(GridRect(2, 0, 2, 1), items.rect("t1"))
        assertEquals(GridRect(2, 1, 2, 1), items.rect("t2"))
        assertEquals(GridRect(0, 2, 2, 1), items.rect("t3"))
        items.assertNoOverlap()
    }

    @Test
    fun `flow groups into the same rows as the old tileRows`() {
        val random = Random(7)
        val sizes = listOf(TileSize.Small, TileSize.Small, TileSize.Wide, TileSize.Medium, TileSize.Large)
        repeat(200) {
            val tiles = List(random.nextInt(0, 12)) { i -> tile("t$i", sizes[random.nextInt(sizes.size)]) }
            val oldRows = tileRows(tiles).map { row -> row.map { it.id } }
            val newRows = SurfaceEngine.fromTiles(tiles, home).groupBy { it.rect.row }.toSortedMap().values.map { row -> row.sortedBy { it.rect.col }.map { it.id } }
            assertEquals(tiles.toString(), oldRows, newRows)
        }
    }

    @Test
    fun `flow skips minimised tiles but keeps them in the list`() {
        val items = SurfaceEngine.fromTiles(listOf(tile("a", TileSize.Small), tile("b", TileSize.Small), tile("c", TileSize.Small)), home)
        val minimised = SurfaceEngine.minimise(items, "b", home)
        assertEquals(listOf("a", "b", "c"), minimised.map { it.id })
        assertEquals(GridRect(2, 0, 2, 2), minimised.rect("c"))
        assertEquals(1, SurfaceEngine.minimised(minimised).size)
        assertEquals(GridRect(2, 0, 2, 2), SurfaceEngine.restore(minimised, "b", home).rect("b"))
    }

    // Auto-place

    @Test
    fun `add appends to a flow surface and first-fits a free one`() {
        val flow = SurfaceEngine.add(SurfaceEngine.fromTiles(listOf(tile("a", TileSize.Small)), home), tile("b", TileSize.Small), home)
        assertEquals(GridRect(2, 0, 2, 2), flow.rect("b"))

        val items = listOf(item("a", TileSize.Small, 0, 0), item("b", TileSize.Wide, 0, 2))
        val added = SurfaceEngine.add(items, tile("c", TileSize.Small), free)
        assertEquals(GridRect(2, 0, 2, 2), added.rect("c"))
        val full = SurfaceEngine.add(added, tile("d", TileSize.Small), free)
        assertEquals(GridRect(0, 4, 2, 2), full.rect("d"))
        full.assertNoOverlap()
    }

    @Test
    fun `first fit ignores minimised tiles`() {
        val items = listOf(item("a", TileSize.Small, 0, 0).let { it.copy(placement = it.placement.copy(minimised = true)) })
        assertEquals(GridRect(0, 0, 2, 2), SurfaceEngine.firstFit(items, TileSize.Small.footprint(), free))
    }

    // Collisions

    @Test
    fun `dropping on a tile pushes it down and keeps the dropped tile in place`() {
        val items = listOf(item("a", TileSize.Small, 0, 0), item("b", TileSize.Small, 2, 0))
        val result = SurfaceEngine.moveTo(items, "b", GridRect(0, 0, 2, 2), free)
        assertEquals(GridRect(0, 0, 2, 2), result.rect("b"))
        assertEquals(GridRect(0, 2, 2, 2), result.rect("a"))
        result.assertNoOverlap()
    }

    @Test
    fun `pushes cascade down through a stack`() {
        val items = listOf(item("a", TileSize.Small, 0, 0), item("b", TileSize.Small, 0, 2), item("c", TileSize.Small, 2, 4))
        val result = SurfaceEngine.moveTo(items, "c", GridRect(0, 1, 2, 2), free)
        assertEquals(GridRect(0, 1, 2, 2), result.rect("c"))
        result.assertNoOverlap()
        assertTrue(result.rect("a").row >= 3)
        assertTrue(result.rect("b").row >= 3)
    }

    @Test
    fun `random drops never leave overlaps or tiles outside the grid`() {
        val random = Random(42)
        val sizes = listOf(TileSize.Small, TileSize.Wide, TileSize.Medium, TileSize.Small)
        var items = SurfaceEngine.normalise(
            List(8) { i -> item("t$i", sizes[i % sizes.size], 0, 0, z = i) },
            free,
        )
        items.assertNoOverlap()
        repeat(300) {
            val id = "t${random.nextInt(8)}"
            when (random.nextInt(3)) {
                0 -> items = SurfaceEngine.moveTo(items, id, GridRect(random.nextInt(-1, 5), random.nextInt(-1, 12), items.rect(id).colSpan, items.rect(id).rowSpan), free)
                1 -> items = SurfaceEngine.cycleSize(items, id, free)
                else -> items = if (random.nextBoolean()) SurfaceEngine.minimise(items, id, free) else SurfaceEngine.restore(items, id, free)
            }
            items.assertNoOverlap()
        }
    }

    // Snap

    @Test
    fun `snap picks the nearest cell and stays inside the grid`() {
        // 380dp wide: cell 86dp, column pitch 98dp, row pitch 70dp.
        val spec = free
        assertEquals(GridRect(1, 1, 2, 2), SurfaceEngine.snap(spec, 380f, 98f, 70f, 2, 2))
        assertEquals(GridRect(0, 0, 2, 2), SurfaceEngine.snap(spec, 380f, 48f, 34f, 2, 2))
        assertEquals(GridRect(1, 1, 2, 2), SurfaceEngine.snap(spec, 380f, 50f, 36f, 2, 2))
        assertEquals(GridRect(2, 3, 2, 2), SurfaceEngine.snap(spec, 380f, 1000f, 200f, 2, 2))
        assertEquals(GridRect(0, 0, 4, 2), SurfaceEngine.snap(spec, 380f, 90f, -50f, 4, 2))
        assertEquals(GridRect(3, 0, 1, 1), SurfaceEngine.snap(spec, 380f, 400f, 0f, 1, 1))
    }

    // Flow reorder

    @Test
    fun `dropping on the top row of a flow surface moves the tile to the front`() {
        val items = SurfaceEngine.fromTiles(listOf(tile("a", TileSize.Wide), tile("b", TileSize.Wide), tile("c", TileSize.Wide)), home)
        val result = SurfaceEngine.moveTo(items, "c", GridRect(0, 0, 4, 2), home)
        assertEquals(listOf("c", "a", "b"), result.map { it.id })
        assertEquals(GridRect(0, 2, 4, 2), result.rect("a"))
    }

    @Test
    fun `dropping below everything moves the tile to the end`() {
        val items = SurfaceEngine.fromTiles(listOf(tile("a", TileSize.Wide), tile("b", TileSize.Wide), tile("c", TileSize.Wide)), home)
        val result = SurfaceEngine.moveTo(items, "a", GridRect(0, 20, 4, 2), home)
        assertEquals(listOf("b", "c", "a"), result.map { it.id })
    }

    @Test
    fun `dropping beside a small tile inserts before the one on the right`() {
        val items = SurfaceEngine.fromTiles(
            listOf(tile("a", TileSize.Small), tile("b", TileSize.Small), tile("c", TileSize.Small), tile("d", TileSize.Small)),
            home,
        )
        // Pick up d and drop it in the first row's right cell: it goes between a and b.
        val result = SurfaceEngine.moveTo(items, "d", GridRect(2, 0, 2, 2), home)
        assertEquals(listOf("a", "d", "b", "c"), result.map { it.id })
        assertEquals(GridRect(2, 0, 2, 2), result.rect("d"))
    }

    @Test
    fun `shift moves a tile along the order`() {
        val items = SurfaceEngine.fromTiles(listOf(tile("a", TileSize.Wide), tile("b", TileSize.Wide), tile("c", TileSize.Wide)), home)
        assertEquals(listOf("a", "c", "b"), SurfaceEngine.shift(items, "c", -1, home).map { it.id })
        assertEquals(items, SurfaceEngine.shift(items, "a", -1, home))
    }

    // Resize

    @Test
    fun `resize only goes to sizes the type allows`() {
        val items = SurfaceEngine.fromTiles(listOf(tile("n", TileSize.Small, TileType.Notes)), home)
        val wide = SurfaceEngine.resize(items, "n", TileSize.Wide, home)
        assertEquals(GridRect(0, 0, 4, 2), wide.rect("n"))
        assertEquals(TileSize.Wide, wide.first().tile.size)
        // Notes has no Large.
        assertEquals(items, SurfaceEngine.resize(items, "n", TileSize.Large, home))
        assertEquals(items, SurfaceEngine.resize(items, "missing", TileSize.Wide, home))
    }

    @Test
    fun `resize on a free surface pushes neighbours and shifts left to fit`() {
        val items = listOf(item("a", TileSize.Small, 2, 0), item("b", TileSize.Small, 2, 2))
        val result = SurfaceEngine.resize(items, "a", TileSize.Wide, free)
        assertEquals(GridRect(0, 0, 4, 2), result.rect("a"))
        assertEquals(TileSize.Wide, result.first { it.id == "a" }.tile.size)
        result.assertNoOverlap()
        val grown = SurfaceEngine.resize(result, "a", TileSize.Medium, free)
        assertEquals(GridRect(0, 0, 4, 3), grown.rect("a"))
        assertTrue(grown.rect("b").row >= 3)
        grown.assertNoOverlap()
    }

    @Test
    fun `cycle size wraps round the allowed sizes`() {
        var items = SurfaceEngine.fromTiles(listOf(tile("n", TileSize.Small, TileType.Notes)), home)
        val seen = mutableListOf<TileSize>()
        repeat(4) {
            items = SurfaceEngine.cycleSize(items, "n", home)
            seen += items.first().tile.size
        }
        assertEquals(listOf(TileSize.Wide, TileSize.Medium, TileSize.Small, TileSize.Wide), seen)
        // One allowed size: nothing happens.
        val bar = SurfaceEngine.fromTiles(listOf(tile("b", TileSize.Bar, TileType.Brightness)), home)
        assertEquals(bar, SurfaceEngine.cycleSize(bar, "b", home))
    }

    @Test
    fun `allowed footprints come from the tile type`() {
        val toggle = SurfaceEngine.fromTiles(listOf(tile("t", TileSize.Toggle, TileType.Toggle)), home).first()
        assertEquals(listOf(GridRect(0, 0, 2, 1), GridRect(0, 0, 2, 2)), SurfaceEngine.allowedFootprints(toggle, home))
    }

    // Window behaviour

    @Test
    fun `restoring a minimised tile pushes whatever took its place down`() {
        val items = listOf(item("a", TileSize.Small, 0, 0), item("b", TileSize.Small, 2, 0))
        val minimised = SurfaceEngine.minimise(items, "a", free)
        val replaced = SurfaceEngine.moveTo(minimised, "b", GridRect(0, 0, 2, 2), free)
        val restored = SurfaceEngine.restore(replaced, "a", free)
        assertEquals(GridRect(0, 0, 2, 2), restored.rect("a"))
        assertEquals(GridRect(0, 2, 2, 2), restored.rect("b"))
        restored.assertNoOverlap()
    }

    @Test
    fun `bring to front raises z only when needed`() {
        val items = listOf(item("a", TileSize.Small, 0, 0, z = 0), item("b", TileSize.Small, 2, 0, z = 1))
        val raised = SurfaceEngine.bringToFront(items, "a")
        assertTrue(raised.first { it.id == "a" }.placement.z > raised.first { it.id == "b" }.placement.z)
        assertEquals(raised, SurfaceEngine.bringToFront(raised, "a"))
    }

    // Between surfaces

    @Test
    fun `moving a tile to another surface keeps its id and settings`() {
        val settings = mapOf(TileDefaults.URL to "https://example.com")
        val from = SurfaceEngine.fromTiles(listOf(tile("keep", TileSize.Wide), tile("w", TileSize.Large, TileType.Web, settings)), home)
        val to = SurfaceEngine.fromTiles(listOf(tile("s", TileSize.Wide)), SurfaceSpec.Shade)
        val (newFrom, newTo) = SurfaceEngine.moveBetween(from, home, to, SurfaceSpec.Shade, "w")!!
        assertEquals(listOf("keep"), newFrom.map { it.id })
        assertEquals(listOf("s", "w"), newTo.map { it.id })
        val moved = newTo.first { it.id == "w" }
        assertEquals(settings, moved.tile.settings)
        assertEquals(TileType.Web, moved.tile.type)
        assertEquals(GridRect(0, 2, 4, 4), moved.rect)
        // And back.
        val (backTo, backFrom) = SurfaceEngine.moveBetween(newTo, SurfaceSpec.Shade, newFrom, home, "w")!!
        assertEquals(listOf("s"), backTo.map { it.id })
        assertEquals(settings, backFrom.first { it.id == "w" }.tile.settings)
    }

    @Test
    fun `a moved tile gets a fresh id if the target already has that id`() {
        val a = SurfaceEngine.fromTiles(listOf(tile("x", TileSize.Small)), home)
        val b = SurfaceEngine.fromTiles(listOf(tile("x", TileSize.Small)), SurfaceSpec.Shade)
        val (_, newTo) = SurfaceEngine.moveBetween(a, home, b, SurfaceSpec.Shade, "x")!!
        assertEquals(listOf("x", "x-2"), newTo.map { it.id })
    }

    @Test
    fun `moving to a narrower surface picks the nearest allowed size`() {
        val narrow = SurfaceSpec(SurfaceId.SHADE, LayoutMode.Flow, GridSpec(columns = 2))
        val from = SurfaceEngine.fromTiles(listOf(tile("m", TileSize.Medium)), home)
        val (_, to) = SurfaceEngine.moveBetween(from, home, emptyList(), narrow, "m")!!
        assertEquals(TileSize.Small, to.first().tile.size)
        assertEquals(GridRect(0, 0, 2, 2), to.first().rect)
    }

    @Test
    fun `moving a missing tile does nothing`() {
        assertNull(SurfaceEngine.moveBetween(emptyList(), home, emptyList(), SurfaceSpec.Shade, "nope"))
    }

    @Test
    fun `remove repacks a flow surface`() {
        val items = SurfaceEngine.fromTiles(listOf(tile("a", TileSize.Wide), tile("b", TileSize.Wide)), home)
        val result = SurfaceEngine.remove(items, "a", home)
        assertEquals(GridRect(0, 0, 4, 2), result.rect("b"))
        assertEquals(2, SurfaceEngine.rowCount(result))
    }

    @Test
    fun `defaults only use sizes each type allows and the shade matches the mockup`() {
        SurfaceId.entries.forEach { id ->
            val spec = SurfaceSpec.forId(id)
            val items = SurfaceDefaults.items(id)
            items.assertNoOverlap()
            items.forEach { assertTrue(it.toString(), TileSize.fromFootprint(it.rect.colSpan, it.rect.rowSpan) in it.tile.type.sizesFor(spec)) }
        }
        val shade = SurfaceDefaults.items(SurfaceId.SHADE)
        assertEquals(GridRect(0, 0, 4, 1), shade.rect("shade-brightness"))
        assertEquals(GridRect(0, 1, 2, 1), shade.rect("shade-toggle-internet"))
        assertEquals(GridRect(2, 1, 2, 1), shade.rect("shade-toggle-bluetooth"))
        assertEquals(GridRect(2, 3, 2, 1), shade.rect("shade-toggle-battery"))
        assertEquals(GridRect(2, 5, 2, 1), shade.rect("shade-toggle-dark"))
        assertEquals(GridRect(0, 6, 4, 2), shade.rect("shade-claude"))
        assertEquals(GridRect(0, 8, 4, 3), shade.rect("shade-options"))
        assertEquals(GridRect(0, 11, 4, 4), shade.rect("shade-notifications"))
        assertNotNull(SurfaceDefaults.items(SurfaceId.WORKSPACE))
    }
}
