package io.github.ghostedlol.ultilauncher.ui.home.tiles

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch
import kotlin.math.abs
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.focus.focusRequester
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

/** Packages the user picked for a Messages tile, or empty for the defaults. */
fun TileConfig.messageApps(): Set<String> =
    setting(io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults.MSG_APPS)?.split('\n')?.filter { it.isNotBlank() }?.toSet().orEmpty()

/** The tile's messages: only from the chosen apps when some are chosen. */
fun TileData.messages(config: TileConfig): List<NotificationItem> {
    val chosen = config.messageApps()
    return if (chosen.isEmpty()) messages() else messages().filter { it.packageName in chosen }
}


private fun rowsFor(size: TileSize) = when (size) {
    TileSize.Small, TileSize.Toggle, TileSize.Bar, TileSize.Mini -> 0
    TileSize.Wide -> 1
    TileSize.Medium -> 2
    TileSize.Large -> 4
}

/**
 * Chat apps for the messages tile: the messaging apps among your favourites, in favourites
 * order; when none are favourited, the installed ones from [MessagingApps.shortcuts].
 */
fun TileData.messagingShortcuts(config: TileConfig? = null): List<io.github.ghostedlol.ultilauncher.data.apps.AppEntry> {
    val chosen = config?.messageApps().orEmpty()
    if (chosen.isNotEmpty()) return chosen.mapNotNull { app(it) }
    val chat = MessagingApps.packages + MessagingApps.shortcuts
    val favs = favourites.filter { it.packageName in chat }
    return favs.ifEmpty { MessagingApps.shortcuts.mapNotNull { app(it) } }
}

/**
 * Messages hub. Left: your chat apps as shortcuts, filled top-left down, then the next column.
 * Right: the latest messages, each with Reply when the app allows it.
 */
@Composable
fun MessagesTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val messages = data.messages(config)
    val shortcuts = data.messagingShortcuts(config)
    val small = config.size == TileSize.Small
    Tile(modifier) {
        Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val columns = when {
                small -> 2
                config.size == TileSize.Large || config.size == TileSize.Medium -> 2
                else -> 1
            }
            if (shortcuts.isNotEmpty()) {
                ShortcutColumns(shortcuts, columns, messages, actions, if (small) Modifier.fillMaxSize() else Modifier.fillMaxHeight())
            }
            if (!small || shortcuts.isEmpty()) {
                Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TileHeader("Messages", LineIcons.CHAT, LauncherColors.IconTeal, onClick = { actions.expand(config) }) {
                        if (messages.isNotEmpty()) CountBadge(messages.size, LauncherColors.IconTeal)
                    }
                    when {
                        !data.notificationAccess -> AccessPrompt("See new messages here", actions, compact = true)
                        messages.isEmpty() -> EmptyLine("No new messages")
                        else -> ReplyList(messages, data, actions, rows = (rowsFor(config.size)).coerceAtLeast(1))
                    }
                }
            }
        }
    }
}

/** Icons in columns: top to bottom, then the next column to the right. */
@Composable
private fun ShortcutColumns(
    apps: List<io.github.ghostedlol.ultilauncher.data.apps.AppEntry>,
    columns: Int,
    messages: List<NotificationItem>,
    actions: TileActions,
    modifier: Modifier,
) {
    androidx.compose.foundation.layout.BoxWithConstraints(modifier) {
        val icon = 34.dp
        val gap = 10.dp
        val perColumn = ((maxHeight + gap) / (icon + gap)).toInt().coerceAtLeast(1)
        val unread = messages.groupingBy { it.packageName }.eachCount()
        Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
            apps.take(perColumn * columns).chunked(perColumn).forEach { column ->
                Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                    column.forEach { app ->
                        Box {
                            AppIcon(app, Modifier.clickable(onClickLabel = "Open ${app.label}", role = Role.Button) { actions.launch(app) }, size = icon)
                            val count = unread[app.packageName] ?: 0
                            if (count > 0) {
                                Box(
                                    Modifier.align(Alignment.TopEnd).size(14.dp).clip(CircleShape).background(LauncherColors.IconRed),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(if (count > 9) "9+" else "$count", style = LauncherTheme.type.ui(8.sp, Color.White, FontWeight.Bold))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Message rows with an inline reply box (one open at a time). */
@Composable
private fun ReplyList(messages: List<NotificationItem>, data: TileData, actions: TileActions, rows: Int) {
    var replying by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val open = messages.firstOrNull { it.key == replying }
    if (open != null) {
        NotificationRow(open, data, actions, iconSize = 24.dp)
        ReplyBox(open, onSend = { text ->
            actions.replyNotification(open, text)
            replying = null
        }, onCancel = { replying = null })
        return
    }
    messages.take(rows).forEach { item ->
        NotificationRow(item, data, actions, iconSize = 26.dp) {
            if (item.reply != null) {
                Box(
                    Modifier.size(30.dp).clip(CircleShape).background(LauncherColors.IconTile)
                        .clickable(onClickLabel = "Reply to ${item.title}", role = Role.Button) { replying = item.key },
                    contentAlignment = Alignment.Center,
                ) {
                    LineIcon(LineIcons.ARROW_LEFT, LauncherColors.IconLight, size = 14.dp)
                }
            }
        }
    }
}

@Composable
private fun ReplyBox(item: NotificationItem, onSend: (String) -> Unit, onCancel: () -> Unit) {
    var text by androidx.compose.runtime.saveable.rememberSaveable(item.key) { androidx.compose.runtime.mutableStateOf("") }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    androidx.compose.runtime.LaunchedEffect(item.key) { runCatching { focus.requestFocus() } }
    Row(
        Modifier.fillMaxWidth().clip(CircleShape).background(LauncherColors.Input).padding(start = 14.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
            if (text.isEmpty()) Text(item.reply?.label ?: "Reply", style = LauncherTheme.type.ui(13.sp, LauncherColors.Placeholder))
            androidx.compose.foundation.text.BasicTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = LauncherTheme.type.ui(13.sp, LauncherColors.Text),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(LauncherColors.Accent),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Send),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSend = { if (text.isNotBlank()) onSend(text.trim()) }),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        }
        Box(
            Modifier.size(32.dp).clip(CircleShape).clickable(onClickLabel = "Cancel reply", role = Role.Button, onClick = onCancel),
            contentAlignment = Alignment.Center,
        ) { LineIcon(LineIcons.CLOSE, LauncherColors.IconMuted, size = 14.dp) }
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(if (text.isBlank()) LauncherColors.IconTile else LauncherColors.Accent)
                .clickable(enabled = text.isNotBlank(), onClickLabel = "Send reply", role = Role.Button) { onSend(text.trim()) },
            contentAlignment = Alignment.Center,
        ) { LineIcon(LineIcons.SEND, if (text.isBlank()) LauncherColors.IconMuted else LauncherColors.OnAccent, size = 14.dp) }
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
    SwipeToClear(onClear = { actions.dismissNotification(item) }, modifier = modifier) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button) { actions.openNotification(item) },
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
}

/**
 * Swipe a row left or right to clear it. The row slides out, then the notification is cancelled
 * through the notification listener (same as the X button). Ongoing notifications never reach
 * the tiles, so every row here can be cleared.
 */
@Composable
fun SwipeToClear(onClear: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var width by remember { mutableFloatStateOf(1f) }
    val velocity = remember { VelocityTracker() }
    // Finger travel is summed here: positions are local to the card, which moves with the finger.
    var travelled by remember { mutableFloatStateOf(0f) }
    Box(
        modifier
            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
            .graphicsLayer {
                translationX = offset.value
                alpha = 1f - (abs(offset.value) / width).coerceIn(0f, 1f)
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { velocity.resetTracking(); travelled = 0f },
                    onDragEnd = {
                        val speed = velocity.calculateVelocity().x
                        // A short drag is enough, and so is a quick flick in the direction of travel.
                        val flicked = abs(speed) > 300.dp.toPx() && speed * offset.value > 0
                        scope.launch {
                            if (flicked || abs(offset.value) > width * 0.18f) {
                                offset.animateTo(if (offset.value > 0) width else -width, tween(150))
                                onClear()
                            } else {
                                offset.animateTo(0f, tween(150))
                            }
                        }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f, tween(150)) } },
                    onHorizontalDrag = { change, dx ->
                        change.consume()
                        travelled += dx
                        velocity.addPosition(change.uptimeMillis, Offset(travelled, 0f))
                        val speed = velocity.calculateVelocity().x
                        // A short drag is enough, and so is a quick flick in the direction of travel.
                        val flicked = abs(speed) > 300.dp.toPx() && speed * offset.value > 0
                        scope.launch { offset.snapTo(offset.value + dx) }
                    },
                )
            },
    ) { content() }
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
