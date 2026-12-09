package io.github.ghostedlol.ultilauncher.data.surface

import io.github.ghostedlol.ultilauncher.data.quick.QuickKind
import io.github.ghostedlol.ultilauncher.data.quick.QuickState
import io.github.ghostedlol.ultilauncher.data.quick.QuickToggleState
import io.github.ghostedlol.ultilauncher.data.tiles.TileCatalog
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeIcons
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickModelTest {

    @Test
    fun `toggle kinds round trip through their stored key`() {
        QuickKind.entries.forEach { assertEquals(it, QuickKind.fromKey(it.key)) }
        assertEquals(QuickKind.Internet, QuickKind.fromKey("nonsense"))
        assertEquals(QuickKind.Internet, QuickKind.fromKey(null))
    }

    @Test
    fun `every kind has an icon and the shade defaults cover them all`() {
        QuickKind.entries.forEach { assertTrue(ShadeIcons.forKind(it).isNotBlank()) }
        val keys = QuickKind.entries.map { it.key }.toSet()
        assertTrue(keys.containsAll(SurfaceDefaults.shadeToggleKinds))
        assertEquals(SurfaceDefaults.shadeToggleKinds.size, SurfaceDefaults.shadeToggleKinds.toSet().size)
    }

    @Test
    fun `toggle keys are unique`() {
        assertEquals(QuickKind.entries.size, QuickKind.entries.map { it.key }.toSet().size)
    }

    @Test
    fun `add sheet offers every current tile type exactly once and no retired ones`() {
        val offered = TileCatalog.groups.flatMap { it.second }
        assertEquals(offered.size, offered.toSet().size)
        assertEquals(TileType.entries.toSet() - TileCatalog.retired, offered.toSet())
    }

    @Test
    fun `new tiles merge extra settings over the defaults`() {
        val tile = TileConfig.new(TileType.Toggle, mapOf(TileDefaults.KIND to QuickKind.Airplane.key))
        assertEquals(QuickKind.Airplane, QuickKind.fromKey(tile.setting(TileDefaults.KIND)))
    }

    @Test
    fun `default toggle tile settings use a known kind`() {
        val kind = TileDefaults.settings(TileType.Toggle)[TileDefaults.KIND]
        assertEquals(QuickKind.Internet.key, kind)
    }

    @Test
    fun `missing toggle state reads as off with no subtitle`() {
        assertEquals(QuickToggleState(), QuickState().toggle(QuickKind.Dnd))
    }
}
