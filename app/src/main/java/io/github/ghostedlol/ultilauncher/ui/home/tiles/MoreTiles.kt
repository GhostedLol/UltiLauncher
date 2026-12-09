package io.github.ghostedlol.ultilauncher.ui.home.tiles

import android.app.AlarmManager
import android.net.Uri
import android.text.format.DateFormat
import android.util.Size
import androidx.compose.foundation.Image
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.people.People
import io.github.ghostedlol.ultilauncher.data.people.Person
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.shell.ShellTab
import io.github.ghostedlol.ultilauncher.shell.ui.PackageIcon
import io.github.ghostedlol.ultilauncher.system.AndroidSettings
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill
import io.github.ghostedlol.ultilauncher.ui.components.AppIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.components.Tile
import io.github.ghostedlol.ultilauncher.ui.components.TileHeader
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

private val TilePadding = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)

/** Current time in millis, ticking on the minute. */
@Composable
private fun minuteClock(): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000 - System.currentTimeMillis() % 60_000)
            now = System.currentTimeMillis()
        }
    }
    return now
}

// --- Clock -----------------------------------------------------------------------------------

@Composable
fun ClockTile(config: TileConfig, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val context = LocalContext.current
    val now = minuteClock()
    val is24 = DateFormat.is24HourFormat(context)
    val zone = ZoneId.systemDefault()
    val locale = LocalConfiguration.current.locales[0]
    val time = remember(now, is24) { DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm", locale).format(java.time.Instant.ofEpochMilli(now).atZone(zone)) }
    val date = remember(now) { DateTimeFormatter.ofPattern("EEE d MMM", locale).format(java.time.Instant.ofEpochMilli(now).atZone(zone)) }
    val alarm = remember(now) {
        context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.triggerTime?.let { at ->
            val zoned = java.time.Instant.ofEpochMilli(at).atZone(zone)
            val days = ChronoUnit.DAYS.between(LocalDate.now(zone), zoned.toLocalDate())
            val clock = DateTimeFormatter.ofPattern(if (is24) "HH:mm" else "h:mm a", locale).format(zoned)
            when {
                days <= 0L -> clock
                days == 1L -> "Tomorrow $clock"
                else -> DateTimeFormatter.ofPattern("EEE", locale).format(zoned) + " " + clock
            }
        }
    }
    Tile(modifier.clickable(role = Role.Button, onClickLabel = "Open Clock", onClick = actions.openClock)) {
        Column(Modifier.fillMaxSize().then(TilePadding), verticalArrangement = Arrangement.SpaceBetween) {
            Text(date, style = type.ui(13.sp, LauncherColors.TextMuted))
            Text(time, style = type.serif(if (config.size == TileSize.Small) 38.sp else 44.sp), maxLines = 1)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                LineIcon(LineIcons.CLOCK, if (alarm != null) LauncherColors.Accent else LauncherColors.Placeholder, size = 13.dp)
                Text(alarm ?: "No alarm", style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

// --- Timer -----------------------------------------------------------------------------------

@Composable
fun TimerTile(config: TileConfig, actions: TileActions, modifier: Modifier = Modifier) {
    val minutes = if (config.size == TileSize.Small) listOf(1, 5, 10, 25) else listOf(1, 3, 5, 10, 15, 25, 45, 60)
    Tile(modifier) {
        Column(Modifier.fillMaxSize().then(TilePadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TileHeader("Timer", LineIcons.CLOCK, LauncherColors.IconOrange, onClick = { actions.startTimer(0) })
            minutes.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { m ->
                        Box(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(12.dp))
                                .background(LauncherColors.Accent.copy(alpha = 0.12f))
                                .clickable(role = Role.Button, onClickLabel = "Start a $m minute timer") { actions.startTimer(m) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(if (m >= 60) "${m / 60}h" else "${m}m", style = LauncherTheme.type.ui(13.sp, LauncherColors.Accent, FontWeight.SemiBold))
                        }
                    }
                }
            }
        }
    }
}

// --- Photos ----------------------------------------------------------------------------------

@Composable
fun PhotosTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    Tile(modifier) {
        Column(Modifier.fillMaxSize().then(TilePadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TileHeader("Photos", LineIcons.CAMERA, LauncherColors.IconYellow, onClick = { actions.openPhoto(null) })
            when (val state = data.photos) {
                PhotosState.NeedsPermission -> {
                    Text("Allow photo access to see your newest pictures.", style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 2)
                    AccentPill("Allow", actions.requestPhotos)
                }
                is PhotosState.Ready -> {
                    val count = when (config.size) {
                        TileSize.Small -> 4
                        TileSize.Medium -> 8
                        else -> 4
                    }
                    val columns = if (config.size == TileSize.Small) 2 else 4
                    if (state.photos.isEmpty()) {
                        Text("No photos yet", style = type.ui(12.sp, LauncherColors.TextMuted))
                    } else {
                        state.photos.take(count).chunked(columns).forEach { row ->
                            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                row.forEach { uri -> Thumbnail(uri, Modifier.weight(1f).fillMaxHeight()) { actions.openPhoto(uri) } }
                                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Thumbnail(uri: Uri, modifier: Modifier, onClick: () -> Unit) {
    val context = LocalContext.current
    var image by remember(uri) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(uri) {
        image = withContext(Dispatchers.IO) {
            runCatching { context.contentResolver.loadThumbnail(uri, Size(320, 320), null).asImageBitmap() }.getOrNull()
        }
    }
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(LauncherColors.IconTile).clickable(role = Role.Image, onClickLabel = "Open photo", onClick = onClick)) {
        image?.let { Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}

// --- People ----------------------------------------------------------------------------------

@Composable
fun PeopleTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val people = remember(data.notifications) { People.from(data.notifications) }
    val rows = when (config.size) {
        TileSize.Wide -> 1
        TileSize.Medium -> 2
        else -> 4
    }
    Tile(modifier) {
        Column(Modifier.fillMaxSize().then(TilePadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TileHeader("People", LineIcons.PEOPLE, LauncherColors.IconPink)
            when {
                !data.notificationAccess -> {
                    Text("Allow notification access to see who's messaged you.", style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 2)
                    AccentPill("Allow", actions.requestNotificationAccess)
                }
                people.isEmpty() -> Text("No new messages", style = type.ui(13.sp, LauncherColors.TextMuted))
                else -> people.take(rows).forEach { person -> PersonRow(person, Modifier.weight(1f)) { actions.openNotification(person.latest) } }
            }
        }
    }
}

@Composable
fun PersonRow(person: Person, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val type = LauncherTheme.type
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Open chat with ${person.name}", onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box {
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(avatarColor(person.name).copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center,
            ) {
                Text(People.initials(person.name), style = type.ui(13.sp, avatarColor(person.name), FontWeight.SemiBold))
            }
            Box(Modifier.align(Alignment.BottomEnd)) { PackageIcon(person.packageName, 14.dp) }
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(person.name, style = type.ui(13.sp, weight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                if (person.count > 1) Text("  ${person.count}", style = type.ui(11.sp, LauncherColors.Accent, FontWeight.SemiBold))
            }
            Text(person.latest.text.ifBlank { "New message" }, style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private val avatarColors = listOf(
    LauncherColors.IconBlue, LauncherColors.IconGreen, LauncherColors.IconOrange, LauncherColors.IconPurple,
    LauncherColors.IconPink, LauncherColors.IconTeal, LauncherColors.IconYellow,
)

private fun avatarColor(name: String): Color = avatarColors[Math.floorMod(name.lowercase().hashCode(), avatarColors.size)]

// --- Recent apps -----------------------------------------------------------------------------

@Composable
fun RecentAppsTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val count = if (config.size == TileSize.Small) 4 else 5
    Tile(modifier) {
        Column(Modifier.fillMaxSize().then(TilePadding), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TileHeader("Recent", LineIcons.CLOCK, LauncherColors.IconPurple)
            val apps = data.recentApps.take(count)
            if (apps.isEmpty()) {
                Text("Apps you open show up here", style = type.ui(12.sp, LauncherColors.TextMuted))
            } else if (config.size == TileSize.Small) {
                apps.chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        row.forEach { app ->
                            Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Open ${app.label}") { actions.launch(app) }) {
                                AppIcon(app, size = 34.dp)
                            }
                        }
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    apps.forEach { app ->
                        Column(
                            Modifier.width(56.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Open ${app.label}") { actions.launch(app) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AppIcon(app, size = 40.dp)
                            Text(app.label, style = type.ui(10.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                        }
                    }
                }
            }
        }
    }
}

// --- Android settings ------------------------------------------------------------------------

@Composable
fun AndroidSettingsTile(config: TileConfig, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val (count, columns) = when (config.size) {
        TileSize.Small -> 4 to 2
        TileSize.Medium -> 8 to 4
        else -> 4 to 4
    }
    val all = AndroidSettings.shortcuts.last()
    Tile(modifier) {
        Column(Modifier.fillMaxSize().then(TilePadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TileHeader("Settings", LineIcons.SETTINGS, LauncherColors.IconLightStatic, onClick = { actions.openSystemSettings(all) })
            AndroidSettings.shortcuts.take(count).chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    row.forEach { s ->
                        Column(
                            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Open ${s.label} settings") { actions.openSystemSettings(s) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            LineIcon(s.icon, LauncherColors.IconLight, size = 18.dp)
                            if (config.size != TileSize.Small) {
                                Text(s.label, style = type.ui(10.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 3.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

// --- Countdown -------------------------------------------------------------------------------

@Composable
fun CountdownTile(config: TileConfig, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val now = minuteClock()
    val title = config.setting(TileDefaults.TITLE).orEmpty().ifBlank { "Countdown" }
    val target = runCatching { LocalDate.parse(config.setting(TileDefaults.DATE)) }.getOrNull()
    val days = remember(now, target) { target?.let { ChronoUnit.DAYS.between(LocalDate.now(), it) } }
    Tile(modifier.clickable(role = Role.Button, onClickLabel = "Change countdown") { actions.openTileSettings(config) }) {
        Column(Modifier.fillMaxSize().then(TilePadding), verticalArrangement = Arrangement.SpaceBetween) {
            Text(title, style = type.ui(13.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    when {
                        days == null -> "?"
                        days < 0 -> "${-days}"
                        else -> "$days"
                    },
                    style = type.serif(40.sp, LauncherColors.Accent),
                )
                Text(
                    when {
                        days == null -> "Set a date"
                        days == 0L -> "today!"
                        days < 0 -> if (days == -1L) "day ago" else "days ago"
                        days == 1L -> "day to go"
                        else -> "days to go"
                    },
                    style = type.ui(13.sp, LauncherColors.TextMuted),
                    modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            Text(target?.let { DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.getDefault()).format(it) } ?: "Tap to set", style = type.ui(11.sp, LauncherColors.Placeholder))
        }
    }
}

// --- Continue --------------------------------------------------------------------------------

@Composable
fun ContinueTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val tabs = remember(data.openTabs) { data.openTabs.sortedByDescending { it.lastUsed } }
    val rows = if (config.size == TileSize.Medium) 3 else 2
    Tile(modifier) {
        Column(Modifier.fillMaxSize().then(TilePadding), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TileHeader("Continue", LineIcons.ARROW_RIGHT, LauncherColors.IconTeal)
            val playing = data.nowPlaying
            if (playing != null) {
                ContinueRow(LineIcons.MUSIC, null, playing.title.ifBlank { "Now playing" }, playing.artist.ifBlank { "Music" }, Modifier.weight(1f), actions.mediaOpen)
            }
            val left = rows - if (playing != null) 1 else 0
            if (tabs.isEmpty() && playing == null) {
                Text("Nothing open. Apps and tabs you leave show up here.", style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 2)
            }
            tabs.take(left).forEach { tab -> ContinueRow(tab.icon ?: LineIcons.GRID, tab.packageName, tab.title, subtitle(tab), Modifier.weight(1f)) { actions.openTab(tab.id) } }
        }
    }
}

private fun subtitle(tab: ShellTab) = when {
    tab.sourceId == "browser" -> tab.url?.let { runCatching { Uri.parse(it).host?.removePrefix("www.") }.getOrNull() } ?: "Browser"
    tab.sourceId == "claude" -> "Claude"
    else -> "App"
}

@Composable
fun ContinueRow(icon: String, packageName: String?, title: String, subtitle: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val type = LauncherTheme.type
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClickLabel = "Continue $title", onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (packageName != null) {
            PackageIcon(packageName, 28.dp)
        } else {
            Box(Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(LauncherColors.IconTile), contentAlignment = Alignment.Center) {
                LineIcon(icon, LauncherColors.IconLight, size = 15.dp)
            }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = type.ui(13.sp, weight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, style = type.ui(11.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// --- PC remote -------------------------------------------------------------------------------

@Composable
fun PcRemoteTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val online = data.pc is io.github.ghostedlol.ultilauncher.pc.PcLinkState.Online
    Tile(modifier.clickable(role = Role.Button, onClickLabel = "Open PC remote", onClick = actions.openPcRemote)) {
        Column(Modifier.fillMaxSize().then(TilePadding), verticalArrangement = Arrangement.SpaceBetween) {
            TileHeader("PC remote", LineIcons.MONITOR, LauncherColors.IconPurple)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(if (online) LauncherColors.Online else LauncherColors.Offline))
                Text(
                    when (val pc = data.pc) {
                        is io.github.ghostedlol.ultilauncher.pc.PcLinkState.Online -> pc.name
                        is io.github.ghostedlol.ultilauncher.pc.PcLinkState.Offline -> "Offline"
                        is io.github.ghostedlol.ultilauncher.pc.PcLinkState.Checking -> "Checking…"
                        io.github.ghostedlol.ultilauncher.pc.PcLinkState.NotPaired -> "Not paired"
                    },
                    style = type.ui(12.sp, LauncherColors.TextMuted),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (config.size != TileSize.Small) {
                Text("Touchpad · files · apps · screen", style = type.ui(12.sp, LauncherColors.Placeholder), maxLines = 1)
            }
        }
    }
}
