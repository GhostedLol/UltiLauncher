package io.github.ghostedlol.ultilauncher.ui.shade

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.home.HeaderState
import io.github.ghostedlol.ultilauncher.ui.home.tiles.AccessPrompt
import io.github.ghostedlol.ultilauncher.ui.home.tiles.DismissButton
import io.github.ghostedlol.ultilauncher.ui.home.tiles.NotificationRow
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/**
 * The shade's first stop: a panel at the top with just your notifications, as tall as they
 * need (up to most of the screen, then it scrolls). Pull further for the full shade.
 */
@Composable
fun NotificationPanel(
    header: HeaderState?,
    data: TileData,
    actions: TileActions,
    state: ShadeState,
    onOptions: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = LauncherTheme.type
    val scope = rememberCoroutineScope()
    val maxList = (LocalConfiguration.current.screenHeightDp * 0.62f).dp
    val connection = rememberPanelScrollConnection(state)
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
            .background(LauncherColors.Background)
            .clickable(interactionSource = null, indication = null) {}
            .verticalDragWithVelocity(onDelta = state::dragBy, onEnd = { state.settle(scope, it) })
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
            .padding(start = 16.dp, end = 16.dp, top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(header?.time.orEmpty(), style = type.ui(22.sp, weight = FontWeight.Light))
            if (header != null) {
                Text(
                    "${header.weekday.take(3)}, ${header.day} ${header.month.take(3)}",
                    style = type.ui(12.sp, LauncherColors.TextMuted),
                    modifier = Modifier.padding(start = 10.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            data.device?.let { Text("${it.batteryPercent}%", style = type.ui(13.sp, LauncherColors.IconLight), modifier = Modifier.padding(end = 6.dp)) }
            PanelIcon(LineIcons.SETTINGS, "Launcher options", onOptions)
            PanelIcon(LineIcons.CHEVRON_DOWN, "Open full shade") { state.open(scope) }
        }
        NotificationList(data, actions, Modifier.heightIn(max = maxList).nestedScroll(connection))
        Box(
            Modifier.fillMaxWidth().clickable(onClickLabel = "Open full shade", role = Role.Button) { state.open(scope) }.padding(top = 2.dp, bottom = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(Modifier.size(width = 40.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(LauncherColors.Handle))
        }
    }
}

/**
 * Notifications sized to their content: Clear all, then one row each (swipe sideways or tap X
 * to clear). Scrolls once it reaches the height its [modifier] allows.
 */
@Composable
fun NotificationList(data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val items = data.notifications
    Column(
        modifier
            .fillMaxWidth()
            .clip(LauncherShapes.Tile)
            .background(LauncherColors.Tile)
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Notifications", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.weight(1f).semantics { heading() })
            if (items.isNotEmpty()) {
                Text(
                    "Clear all",
                    style = type.ui(12.sp, LauncherColors.Accent),
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable(role = Role.Button, onClick = actions.dismissAllNotifications).padding(4.dp),
                )
            }
        }
        when {
            !data.notificationAccess -> AccessPrompt("See notifications here", actions)
            items.isEmpty() -> Text("No notifications", style = type.ui(13.sp, LauncherColors.TextMuted), modifier = Modifier.padding(bottom = 4.dp))
            else -> Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items.forEach { item ->
                    androidx.compose.runtime.key(item.key) {
                        NotificationRow(item, data, actions, trailing = { DismissButton { actions.dismissNotification(item) } })
                    }
                }
            }
        }
    }
}

@Composable
private fun PanelIcon(icon: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(LauncherShapes.Pill).clickable(onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, LauncherColors.IconLight, size = 18.dp, contentDescription = label)
    }
}

/** Scrolling past either end of the list moves the shade (down: full shade, up: close). */
@Composable
private fun rememberPanelScrollConnection(state: ShadeState): NestedScrollConnection {
    val scope = rememberCoroutineScope()
    return remember(state) {
        object : NestedScrollConnection {
            private var moved = false

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // Once the shade is moving, it keeps the gesture.
                if (moved) {
                    state.dragBy(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (available.y != 0f && source == NestedScrollSource.UserInput) {
                    moved = true
                    state.dragBy(available.y)
                    return Offset(0f, available.y)
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!moved) return Velocity.Zero
                moved = false
                state.settle(scope, available.y)
                return available
            }
        }
    }
}
