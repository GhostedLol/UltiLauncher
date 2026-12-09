package io.github.ghostedlol.ultilauncher.ui.foryou

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.people.People
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceItem
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceSpec
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.pc.PcLinkState
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill
import io.github.ghostedlol.ultilauncher.ui.components.HapticEvent
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.components.LocalHaptics
import io.github.ghostedlol.ultilauncher.ui.home.tiles.ContinueRow
import io.github.ghostedlol.ultilauncher.ui.home.tiles.PersonRow
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileContent
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileEditActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileEditOverlay
import io.github.ghostedlol.ultilauncher.ui.home.tiles.SelectedTileActions
import io.github.ghostedlol.ultilauncher.ui.surface.SurfaceDragState
import io.github.ghostedlol.ultilauncher.ui.surface.TileSurface
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** What the For you page can do beyond the tile actions. */
data class ForYouCallbacks(
    val openPcRemote: () -> Unit = {},
    val addTile: () -> Unit = {},
    val moveTile: (String, io.github.ghostedlol.ultilauncher.data.surface.GridRect) -> Unit = { _, _ -> },
    val resizeTile: (String, io.github.ghostedlol.ultilauncher.data.surface.TileFootprint) -> Unit = { _, _ -> },
    val restoreTile: (String) -> Unit = {},
    val openTileSettings: (TileConfig) -> Unit = {},
)

/** How far (dp) to pull down from the top before letting go opens the PC remote. */
private const val PULL_TRIGGER_DP = 96

/**
 * The page left of Home: what you were doing (Continue), who wants you (People) and your own
 * tiles. Pull down from the top to open the PC remote.
 */
@Composable
fun ForYouPage(
    items: List<SurfaceItem>?,
    data: TileData,
    actions: TileActions,
    callbacks: ForYouCallbacks,
    edit: TileEditActions,
    editing: Boolean,
    onEditingChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = LauncherTheme.type
    val haptics = LocalHaptics.current
    val density = LocalDensity.current
    val triggerPx = with(density) { PULL_TRIGGER_DP.dp.toPx() }
    var pull by remember { mutableFloatStateOf(0f) }
    var armed by remember { mutableStateOf(false) }
    val openRemote by rememberUpdatedState(callbacks.openPcRemote)
    val scroll = rememberScrollState()

    // Overscroll at the top becomes the pull; letting go past the trigger opens the remote.
    val connection = remember(triggerPx) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (pull > 0f && available.y < 0f) {
                    val used = maxOf(available.y, -pull)
                    pull += used
                    if (armed && pull < triggerPx) armed = false
                    return Offset(0f, used)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y > 0f && source == NestedScrollSource.UserInput) {
                    pull += available.y * 0.5f
                    if (!armed && pull >= triggerPx) {
                        armed = true
                        haptics.perform(HapticEvent.Switch)
                    }
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                val open = pull >= triggerPx
                val had = pull > 0f
                pull = 0f
                armed = false
                if (open) openRemote()
                return if (had) available else Velocity.Zero
            }
        }
    }

    val people = remember(data.notifications) { People.from(data.notifications, limit = 4) }
    val tabs = remember(data.openTabs) { data.openTabs.sortedByDescending { it.lastUsed }.take(4) }
    val playing = data.nowPlaying
    val dragState = remember { SurfaceDragState() }
    val shown = items?.filterNot { it.placement.minimised }.orEmpty()
    val minimised = items?.filter { it.placement.minimised }.orEmpty()

    Box(
        modifier
            .fillMaxSize()
            .background(LauncherColors.Background)
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)),
    ) {
        PullHint(progress = (pull / triggerPx).coerceIn(0f, 1.2f), armed = armed, pc = data.pc)
        Column(
            Modifier
                .fillMaxSize()
                .graphicsLayer { translationY = pull }
                .nestedScroll(connection)
                .verticalScroll(scroll)
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).union(WindowInsets(bottom = 28.dp)))
                .padding(start = 16.dp, end = 16.dp, top = 22.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("For you", style = type.serif(26.sp))
                    Text("Pull down for your PC", style = type.ui(12.sp, LauncherColors.TextMuted))
                }
                if (editing) {
                    AccentPill("Done", { onEditingChange(false) })
                } else {
                    RoundIcon(LineIcons.MONITOR, "Open PC remote", callbacks.openPcRemote)
                }
            }

            Section("Continue") {
                if (playing == null && tabs.isEmpty()) {
                    Muted("Nothing open. Apps, tabs and music you leave show up here.")
                }
                if (playing != null) {
                    ContinueRow(LineIcons.MUSIC, null, playing.title.ifBlank { "Now playing" }, playing.artist.ifBlank { "Music" }, Modifier.height(44.dp), actions.mediaOpen)
                }
                tabs.forEach { tab ->
                    val sub = when (tab.sourceId) {
                        "browser" -> tab.url?.let { runCatching { Uri.parse(it).host?.removePrefix("www.") }.getOrNull() } ?: "Browser"
                        "claude" -> "Claude"
                        else -> "App"
                    }
                    ContinueRow(tab.icon ?: LineIcons.GRID, tab.packageName, tab.title, sub, Modifier.height(44.dp)) { actions.openTab(tab.id) }
                }
            }

            Section("People") {
                when {
                    !data.notificationAccess -> {
                        Muted("Allow notification access to see who's messaged you.")
                        AccentPill("Allow", actions.requestNotificationAccess)
                    }
                    people.isEmpty() -> Muted("No new messages")
                    else -> people.forEach { person -> PersonRow(person, Modifier.height(44.dp)) { actions.openNotification(person.latest) } }
                }
            }

            Row(Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Your tiles", style = type.ui(13.sp, LauncherColors.TextMuted, FontWeight.Medium), modifier = Modifier.weight(1f))
                Text(
                    "Add",
                    style = type.ui(13.sp, LauncherColors.Accent, FontWeight.Medium),
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = callbacks.addTile).padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            if (items != null && shown.isEmpty()) {
                Muted("Add tiles here for things you check now and then. Hold a tile to move or resize it.")
            }
            if (items != null && shown.isNotEmpty()) {
                TileSurface(
                    spec = SurfaceSpec.Workspace,
                    items = items,
                    editing = editing,
                    dragState = dragState,
                    onMove = callbacks.moveTile,
                    onAutoScroll = { scroll.dispatchRawDelta(it) },
                    onResize = callbacks.resizeTile,
                    arrange = true,
                    selectedOverlay = { item -> SelectedTileActions(item.tileForDrawing(), edit, callbacks.openTileSettings, Modifier.align(Alignment.TopEnd)) },
                    editOverlay = { item ->
                        TileEditOverlay(
                            item.tileForDrawing(),
                            isFirst = shown.firstOrNull()?.id == item.id,
                            isLast = shown.lastOrNull()?.id == item.id,
                            edit = edit,
                            onSettings = callbacks.openTileSettings,
                        )
                    },
                ) { item ->
                    val tile = item.tileForDrawing()
                    Box(
                        Modifier
                            .fillMaxSize()
                            .semantics { customActions = listOf(CustomAccessibilityAction("Edit tiles") { onEditingChange(true); true }) },
                    ) {
                        TileContent(tile, data, actions, liveWeb = false, onLongPress = { onEditingChange(true) }, modifier = Modifier.fillMaxSize())
                    }
                }
            }
            if (minimised.isNotEmpty()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    minimised.take(4).forEach { item ->
                        Text(
                            item.tile.type.label,
                            style = type.ui(12.sp, LauncherColors.Text),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(LauncherColors.Tile)
                                .clickable(role = Role.Button, onClickLabel = "Show ${item.tile.type.label}") { callbacks.restoreTile(item.id) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(LauncherColors.Tile)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(title, style = LauncherTheme.type.ui(13.sp, LauncherColors.TextMuted, FontWeight.Medium))
        content()
    }
}

@Composable
private fun Muted(text: String) {
    Text(text, style = LauncherTheme.type.ui(13.sp, LauncherColors.TextMuted))
}

@Composable
private fun RoundIcon(icon: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(LauncherColors.Tile)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, LauncherColors.IconLight, size = 18.dp)
    }
}

/** Shown above the content while pulling: what letting go will do. */
@Composable
private fun PullHint(progress: Float, armed: Boolean, pc: PcLinkState) {
    if (progress <= 0f) return
    val type = LauncherTheme.type
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 28.dp)
            .graphicsLayer { alpha = progress.coerceAtMost(1f) },
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(32.dp)
                .clip(CircleShape)
                .background(if (armed) LauncherColors.Accent else LauncherColors.Tile),
            contentAlignment = Alignment.Center,
        ) {
            LineIcon(LineIcons.MONITOR, if (armed) LauncherColors.OnAccent else LauncherColors.IconLight, size = 16.dp)
        }
        Text(
            when {
                armed -> "Release for PC remote"
                pc is PcLinkState.NotPaired -> "Pull to pair your PC"
                else -> "Pull for PC remote"
            },
            style = type.ui(13.sp, LauncherColors.Text),
            modifier = Modifier.padding(start = 10.dp),
        )
    }
}
