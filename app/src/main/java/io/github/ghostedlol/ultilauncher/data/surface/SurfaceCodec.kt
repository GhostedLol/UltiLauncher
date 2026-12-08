package io.github.ghostedlol.ultilauncher.data.surface

import io.github.ghostedlol.ultilauncher.data.tiles.TileCodec
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Versioned JSON for one surface.
 *
 * - v2 (this engine): `{"v":2,"tiles":[{"id","type","settings","col","row","cs","rs","min","z"}]}`.
 * - v1 (before phase 3.4, home only): a bare JSON array of `{"id","type","size","settings"}` in
 *   display order. [decode] migrates it losslessly: order, sizes and settings are kept and
 *   positions are flowed, which is exactly how the old home page drew them.
 *
 * Unknown tile types are dropped, a footprint the type no longer allows is reset to its
 * default size, and the result is normalised for the surface's layout mode.
 */
object SurfaceCodec {
    const val VERSION = 2

    fun encode(items: List<SurfaceItem>): String = JSONObject()
        .put("v", VERSION)
        .put(
            "tiles",
            JSONArray().apply {
                items.forEach { item ->
                    put(
                        JSONObject()
                            .put("id", item.tile.id)
                            .put("type", item.tile.type.name)
                            .put("settings", JSONObject(item.tile.settings))
                            .put("col", item.rect.col)
                            .put("row", item.rect.row)
                            .put("cs", item.rect.colSpan)
                            .put("rs", item.rect.rowSpan)
                            .put("min", item.placement.minimised)
                            .put("z", item.placement.z),
                    )
                }
            },
        )
        .toString()

    /** Returns null when [json] is neither format, so the caller can fall back to defaults. */
    fun decode(json: String, spec: SurfaceSpec): List<SurfaceItem>? {
        val trimmed = json.trim()
        return when {
            trimmed.startsWith("[") -> decodeLegacy(trimmed, spec)
            trimmed.startsWith("{") -> decodeV2(trimmed, spec)
            else -> null
        }
    }

    private fun decodeLegacy(json: String, spec: SurfaceSpec): List<SurfaceItem>? {
        runCatching { JSONArray(json) }.getOrNull() ?: return null
        return SurfaceEngine.fromTiles(TileCodec.decode(json), spec)
    }

    private fun decodeV2(json: String, spec: SurfaceSpec): List<SurfaceItem>? {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return null
        val array = root.optJSONArray("tiles") ?: return null
        val items = (0 until array.length()).mapNotNull { i ->
            val obj = array.optJSONObject(i) ?: return@mapNotNull null
            val type = TileType.fromName(obj.optString("type")) ?: return@mapNotNull null
            val settingsJson = obj.optJSONObject("settings")
            val settings = settingsJson?.keys()?.asSequence()?.associateWith { settingsJson.optString(it) }.orEmpty()
            val cols = spec.grid.columns
            val colSpan = obj.optInt("cs", 1).coerceIn(1, cols)
            val rowSpan = obj.optInt("rs", 1).coerceAtLeast(1)
            val size = TileSize.entries.firstOrNull { it.cols == colSpan && it.rows == rowSpan }
                ?.takeIf { it in type.sizes && it.cols <= cols } ?: type.defaultSize
            val rect = GridRect(obj.optInt("col", 0).coerceIn(0, cols - size.cols), obj.optInt("row", 0).coerceAtLeast(0), size.cols, size.rows)
            val id = obj.optString("id").ifEmpty { UUID.randomUUID().toString().take(8) }
            SurfaceItem(
                TileConfig(id, type, size, settings),
                Placement(rect, minimised = obj.optBoolean("min", false), z = obj.optInt("z", i)),
            )
        }
        return SurfaceEngine.normalise(items, spec)
    }
}
