package io.github.ghostedlol.ultilauncher.ui.shade

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.surface.GridRect
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceItem
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceEngine
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceSpec
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.home.HeaderState
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.autoFit
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileContent
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileEditActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileEditOverlay
import io.github.ghostedlol.ultilauncher.ui.home.tiles.SelectedTileActions
import io.github.ghostedlol.ultilauncher.ui.surface.EdgeDrop
import io.github.ghostedlol.ultilauncher.ui.surface.EdgeDropStrip
import io.github.ghostedlol.ultilauncher.ui.surface.SurfaceDragState
import io.github.ghostedlol.ultilauncher.ui.surface.TileSurface
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** What the shade chrome can trigger. Defaults are no-ops for previews and screenshot tests. */
data class ShadeCallbacks(
    val close: () -> Unit = {},
    val startEditing: () -> Unit = {},
    val stopEditing: () -> Unit = {},
    val addTile: () -> Unit = {},
    val openOptions: () -> Unit = {},
    val openTileSettings: (TileConfig) -> Unit = {},
    val moveTile: (String, GridRect) -> Unit = { _, _ -> },
    val resizeTile: (String, io.github.ghostedlol.ultilauncher.data.surface.TileFootprint) -> Unit = { _, _ -> },
)

/**
 * The shade page: clock and status on top, then the shade's tiles on the shared [TileSurface]
 * (toggles, brightness, Claude bar, launcher options, notifications), flat and in the launcher's
 * colours. [items] is null while the layout loads. Stateless: [ShadeHost] drives it.
 */
private val NotificationTileTypes = setOf(TileType.NotificationList, TileType.Notifications)

@Composable
fun ShadeContent(
    header: HeaderState?,
    items: List<SurfaceItem>?,
    data: TileData,
    actions: TileActions,
    callbacks: ShadeCallbacks,
    modifier: Modifier = Modifier,
    editing: Boolean = false,
    edit: TileEditActions = TileEditActions(),
    nestedScrollModifier: Modifier = Modifier,
    handleModifier: Modifier = Modifier,
    dragState: SurfaceDragState = remember { SurfaceDragState() },
    edgeDrop: EdgeDrop? = null,
    /** Half-open shade: only the header and the notifications. */
    semi: Boolean = false,
    /** Space kept free at the bottom while [semi], so the content fits the visible half. */
    semiBottomPad: androidx.compose.ui.unit.Dp = 0.dp,
) {
    val scroll = rememberScrollState()
    val semiNow = semi && !editing
    // Notification tiles only take space while there is something to show (always while editing).
    val hideNotifications = !editing && (!data.notificationsReady || (data.notificationAccess && data.notifications.isEmpty()))
    val shownItems = remember(items, hideNotifications, semiNow) {
        when {
            items == null -> items
            semiNow -> SurfaceEngine.flow(items.filter { it.tile.type in NotificationTileTypes }, SurfaceSpec.Shade)
            hideNotifications -> SurfaceEngine.flow(items.filterNot { it.tile.type in NotificationTileTypes }, SurfaceSpec.Shade)
            else -> items
        }
    }
    // Slightly see-through: the blurred home shows behind, like Android's own panel.
    Box(modifier.fillMaxSize().background(LauncherColors.Background.copy(alpha = 0.9f))) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Top))
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
                .padding(bottom = if (semiNow) semiBottomPad else 0.dp),
        ) {
            ShadeHeader(header, data, editing, callbacks, Modifier.then(if (editing) Modifier else handleModifier).padding(top = 18.dp, start = 20.dp, end = 20.dp))
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(nestedScrollModifier)
                    .verticalScroll(scroll)
                    .padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 12.dp),
            ) {
                if (shownItems != null) {
                    val items = SurfaceEngine.applyAuto(shownItems, SurfaceSpec.Shade) { tile, cols -> autoFit(tile, data, cols) }
                    TileSurface(
                        spec = SurfaceSpec.Shade,
                        items = items,
                        editing = editing,
                        dragState = dragState,
                        edgeDrop = edgeDrop,
                        onMove = callbacks.moveTile,
                        onResize = callbacks.resizeTile,
                        onAutoScroll = { scroll.dispatchRawDelta(it) },
                        arrange = true,
                        selectedOverlay = { item -> SelectedTileActions(item.tileForDrawing(), edit, callbacks.openTileSettings, Modifier.align(Alignment.TopEnd)) },
                        editOverlay = { item -> TileEditOverlay(item.tileForDrawing(), isFirst = items.firstOrNull()?.id == item.id, isLast = items.lastOrNull()?.id == item.id, edit = edit, onSettings = callbacks.openTileSettings) },
                    ) { item ->
                        Box(Modifier.fillMaxSize()) {
                            TileContent(item.tileForDrawing(), data, actions, liveWeb = false, onLongPress = callbacks.startEditing, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            }
            // Swipe up here (or anywhere on the content, or press back) to close.
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .then(handleModifier)
                    .clickable(onClickLabel = "Close shade", role = Role.Button, onClick = callbacks.close)
                    .semantics { contentDescription = "Close shade" },
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(Modifier.padding(top = 10.dp).size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(LauncherColors.Handle))
            }
        }
        EdgeDropStrip(dragState, edgeDrop, Modifier.align(Alignment.BottomCenter))
    }
}

@Composable
private fun ShadeHeader(header: HeaderState?, data: TileData, editing: Boolean, callbacks: ShadeCallbacks, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    if (editing) {
        Row(
            modifier
                .fillMaxWidth()
                .clip(LauncherShapes.Tile)
                .background(LauncherColors.Accent.copy(alpha = 0.14f))
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Editing shade", style = type.ui(14.sp, weight = FontWeight.SemiBold), modifier = Modifier.weight(1f))
            HeaderPill("Add tile", LineIcons.PLUS, callbacks.addTile)
            Box(
                Modifier.height(34.dp).clip(LauncherShapes.Pill).background(LauncherColors.Accent)
                    .clickable(role = Role.Button, onClick = callbacks.stopEditing).padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("Done", style = type.ui(13.sp, LauncherColors.OnAccent, FontWeight.SemiBold))
            }
        }
        return
    }
    Row(modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Column {
            Text(header?.time.orEmpty(), style = type.ui(30.sp, weight = FontWeight.Light).copy(lineHeight = 32.sp))
            if (header != null) {
                Text("${header.weekday.take(3)}, ${header.day} ${header.month.take(3)}", style = type.ui(12.sp, LauncherColors.TextMuted))
            }
        }
        Spacer(Modifier.weight(1f))
        data.device?.let { Text("${it.batteryPercent}%", style = type.ui(13.sp, LauncherColors.IconLight)) }
        HeaderIcon(LineIcons.PENCIL, "Edit shade", callbacks.startEditing)
        HeaderIcon(LineIcons.SETTINGS, "Launcher options", callbacks.openOptions)
    }
}

@Composable
private fun HeaderIcon(icon: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.minimumInteractiveComponentSize().size(40.dp).clip(LauncherShapes.Pill).clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, LauncherColors.IconLight, size = 19.dp, strokeWidth = 1.7f, contentDescription = label)
    }
}

@Composable
private fun HeaderPill(label: String, icon: String, onClick: () -> Unit) {
    Row(
        Modifier.height(34.dp).clip(LauncherShapes.Pill).background(LauncherColors.Tile)
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LineIcon(icon, LauncherColors.IconLight, size = 14.dp, strokeWidth = 1.7f)
        Text(label, style = LauncherTheme.type.ui(12.sp))
    }
}

/**
 * Slides [ShadeContent] down over home by [state]'s progress and swallows touches so nothing
 * underneath reacts. Compose it only while `state.visible`.
 */
@Composable
fun ShadeHost(
    state: ShadeState,
    editing: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable (nested: Modifier, handle: Modifier) -> Unit,
) {
    val connection = rememberShadeDismissConnection(state, enabled = !editing)
    val scope = rememberCoroutineScope()
    Box(
        modifier
            .fillMaxSize()
            .revealDownTo { state.progress }
            .clickable(interactionSource = null, indication = null) {},
    ) {
        content(
            Modifier.nestedScroll(connection),
            Modifier.verticalDragWithVelocity(
                onDelta = { if (!editing) state.dragBy(it) },
                onEnd = { if (!editing) state.settle(scope, it) },
            ),
        )
    }
}
