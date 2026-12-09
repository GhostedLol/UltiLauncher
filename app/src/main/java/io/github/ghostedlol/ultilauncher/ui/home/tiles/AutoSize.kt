package io.github.ghostedlol.ultilauncher.ui.home.tiles

import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileType

/**
 * Rows a tile needs to show what it has, for tiles with auto size on. Null means the tile
 * has no content-dependent height and keeps the size it was given.
 */
fun autoRows(tile: TileConfig, data: TileData, cols: Int): Int? {
    fun perRow(count: Int, perRow: Int) = (count + perRow - 1) / maxOf(1, perRow)
    return when (tile.type) {
        TileType.Notifications, TileType.Communication, TileType.People, TileType.NotificationList ->
            2 + data.notifications.take(5).size.coerceAtLeast(0)
        TileType.Stocks -> 1 + tile.setting(TileDefaults.SYMBOLS).orEmpty().split(',').count { it.isNotBlank() }.coerceIn(1, 6)
        TileType.AppFolder -> 1 + perRow(tile.folderKeys().size, cols).coerceAtLeast(1) * 1
        TileType.Notes -> 1 + perRow(tile.setting(TileDefaults.NOTE).orEmpty().length, cols * 14).coerceIn(1, 6)
        TileType.Continue -> 1 + data.openTabs.size.coerceIn(1, 5)
        TileType.RecentApps -> 1 + perRow(data.recentApps.size.coerceAtMost(8), cols + 1).coerceAtLeast(1)
        else -> null
    }
}
