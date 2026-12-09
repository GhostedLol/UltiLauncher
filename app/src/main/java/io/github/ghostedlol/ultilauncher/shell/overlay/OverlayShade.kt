package io.github.ghostedlol.ultilauncher.shell.overlay

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.rememberCoroutineScope
import io.github.ghostedlol.ultilauncher.data.quick.QuickKind
import io.github.ghostedlol.ultilauncher.data.quick.QuickState
import io.github.ghostedlol.ultilauncher.notifications.NotificationItem
import io.github.ghostedlol.ultilauncher.shell.ui.PackageIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeIcons
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeState
import io.github.ghostedlol.ultilauncher.ui.shade.rememberShadeDismissConnection
import io.github.ghostedlol.ultilauncher.ui.shade.revealDownTo
import io.github.ghostedlol.ultilauncher.ui.shade.verticalDragWithVelocity
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/**
 * The swipe-down panel drawn over other apps by the accessibility overlay. Same behaviour as the
 * launcher's shade: a short pull rests half way showing the notifications, a longer pull opens
 * it fully (quick toggles too), a short swipe up puts it back. Compose it only while
 * `state.visible`; it fills the screen and sits under the tab bar and status row.
 *
 * It is a lighter panel than the launcher's own shade (that one is built from the user's tiles
 * and needs the launcher's screen); "Open launcher shade" jumps to the full one.
 */
@Composable
fun OverlayShadePanel(
    state: ShadeState,
    notifications: List<NotificationItem>,
    quick: QuickState,
    topInset: Dp,
    screenHeight: Dp,
    onToggle: (QuickKind) -> Unit,
    onOpenNotification: (NotificationItem) -> Unit,
    onDismiss: (NotificationItem) -> Unit,
    onDismissAll: () -> Unit,
    onOpenLauncherShade: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = LauncherTheme.type
    val scope = rememberCoroutineScope()
    val connection = rememberShadeDismissConnection(state, enabled = true)
    val scroll = rememberScrollState()
    val semi = state.semi
    Box(modifier.fillMaxSize()) {
        // Scrim: tapping outside the panel closes it.
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.35f * state.progress))
                .clickable(interactionSource = null, indication = null) { state.close(scope) },
        )
        Column(
            Modifier
                .fillMaxSize()
                .revealDownTo { state.progress }
                .background(LauncherColors.Background.copy(alpha = 0.97f))
                .clickable(interactionSource = null, indication = null) {}
                .padding(top = topInset + 52.dp)
                .padding(bottom = if (semi) screenHeight * (1f - ShadeState.SEMI_PROGRESS) else 0.dp),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .verticalDragWithVelocity(onDelta = state::dragBy, onEnd = { state.settle(scope, it) })
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (notifications.isEmpty()) "No notifications" else "Notifications",
                    style = type.ui(13.sp, LauncherColors.Placeholder),
                    modifier = Modifier.weight(1f),
                )
                if (notifications.isNotEmpty()) {
                    Text(
                        "Clear all",
                        style = type.ui(12.sp, LauncherColors.Accent),
                        modifier = Modifier.clickable(role = Role.Button, onClick = onDismissAll).padding(8.dp),
                    )
                }
            }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .nestedScroll(connection)
                    .verticalScroll(scroll)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                notifications.take(if (semi) 12 else 6).forEach { item ->
                    NotificationLine(item, onOpenNotification, onDismiss)
                }
                if (!semi) {
                    Text("Quick settings", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(top = 10.dp, start = 4.dp))
                    QuickKind.entries.chunked(2).forEach { pair ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            pair.forEach { kind -> QuickTile(kind, quick, onToggle, Modifier.weight(1f)) }
                            if (pair.size == 1) Box(Modifier.weight(1f))
                        }
                    }
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                            .clip(LauncherShapes.Tile)
                            .background(LauncherColors.Tile)
                            .clickable(role = Role.Button, onClick = onOpenLauncherShade),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Open launcher shade", style = type.ui(13.sp, LauncherColors.Accent, FontWeight.Medium))
                    }
                }
            }
            // Short swipe up here (or on the notifications) puts the shade back.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .verticalDragWithVelocity(onDelta = state::dragBy, onEnd = { state.settle(scope, it) })
                    .clickable(onClickLabel = "Close shade", role = Role.Button) { state.close(scope) }
                    .semantics { contentDescription = "Close shade" },
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(Modifier.padding(top = 10.dp).size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(LauncherColors.Handle))
            }
        }
    }
}

@Composable
private fun NotificationLine(item: NotificationItem, onOpen: (NotificationItem) -> Unit, onDismiss: (NotificationItem) -> Unit) {
    val type = LauncherTheme.type
    Row(
        Modifier
            .fillMaxWidth()
            .clip(LauncherShapes.Tile)
            .background(LauncherColors.Tile)
            .clickable(role = Role.Button) { onOpen(item) }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        PackageIcon(item.packageName, 28.dp)
        Column(Modifier.weight(1f)) {
            Text(item.title, style = type.ui(13.sp, weight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.text.isNotBlank()) {
                Text(item.text, style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(
            Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(16.dp))
                .semantics { contentDescription = "Dismiss notification" }
                .clickable(role = Role.Button) { onDismiss(item) },
            contentAlignment = Alignment.Center,
        ) {
            LineIcon(LineIcons.CLOSE, LauncherColors.Placeholder, size = 12.dp, strokeWidth = 2f)
        }
    }
}

@Composable
private fun QuickTile(kind: QuickKind, quick: QuickState, onToggle: (QuickKind) -> Unit, modifier: Modifier) {
    val type = LauncherTheme.type
    val state = quick.toggle(kind)
    val bg = if (state.on) LauncherColors.Accent else LauncherColors.Tile
    val fg = if (state.on) LauncherColors.OnAccent else LauncherColors.Text
    Row(
        modifier
            .height(52.dp)
            .clip(LauncherShapes.Tile)
            .background(bg)
            .clickable(onClickLabel = kind.label, role = Role.Switch) { onToggle(kind) }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        LineIcon(ShadeIcons.forKind(kind), fg, size = 20.dp, strokeWidth = 1.8f)
        Column(Modifier.weight(1f)) {
            Text(kind.label, style = type.ui(13.sp, fg, FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (state.subtitle.isNotEmpty()) Text(state.subtitle, style = type.ui(11.sp, fg.copy(alpha = 0.8f)), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
