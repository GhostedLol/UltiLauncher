package io.github.ghostedlol.ultilauncher.ui.home.tiles

import androidx.compose.foundation.background
import android.text.format.DateFormat
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import io.github.ghostedlol.ultilauncher.data.microsoft.MicrosoftState
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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

/**
 * Microsoft tile: Outlook unread count, the next Teams meeting with a Join button, and the
 * Office apps. Real data from Microsoft Graph once signed in; otherwise a plain empty state.
 */
@Composable
fun MicrosoftTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val state = data.microsoft
    Tile(modifier) {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TileHeader("Microsoft", LineIcons.GRID, LauncherColors.IconBlue)
            when (state) {
                is MicrosoftState.NotConfigured, is MicrosoftState.SignedOut -> {
                    val label = if (state is MicrosoftState.NotConfigured) "Set up Microsoft sign-in" else "Connect Microsoft to see Outlook and Teams"
                    Text(
                        label,
                        style = type.ui(12.sp, LauncherColors.TextMuted),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.clickable(onClickLabel = "Connect Microsoft", role = Role.Button, onClick = actions.connectMicrosoft),
                    )
                    Box(
                        Modifier.height(24.dp).clip(LauncherShapes.Pill).background(LauncherColors.Accent)
                            .clickable(onClickLabel = "Connect Microsoft", role = Role.Button, onClick = actions.connectMicrosoft)
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Connect", style = type.ui(12.sp, LauncherColors.OnAccent, FontWeight.SemiBold))
                    }
                }
                is MicrosoftState.Loading -> {
                    Skeleton(0.5f)
                    Skeleton(0.8f)
                }
                is MicrosoftState.Ready -> {
                    SmallRow(
                        LineIcons.MAIL, LauncherColors.IconBlue,
                        when {
                            state.unread != null -> "${state.unread} unread"
                            state.failed -> "Outlook unavailable"
                            else -> "Outlook"
                        },
                    ) { actions.openApp(Packages.OUTLOOK) }
                    MeetingRow(state, actions)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                listOf("Word" to Packages.WORD, "Excel" to Packages.EXCEL, "OneDrive" to Packages.ONEDRIVE)
                    .forEachIndexed { i, (label, pkg) ->
                        if (i > 0) Text(" \u00b7 ", style = type.ui(12.sp, LauncherColors.TextMuted))
                        Text(
                            label,
                            style = type.ui(12.sp, LauncherColors.TextMuted),
                            modifier = Modifier.clickable(onClickLabel = "Open $label", role = Role.Button) { actions.openApp(pkg) },
                        )
                    }
            }
        }
    }
}

@Composable
private fun MeetingRow(state: MicrosoftState.Ready, actions: TileActions) {
    val type = LauncherTheme.type
    val meeting = state.meeting
    if (meeting == null) {
        SmallRow(LineIcons.PEOPLE, LauncherColors.IconPurple, if (state.failed) "Teams unavailable" else "No meetings soon") {
            actions.openApp(Packages.TEAMS)
        }
        return
    }
    val context = LocalContext.current
    val label = remember(meeting, context) {
        meetingTime(meeting.start, Instant.now(), ZoneId.systemDefault(), DateFormat.is24HourFormat(context), Locale.getDefault()) +
            " " + meeting.subject
    }
    Row(
        Modifier.fillMaxWidth().height(24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LineIcon(LineIcons.PEOPLE, LauncherColors.IconPurple, size = 15.dp)
        Text(
            label,
            style = type.ui(13.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).clickable(onClickLabel = "Open Teams", role = Role.Button) { actions.openApp(Packages.TEAMS) },
        )
        Box(
            Modifier.height(24.dp).clip(LauncherShapes.Pill).background(LauncherColors.Accent)
                .clickable(onClickLabel = "Join ${meeting.subject}", role = Role.Button) { actions.openUrl(meeting.joinUrl) }
                .padding(horizontal = 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Join", style = type.ui(12.sp, LauncherColors.OnAccent, FontWeight.SemiBold))
        }
    }
}

@Composable
private fun Skeleton(fraction: Float) {
    Box(Modifier.fillMaxWidth(fraction).height(14.dp).clip(RoundedCornerShape(4.dp)).background(LauncherColors.Divider))
}

/** "14:30" today, "Tomorrow 14:30" or "Thu 14:30" later. */
internal fun meetingTime(start: Instant, now: Instant, zone: ZoneId, is24Hour: Boolean, locale: Locale): String {
    val time = DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", locale).format(start.atZone(zone))
    val days = ChronoUnit.DAYS.between(now.atZone(zone).toLocalDate(), start.atZone(zone).toLocalDate())
    return when {
        days <= 0L -> time
        days == 1L -> "Tomorrow $time"
        else -> DateTimeFormatter.ofPattern("EEE", locale).format(start.atZone(zone)) + " " + time
    }
}

@Composable
private fun SmallRow(icon: String, color: Color, text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val type = LauncherTheme.type
    Row(
        modifier.fillMaxWidth().height(20.dp).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        LineIcon(icon, color, size = 15.dp)
        Text(text, style = type.ui(13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** PC link tile, unpaired state. Pairing and actions arrive with the Windows companion (phase 6). */
@Composable
fun PcLinkTile(config: TileConfig, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    Tile(modifier.clickable(onClickLabel = "Open PC link", role = Role.Button) { actions.expand(config) }) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            TileHeader("PC link", LineIcons.MONITOR, LauncherColors.Accent)
            Row(
                Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(LauncherColors.Offline))
                Text("Not paired", style = type.ui(12.sp, LauncherColors.TextMuted))
            }
            Spacer(Modifier.weight(1f))
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp).alpha(0.4f).semantics { disabled() },
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                listOf("Clipboard" to LineIcons.CLIPBOARD, "Send" to LineIcons.SEND, "Mirror" to LineIcons.PHONE)
                    .forEach { (label, icon) ->
                        Column(Modifier.width(44.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            LineIcon(icon, LauncherColors.IconLight, size = 20.dp, strokeWidth = 1.7f)
                            Text(label, style = type.ui(10.sp, LauncherColors.TextMuted))
                        }
                    }
            }
        }
    }
}
