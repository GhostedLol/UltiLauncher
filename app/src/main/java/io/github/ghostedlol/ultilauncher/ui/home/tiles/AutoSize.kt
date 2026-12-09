package io.github.ghostedlol.ultilauncher.ui.home.tiles

import io.github.ghostedlol.ultilauncher.data.surface.TileFootprint
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileType

/**
 * The width and height a tile needs to show what it has, for tiles with auto size on. Null means
 * the tile has no content-dependent size and keeps the one it was given. Little content gets a
 * half-width tile; more content gets the full width.
 */
fun autoFit(tile: TileConfig, data: TileData, cols: Int): TileFootprint? {
    fun perRow(count: Int, perRow: Int) = (count + perRow - 1) / maxOf(1, perRow)
    fun fit(count: Int, rows: Int) = TileFootprint(if (count <= 2) 2 else 4, rows)
    return when (tile.type) {
        TileType.Notifications, TileType.Communication, TileType.People, TileType.NotificationList -> {
            val n = data.notifications.take(5).size
            TileFootprint(if (n == 0) 2 else 4, 2 + n)
        }
        TileType.Stocks -> {
            val n = tile.setting(TileDefaults.SYMBOLS).orEmpty().split(',').count { it.isNotBlank() }.coerceIn(1, 6)
            fit(n, 1 + n)
        }
        TileType.AppFolder -> {
            val n = tile.folderKeys().size
            val c = if (n <= 2) 2 else 4
            TileFootprint(c, 1 + perRow(n, c).coerceAtLeast(1))
        }
        TileType.Notes -> {
            val len = tile.setting(TileDefaults.NOTE).orEmpty().length
            val c = if (len < 30) 2 else 4
            TileFootprint(c, 1 + perRow(len, c * 14).coerceIn(1, 6))
        }
        TileType.Continue -> {
            val n = data.openTabs.size.coerceIn(1, 5)
            fit(n, 1 + n)
        }
        TileType.RecentApps -> {
            val n = data.recentApps.size.coerceAtMost(8)
            val c = if (n <= 2) 2 else 4
            TileFootprint(c, 1 + perRow(n, c + 1).coerceAtLeast(1))
        }
        else -> null
    }
}
