package io.github.ghostedlol.ultilauncher.ui.home.tiles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.google.DriveFile
import io.github.ghostedlol.ultilauncher.data.google.DriveKind
import io.github.ghostedlol.ultilauncher.data.google.GoogleStatus
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.system.Packages
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.components.Tile
import io.github.ghostedlol.ultilauncher.ui.components.TileHeader
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** A row of the Google tile: text, trailing label, what a tap does. */
data class GoogleRowModel(val icon: String, val color: Color, val text: String, val trailing: String, val onClick: () -> Unit)

data class CreateItem(val label: String, val color: Color, val icon: String, val url: String)

val googleCreateItems = listOf(
    CreateItem("Doc", LauncherColors.IconBlue, LineIcons.DOC, "https://docs.new"),
    CreateItem("Sheet", LauncherColors.IconGreen, LineIcons.SHEET, "https://sheets.new"),
    CreateItem("Slides", LauncherColors.IconOrange, LineIcons.SLIDES, "https://slides.new"),
    CreateItem("Form", LauncherColors.IconPurple, LineIcons.FORM, "https://forms.new"),
)

/** Gmail notifications, newest first. */
fun TileData.gmail() = notifications.filter { it.packageName == Packages.GMAIL }

fun calendarRow(data: TileData, actions: TileActions): GoogleRowModel = when (val c = data.calendar) {
    CalendarState.NeedsPermission -> GoogleRowModel(
        LineIcons.CALENDAR, LauncherColors.IconBlue, "Allow calendar access to see events", "Allow", actions.requestCalendar,
    )
    CalendarState.Loading -> GoogleRowModel(LineIcons.CALENDAR, LauncherColors.IconBlue, "Loading calendar…", "", {})
    is CalendarState.Ready -> c.events.firstOrNull()?.let { e ->
        GoogleRowModel(LineIcons.CALENDAR, LauncherColors.IconBlue, e.title, eventTime(e)) { actions.openCalendarEvent(e) }
    } ?: GoogleRowModel(LineIcons.CALENDAR, LauncherColors.IconBlue, "Nothing on your calendar this week", "Calendar") {
        actions.openApp(Packages.CALENDAR)
    }
}

/** Coloured line icon for a Drive file, by MIME type. */
fun driveIcon(file: DriveFile): Pair<String, Color> = when (file.kind) {
    DriveKind.Doc -> LineIcons.DOC to LauncherColors.IconBlue
    DriveKind.Sheet -> LineIcons.SHEET to LauncherColors.IconGreen
    DriveKind.Slides -> LineIcons.SLIDES to LauncherColors.IconOrange
    DriveKind.Form -> LineIcons.FORM to LauncherColors.IconPurple
    DriveKind.Pdf -> LineIcons.FILE to LauncherColors.IconRed
    DriveKind.Image -> LineIcons.CAMERA to LauncherColors.IconTeal
    DriveKind.Video -> LineIcons.PLAY to LauncherColors.IconRed
    DriveKind.Folder -> LineIcons.FOLDER to LauncherColors.IconYellow
    DriveKind.Other -> LineIcons.FILE to LauncherColors.IconGreen
}

fun driveFileRow(file: DriveFile, actions: TileActions): GoogleRowModel {
    val (icon, color) = driveIcon(file)
    return GoogleRowModel(icon, color, file.name, file.modifiedTime?.let { ago(it) }.orEmpty()) {
        file.webViewLink?.let(actions.openUrl) ?: actions.openApp(Packages.DRIVE)
    }
}

fun gmailRow(data: TileData, actions: TileActions): GoogleRowModel {
    val summary = data.google.mail
    if (data.google.status == GoogleStatus.Ready && summary != null) {
        val open = { actions.openApp(Packages.GMAIL) }
        return if (summary.unread == 0) {
            GoogleRowModel(LineIcons.MAIL, LauncherColors.IconRed, "Inbox zero", "Gmail", open)
        } else {
            val text = listOfNotNull(summary.sender, summary.subject).joinToString(" — ").ifEmpty { "Unread mail" }
            GoogleRowModel(LineIcons.MAIL, LauncherColors.IconRed, text, "${summary.unread} unread", open)
        }
    }
    if (!data.notificationAccess) {
        return GoogleRowModel(LineIcons.MAIL, LauncherColors.IconRed, "Allow notification access to see new mail", "Allow", actions.requestNotificationAccess)
    }
    val mail = data.gmail()
    val latest = mail.firstOrNull()
    return if (latest == null) {
        GoogleRowModel(LineIcons.MAIL, LauncherColors.IconRed, "No new mail", "Gmail") { actions.openApp(Packages.GMAIL) }
    } else {
        GoogleRowModel(LineIcons.MAIL, LauncherColors.IconRed, "${latest.title} — ${latest.text}", "${mail.size} new") {
            actions.openNotification(latest)
        }
    }
}

fun driveRow(data: TileData, actions: TileActions): GoogleRowModel {
    val green = LauncherColors.IconGreen
    val google = data.google
    return when (google.status) {
        GoogleStatus.Ready -> google.files.firstOrNull()?.let { driveFileRow(it, actions) }
            ?: GoogleRowModel(LineIcons.FILE, green, "No recent files", "Drive") { actions.openApp(Packages.DRIVE) }
        GoogleStatus.Loading -> GoogleRowModel(LineIcons.FILE, green, "Loading files…", "", {})
        GoogleStatus.SignedOut -> GoogleRowModel(LineIcons.FILE, green, "Connect Google to see recent files", "Connect", actions.googleConnect)
        GoogleStatus.NeedsAuthorization -> GoogleRowModel(LineIcons.FILE, green, "Allow Gmail and Drive access", "Allow", actions.googleConnect)
        GoogleStatus.Error -> GoogleRowModel(LineIcons.FILE, green, google.error ?: "Couldn't load Drive", "Retry", actions.googleConnect)
        GoogleStatus.NotConfigured -> GoogleRowModel(LineIcons.FILE, green, "Google sign-in isn't configured", "Drive") { actions.openApp(Packages.DRIVE) }
    }
}

fun authenticatorRow(actions: TileActions) = GoogleRowModel(
    LineIcons.KEY, LauncherColors.IconPurple, "Authenticator", "View codes", actions.openAuthenticator,
)

/**
 * Google tile. Calendar comes from the phone's calendars, mail from Gmail notifications;
 * Gmail and Drive come from Google sign-in when connected. The header expands the full Google view.
 */
@Composable
fun GoogleTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val rows = when (config.size) {
        TileSize.Small -> listOf(calendarRow(data, actions))
        TileSize.Medium -> listOf(calendarRow(data, actions), gmailRow(data, actions))
        else -> listOf(calendarRow(data, actions), gmailRow(data, actions), driveRow(data, actions), authenticatorRow(actions))
    }
    Tile(modifier) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp)) {
            TileHeader("Google", LineIcons.SEARCH, LauncherColors.IconBlue, onClick = { actions.expand(config) }) {
                LineIcon(LineIcons.EXPAND, LauncherColors.TextMuted, size = 16.dp)
            }
            if (config.size == TileSize.Small) {
                val row = rows.first()
                Spacer(Modifier.weight(1f))
                Column(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = row.onClick)) {
                    Text(row.text, style = LauncherTheme.type.ui(13.sp), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (row.trailing.isNotEmpty()) Text(row.trailing, style = LauncherTheme.type.ui(12.sp, LauncherColors.Accent))
                }
            } else {
                Column(Modifier.padding(top = 6.dp)) {
                    rows.forEachIndexed { index, row ->
                        GoogleRow(row)
                        if (index < rows.lastIndex) HorizontalDivider(thickness = 1.dp, color = LauncherColors.Divider)
                    }
                }
                Spacer(Modifier.weight(1f))
                CreateRow(actions)
            }
        }
    }
}

@Composable
fun GoogleRow(row: GoogleRowModel, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    Row(
        modifier
            .fillMaxWidth()
            .height(40.dp)
            .clickable(role = Role.Button, onClick = row.onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LineIcon(row.icon, row.color, size = 18.dp, strokeWidth = 1.7f)
        Text(row.text, style = type.ui(14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (row.trailing.isNotEmpty()) Text(row.trailing, style = type.ui(12.sp, LauncherColors.TextMuted))
    }
}

@Composable
private fun CreateRow(actions: TileActions) {
    val type = LauncherTheme.type
    Row(
        Modifier.fillMaxWidth().height(28.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        googleCreateItems.forEach { item ->
            Row(
                Modifier.clickable(onClickLabel = "New ${item.label}", role = Role.Button) { actions.openUrl(item.url) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                LineIcon(item.icon, item.color, size = 16.dp, strokeWidth = 1.7f)
                Text(item.label, style = type.ui(13.sp, LauncherColors.IconLight))
            }
        }
    }
}
