package io.github.ghostedlol.ultilauncher.data.surface

import io.github.ghostedlol.ultilauncher.data.quick.QuickKind
import io.github.ghostedlol.ultilauncher.data.quick.QuickState
import io.github.ghostedlol.ultilauncher.data.quick.QuickToggleState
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
        assertEquals(QuickKind.entries.map { it.key }.toSet(), SurfaceDefaults.shadeToggleKinds.toSet())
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
