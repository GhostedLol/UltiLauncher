package io.github.ghostedlol.ultilauncher.data.surface

import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.data.tiles.TileType

/** What each surface starts with. */
object SurfaceDefaults {

    /** Order of the shade's default toggles, as in the FinalShade mockup. */
    val shadeToggleKinds = listOf(
        "internet", "bluetooth", "flashlight", "hotspot",
        "dnd", "rotate", "location", "airplane",
        "sound", "battery", "dark", "temperature",
    )

    private fun shadeTiles(): List<TileConfig> = buildList {
        add(TileConfig("shade-brightness", TileType.Brightness, TileSize.Bar))
        shadeToggleKinds.forEach { kind ->
            add(TileConfig("shade-toggle-$kind", TileType.Toggle, TileSize.Mini, mapOf(TileDefaults.KIND to kind)))
        }
        add(TileConfig("shade-claude", TileType.ClaudeBar, TileSize.Bar))
        add(TileConfig("shade-options", TileType.LauncherOptions, TileSize.Bar))
        add(TileConfig("shade-notifications", TileType.NotificationList, TileSize.Large))
    }

    fun items(id: SurfaceId): List<SurfaceItem> {
        val spec = SurfaceSpec.forId(id)
        return when (id) {
            SurfaceId.HOME -> SurfaceEngine.fromTiles(TileDefaults.layout, spec)
            SurfaceId.SHADE -> SurfaceEngine.fromTiles(shadeTiles(), spec)
            SurfaceId.WORKSPACE -> emptyList()
        }
    }
}
