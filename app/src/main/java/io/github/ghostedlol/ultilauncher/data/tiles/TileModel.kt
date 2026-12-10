package io.github.ghostedlol.ultilauncher.data.tiles

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Tile footprints on the 4-column surface grid ([io.github.ghostedlol.ultilauncher.data.surface.GridSpec]):
 * [cols] × [rows] cells. Small is half width; Wide, Medium and Large are full width.
 * [Toggle] and [Bar] are the one-row shapes used by the shade.
 */
enum class TileSize(val label: String, val cols: Int, val rows: Int) {
    Small("Small", cols = 2, rows = 2),
    Wide("Wide", cols = 4, rows = 2),
    Medium("Medium", cols = 4, rows = 3),
    Large("Large", cols = 4, rows = 4),
    Toggle("Toggle", cols = 2, rows = 1),
    Bar("Bar", cols = 4, rows = 1),

    /** One cell: the shade's icon-only toggles. */
    Mini("Mini", cols = 1, rows = 1),
    ;

    val fullWidth: Boolean get() = cols >= 4

    /** Height on the home grid, dp. */
    val heightDp: Int get() = io.github.ghostedlol.ultilauncher.data.surface.GridSpec.Default.heightDp(rows)

    companion object {
        /** The size whose footprint is exactly [cols] × [rows], else the closest layout (width first, then height). */
        fun fromFootprint(cols: Int, rows: Int): TileSize =
            entries.firstOrNull { it.cols == cols && it.rows == rows }
                ?: entries.minBy { Math.abs(it.cols - cols) * 20 + Math.abs(it.rows - rows) * 3 + (if (it.fullWidth != (cols >= 3)) 40 else 0) }

        /**
         * The layout a tile of [type] draws with when it is [cols] × [rows] cells. Any footprint is
         * allowed; the tile content picks the nearest of its own layouts.
         */
        fun drawingSize(type: TileType, cols: Int, rows: Int): TileSize {
            val exact = type.sizes.firstOrNull { it.cols == cols && it.rows == rows }
            if (exact != null) return exact
            return type.sizes.minByOrNull { Math.abs(it.cols - cols) * 20 + Math.abs(it.rows - rows) * 3 + (if (it.fullWidth != (cols >= 3)) 40 else 0) }
                ?: fromFootprint(cols, rows)
        }
    }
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
    Microsoft("Microsoft", "Outlook, Teams and Office apps", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = false, hasSettings = true),
    PcLink("PC link", "Your Windows PC: status, files, clipboard", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = true),
    Communication("Messages", "Latest messages from WhatsApp, Messages, Discord, Gmail…", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium, TileSize.Large), TileSize.Medium, expandable = true),
    Notifications("Notifications", "Everything waiting for you", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium, TileSize.Large), TileSize.Small, expandable = true),
    Video("Video", "YouTube, Netflix, Crunchyroll and more", listOf(TileSize.Small, TileSize.Wide), TileSize.Wide, expandable = false, hasSettings = true),
    NowPlaying("Now playing", "Music and video controls, with a full player", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = true),
    Stocks("Stocks", "Prices for your watchlist", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium), TileSize.Wide, expandable = true, hasSettings = true),
    Web("Web tab", "One live browser tab, right on home", listOf(TileSize.Medium, TileSize.Large), TileSize.Large, expandable = true, hasSettings = true),
    Weather("Weather", "Local conditions and today's range", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = false),
    Notes("Notes", "A quick note pad", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium), TileSize.Small, expandable = false),
    AppFolder("App folder", "A group of apps you choose", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium), TileSize.Small, expandable = false, hasSettings = true),
    Device("Device", "Battery, power and storage", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = false, hasSettings = true),

    // Shade tiles (phase 3.4). They can live on any surface.
    Toggle("Quick toggle", "Wi-Fi, Bluetooth, torch, hotspot, location, sound, Do Not Disturb, rotate and more", listOf(TileSize.Mini, TileSize.Toggle, TileSize.Small), TileSize.Mini, expandable = false, hasSettings = true),
    Brightness("Brightness", "Screen brightness slider", listOf(TileSize.Bar), TileSize.Bar, expandable = false),
    ClaudeBar("Claude bar", "Ask Claude in one line, with a screenshot button", listOf(TileSize.Bar, TileSize.Wide), TileSize.Bar, expandable = false),
    LauncherOptions("Launcher options", "Edit tiles, theme and all options", listOf(TileSize.Bar, TileSize.Wide, TileSize.Medium), TileSize.Bar, expandable = false),
    NotificationList("Notification list", "The latest notifications, with Clear all", listOf(TileSize.Medium, TileSize.Large), TileSize.Large, expandable = false),

    // More tiles for everyday use. They can live on any surface.
    Clock("Clock", "Time, date and your next alarm", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = false),
    Timer("Timer", "One-tap timers in the Clock app", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = false),
    Photos("Photos", "Your newest photos and screenshots", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium), TileSize.Wide, expandable = false),
    People("People", "The latest message from each person", listOf(TileSize.Wide, TileSize.Medium, TileSize.Large), TileSize.Medium, expandable = false),
    RecentApps("Recent apps", "The apps you used last", listOf(TileSize.Small, TileSize.Wide), TileSize.Wide, expandable = false),
    Dock("Dock", "Apps you choose, laid out like Recent", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium), TileSize.Wide, expandable = false, hasSettings = true),
    PcApps("PC apps", "Open programs on your PC", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium), TileSize.Wide, expandable = false, hasSettings = true),
    AndroidSettings("Android settings", "Wi-Fi, Bluetooth, display, battery and more", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium), TileSize.Wide, expandable = false),
    Countdown("Countdown", "Days until a date you choose", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = false, hasSettings = true),
    Continue("Continue", "Pick up open apps, tabs and music", listOf(TileSize.Wide, TileSize.Medium), TileSize.Wide, expandable = false),
    PcRemote("PC remote", "Touchpad, files and apps on your PC", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = false),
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
    /** The PC programs on a PC apps tile: one "id\tname" per line. */
    const val PC_APPS = "pcApps"
    const val NOTE = "note"

    /** "1" when the tile grows and shrinks to fit what it has to show. */
    const val AUTO = "auto"

    /** Video and Microsoft tiles: packages (one per line, in order) shown as shortcuts; empty means the automatic list. */
    const val SHORTCUTS = "shortcuts"

    /** Messages tile: packages (one per line) whose messages and shortcuts it shows; empty means the default chat apps. */
    const val MSG_APPS = "msgApps"

    /** Exact footprint carried on plain tile lists (see SurfaceItem.tileForDrawing). */
    const val COLS = "_cols"
    const val ROWS = "_rows"

    /** Device tile: charge rate (W) above which the amount is shown large in the accent colour. */
    const val CHARGE_THRESHOLD = "chargeThresholdW"
    /** Workspace tiles: ids of other workspace tiles this one also opens (comma separated). */
    const val RELATED = "related"

    /** Quick toggle kind: see QuickKind.key (internet, bluetooth, flashlight, hotspot, …). */
    const val KIND = "kind"

    /** Countdown target, ISO date (2026-12-25). */
    const val DATE = "date"

    fun settings(type: TileType): Map<String, String> = when (type) {
        TileType.Web -> mapOf(URL to "https://www.google.com")
        TileType.Stocks -> mapOf(SYMBOLS to "^GSPC,^IXIC,BTC-USD")
        TileType.AppFolder -> mapOf(TITLE to "Folder")
        TileType.Device -> mapOf(CHARGE_THRESHOLD to "15")
        TileType.Toggle -> mapOf(KIND to "internet")
        TileType.Countdown -> mapOf(TITLE to "Holiday", DATE to java.time.LocalDate.now().plusDays(30).toString())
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
