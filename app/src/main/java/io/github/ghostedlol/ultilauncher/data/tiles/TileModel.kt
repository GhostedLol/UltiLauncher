package io.github.ghostedlol.ultilauncher.data.tiles

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Tile footprints. Small is half width; the rest are full width. Heights are dp. */
enum class TileSize(val label: String, val fullWidth: Boolean, val heightDp: Int) {
    Small("Small", fullWidth = false, heightDp = 128),
    Wide("Wide", fullWidth = true, heightDp = 128),
    Medium("Medium", fullWidth = true, heightDp = 192),
    Large("Large", fullWidth = true, heightDp = 272),
}

/** Every kind of tile the home screen can show. */
enum class TileType(
    val label: String,
    val description: String,
    val sizes: List<TileSize>,
    val defaultSize: TileSize,
    val expandable: Boolean,
    val hasSettings: Boolean = false,
) {
    Claude("Claude", "Chat, projects and code, with a mini Claude", listOf(TileSize.Wide, TileSize.Medium, TileSize.Large), TileSize.Medium, expandable = true),
    Google("Google", "Calendar, Gmail, Drive and quick create", listOf(TileSize.Small, TileSize.Medium, TileSize.Large), TileSize.Large, expandable = true),
    Microsoft("Microsoft", "Outlook, Teams and Office apps", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = false),
    PcLink("PC link", "Your Windows PC: status, files, clipboard", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = true),
    Communication("Messages", "Latest messages from WhatsApp, Messages, Discord, Gmail…", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium, TileSize.Large), TileSize.Medium, expandable = true),
    Notifications("Notifications", "Everything waiting for you", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium, TileSize.Large), TileSize.Small, expandable = true),
    Video("Video", "YouTube, Netflix, Crunchyroll and more", listOf(TileSize.Small, TileSize.Wide), TileSize.Wide, expandable = false),
    NowPlaying("Now playing", "Music and video controls", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = false),
    Stocks("Stocks", "Prices for your watchlist", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium), TileSize.Wide, expandable = true, hasSettings = true),
    Web("Web tab", "One live browser tab, right on home", listOf(TileSize.Medium, TileSize.Large), TileSize.Large, expandable = true, hasSettings = true),
    Weather("Weather", "Local conditions and today's range", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = false),
    Notes("Notes", "A quick note pad", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium), TileSize.Small, expandable = false),
    AppFolder("App folder", "A group of apps you choose", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium), TileSize.Small, expandable = false, hasSettings = true),
    Device("Device", "Battery, power and storage", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = false, hasSettings = true),
    ;

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name }
    }
}

/** One tile on the home screen. [settings] holds per-tile options (URL, symbols, apps…). */
data class TileConfig(
    val id: String,
    val type: TileType,
    val size: TileSize,
    val settings: Map<String, String> = emptyMap(),
) {
    fun setting(key: String): String? = settings[key]

    companion object {
        fun new(type: TileType) = TileConfig(UUID.randomUUID().toString().take(8), type, type.defaultSize, TileDefaults.settings(type))
    }
}

object TileDefaults {
    const val URL = "url"
    const val SYMBOLS = "symbols"
    const val TITLE = "title"
    const val APPS = "apps"
    const val NOTE = "note"

    /** Device tile: charge rate (W) above which the amount is shown large in the accent colour. */
    const val CHARGE_THRESHOLD = "chargeThresholdW"

    fun settings(type: TileType): Map<String, String> = when (type) {
        TileType.Web -> mapOf(URL to "https://www.google.com")
        TileType.Stocks -> mapOf(SYMBOLS to "^GSPC,^IXIC,BTC-USD")
        TileType.AppFolder -> mapOf(TITLE to "Folder")
        TileType.Device -> mapOf(CHARGE_THRESHOLD to "15")
        else -> emptyMap()
    }

    /** First-run home: the mockup's tiles plus a messages hub. */
    val layout: List<TileConfig> = listOf(
        TileConfig("claude", TileType.Claude, TileSize.Medium),
        TileConfig("google", TileType.Google, TileSize.Large),
        TileConfig("microsoft", TileType.Microsoft, TileSize.Small),
        TileConfig("pc", TileType.PcLink, TileSize.Small),
        TileConfig("messages", TileType.Communication, TileSize.Medium),
        TileConfig("video", TileType.Video, TileSize.Wide),
        TileConfig("notifications", TileType.Notifications, TileSize.Small),
        TileConfig("playing", TileType.NowPlaying, TileSize.Small),
    )
}

/** JSON storage for the home layout. Unknown tile types are dropped, unknown sizes reset. */
object TileCodec {
    fun encode(tiles: List<TileConfig>): String = JSONArray().apply {
        tiles.forEach { tile ->
            put(
                JSONObject()
                    .put("id", tile.id)
                    .put("type", tile.type.name)
                    .put("size", tile.size.name)
                    .put("settings", JSONObject(tile.settings)),
            )
        }
    }.toString()

    fun decode(json: String): List<TileConfig> {
        val array = runCatching { JSONArray(json) }.getOrNull() ?: return TileDefaults.layout
        return (0 until array.length()).mapNotNull { i ->
            val obj = array.optJSONObject(i) ?: return@mapNotNull null
            val type = TileType.fromName(obj.optString("type")) ?: return@mapNotNull null
            val size = TileSize.entries.firstOrNull { it.name == obj.optString("size") }
                ?.takeIf { it in type.sizes } ?: type.defaultSize
            val settingsJson = obj.optJSONObject("settings")
            val settings = settingsJson?.keys()?.asSequence()?.associateWith { settingsJson.optString(it) }.orEmpty()
            TileConfig(obj.optString("id").ifEmpty { UUID.randomUUID().toString().take(8) }, type, size, settings)
        }
    }
}

/** Groups tiles into rows: full-width tiles alone, consecutive small tiles in pairs. */
fun tileRows(tiles: List<TileConfig>): List<List<TileConfig>> {
    val rows = mutableListOf<List<TileConfig>>()
    var pending: TileConfig? = null
    tiles.forEach { tile ->
        if (tile.size.fullWidth) {
            pending?.let { rows += listOf(it); pending = null }
            rows += listOf(tile)
        } else if (pending == null) {
            pending = tile
        } else {
            rows += listOf(pending!!, tile)
            pending = null
        }
    }
    pending?.let { rows += listOf(it) }
    return rows
}
