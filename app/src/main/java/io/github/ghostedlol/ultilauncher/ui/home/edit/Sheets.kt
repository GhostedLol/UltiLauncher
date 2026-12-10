package io.github.ghostedlol.ultilauncher.ui.home.edit

import io.github.ghostedlol.ultilauncher.ui.home.tiles.pcApps
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import io.github.ghostedlol.ultilauncher.data.surface.MAX_TILE_ROWS
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.apps.AppCategory
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.quick.QuickKind
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill
import io.github.ghostedlol.ultilauncher.ui.components.AppIcon
import io.github.ghostedlol.ultilauncher.ui.components.IconChip
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.home.tiles.folderKeys
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeIcons
import io.github.ghostedlol.ultilauncher.ui.home.tiles.shortcutPackages
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** Icon and colour for each tile type, used in the add-tile list. */
fun TileType.look(): Pair<String, Color> = when (this) {
    TileType.Claude -> LineIcons.CHAT to LauncherColors.IconPurple
    TileType.Google -> LineIcons.SEARCH to LauncherColors.IconBlue
    TileType.Microsoft -> LineIcons.GRID to LauncherColors.IconBlue
    TileType.PcLink -> LineIcons.MONITOR to LauncherColors.IconPurple
    TileType.Communication -> LineIcons.CHAT to LauncherColors.IconTeal
    TileType.Notifications -> LineIcons.BELL to LauncherColors.IconYellow
    TileType.Video -> LineIcons.TV to LauncherColors.IconRed
    TileType.NowPlaying -> LineIcons.MUSIC to LauncherColors.IconPink
    TileType.Stocks -> LineIcons.CHART to LauncherColors.IconGreen
    TileType.Web -> LineIcons.GLOBE to LauncherColors.IconBlue
    TileType.Weather -> LineIcons.SUN to LauncherColors.IconYellow
    TileType.Notes -> LineIcons.PENCIL to LauncherColors.IconOrange
    TileType.AppFolder -> LineIcons.FOLDER to LauncherColors.IconPurple
    TileType.Dock -> LineIcons.GRID to LauncherColors.IconBlue
    TileType.PcApps -> LineIcons.GRID to LauncherColors.IconTeal
    TileType.Device -> LineIcons.BATTERY to LauncherColors.Online
    TileType.Toggle -> ShadeIcons.WIFI to LauncherColors.IconBlue
    TileType.Brightness -> ShadeIcons.BRIGHTNESS to LauncherColors.IconYellow
    TileType.ClaudeBar -> LineIcons.CHAT to LauncherColors.IconPurple
    TileType.LauncherOptions -> LineIcons.SETTINGS to LauncherColors.IconLightStatic
    TileType.NotificationList -> LineIcons.BELL to LauncherColors.IconYellow
    TileType.Clock -> LineIcons.CLOCK to LauncherColors.IconBlue
    TileType.Timer -> LineIcons.CLOCK to LauncherColors.IconOrange
    TileType.Photos -> LineIcons.CAMERA to LauncherColors.IconYellow
    TileType.People -> LineIcons.PEOPLE to LauncherColors.IconPink
    TileType.RecentApps -> LineIcons.GRID to LauncherColors.IconPurple
    TileType.AndroidSettings -> LineIcons.SETTINGS to LauncherColors.IconLightStatic
    TileType.Countdown -> LineIcons.EVENT to LauncherColors.IconGreen
    TileType.Continue -> LineIcons.ARROW_RIGHT to LauncherColors.IconTeal
    TileType.PcRemote -> LineIcons.MONITOR to LauncherColors.IconPurple
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Sheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LauncherColors.Tile,
        contentColor = LauncherColors.Text,
    ) {
        content()
    }
}

@Composable
internal fun SheetTitle(text: String) {
    Text(
        text,
        style = LauncherTheme.type.serif(22.sp),
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp).semantics { heading() },
    )
}

/** Every tile type with a one-line description; tap to add it to the bottom of home. */
@Composable
fun AddTileSheet(onAdd: (TileType) -> Unit, onDismiss: () -> Unit, title: String = "Add a tile") {
    val type = LauncherTheme.type
    Sheet(onDismiss) {
        SheetTitle(title)
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp)) {
            items(TileType.entries) { t ->
                val (icon, color) = t.look()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(LauncherShapes.Input)
                        .clickable(onClickLabel = "Add ${t.label}", role = Role.Button) { onAdd(t) }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    IconChip(icon, color, size = 40.dp, iconSize = 20.dp)
                    Column(Modifier.weight(1f)) {
                        Text(t.label, style = type.ui(15.sp, weight = FontWeight.Medium))
                        Text(t.description, style = type.ui(12.sp, LauncherColors.TextMuted))
                    }
                    LineIcon(LineIcons.PLUS, LauncherColors.Accent, size = 18.dp)
                }
            }
        }
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, label: String, keyboard: KeyboardOptions = KeyboardOptions.Default) {
    val type = LauncherTheme.type
    Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
        Text(label, style = type.ui(12.sp, LauncherColors.TextMuted), modifier = Modifier.padding(bottom = 6.dp))
        Box(
            Modifier.fillMaxWidth().height(48.dp).clip(LauncherShapes.Input).background(LauncherColors.Input)
                .border(1.dp, LauncherColors.InputBorder, LauncherShapes.Input).padding(horizontal = 14.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = type.ui(15.sp),
                cursorBrush = SolidColor(LauncherColors.Accent),
                keyboardOptions = keyboard,
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
    }
}

/** Settings for tiles that have them: web address, stock symbols, folder name and apps. */
@Composable
fun TileSettingsSheet(
    tile: TileConfig,
    apps: List<AppEntry>,
    onSave: (Map<String, String>) -> Unit,
    onDismiss: () -> Unit,
    onSize: (cols: Int, rows: Int) -> Unit = { _, _ -> },
    onAuto: (Boolean) -> Unit = {},
    maxCols: Int = 4,
) {
    val type = LauncherTheme.type
    Sheet(onDismiss) {
        SheetTitle("${tile.type.label} settings")
        TileSizeControls(tile, maxCols, onSize, onAuto)
        when (tile.type) {
            TileType.Web -> {
                var url by remember { mutableStateOf(tile.setting(TileDefaults.URL).orEmpty()) }
                Field(url, { url = it }, "Page address", KeyboardOptions(keyboardType = KeyboardType.Uri))
                SaveRow { onSave(mapOf(TileDefaults.URL to url.trim())) }
            }
            TileType.Stocks -> {
                var symbols by remember { mutableStateOf(tile.setting(TileDefaults.SYMBOLS).orEmpty()) }
                Field(symbols, { symbols = it }, "Symbols, comma separated (AAPL, ^GSPC, BTC-USD)", KeyboardOptions(capitalization = KeyboardCapitalization.Characters))
                SaveRow { onSave(mapOf(TileDefaults.SYMBOLS to symbols)) }
            }
            TileType.Device -> {
                var threshold by remember { mutableStateOf(tile.setting(TileDefaults.CHARGE_THRESHOLD) ?: "15") }
                Field(threshold, { threshold = it }, "Show charge rate large above (watts, default 15)", KeyboardOptions(keyboardType = KeyboardType.Decimal))
                SaveRow { onSave(mapOf(TileDefaults.CHARGE_THRESHOLD to threshold.trim())) }
            }
            TileType.Dock -> {
                var chosen by remember { mutableStateOf(tile.folderKeys()) }
                Text(
                    "Apps · ${chosen.size} chosen",
                    style = type.ui(12.sp, LauncherColors.TextMuted),
                    modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp),
                )
                AppPickerList(apps, chosen) { chosen = it }
                SaveRow { onSave(mapOf(TileDefaults.APPS to chosen.joinToString("\n"))) }
            }
            TileType.PcApps -> PcAppPicker(tile, onSave)
            TileType.AppFolder -> {
                var title by remember { mutableStateOf(tile.setting(TileDefaults.TITLE).orEmpty()) }
                var chosen by remember { mutableStateOf(tile.folderKeys()) }
                Field(title, { title = it }, "Name", KeyboardOptions(capitalization = KeyboardCapitalization.Words))
                Text(
                    "Apps · ${chosen.size} chosen",
                    style = type.ui(12.sp, LauncherColors.TextMuted),
                    modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp),
                )
                AppPickerList(apps, chosen) { chosen = it }
                SaveRow { onSave(mapOf(TileDefaults.TITLE to title.trim(), TileDefaults.APPS to chosen.joinToString("\n"))) }
            }
            TileType.Communication -> {
                val chat = io.github.ghostedlol.ultilauncher.notifications.MessagingApps.packages + io.github.ghostedlol.ultilauncher.notifications.MessagingApps.shortcuts
                var chosen by remember { mutableStateOf(tile.setting(TileDefaults.MSG_APPS).orEmpty().split('\n').filter { it.isNotBlank() }.toSet()) }
                // Chat apps first, then everything else, so the usual ones are easy to find.
                val sorted = remember(apps) { apps.sortedWith(compareByDescending<AppEntry> { it.packageName in chat }.thenBy { it.label.lowercase() }) }
                Text(
                    if (chosen.isEmpty()) "Message apps · automatic (your favourite chat apps)" else "Message apps · ${chosen.size} chosen",
                    style = type.ui(12.sp, LauncherColors.TextMuted),
                    modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp),
                )
                AppPickerList(sorted, chosen.map { key -> apps.firstOrNull { it.packageName == key }?.key ?: key }) { keys ->
                    chosen = keys.mapNotNull { key -> apps.firstOrNull { it.key == key }?.packageName }.toSet()
                }
                SaveRow { onSave(mapOf(TileDefaults.MSG_APPS to chosen.joinToString("\n"))) }
            }
            TileType.Video, TileType.Microsoft -> {
                val preferred = if (tile.type == TileType.Video) io.github.ghostedlol.ultilauncher.ui.home.tiles.videoPackages else microsoftPackages
                var chosen by remember { mutableStateOf(tile.shortcutPackages()) }
                val sorted = remember(apps) { apps.sortedWith(compareByDescending<AppEntry> { it.packageName in preferred }.thenBy { it.label.lowercase() }) }
                Text(
                    if (chosen.isEmpty()) "Shortcuts · automatic" else "Shortcuts · ${chosen.size} chosen, shown in the order you tap them",
                    style = type.ui(12.sp, LauncherColors.TextMuted),
                    modifier = Modifier.padding(start = 20.dp, top = 10.dp, bottom = 4.dp),
                )
                AppPickerList(sorted, chosen.map { pkg -> apps.firstOrNull { it.packageName == pkg }?.key ?: pkg }) { keys ->
                    chosen = keys.mapNotNull { key -> apps.firstOrNull { it.key == key }?.packageName }
                }
                SaveRow { onSave(mapOf(TileDefaults.SHORTCUTS to chosen.joinToString("\n"))) }
            }
            TileType.Countdown -> {
                var title by remember { mutableStateOf(tile.setting(TileDefaults.TITLE).orEmpty()) }
                var date by remember { mutableStateOf(tile.setting(TileDefaults.DATE).orEmpty()) }
                Field(title, { title = it }, "What are you counting down to?", KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                Field(date, { date = it }, "Date (YYYY-MM-DD)", KeyboardOptions(keyboardType = KeyboardType.Number))
                val valid = runCatching { java.time.LocalDate.parse(date.trim()) }.isSuccess
                if (!valid) {
                    Text("Use a date like 2026-12-25", style = type.ui(12.sp, LauncherColors.Down), modifier = Modifier.padding(start = 20.dp, top = 6.dp))
                }
                SaveRow { if (valid) onSave(mapOf(TileDefaults.TITLE to title.trim(), TileDefaults.DATE to date.trim())) }
            }
            TileType.Toggle -> {
                var kind by remember { mutableStateOf(QuickKind.fromKey(tile.setting(TileDefaults.KIND))) }
                Column(Modifier.padding(horizontal = 12.dp)) {
                    QuickKind.entries.forEach { k ->
                        CategoryRow(k.label, ShadeIcons.forKind(k), LauncherColors.IconLight, selected = k == kind) { kind = k }
                    }
                }
                SaveRow { onSave(mapOf(TileDefaults.KIND to kind.key)) }
            }
            else -> Spacer(Modifier.height(24.dp))
        }
    }
}

private val microsoftPackages = listOf(
    io.github.ghostedlol.ultilauncher.system.Packages.OUTLOOK, io.github.ghostedlol.ultilauncher.system.Packages.TEAMS,
    io.github.ghostedlol.ultilauncher.system.Packages.WORD, io.github.ghostedlol.ultilauncher.system.Packages.EXCEL,
    "com.microsoft.office.powerpoint", io.github.ghostedlol.ultilauncher.system.Packages.ONEDRIVE, "com.microsoft.office.onenote",
)

/** Scrolling checklist of apps; [chosen] and the result hold app keys. */
@Composable
private fun AppPickerList(apps: List<AppEntry>, chosen: List<String>, onChange: (List<String>) -> Unit) {
    val type = LauncherTheme.type
    LazyColumn(Modifier.heightIn(max = 380.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
                    items(apps, key = { it.key }) { app ->
                        val selected = app.key in chosen
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(LauncherShapes.Input)
                                .semantics { toggleableState = ToggleableState(selected) }
                                .clickable(role = Role.Checkbox) { onChange(if (selected) chosen - app.key else chosen + app.key) }
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            AppIcon(app, size = 36.dp)
                            Text(app.label, style = type.ui(14.sp), modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Box(
                                Modifier.size(22.dp).clip(CircleShape)
                                    .background(if (selected) LauncherColors.Accent else Color.Transparent)
                                    .border(1.5.dp, if (selected) LauncherColors.Accent else LauncherColors.InputBorder, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (selected) LineIcon(LineIcons.CHECK, LauncherColors.OnAccent, size = 14.dp, strokeWidth = 2.4f)
                            }
                        }
                    }
                }
}

/** Width, height (any size in grid cells) and auto size, applied as soon as they are changed. */
@Composable
private fun TileSizeControls(tile: TileConfig, maxCols: Int, onSize: (Int, Int) -> Unit, onAuto: (Boolean) -> Unit) {
    val type = LauncherTheme.type
    var cols by remember(tile.id) { mutableStateOf((tile.setting(TileDefaults.COLS)?.toIntOrNull() ?: tile.size.cols).coerceIn(1, maxCols)) }
    var rows by remember(tile.id) { mutableStateOf((tile.setting(TileDefaults.ROWS)?.toIntOrNull() ?: tile.size.rows).coerceIn(1, MAX_TILE_ROWS)) }
    var auto by remember(tile.id) { mutableStateOf(tile.setting(TileDefaults.AUTO) == "1") }
    Column(Modifier.padding(horizontal = 20.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Size", style = type.ui(12.sp, LauncherColors.TextMuted))
        Stepper("Width", if (auto) "Auto" else "$cols", !auto && cols > 1, !auto && cols < maxCols, { cols--; onSize(cols, rows) }, { cols++; onSize(cols, rows) })
        Stepper("Height", if (auto) "Auto" else "$rows", !auto && rows > 1, !auto && rows < MAX_TILE_ROWS, { rows--; onSize(cols, rows) }, { rows++; onSize(cols, rows) })
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Fit to content (auto width and height)", style = type.ui(14.sp), modifier = Modifier.weight(1f))
            androidx.compose.material3.Switch(checked = auto, onCheckedChange = { auto = it; onAuto(it) })
        }
    }
}

@Composable
private fun Stepper(label: String, value: String, canDec: Boolean, canInc: Boolean, onDec: () -> Unit, onInc: () -> Unit) {
    val type = LauncherTheme.type
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(label, style = type.ui(14.sp), modifier = Modifier.weight(1f))
        StepButton("−", canDec, onDec)
        Text(value, style = type.ui(14.sp), modifier = Modifier.width(40.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        StepButton("+", canInc, onInc)
    }
}

@Composable
private fun StepButton(text: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(LauncherColors.InputBorder.copy(alpha = if (enabled) 0.6f else 0.2f))
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = if (text == "+") "Increase" else "Decrease", onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = LauncherTheme.type.ui(18.sp, if (enabled) LauncherColors.Text else LauncherColors.TextMuted))
    }
}

@Composable
internal fun SaveRow(onSave: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 32.dp), horizontalArrangement = Arrangement.End) {
        AccentPill("Save", onClick = onSave)
    }
}

/** "Move to category…": pick a drawer group, or Automatic to undo. */
@Composable
fun CategorySheet(app: AppEntry, onPick: (AppCategory?) -> Unit, onDismiss: () -> Unit) {
    Sheet(onDismiss) {
        SheetTitle("Move ${app.label} to…")
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp)) {
            item {
                CategoryRow("Automatic", LineIcons.REFRESH, LauncherColors.TextMuted, selected = false) { onPick(null) }
            }
            items(io.github.ghostedlol.ultilauncher.data.apps.assignableCategories) { c ->
                val (icon, color) = c.look()
                CategoryRow(c.label, icon, color, selected = c == app.category) { onPick(c) }
            }
        }
    }
}

@Composable
private fun CategoryRow(label: String, icon: String, color: Color, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (selected) LauncherColors.Accent.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconChip(icon, color, size = 32.dp, iconSize = 16.dp)
        Text(label, style = LauncherTheme.type.ui(15.sp), modifier = Modifier.weight(1f))
        if (selected) LineIcon(LineIcons.CHECK, LauncherColors.Accent, size = 16.dp)
    }
}

/** Icon and colour for each drawer category. */
fun AppCategory.look(): Pair<String, Color> = when (this) {
    AppCategory.Recent -> LineIcons.CLOCK to LauncherColors.IconPurple
    AppCategory.Communication -> LineIcons.CHAT to LauncherColors.IconTeal
    AppCategory.Social -> LineIcons.PEOPLE to LauncherColors.IconPink
    AppCategory.Google -> LineIcons.SEARCH to LauncherColors.IconBlue
    AppCategory.Microsoft -> LineIcons.GRID to LauncherColors.IconBlue
    AppCategory.Design -> LineIcons.CUBE to LauncherColors.IconOrange
    AppCategory.Money -> LineIcons.WALLET to LauncherColors.IconGreen
    AppCategory.Productivity -> LineIcons.CHECK to LauncherColors.IconPurple
    AppCategory.Video -> LineIcons.TV to LauncherColors.IconRed
    AppCategory.Music -> LineIcons.MUSIC to LauncherColors.IconPink
    AppCategory.Photos -> LineIcons.CAMERA to LauncherColors.IconYellow
    AppCategory.Games -> LineIcons.GAME to LauncherColors.IconPurple
    AppCategory.Shopping -> LineIcons.CART to LauncherColors.IconOrange
    AppCategory.Food -> LineIcons.FOOD to LauncherColors.IconRed
    AppCategory.Travel -> LineIcons.MAP to LauncherColors.IconTeal
    AppCategory.Health -> LineIcons.HEART to LauncherColors.IconRed
    AppCategory.News -> LineIcons.BOOK to LauncherColors.IconYellow
    AppCategory.Education -> LineIcons.GRAD to LauncherColors.IconBlue
    AppCategory.Tools -> LineIcons.TOOLS to LauncherColors.IconLightStatic
    AppCategory.Other -> LineIcons.DOTS to LauncherColors.IconLightStatic
}

/** Apps hidden from the drawer and search, each with Unhide. */
@Composable
fun HiddenAppsSheet(apps: List<AppEntry>, onUnhide: (AppEntry) -> Unit, onDismiss: () -> Unit) {
    Sheet(onDismiss) {
        SheetTitle("Hidden apps")
        if (apps.isEmpty()) {
            Text(
                "Nothing hidden. Long-press an app in the drawer and choose Hide from apps.",
                style = LauncherTheme.type.ui(14.sp, LauncherColors.TextMuted),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            )
        }
        LazyColumn(contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 32.dp)) {
            items(apps, key = { it.key }) { app ->
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    io.github.ghostedlol.ultilauncher.ui.components.AppIcon(app, size = 40.dp)
                    Text(app.label, style = LauncherTheme.type.ui(15.sp), modifier = Modifier.weight(1f))
                    Text(
                        "Unhide",
                        style = LauncherTheme.type.ui(13.sp, LauncherColors.Accent, androidx.compose.ui.text.font.FontWeight.SemiBold),
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { onUnhide(app) }.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

/** Picks programs from the paired PC's Start menu for a PC apps tile. */
@Composable
private fun PcAppPicker(tile: TileConfig, onSave: (Map<String, String>) -> Unit) {
    val viewModel: io.github.ghostedlol.ultilauncher.pc.remote.PcRemoteViewModel = androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
    val all by viewModel.apps.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf(tile.pcApps()) }
    var filter by remember { mutableStateOf("") }
    val type = LauncherTheme.type
    LaunchedEffect(viewModel) { viewModel.loadApps(force = true) }
    Field(filter, { filter = it }, "Search the PC's apps", KeyboardOptions(capitalization = KeyboardCapitalization.None))
    val list = all
    if (list == null) {
        Text(
            "Loading from the PC… it needs to be paired and online.",
            style = type.ui(12.sp, LauncherColors.TextMuted),
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }
    // Chosen ones stay listed (and removable) even when the search or the PC doesn't have them.
    val shown = (chosen + list.orEmpty().filter { app -> chosen.none { it.id == app.id } })
        .filter { filter.isBlank() || it.name.contains(filter, ignoreCase = true) }
        .take(40)
    shown.forEach { app ->
        val picked = chosen.any { it.id == app.id }
        Text(
            (if (picked) "✓  " else "     ") + app.name,
            style = type.ui(14.sp, if (picked) LauncherColors.Accent else LauncherColors.Text),
            modifier = Modifier
                .fillMaxWidth()
                .clickable { chosen = if (picked) chosen.filterNot { it.id == app.id } else chosen + app }
                .padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }
    SaveRow { onSave(mapOf(TileDefaults.PC_APPS to chosen.joinToString("\n") { "${it.id}\t${it.name}" })) }
}
