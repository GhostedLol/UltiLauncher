package io.github.ghostedlol.ultilauncher.data.surface

import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileType

/**
 * Window-like behaviour of the Workspace page (phase 3.5), on top of [SurfaceEngine]. Pure
 * functions over a [SurfaceSpec.Workspace] item list so they are unit tested on the JVM.
 *
 * ## Windows
 * - Minimised tiles keep their settings and rect but take no grid space; they show in the chip
 *   row ([chips]). [minimise] stamps the tile with the top z, so the chip row is in the order
 *   tiles were minimised (oldest first).
 * - [open] restores a tile (from its chip) and brings it to the front.
 *
 * ## Related tiles ("Also open...")
 * Each tile can list other workspace tiles in [TileDefaults.RELATED] (comma separated ids).
 * [open] restores those too and raises them just below the tile that was opened, so opening
 * Calendar can bring up Mail and Meet. Opening happens when a tile is restored from the chip
 * row or from its menu ("Open with related"); dragging or touching a tile only raises that tile,
 * so related tiles you minimised on purpose don't keep coming back.
 *
 * Known pairings ([pairingsFor]) are applied once, when a tile is added with [addWithPairings]:
 * missing partners are added minimised and linked through the setting, so the user can edit or
 * clear the list afterwards. Known pairings: a Google Calendar web tile pulls in Gmail and
 * Google Meet web tiles; the Google tile pulls in Messages.
 */
object WorkspaceEngine {
    private val spec = SurfaceSpec.Workspace

    // Chip row

    /** Minimised tiles in the order of the chip row (oldest minimised first). */
    fun chips(items: List<SurfaceItem>): List<SurfaceItem> =
        items.filter { it.placement.minimised }.sortedWith(compareBy({ it.placement.z }, { it.id }))

    /** Tiles drawn on the grid, back to front. */
    fun windows(items: List<SurfaceItem>): List<SurfaceItem> =
        items.filterNot { it.placement.minimised }.sortedBy { it.placement.z }

    // Minimise / restore

    fun minimise(items: List<SurfaceItem>, id: String): List<SurfaceItem> {
        val top = (items.maxOfOrNull { it.placement.z } ?: 0) + 1
        val stamped = items.map { if (it.id == id) it.copy(placement = it.placement.copy(z = top)) else it }
        return SurfaceEngine.minimise(stamped, id, spec)
    }

    /** Restores [id] at its last rect on top of everything. Does not open related tiles. */
    fun restore(items: List<SurfaceItem>, id: String): List<SurfaceItem> =
        SurfaceEngine.bringToFront(SurfaceEngine.restore(items, id, spec), id)

    /**
     * Opens [id]: restores it and its related tiles, related ones stacked just below it. The
     * opened tile is restored last, so it keeps its spot and the related windows are pushed
     * around it. Related ids that no longer exist are ignored.
     */
    fun open(items: List<SurfaceItem>, id: String): List<SurfaceItem> {
        val item = items.firstOrNull { it.id == id } ?: return items
        var result = items
        relatedIds(item, items).forEach { result = restore(result, it) }
        return restore(result, id)
    }

    // Related tiles

    fun relatedIds(item: SurfaceItem, items: List<SurfaceItem>): List<String> {
        val present = items.mapTo(HashSet()) { it.id }
        return item.tile.setting(TileDefaults.RELATED).orEmpty().split(',')
            .map { it.trim() }
            .filter { it.isNotEmpty() && it != item.id && it in present }
            .distinct()
    }

    fun setRelated(items: List<SurfaceItem>, id: String, related: Collection<String>): List<SurfaceItem> =
        items.map {
            if (it.id == id) {
                val value = related.filter { r -> r != id }.joinToString(",")
                it.copy(tile = it.tile.copy(settings = it.tile.settings + (TileDefaults.RELATED to value)))
            } else {
                it
            }
        }

    /** Removes [id] and drops it from every other tile's related list. */
    fun remove(items: List<SurfaceItem>, id: String): List<SurfaceItem> {
        val cleaned = items.map { item ->
            val related = item.tile.setting(TileDefaults.RELATED)?.split(',')
            if (related != null && id in related) {
                val value = related.filter { it != id }.joinToString(",")
                item.copy(tile = item.tile.copy(settings = item.tile.settings + (TileDefaults.RELATED to value)))
            } else {
                item
            }
        }
        return SurfaceEngine.remove(cleaned, id, spec)
    }

    /** Partner tiles (not yet on the surface) that [tile] is normally used with. */
    fun pairingsFor(tile: TileConfig): List<TileConfig> = when {
        tile.type == TileType.Web && host(tile) == "calendar.google.com" ->
            listOf(web("https://mail.google.com"), web("https://meet.google.com"))
        tile.type == TileType.Google -> listOf(TileConfig.new(TileType.Communication))
        else -> emptyList()
    }

    /**
     * Adds [tile] to the workspace; any known partner not already present is added minimised
     * and linked in [TileDefaults.RELATED]. Existing partners are linked too.
     */
    fun addWithPairings(items: List<SurfaceItem>, tile: TileConfig): List<SurfaceItem> {
        var result = SurfaceEngine.add(items, tile, spec)
        val related = mutableListOf<String>()
        pairingsFor(tile).forEach { partner ->
            val existing = result.firstOrNull { it.id != tile.id && sameKind(it.tile, partner) }
            if (existing != null) {
                related += existing.id
            } else {
                result = minimise(SurfaceEngine.add(result, partner, spec), partner.id)
                related += partner.id
            }
        }
        return if (related.isEmpty()) result else setRelated(result, tile.id, related)
    }

    private fun web(url: String): TileConfig =
        TileConfig.new(TileType.Web).let { it.copy(settings = it.settings + (TileDefaults.URL to url)) }

    private fun host(tile: TileConfig): String? =
        tile.setting(TileDefaults.URL)?.substringAfter("://")?.substringBefore('/')?.lowercase()?.removePrefix("www.")

    private fun sameKind(a: TileConfig, b: TileConfig) =
        a.type == b.type && (a.type != TileType.Web || host(a) == host(b))
}
