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
    ;

    val fullWidth: Boolean get() = cols >= 4

    /** Height on the home grid, dp. */
    val heightDp: Int get() = io.github.ghostedlol.ultilauncher.data.surface.GridSpec.Default.heightDp(rows)

    companion object {
        /** The size whose footprint is exactly [cols] × [rows], else the closest by area. */
        fun fromFootprint(cols: Int, rows: Int): TileSize =
            entries.firstOrNull { it.cols == cols && it.rows == rows }
                ?: entries.minBy { Math.abs(it.cols * it.rows - cols * rows) * 10 + Math.abs(it.cols - cols) }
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
    Claude("Claude", "Open Claude, or start remote control on your PC", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium), TileSize.Wide, expandable = false),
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

    // Shade tiles (phase 3.4). They can live on any surface.
    Toggle("Quick toggle", "Any Android shade toggle: internet, Bluetooth, data, airplane, location, dark theme…", listOf(TileSize.Toggle, TileSize.Small), TileSize.Toggle, expandable = false, hasSettings = true),
    Brightness("Brightness", "Screen brightness slider", listOf(TileSize.Bar), TileSize.Bar, expandable = false),
    ClaudeBar("Claude bar", "Ask Claude, screenshot, summarise, code task", listOf(TileSize.Wide, TileSize.Medium), TileSize.Wide, expandable = false),
    LauncherOptions("Launcher options", "Edit home, theme and all options", listOf(TileSize.Wide, TileSize.Medium), TileSize.Medium, expandable = false),
    NotificationList("Notification list", "Notifications with a Claude summary on top", listOf(TileSize.Medium, TileSize.Large), TileSize.Large, expandable = false),

    // More tiles for everyday use. They can live on any surface.
    Clock("Clock", "Time, date and your next alarm", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = false),
    Timer("Timer", "One-tap timers in the Clock app", listOf(TileSize.Small, TileSize.Wide), TileSize.Small, expandable = false),
    Photos("Photos", "Your newest photos and screenshots", listOf(TileSize.Small, TileSize.Wide, TileSize.Medium), TileSize.Wide, expandable = false),
    People("People", "The latest message from each person", listOf(TileSize.Wide, TileSize.Medium, TileSize.Large), TileSize.Medium, expandable = false),
    RecentApps("Recent apps", "The apps you used last", listOf(TileSize.Small, TileSize.Wide), TileSize.Wide, expandable = false),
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
        fun new(type: TileType, settings: Map<String, String> = emptyMap()) =
            TileConfig(UUID.randomUUID().toString().take(8), type, type.defaultSize, TileDefaults.settings(type) + settings)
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
    /** Workspace tiles: ids of other workspace tiles this one also opens (comma separated). */
    const val RELATED = "related"

    /** Quick toggle kind: internet, bluetooth, flashlight, dnd, rotate or battery. */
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
        TileConfig("claude", TileType.Claude, TileSize.Wide),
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

/** How the Add-tile sheet groups tile types. Retired types are left out and can't be added. */
object TileCatalog {
    /** Kept so saved layouts still load, but no longer offered (their job moved elsewhere). */
    val retired = setOf(TileType.ClaudeBar, TileType.LauncherOptions, TileType.NotificationList)

    val groups: List<Pair<String, List<TileType>>> = listOf(
        "Everyday" to listOf(TileType.Clock, TileType.Weather, TileType.Device, TileType.Timer, TileType.Countdown, TileType.Notes),
        "Messages and people" to listOf(TileType.Communication, TileType.People, TileType.Notifications),
        "Apps" to listOf(TileType.AppFolder, TileType.RecentApps, TileType.Continue, TileType.AndroidSettings, TileType.Google, TileType.Microsoft),
        "Media" to listOf(TileType.NowPlaying, TileType.Video, TileType.Photos),
        "Web and info" to listOf(TileType.Web, TileType.Stocks),
        "PC and Claude" to listOf(TileType.PcLink, TileType.PcRemote, TileType.Claude),
        "Shade" to listOf(TileType.Brightness, TileType.Toggle),
    )
}
