package io.github.ghostedlol.ultilauncher.data.surface

import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.data.tiles.TileType

/**
 * # Tile surface engine
 *
 * One tile model for every page that shows tiles. A *surface* ([SurfaceId]) is a list of
 * [SurfaceItem]s: the tile's identity and settings ([TileConfig], unchanged from phase 3)
 * plus where it sits on the grid ([Placement]). Everything in this package except
 * [SurfaceRepository] is pure Kotlin (no Android UI), so it is unit tested on the JVM.
 *
 * - [SurfaceEngine] holds the pure functions: flow/auto-place, collision push-down, snap,
 *   resize, minimise, z-order, move between surfaces.
 * - [SurfaceCodec] stores a surface as versioned JSON (and reads the pre-3.4 home list).
 * - [SurfaceRepository] persists each surface in DataStore and moves tiles between surfaces.
 * - `ui/surface/TileSurface.kt` is the one renderer: it lays items out on the grid, draws
 *   each with the existing `TileContent`, and handles edit mode (pick up, drag with a
 *   snapping preview, drop, move to another surface).
 *
 * ## Plugging in a new surface (Workspace, phase 3.5)
 * 1. Add its id to [SurfaceId] (WORKSPACE already exists) and give it a [SurfaceSpec] in
 *    [SurfaceSpec.forId]: choose [LayoutMode.Free] (tiles stay where dropped, collisions
 *    push down, minimise is honoured) or [LayoutMode.Flow] (tiles pack in order, as home).
 * 2. Persist it with [SurfaceRepository.layout] / [SurfaceRepository.update]; the key and
 *    JSON are already wired for every [SurfaceId]. Defaults live in [SurfaceDefaults].
 * 3. Render it with `TileSurface(spec, items, editing, ...)` inside your own page, passing
 *    a `tile` lambda that calls `TileContent`. Drops arrive as `onMove(id, GridRect)`;
 *    apply them with [SurfaceEngine.moveTo] then save. Use [SurfaceEngine.resize] with
 *    [SurfaceEngine.allowedFootprints], [SurfaceEngine.minimise]/[SurfaceEngine.restore]
 *    for the window-like chip row, and [SurfaceEngine.bringToFront] on focus. New tile
 *    shapes (a 1x1) are new [TileSize] entries listed in the types' `sizes`.
 * 4. Moving tiles to and from other surfaces is [SurfaceRepository.moveToSurface]; the
 *    tile keeps its id and settings, only its footprint is adapted if the target spec
 *    allows fewer sizes.
 *
 * Free surfaces: minimised items are kept in the list (so they keep their settings and
 * last rect) but take no space on the grid until restored.
 */
enum class SurfaceId(val label: String, val storageKey: String) {
    /** Page 1. Key kept from before the engine so existing layouts migrate in place. */
    HOME("Home", "home_tiles"),
    SHADE("Shade", "shade_tiles"),
    WORKSPACE("Workspace", "workspace_tiles"),
    ;

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name }
    }
}

enum class LayoutMode {
    /** Tiles pack in list order, left to right then down. Moving a tile changes its place in the order. */
    Flow,

    /** Tiles sit exactly where they are put; overlaps are pushed down. */
    Free,
}

/**
 * Geometry shared by every surface: [columns] equal columns, rows [rowUnitDp] high, [gapDp] between
 * cells. A tile spanning n rows is `n * rowUnitDp + (n - 1) * gapDp` tall, so the home sizes
 * (2, 3 and 4 rows) are 128, 198 and 268dp.
 */
data class GridSpec(val columns: Int = 4, val rowUnitDp: Int = 58, val gapDp: Int = 12) {
    fun heightDp(rows: Int): Int = if (rows <= 0) 0 else rows * rowUnitDp + (rows - 1) * gapDp

    fun cellWidthDp(totalWidthDp: Float): Float = (totalWidthDp - gapDp * (columns - 1)) / columns

    companion object {
        val Default = GridSpec()
    }
}

/** A rectangle of grid cells. [col] and [row] are zero-based. */
data class GridRect(val col: Int, val row: Int, val colSpan: Int, val rowSpan: Int) {
    val right: Int get() = col + colSpan
    val bottom: Int get() = row + rowSpan

    fun intersects(other: GridRect) =
        col < other.right && other.col < right && row < other.bottom && other.row < bottom

    fun withCell(col: Int, row: Int) = copy(col = col, row = row)
}

/** Where an item sits. [z] orders overlapping drawing (Free surfaces); [minimised] items take no grid space. */
data class Placement(val rect: GridRect, val minimised: Boolean = false, val z: Int = 0)

/** A tile on a surface. Its id is the tile's id. */
data class SurfaceItem(val tile: TileConfig, val placement: Placement) {
    val id: String get() = tile.id
    val rect: GridRect get() = placement.rect

    /** The tile with [TileConfig.size] matching its footprint, for the tile composables that read `size`. */
    fun tileForDrawing(): TileConfig = tile.copy(
        size = TileSize.drawingSize(tile.type, rect.colSpan, rect.rowSpan),
        // The exact footprint rides along so a list of plain tiles keeps any size ([SurfaceEngine.fromTiles] reads it back).
        settings = tile.settings + mapOf(TileDefaults.COLS to rect.colSpan.toString(), TileDefaults.ROWS to rect.rowSpan.toString()),
    )
}

/** How one surface lays out: its id, mode and grid. */
data class SurfaceSpec(val id: SurfaceId, val mode: LayoutMode, val grid: GridSpec = GridSpec.Default) {
    companion object {
        val Home = SurfaceSpec(SurfaceId.HOME, LayoutMode.Flow)
        val Shade = SurfaceSpec(SurfaceId.SHADE, LayoutMode.Flow)
        val Workspace = SurfaceSpec(SurfaceId.WORKSPACE, LayoutMode.Free)

        fun forId(id: SurfaceId): SurfaceSpec = when (id) {
            SurfaceId.HOME -> Home
            SurfaceId.SHADE -> Shade
            SurfaceId.WORKSPACE -> Workspace
        }
    }
}

/** Any width × height in grid cells (tiles are no longer limited to the [TileSize] presets). */
data class TileFootprint(val cols: Int, val rows: Int)

/** Tallest a tile can be, in grid rows. */
const val MAX_TILE_ROWS = 8

/** Footprint of a tile size as a rect at the origin. */
fun TileSize.footprint(): GridRect = GridRect(0, 0, cols, rows)

/** Items in list order as plain tiles whose size matches their footprint. */
fun List<SurfaceItem>.tiles(): List<TileConfig> = map { it.tileForDrawing() }

/** Allowed sizes for a type on this spec (columns limit how wide a tile can be). */
fun TileType.sizesFor(spec: SurfaceSpec): List<TileSize> = sizes.filter { it.cols <= spec.grid.columns }
