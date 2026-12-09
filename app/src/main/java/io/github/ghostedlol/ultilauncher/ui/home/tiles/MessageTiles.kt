package io.github.ghostedlol.ultilauncher.ui.home.tiles

import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.notifications.MessagingApps
import io.github.ghostedlol.ultilauncher.notifications.NotificationItem
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill
import io.github.ghostedlol.ultilauncher.ui.components.AppIcon
import io.github.ghostedlol.ultilauncher.ui.components.IconChip
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.components.Tile
import io.github.ghostedlol.ultilauncher.ui.components.TileHeader
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui

fun TileData.messages() = notifications.filter { it.isMessage }

fun TileData.messagingShortcuts() = MessagingApps.shortcuts.mapNotNull { app(it) }

private fun rowsFor(size: TileSize) = when (size) {
    TileSize.Small, TileSize.Toggle, TileSize.Bar -> 0
    TileSize.Wide -> 1
    TileSize.Medium -> 2
    TileSize.Large -> 4
}

/** Messages hub: shortcuts to your chat apps and the latest messages from all of them. */
@Composable
fun MessagesTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val messages = data.messages()
    Tile(modifier) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TileHeader("Messages", LineIcons.CHAT, LauncherColors.IconTeal, onClick = { actions.expand(config) }) {
                if (messages.isNotEmpty()) CountBadge(messages.size, LauncherColors.IconTeal)
            }
            val shortcuts = data.messagingShortcuts()
            if (shortcuts.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    shortcuts.take(if (config.size == TileSize.Small) 4 else 7).forEach { app ->
                        AppIcon(app, Modifier.clickable(onClickLabel = "Open ${app.label}", role = Role.Button) { actions.launch(app) }, size = 30.dp)
                    }
                }
            }
            when {
                !data.notificationAccess -> AccessPrompt("See new messages here", actions, compact = config.size == TileSize.Small)
                config.size == TileSize.Small -> Text(
                    messages.firstOrNull()?.let { "${it.title}: ${it.text}" } ?: "No new messages",
                    style = LauncherTheme.type.ui(12.sp, LauncherColors.TextMuted),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                messages.isEmpty() -> EmptyLine("No new messages")
                else -> messages.take(rowsFor(config.size)).forEach { NotificationRow(it, data, actions) }
            }
        }
    }
}

/** Every notification waiting for you, newest first. */
@Composable
fun NotificationsTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val items = data.notifications
    val type = LauncherTheme.type
    Tile(modifier) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            TileHeader("Notifications", LineIcons.BELL, LauncherColors.IconYellow, onClick = { actions.expand(config) }) {
                if (items.isNotEmpty() && config.size != TileSize.Small) CountBadge(items.size, LauncherColors.IconYellow)
            }
            when {
                !data.notificationAccess -> AccessPrompt("See notifications here", actions, compact = config.size == TileSize.Small)
                config.size == TileSize.Small -> {
                    Spacer(Modifier.weight(1f))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${items.size}", style = type.serif(30.sp, LauncherColors.Text))
                        Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                            items.map { it.packageName }.distinct().take(4).forEach { pkg ->
                                data.app(pkg)?.let { AppIcon(it, size = 22.dp) }
                            }
                        }
                    }
                }
                items.isEmpty() -> EmptyLine("You're all caught up")
                else -> items.take(rowsFor(config.size)).forEach { NotificationRow(it, data, actions) }
            }
        }
    }
}

@Composable
fun CountBadge(count: Int, color: Color) {
    Box(
        Modifier.height(20.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text("$count", style = LauncherTheme.type.ui(11.sp, color, FontWeight.SemiBold))
    }
}

@Composable
fun EmptyLine(text: String) {
    Text(text, style = LauncherTheme.type.ui(13.sp, LauncherColors.TextMuted))
}

/** One-line reason plus an Allow button that opens the notification-access setting. */
@Composable
fun AccessPrompt(reason: String, actions: TileActions, compact: Boolean = false) {
    if (compact) {
        Text(
            "Allow notification access",
            style = LauncherTheme.type.ui(12.sp, LauncherColors.Accent),
            modifier = Modifier.clickable(role = Role.Button, onClick = actions.requestNotificationAccess),
        )
    } else {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "$reason: allow notification access",
                style = LauncherTheme.type.ui(13.sp, LauncherColors.TextMuted),
                modifier = Modifier.weight(1f),
            )
            AccentPill("Allow", onClick = actions.requestNotificationAccess)
        }
    }
}

@Composable
fun NotificationRow(
    item: NotificationItem,
    data: TileData,
    actions: TileActions,
    modifier: Modifier = Modifier,
    iconSize: Dp = 28.dp,
    trailing: @Composable () -> Unit = {},
) {
    val type = LauncherTheme.type
    Row(
        modifier.fillMaxWidth().clickable(role = Role.Button) { actions.openNotification(item) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val app = data.app(item.packageName)
        if (app != null) AppIcon(app, size = iconSize) else IconChip(LineIcons.BELL, LauncherColors.IconYellow, size = iconSize)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.title.ifBlank { app?.label.orEmpty() },
                    style = type.ui(13.sp, weight = FontWeight.Medium),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Text(ago(item.postTime), style = type.ui(11.sp, LauncherColors.Placeholder))
            }
            Text(item.text, style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        trailing()
    }
}

@Composable
fun DismissButton(onClick: () -> Unit) {
    Box(
        Modifier.size(28.dp).clip(CircleShape).clickable(onClickLabel = "Dismiss", role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(LineIcons.CLOSE, LauncherColors.Placeholder, size = 14.dp, contentDescription = "Dismiss")
    }
}
