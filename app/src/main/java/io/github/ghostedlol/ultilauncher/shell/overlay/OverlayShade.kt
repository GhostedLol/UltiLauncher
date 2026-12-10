package io.github.ghostedlol.ultilauncher.shell.overlay

import io.github.ghostedlol.ultilauncher.ui.home.tiles.SwipeToClear
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceItem
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceSpec
import io.github.ghostedlol.ultilauncher.notifications.NotificationItem
import io.github.ghostedlol.ultilauncher.shell.ui.PackageIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileContent
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeState
import io.github.ghostedlol.ultilauncher.ui.shade.rememberShadeDismissConnection
import io.github.ghostedlol.ultilauncher.ui.shade.revealDownTo
import io.github.ghostedlol.ultilauncher.ui.shade.verticalDragWithVelocity
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** Rounded lower corners of the overlay shade, shared with the bar's grab handle. */
val OverlayCorner = 28.dp

/**
 * The swipe-down panel drawn over other apps by the accessibility overlay. Same behaviour as the
 * launcher's shade: a short pull rests half way showing the notifications, a longer pull opens
 * it fully, a short swipe up puts it back.
 *
 * It uses the launcher's own tiles (the toggles and brightness slider you set up in the launcher's
 * shade, in your theme), laid out in the same grid. Tiles that need a keyboard or an app screen
 * (Claude bar, options, anything else) stay in the launcher's shade, one tap away.
 */
@Composable
fun OverlayShadePanel(
    state: ShadeState,
    notifications: List<NotificationItem>,
    data: TileData,
    actions: TileActions,
    tiles: List<SurfaceItem>,
    topInset: Dp,
    screenHeight: Dp,
    onOpenNotification: (NotificationItem) -> Unit,
    onDismiss: (NotificationItem) -> Unit,
    onDismissAll: () -> Unit,
    onOpenLauncherShade: () -> Unit,
    onAskClaude: () -> Unit,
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
                .background(Color.Black.copy(alpha = 0.45f * state.progress))
                .clickable(interactionSource = null, indication = null) { state.close(scope) },
        )
        Column(
            Modifier
                .fillMaxSize()
                .revealDownTo(OverlayCorner) { state.progress }
                .background(LauncherColors.Background.copy(alpha = 0.98f))
                .clickable(interactionSource = null, indication = null) {}
                .padding(top = topInset + OVERLAY_BAR_HEIGHT)
                .padding(bottom = if (semi) screenHeight * (1f - ShadeState.SEMI_PROGRESS) else 0.dp),
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .nestedScroll(connection)
                    .verticalScroll(scroll)
                    .padding(horizontal = 16.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (!semi) {
                    StaticTileGrid(tiles, SurfaceSpec.Shade) { item ->
                        TileContent(item.tileForDrawing(), data, actions, liveWeb = false, onLongPress = {}, modifier = Modifier.fillMaxSize())
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PanelButton("Ask Claude", LineIcons.SPARK, onAskClaude, Modifier.weight(1f))
                        PanelButton("Launcher shade", LineIcons.GRID, onOpenLauncherShade, Modifier.weight(1f))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (notifications.isEmpty()) "No notifications" else "Notifications",
                        style = type.ui(13.sp, LauncherColors.Placeholder),
                        modifier = Modifier.weight(1f),
                    )
                    if (notifications.isNotEmpty()) {
                        Text(
                            "Clear all",
                            style = type.ui(12.sp, LauncherColors.Accent, FontWeight.Medium),
                            modifier = Modifier.clip(LauncherShapes.Pill).clickable(role = Role.Button, onClick = onDismissAll).padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
                notifications.take(if (semi) 12 else 8).forEach { item ->
                    SwipeToClear(onClear = { onDismiss(item) }) { NotificationCard(item, onOpenNotification, onDismiss) }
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
                Box(Modifier.padding(top = 12.dp).size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(LauncherColors.Handle))
            }
        }
    }
}

/** Height of the tab bar under the status row, so the panel starts right below both. */
private val OVERLAY_BAR_HEIGHT = 56.dp

/**
 * Lays [items] on the shade grid exactly where the shared surface would, without any editing
 * gestures (the overlay has no back dispatcher or keyboard, so the editable surface can't run here).
 */
@Composable
private fun StaticTileGrid(items: List<SurfaceItem>, spec: SurfaceSpec, tile: @Composable (SurfaceItem) -> Unit) {
    if (items.isEmpty()) return
    val grid = spec.grid
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cellW = grid.cellWidthDp(maxWidth.value)
        val rows = items.maxOf { it.rect.bottom }
        Box(Modifier.fillMaxWidth().height(grid.heightDp(rows).dp)) {
            items.forEach { item ->
                key(item.id) {
                    val r = item.rect
                    Box(
                        Modifier
                            .offset((r.col * (cellW + grid.gapDp)).dp, (r.row * (grid.rowUnitDp + grid.gapDp)).dp)
                            .size((r.colSpan * cellW + (r.colSpan - 1) * grid.gapDp).dp, grid.heightDp(r.rowSpan).dp),
                    ) { tile(item) }
                }
            }
        }
    }
}

@Composable
private fun PanelButton(label: String, icon: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .height(42.dp)
            .clip(LauncherShapes.Pill)
            .background(LauncherColors.Tile)
            .border(BorderStroke(1.dp, LauncherColors.Divider), LauncherShapes.Pill)
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        LineIcon(icon, LauncherColors.Accent, size = 16.dp, strokeWidth = 1.8f)
        Text(label, style = LauncherTheme.type.ui(13.sp, LauncherColors.Text, FontWeight.Medium), modifier = Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun NotificationCard(item: NotificationItem, onOpen: (NotificationItem) -> Unit, onDismiss: (NotificationItem) -> Unit) {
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
        PackageIcon(item.packageName, 30.dp)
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
