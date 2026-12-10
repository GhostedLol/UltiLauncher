package io.github.ghostedlol.ultilauncher.data.surface

import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize

/** Pure layout functions for tile surfaces. See [SurfaceId] for how the pieces fit together. */
object SurfaceEngine {

    // Flow and auto-place

    /**
     * Packs [items] in list order for [spec]: each tile goes at the first free spot at or after
     * the previous tile (left to right, then down). Spans are kept, positions are recomputed, so
     * a list of tiles with sizes always produces the layout the home page has always drawn:
     * a half-width tile followed by a full-width one leaves the rest of its row empty.
     * Minimised items keep their order but are not placed on the grid.
     */
    fun flow(items: List<SurfaceItem>, spec: SurfaceSpec): List<SurfaceItem> {
        val cols = spec.grid.columns
        val placed = mutableListOf<GridRect>()
        var cursor = Pair(0, 0) // column, row
        return items.map { item ->
            if (item.placement.minimised) return@map item
            val rect = clampWidth(item.rect, cols)
            val at = firstFreeFrom(cursor.first, cursor.second, rect, placed, cols)
            placed += at
            cursor = if (at.right >= cols) Pair(0, at.row + 1) else Pair(at.right, at.row)
            item.copy(placement = item.placement.copy(rect = at))
        }
    }

    private fun firstFreeFrom(startCol: Int, startRow: Int, rect: GridRect, placed: List<GridRect>, cols: Int): GridRect {
        var col = startCol
        var row = startRow
        while (true) {
            if (col + rect.colSpan > cols) {
                col = 0
                row++
            }
            val candidate = rect.withCell(col, row)
            if (placed.none { it.intersects(candidate) }) return candidate
            col++
        }
    }

    /** Builds a flowed surface from plain tiles, each at the footprint of its [TileConfig.size]. */
    fun fromTiles(tiles: List<TileConfig>, spec: SurfaceSpec): List<SurfaceItem> =
        flow(
            tiles.mapIndexed { index, tile ->
                val cols = tile.setting(TileDefaults.COLS)?.toIntOrNull()
                val rows = tile.setting(TileDefaults.ROWS)?.toIntOrNull()
                val footprint = if (cols != null && rows != null) GridRect(0, 0, cols.coerceIn(1, spec.grid.columns), rows.coerceIn(1, MAX_TILE_ROWS)) else tile.size.footprint()
                val clean = tile.copy(settings = tile.settings - TileDefaults.COLS - TileDefaults.ROWS)
                SurfaceItem(clean, Placement(footprint, z = index))
            },
            spec,
        )

    /** First free spot for [footprint], scanning rows top to bottom (Free surfaces). */
    fun firstFit(items: List<SurfaceItem>, footprint: GridRect, spec: SurfaceSpec): GridRect {
        val cols = spec.grid.columns
        val fp = clampWidth(footprint, cols)
        val occupied = items.filterNot { it.placement.minimised }.map { it.rect }
        var row = 0
        while (true) {
            for (col in 0..(cols - fp.colSpan)) {
                val candidate = fp.withCell(col, row)
                if (occupied.none { it.intersects(candidate) }) return candidate
            }
            row++
        }
    }

    /**
     * Adds [tile] at the end of a Flow surface, or at the first free spot of a Free one.
     * The tile's own [TileConfig.size] picks the footprint.
     */
    fun add(items: List<SurfaceItem>, tile: TileConfig, spec: SurfaceSpec): List<SurfaceItem> {
        val z = (items.maxOfOrNull { it.placement.z } ?: -1) + 1
        val footprint = tile.size.footprint()
        return when (spec.mode) {
            LayoutMode.Flow -> flow(items + SurfaceItem(tile, Placement(footprint, z = z)), spec)
            LayoutMode.Free -> items + SurfaceItem(tile, Placement(firstFit(items, footprint, spec), z = z))
        }
    }

    fun remove(items: List<SurfaceItem>, id: String, spec: SurfaceSpec): List<SurfaceItem> =
        normalise(items.filterNot { it.id == id }, spec)

    // Collisions

    /**
     * Pushes tiles down until nothing overlaps. [anchorId] (the tile being dropped or resized)
     * stays put; the others are visited top to bottom and each moves down just below the
     * lowest tile it overlaps, so the result is stable and always terminates.
     */
    fun resolveCollisions(items: List<SurfaceItem>, anchorId: String?, spec: SurfaceSpec): List<SurfaceItem> {
        val cols = spec.grid.columns
        val live = items.filterNot { it.placement.minimised }
        val fixed = mutableListOf<GridRect>()
        val result = HashMap<String, GridRect>()
        live.firstOrNull { it.id == anchorId }?.let {
            val rect = clampRect(it.rect, cols)
            fixed += rect
            result[it.id] = rect
        }
        live.filter { it.id != anchorId }
            .sortedWith(compareBy({ it.rect.row }, { it.rect.col }, { it.placement.z }))
            .forEach { item ->
                var rect = clampRect(item.rect, cols)
                while (true) {
                    val blocker = fixed.filter { it.intersects(rect) }.maxByOrNull { it.bottom } ?: break
                    rect = rect.copy(row = blocker.bottom)
                }
                fixed += rect
                result[item.id] = rect
            }
        return items.map { item -> result[item.id]?.let { item.copy(placement = item.placement.copy(rect = it)) } ?: item }
    }

    /** Re-establishes the surface invariant: Flow packs, Free resolves overlaps. */
    fun normalise(items: List<SurfaceItem>, spec: SurfaceSpec): List<SurfaceItem> = when (spec.mode) {
        LayoutMode.Flow -> flow(items, spec)
        LayoutMode.Free -> resolveCollisions(items, null, spec)
    }

    // Snap and drop

    /**
     * Snaps a dragged tile to the nearest cell. [x] and [y] are the tile's top-left corner in
     * dp from the surface's top-left; [totalWidthDp] is the surface width. The result stays
     * inside the columns and never above row 0.
     */
    fun snap(spec: SurfaceSpec, totalWidthDp: Float, x: Float, y: Float, colSpan: Int, rowSpan: Int): GridRect {
        val grid = spec.grid
        val pitchX = grid.cellWidthDp(totalWidthDp) + grid.gapDp
        val pitchY = (grid.rowUnitDp + grid.gapDp).toFloat()
        val maxCol = (grid.columns - colSpan).coerceAtLeast(0)
        val col = Math.round(x / pitchX).coerceIn(0, maxCol)
        val row = Math.round(y / pitchY).coerceAtLeast(0)
        return GridRect(col, row, colSpan, rowSpan)
    }

    /**
     * Applies a drop of [id] onto [target] (already snapped). Free surfaces put the tile exactly
     * there and push others down. Flow surfaces reorder: the tile goes before the first tile whose
     * middle is past the dragged tile's middle, then the surface is repacked.
     */
    fun moveTo(items: List<SurfaceItem>, id: String, target: GridRect, spec: SurfaceSpec): List<SurfaceItem> {
        val moving = items.firstOrNull { it.id == id } ?: return items
        return when (spec.mode) {
            LayoutMode.Free -> {
                val z = items.maxOf { it.placement.z } + 1
                val moved = moving.copy(placement = moving.placement.copy(rect = clampRect(target, spec.grid.columns), z = z))
                resolveCollisions(items.map { if (it.id == id) moved else it }, id, spec)
            }
            LayoutMode.Flow -> {
                val others = items.filterNot { it.id == id }
                val live = others.filterNot { it.placement.minimised }
                // Go by midpoints, so dropping onto the top half of a tile (however tall) lands before it
                // and onto the bottom half lands after it. Narrow tiles sharing a row compare sideways.
                val midRow = target.row + target.rowSpan / 2f
                val midCol = target.col + target.colSpan / 2f
                val before = live.firstOrNull {
                    val r = it.rect
                    val besides = target.colSpan < spec.grid.columns && r.colSpan < spec.grid.columns &&
                        midRow >= r.row && midRow < r.bottom
                    if (besides) midCol <= r.col + r.colSpan / 2f else midRow <= r.row + r.rowSpan / 2f
                }
                val index = before?.let { b -> others.indexOfFirst { it.id == b.id } } ?: others.size
                flow(others.toMutableList().apply { add(index, moving) }, spec)
            }
        }
    }

    /** Puts [id] just before [beforeId] in a Flow surface's order, or last when that is null. */
    fun moveBefore(items: List<SurfaceItem>, id: String, beforeId: String?, spec: SurfaceSpec): List<SurfaceItem> {
        val moving = items.firstOrNull { it.id == id } ?: return items
        val others = items.filterNot { it.id == id }
        val index = others.indexOfFirst { it.id == beforeId }.takeIf { it >= 0 } ?: others.size
        return flow(others.toMutableList().apply { add(index, moving) }, spec)
    }

    /** Moves a tile by [by] places in a Flow surface's order (the edit overlay's up/down buttons). */
    fun shift(items: List<SurfaceItem>, id: String, by: Int, spec: SurfaceSpec): List<SurfaceItem> {
        val from = items.indexOfFirst { it.id == id }
        if (from < 0) return items
        val to = (from + by).coerceIn(0, items.lastIndex)
        if (to == from) return items
        return flow(items.toMutableList().apply { add(to, removeAt(from)) }, spec)
    }

    // Resize

    /** Footprints [item]'s type allows on [spec]. */
    fun allowedFootprints(item: SurfaceItem, spec: SurfaceSpec): List<GridRect> =
        item.tile.type.sizes.filter { it.cols <= spec.grid.columns }.map { it.footprint() }

    /**
     * Resizes to [size] if the tile type allows it. Free surfaces keep the top-left corner (shifted
     * left if the new width would leave the grid) and push collisions down; Flow surfaces repack.
     */
    fun resize(items: List<SurfaceItem>, id: String, size: TileSize, spec: SurfaceSpec): List<SurfaceItem> {
        val item = items.firstOrNull { it.id == id } ?: return items
        if (size !in item.tile.type.sizes || size.cols > spec.grid.columns) return items
        val rect = clampRect(item.rect.copy(colSpan = size.cols, rowSpan = size.rows), spec.grid.columns)
        val resized = items.map {
            if (it.id == id) it.copy(tile = it.tile.copy(size = size), placement = it.placement.copy(rect = rect)) else it
        }
        return when (spec.mode) {
            LayoutMode.Flow -> flow(resized, spec)
            LayoutMode.Free -> resolveCollisions(resized, id, spec)
        }
    }

    /** Resizes to any [cols] × [rows] (clamped to the grid and [MAX_TILE_ROWS]); the type's presets don't limit it. */
    fun resizeTo(items: List<SurfaceItem>, id: String, cols: Int, rows: Int, spec: SurfaceSpec): List<SurfaceItem> {
        val item = items.firstOrNull { it.id == id } ?: return items
        val c = cols.coerceIn(1, spec.grid.columns)
        val r = rows.coerceIn(1, MAX_TILE_ROWS)
        if (item.rect.colSpan == c && item.rect.rowSpan == r) return items
        val rect = clampRect(item.rect.copy(colSpan = c, rowSpan = r), spec.grid.columns)
        val resized = items.map {
            if (it.id == id) it.copy(tile = it.tile.copy(size = TileSize.drawingSize(it.tile.type, c, r)), placement = it.placement.copy(rect = rect)) else it
        }
        return when (spec.mode) {
            LayoutMode.Flow -> flow(resized, spec)
            LayoutMode.Free -> resolveCollisions(resized, id, spec)
        }
    }

    /**
     * Display-only: tiles with [TileDefaults.AUTO] on take the height [rowsFor] says they need
     * (the saved layout keeps its own size; width and height both follow the content). Flow surfaces only.
     */
    fun applyAuto(items: List<SurfaceItem>, spec: SurfaceSpec, fit: (TileConfig, Int) -> TileFootprint?): List<SurfaceItem> {
        if (spec.mode != LayoutMode.Flow || items.none { it.tile.setting(TileDefaults.AUTO) == "1" }) return items
        val changed = items.map { item ->
            if (item.tile.setting(TileDefaults.AUTO) != "1") return@map item
            val need = fit(item.tile, item.rect.colSpan) ?: return@map item
            val cols = need.cols.coerceIn(1, spec.grid.columns)
            val rows = need.rows.coerceIn(1, MAX_TILE_ROWS)
            if (cols == item.rect.colSpan && rows == item.rect.rowSpan) item else item.copy(placement = item.placement.copy(rect = item.rect.copy(colSpan = cols, rowSpan = rows)))
        }
        return flow(changed, spec)
    }

    /** Resizes to the next allowed size, wrapping round (the edit overlay's resize button). */
    fun cycleSize(items: List<SurfaceItem>, id: String, spec: SurfaceSpec): List<SurfaceItem> {
        val item = items.firstOrNull { it.id == id } ?: return items
        val sizes = item.tile.type.sizes.filter { it.cols <= spec.grid.columns }
        if (sizes.size < 2) return items
        val current = TileSize.fromFootprint(item.rect.colSpan, item.rect.rowSpan)
        return resize(items, id, sizes[(sizes.indexOf(current) + 1) % sizes.size], spec)
    }

    // Window-like behaviour (Free surfaces)

    fun minimise(items: List<SurfaceItem>, id: String, spec: SurfaceSpec): List<SurfaceItem> =
        normalise(items.map { if (it.id == id) it.copy(placement = it.placement.copy(minimised = true)) else it }, spec)

    /** Restores a minimised tile at its last rect, pushing whatever is there down. */
    fun restore(items: List<SurfaceItem>, id: String, spec: SurfaceSpec): List<SurfaceItem> {
        val restored = items.map { if (it.id == id) it.copy(placement = it.placement.copy(minimised = false)) else it }
        return when (spec.mode) {
            LayoutMode.Flow -> flow(restored, spec)
            LayoutMode.Free -> resolveCollisions(restored, id, spec)
        }
    }

    /** Raises a tile above the others for drawing (focus). */
    fun bringToFront(items: List<SurfaceItem>, id: String): List<SurfaceItem> {
        val item = items.firstOrNull { it.id == id } ?: return items
        val others = items.filter { it.id != id }
        val top = others.maxOfOrNull { it.placement.z } ?: return items
        if (item.placement.z > top) return items
        return items.map { if (it.id == id) it.copy(placement = it.placement.copy(z = top + 1)) else it }
    }

    // Between surfaces

    /**
     * Takes [id] out of [from] and puts it on [to], keeping its id and settings. If the target
     * doesn't allow the current size, the nearest allowed size by area is used. Returns the new
     * (from, to) lists, or null when the tile isn't in [from].
     */
    fun moveBetween(
        from: List<SurfaceItem>,
        fromSpec: SurfaceSpec,
        to: List<SurfaceItem>,
        toSpec: SurfaceSpec,
        id: String,
    ): Pair<List<SurfaceItem>, List<SurfaceItem>>? {
        val item = from.firstOrNull { it.id == id } ?: return null
        val sized = item.tile.copy(size = TileSize.drawingSize(item.tile.type, item.rect.colSpan, item.rect.rowSpan))
        val adapted = adaptTile(sized, toSpec)
        val tile = if (to.any { it.id == adapted.id }) adapted.copy(id = freshId(adapted.id, to)) else adapted
        return remove(from, id, fromSpec) to add(to, tile, toSpec)
    }

    private fun adaptTile(tile: TileConfig, spec: SurfaceSpec): TileConfig {
        val allowed = tile.type.sizes.filter { it.cols <= spec.grid.columns }
        if (tile.size in allowed || allowed.isEmpty()) return tile
        val area = tile.size.cols * tile.size.rows
        return tile.copy(size = allowed.minBy { Math.abs(it.cols * it.rows - area) })
    }

    private fun freshId(id: String, existing: List<SurfaceItem>): String {
        var n = 2
        while (existing.any { it.id == "$id-$n" }) n++
        return "$id-$n"
    }

    // Helpers

    /** Rows the surface occupies (0 when empty). */
    fun rowCount(items: List<SurfaceItem>): Int =
        items.filterNot { it.placement.minimised }.maxOfOrNull { it.rect.bottom } ?: 0

    fun minimised(items: List<SurfaceItem>): List<SurfaceItem> = items.filter { it.placement.minimised }

    private fun clampWidth(rect: GridRect, cols: Int) = rect.copy(colSpan = rect.colSpan.coerceIn(1, cols))

    private fun clampRect(rect: GridRect, cols: Int): GridRect {
        val span = rect.colSpan.coerceIn(1, cols)
        return GridRect(rect.col.coerceIn(0, cols - span), rect.row.coerceAtLeast(0), span, rect.rowSpan.coerceAtLeast(1))
    }
}
