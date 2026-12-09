package io.github.ghostedlol.ultilauncher.ui.home.tiles

import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.device.DeviceStatus
import io.github.ghostedlol.ultilauncher.data.device.PowerMath
import io.github.ghostedlol.ultilauncher.data.stocks.Quote
import io.github.ghostedlol.ultilauncher.data.stocks.StocksRepository
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill
import io.github.ghostedlol.ultilauncher.ui.components.AppIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.components.Sparkline
import io.github.ghostedlol.ultilauncher.ui.components.Tile
import io.github.ghostedlol.ultilauncher.ui.components.TileHeader
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui

fun TileConfig.symbols() = StocksRepository.parseSymbols(setting(TileDefaults.SYMBOLS))

/** Watchlist from Yahoo Finance. Prices are delayed; a failed fetch says "unavailable". */
@Composable
fun StocksTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val symbols = config.symbols()
    Tile(modifier) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TileHeader("Stocks", LineIcons.CHART, LauncherColors.IconGreen, onClick = { actions.expand(config) }) {
                SettingsButton { actions.openTileSettings(config) }
            }
            if (symbols.isEmpty()) {
                AccentPill("Add symbols", onClick = { actions.openTileSettings(config) })
            } else if (config.size == TileSize.Small) {
                val symbol = symbols.first()
                StockBig(symbol, data.quotes[symbol], data.quotes.containsKey(symbol), Modifier.weight(1f))
            } else {
                val rows = if (config.size == TileSize.Wide) 2 else 4
                symbols.take(rows).forEach { symbol ->
                    StockRow(symbol, data.quotes[symbol], data.quotes.containsKey(symbol))
                }
            }
        }
    }
}

@Composable
fun SettingsButton(onClick: () -> Unit) {
    Box(
        Modifier.size(28.dp).clip(CircleShape).clickable(onClickLabel = "Tile settings", role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(LineIcons.SETTINGS, LauncherColors.TextMuted, size = 15.dp, strokeWidth = 1.6f, contentDescription = "Tile settings")
    }
}

@Composable
fun StockRow(symbol: String, quote: Quote?, loaded: Boolean, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val summary = when {
        !loaded -> "${quote?.name ?: symbol}, loading"
        quote == null -> "$symbol, unavailable"
        else -> "${quote.name}, ${price(quote.price)}, ${if (quote.change >= 0) "up" else "down"} ${percent(quote.changePercent).trimStart('+', '-')}"
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = 30.dp).semantics(mergeDescendants = true) { contentDescription = summary },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(quote?.name ?: symbol, style = type.ui(13.sp, weight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        when {
            !loaded -> Text("…", style = type.ui(13.sp, LauncherColors.Placeholder))
            quote == null -> Text("unavailable", style = type.ui(12.sp, LauncherColors.Placeholder))
            else -> {
                val color = if (quote.change >= 0) LauncherColors.Online else LauncherColors.Down
                Sparkline(quote.points, color, Modifier.width(56.dp).height(20.dp))
                Text(price(quote.price), style = type.ui(13.sp), modifier = Modifier.width(76.dp), maxLines = 1)
                Text(percent(quote.changePercent), style = type.ui(12.sp, color), modifier = Modifier.width(62.dp), maxLines = 1)
            }
        }
    }
}

@Composable
private fun StockBig(symbol: String, quote: Quote?, loaded: Boolean, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.Bottom) {
        Text(quote?.name ?: symbol, style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        when {
            !loaded -> Text("…", style = type.ui(18.sp, LauncherColors.Placeholder))
            quote == null -> Text("unavailable", style = type.ui(13.sp, LauncherColors.Placeholder))
            else -> {
                val color = if (quote.change >= 0) LauncherColors.Online else LauncherColors.Down
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(price(quote.price), style = type.ui(18.sp, weight = FontWeight.SemiBold), maxLines = 1)
                    Sparkline(quote.points, color, Modifier.weight(1f).height(22.dp))
                }
                Text(percent(quote.changePercent), style = type.ui(12.sp, color))
            }
        }
    }
}

/** Local weather from Open-Meteo, using the phone's coarse location. */
@Composable
fun WeatherTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val summary = (data.weather as? WeatherState.Ready)?.weather?.let { w ->
        val range = if (w.high != null && w.low != null) ", high ${w.high.toInt()}, low ${w.low.toInt()}" else ""
        "Weather, ${w.temperature.toInt()} degrees, ${w.description}$range"
    }
    Tile(
        modifier
            .clickable(onClickLabel = "Weather forecast", role = Role.Button) { actions.openUrl("https://www.google.com/search?q=weather") }
            .semantics { if (summary != null) contentDescription = summary },
    ) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            TileHeader("Weather", LineIcons.SUN, LauncherColors.IconYellow)
            Spacer(Modifier.weight(1f))
            when (val w = data.weather) {
                WeatherState.NeedsPermission -> Text(
                    "Allow approximate location for local weather",
                    style = type.ui(12.sp, LauncherColors.Accent),
                    modifier = Modifier.clickable(role = Role.Button, onClick = actions.requestLocation),
                )
                WeatherState.Loading -> Text("Loading…", style = type.ui(13.sp, LauncherColors.Placeholder))
                WeatherState.Unavailable -> Text(
                    "Weather unavailable · Retry",
                    style = type.ui(12.sp, LauncherColors.TextMuted),
                    modifier = Modifier.clickable(role = Role.Button, onClick = actions.refreshWeather),
                )
                is WeatherState.Ready -> Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${w.weather.temperature.toInt()}°", style = type.serif(38.sp, lineHeight = 40.sp))
                    Column(Modifier.padding(bottom = 4.dp)) {
                        Text(w.weather.description, style = type.ui(12.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val high = w.weather.high?.toInt()
                        val low = w.weather.low?.toInt()
                        if (high != null && low != null) Text("H $high° · L $low°", style = type.ui(11.sp, LauncherColors.TextMuted))
                    }
                }
            }
        }
    }
}

/** A plain note, saved as you type. */
@Composable
fun NotesTile(config: TileConfig, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    var text by remember(config.id) { mutableStateOf(config.setting(TileDefaults.NOTE).orEmpty()) }
    Tile(modifier) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TileHeader("Notes", LineIcons.PENCIL, LauncherColors.IconOrange)
            Box(Modifier.fillMaxWidth().weight(1f)) {
                if (text.isEmpty()) Text("Write something…", style = type.ui(13.sp, LauncherColors.Placeholder))
                BasicTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        actions.setTileSetting(config, TileDefaults.NOTE, it)
                    },
                    textStyle = type.ui(13.sp),
                    cursorBrush = SolidColor(LauncherColors.Accent),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxSize().semantics { contentDescription = "Note" },
                )
            }
        }
    }
}

fun TileConfig.folderKeys(): List<String> = setting(TileDefaults.APPS)?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

/** A group of apps you pick. */
@Composable
fun AppFolderTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val keys = config.folderKeys()
    val apps: List<AppEntry> = remember(keys, data.apps) { keys.mapNotNull { k -> data.apps.firstOrNull { it.key == k } } }
    val perRow = if (config.size == TileSize.Small) 3 else 6
    val maxRows = if (config.size == TileSize.Medium) 2 else 1
    Tile(modifier) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TileHeader(config.setting(TileDefaults.TITLE)?.ifBlank { null } ?: "Folder", LineIcons.FOLDER, LauncherColors.Accent) {
                SettingsButton { actions.openTileSettings(config) }
            }
            if (apps.isEmpty()) {
                AccentPill("Choose apps", onClick = { actions.openTileSettings(config) })
            } else {
                apps.take(perRow * maxRows).chunked(perRow).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { app ->
                            AppIcon(app, Modifier.clickable(onClickLabel = "Open ${app.label}", role = Role.Button) { actions.launch(app) }, size = 40.dp, showBadge = true)
                        }
                    }
                }
            }
        }
    }
}

/** What the Device tile's lines say, derived from the status (pure, so it is unit-tested). */
data class DeviceTileText(
    /** "18 W" while charging, "3.2 W" while on battery, null when the phone reports no power. */
    val power: String?,
    val powerProminent: Boolean,
    /** "Charging", "Charged" or "Battery". */
    val state: String,
    /** "AC · Fast · 42m to full"; null when there is nothing honest to say. */
    val detail: String?,
    val storage: String?,
)

fun deviceTileText(device: DeviceStatus, thresholdWatts: Double): DeviceTileText {
    val watts = device.powerWatts
    val charging = device.charging && !device.full
    val detail = when {
        device.full -> device.chargerType?.label
        device.charging -> listOfNotNull(
            device.chargerType?.label,
            PowerMath.speedLabel(watts),
            PowerMath.formatDuration(device.timeToFullMs)?.let { "$it to full" },
        ).joinToString(" · ").ifEmpty { null }
        else -> null
    }
    return DeviceTileText(
        power = watts?.let { PowerMath.formatWatts(it) },
        powerProminent = charging && PowerMath.isProminent(watts, thresholdWatts),
        state = if (device.full) "Charged" else if (device.charging) "Charging" else "Battery",
        detail = detail,
        storage = if (device.storageTotalBytes > 0) "${bytes(device.storageFreeBytes)} free of ${bytes(device.storageTotalBytes)}" else null,
    )
}

/**
 * Battery, power draw / charge rate and storage. Same 14dp padding as the other tiles; the 4dp bar sits at a
 * fixed distance from the bottom edge (a reserved line below it), so it never moves with the text.
 */
@Composable
fun DeviceTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val device = data.device
    val wide = config.size == TileSize.Wide
    val threshold = PowerMath.parseThreshold(config.setting(TileDefaults.CHARGE_THRESHOLD))
    val text = device?.let { deviceTileText(it, threshold) }
    val summary = if (device == null || text == null) "Device, loading" else {
        listOfNotNull("Device, battery ${device.batteryPercent} percent", text.state, text.power, text.detail, text.storage).joinToString(", ")
    }
    Tile(modifier.semantics(mergeDescendants = true) { contentDescription = summary }) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            TileHeader("Device", LineIcons.BATTERY, LauncherColors.Online) {
                if (wide && text?.storage != null) {
                    Text(text.storage, style = type.ui(11.sp, LauncherColors.TextMuted), maxLines = 1)
                }
                SettingsButton { actions.openTileSettings(config) }
            }
            Spacer(Modifier.weight(1f))
            if (device == null || text == null) {
                Text("Loading…", style = type.ui(13.sp, LauncherColors.Placeholder))
            } else {
                Row(Modifier.fillMaxWidth().heightIn(min = 34.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${device.batteryPercent}%", style = type.serif(30.sp, lineHeight = 32.sp))
                    val showsRate = text.power != null && device.charging && !device.full
                    // Small tiles have no room for both the label and the rate.
                    if (wide || !showsRate) {
                        Text(text.state, style = type.ui(12.sp, LauncherColors.TextMuted), modifier = Modifier.padding(bottom = 4.dp), maxLines = 1)
                    }
                    if (showsRate && text.power != null) {
                        Spacer(Modifier.weight(1f))
                        if (text.powerProminent) {
                            Text(text.power, style = type.ui(22.sp, LauncherColors.Accent, FontWeight.SemiBold), modifier = Modifier.padding(bottom = 2.dp), maxLines = 1)
                        } else {
                            Text(text.power, style = type.ui(13.sp, LauncherColors.TextMuted), modifier = Modifier.padding(bottom = 4.dp), maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Bar(device.batteryPercent / 100f, if (device.batteryPercent <= 15 && !device.charging) LauncherColors.Down else LauncherColors.Online)
                Spacer(Modifier.height(6.dp))
                // Fixed slot so the bar stays put whether or not this line has anything to say.
                Box(Modifier.fillMaxWidth().height(14.dp), contentAlignment = Alignment.CenterStart) {
                    val line = text.detail
                        ?: text.power?.takeIf { !device.charging }?.let { "Using $it" }
                        ?: text.storage?.takeIf { !wide }
                    if (line != null) Text(line, style = type.ui(11.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Bar(fraction: Float, color: androidx.compose.ui.graphics.Color) {
    Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(LauncherColors.Input)) {
        Box(Modifier.fillMaxWidth(fraction.coerceIn(0f, 1f)).fillMaxHeight().clip(RoundedCornerShape(2.dp)).background(color))
    }
}
