package io.github.ghostedlol.ultilauncher.ui.surface

import io.github.ghostedlol.ultilauncher.data.surface.GridRect
import io.github.ghostedlol.ultilauncher.data.surface.Placement
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceItem
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceSpec
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.shell.ui.TabDrop
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeState
import org.junit.Assert.assertEquals
import org.junit.Test

/** Pure maths behind the resize grips, the two-stage shade and the tab drop zones. */
class GestureMathTest {

    private fun notes(size: TileSize) =
        SurfaceItem(TileConfig("n", TileType.Notes, size), Placement(GridRect(0, 0, size.cols, size.rows)))

    @Test
    fun `pulling the right grip a full width snaps small to wide`() {
        assertEquals(TileSize.Wide, snapSize(notes(TileSize.Small), SurfaceSpec.Home, ResizeHandle.Right, 2f, 0f))
    }

    @Test
    fun `a short pull keeps the current size`() {
        assertEquals(TileSize.Small, snapSize(notes(TileSize.Small), SurfaceSpec.Home, ResizeHandle.Right, 0.4f, 0f))
    }

    @Test
    fun `pulling the bottom grip of a wide tile makes it taller`() {
        assertEquals(TileSize.Medium, snapSize(notes(TileSize.Wide), SurfaceSpec.Home, ResizeHandle.Bottom, 0f, 1f))
    }

    @Test
    fun `shade settles to peek, full or closed`() {
        val peek = 0.35f
        assertEquals(0f, ShadeState.settleTarget(0.1f, peek, 0f))
        assertEquals(peek, ShadeState.settleTarget(0.3f, peek, 0f))
        assertEquals(peek, ShadeState.settleTarget(0.45f, peek, 0f))
        assertEquals(1f, ShadeState.settleTarget(0.8f, peek, 0f))
        assertEquals(1f, ShadeState.settleTarget(0.5f, peek, 10_000f))
        assertEquals(0f, ShadeState.settleTarget(0.9f, peek, -10_000f))
    }

    @Test
    fun `tab drop zones are thirds of the bar`() {
        assertEquals(TabDrop.Pc, TabDrop.at(10f, 300f))
        assertEquals(TabDrop.Close, TabDrop.at(150f, 300f))
        assertEquals(TabDrop.Tablet, TabDrop.at(290f, 300f))
        assertEquals(TabDrop.Close, TabDrop.at(10f, 0f))
    }
}
