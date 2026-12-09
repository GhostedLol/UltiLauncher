package io.github.ghostedlol.ultilauncher.ui.home.tiles

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.shade.BrightnessTile
import io.github.ghostedlol.ultilauncher.ui.shade.ClaudeBarTile
import io.github.ghostedlol.ultilauncher.ui.shade.LauncherOptionsTile
import io.github.ghostedlol.ultilauncher.ui.shade.NotificationListTile
import io.github.ghostedlol.ultilauncher.ui.shade.ToggleTile
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** Edit-mode operations on one tile. */
data class TileEditActions(
    val moveUp: (TileConfig) -> Unit = {},
    val moveDown: (TileConfig) -> Unit = {},
    val resize: (TileConfig) -> Unit = {},
    val remove: (TileConfig) -> Unit = {},
    /** Moves the tile to the other surface (Home to Shade and back); null hides the button. */
    val moveToSurface: ((TileConfig) -> Unit)? = null,
    val moveToSurfaceLabel: String = "Move to Shade",
    /** Moves the tile to the Workspace page; null hides the button. */
    val moveToWorkspace: ((TileConfig) -> Unit)? = null,
)

/** Draws the right composable for [config]. */
@Composable
fun TileContent(config: TileConfig, data: TileData, actions: TileActions, liveWeb: Boolean, onLongPress: () -> Unit, modifier: Modifier = Modifier) {
    when (config.type) {
        TileType.Claude -> ClaudeTile(config, data, actions, modifier)
        TileType.Google -> GoogleTile(config, data, actions, modifier)
        TileType.Microsoft -> MicrosoftTile(config, data, actions, modifier)
        TileType.PcLink -> PcLinkTile(config, data, actions, modifier)
        TileType.Communication -> MessagesTile(config, data, actions, modifier)
        TileType.Notifications -> NotificationsTile(config, data, actions, modifier)
        TileType.Video -> VideoTile(config, data, actions, modifier)
        TileType.NowPlaying -> NowPlayingTile(config, data, actions, modifier)
        TileType.Stocks -> StocksTile(config, data, actions, modifier)
        TileType.Web -> WebTile(config, actions, liveWeb, onLongPress, modifier)
        TileType.Weather -> WeatherTile(config, data, actions, modifier)
        TileType.Notes -> NotesTile(config, actions, modifier)
        TileType.AppFolder -> AppFolderTile(config, data, actions, modifier)
        TileType.Device -> DeviceTile(config, data, actions, modifier)
        TileType.Toggle -> ToggleTile(config, data, actions, modifier)
        TileType.Brightness -> BrightnessTile(data, actions, modifier)
        TileType.ClaudeBar -> ClaudeBarTile(config, data, actions, modifier)
        TileType.LauncherOptions -> LauncherOptionsTile(data, actions, modifier)
        TileType.NotificationList -> NotificationListTile(config, data, actions, modifier)
        TileType.Clock -> ClockTile(config, actions, modifier)
        TileType.Timer -> TimerTile(config, actions, modifier)
        TileType.Photos -> PhotosTile(config, data, actions, modifier)
        TileType.People -> PeopleTile(config, data, actions, modifier)
        TileType.RecentApps -> RecentAppsTile(config, data, actions, modifier)
        TileType.AndroidSettings -> AndroidSettingsTile(config, actions, modifier)
        TileType.Countdown -> CountdownTile(config, actions, modifier)
        TileType.Continue -> ContinueTile(config, data, actions, modifier)
        TileType.PcRemote -> PcRemoteTile(config, data, actions, modifier)
    }
}

/** Edit-mode overlay: dims the tile, blocks its controls and shows move/size/settings/remove. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TileEditOverlay(
    config: TileConfig,
    isFirst: Boolean,
    isLast: Boolean,
    edit: TileEditActions,
    onSettings: (TileConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = LauncherTheme.type
    Box(
        modifier
            .fillMaxSize()
            .clip(LauncherShapes.Tile)
            .background(Color.Black.copy(alpha = 0.55f))
            .pointerInput(Unit) {}, // swallow touches without exposing a button to screen readers
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "${config.type.label} · ${config.size.label}",
                style = type.ui(12.sp, Color.White, FontWeight.Medium),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                EditButton(LineIcons.CHEVRON_UP, "Move up", enabled = !isFirst) { edit.moveUp(config) }
                EditButton(LineIcons.CHEVRON_DOWN, "Move down", enabled = !isLast) { edit.moveDown(config) }
                EditButton(LineIcons.RESIZE, "Change size", enabled = config.type.sizes.size > 1) { edit.resize(config) }
                if (config.type.hasSettings) EditButton(LineIcons.SETTINGS, "Tile settings") { onSettings(config) }
                edit.moveToSurface?.let { move -> EditButton(LineIcons.ARROW_UP_RIGHT, edit.moveToSurfaceLabel) { move(config) } }
                edit.moveToWorkspace?.let { move -> EditButton(LineIcons.MONITOR, "Move to For you") { move(config) } }
                EditButton(LineIcons.TRASH, "Remove tile", tint = LauncherColors.Down) { edit.remove(config) }
            }
        }
    }
}

/**
 * The small action pill on a tile picked with hold-and-release (next to its resize handles):
 * settings, move to the other surface, remove.
 */
@Composable
fun SelectedTileActions(config: TileConfig, edit: TileEditActions, onSettings: (TileConfig) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .padding(8.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.72f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (config.type.hasSettings) EditButton(LineIcons.SETTINGS, "Tile settings") { onSettings(config) }
        edit.moveToSurface?.let { move -> EditButton(LineIcons.ARROW_UP_RIGHT, edit.moveToSurfaceLabel) { move(config) } }
        EditButton(LineIcons.TRASH, "Remove tile", tint = LauncherColors.Down) { edit.remove(config) }
    }
}

@Composable
private fun EditButton(icon: String, label: String, enabled: Boolean = true, tint: Color = Color.White, onClick: () -> Unit) {
    Box(
        Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (enabled) 0.16f else 0.05f))
            .clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, tint.copy(alpha = if (enabled) 1f else 0.3f), size = 17.dp, contentDescription = label)
    }
}

/**
 * Long-press anywhere on a tile, even over its buttons, without stealing their taps or
 * the list's scrolling. Once it fires, the rest of the gesture is swallowed.
 */
fun Modifier.longPressAnywhere(enabled: Boolean, onLongPress: () -> Unit): Modifier =
    if (!enabled) this else pointerInput(onLongPress) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val slop = viewConfiguration.touchSlop
            val ended = withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                awaitEndOrMove(down, slop)
                true
            }
            if (ended == null) {
                onLongPress()
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    event.changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
    }

/** Returns when the finger lifts, moves past [slop], or something else consumes the gesture. */
private suspend fun AwaitPointerEventScope.awaitEndOrMove(down: PointerInputChange, slop: Float) {
    while (true) {
        val event = awaitPointerEvent(PointerEventPass.Initial)
        val change = event.changes.firstOrNull { it.id == down.id } ?: return
        if (!change.pressed || change.isConsumed) return
        if ((change.position - down.position).getDistance() > slop) return
    }
}

