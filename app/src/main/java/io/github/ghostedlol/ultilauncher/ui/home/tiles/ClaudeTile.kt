package io.github.ghostedlol.ultilauncher.ui.home.tiles

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.pc.PcLinkState
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.components.Tile
import io.github.ghostedlol.ultilauncher.ui.components.TileHeader
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/**
 * Claude shortcuts: open the Claude app, and start Claude Code remote control on your PC
 * (`claude remote-control`), whose session then opens in the Claude app. Nothing here uses the
 * Claude API.
 */
@Composable
fun ClaudeTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val online = data.pc is PcLinkState.Online
    val running = data.code.sessions.count { it.kind == "remote" && it.running }
    Tile(modifier) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (config.size == TileSize.Small) {
                Shortcut(LineIcons.CHAT, "Open Claude", actions.openClaude)
                Shortcut(LineIcons.MONITOR, "Remote control", actions.startClaudeRemote, enabled = online)
                return@Column
            }
            TileHeader("Claude", LineIcons.CHAT, LauncherColors.IconPurple)
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Shortcut(LineIcons.CHAT, "Open Claude", actions.openClaude)
                Shortcut(LineIcons.MONITOR, "Remote control", actions.startClaudeRemote, enabled = online)
            }
            Text(
                when {
                    data.pc is PcLinkState.NotPaired -> "Pair your PC for remote control"
                    !online -> "PC offline"
                    data.code.supported == false -> "Update the PC companion for remote control"
                    running == 1 -> "1 remote session running on the PC"
                    running > 1 -> "$running remote sessions running on the PC"
                    else -> "Starts Claude Code on your PC, opens it here"
                },
                style = type.ui(11.sp, LauncherColors.TextMuted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ColumnScope.Shortcut(icon: String, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    ShortcutBox(icon, label, onClick, enabled, Modifier.weight(1f).fillMaxWidth())
}

@Composable
private fun RowScope.Shortcut(icon: String, label: String, onClick: () -> Unit, enabled: Boolean = true) {
    ShortcutBox(icon, label, onClick, enabled, Modifier.weight(1f).fillMaxHeight())
}

@Composable
private fun ShortcutBox(icon: String, label: String, onClick: () -> Unit, enabled: Boolean, modifier: Modifier) {
    val alpha = if (enabled) 1f else 0.4f
    Row(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(LauncherColors.IconTile)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            LineIcon(icon, LauncherColors.IconPurple.copy(alpha = alpha), size = 18.dp)
        }
        Text(
            label,
            style = LauncherTheme.type.ui(13.sp, LauncherColors.Text.copy(alpha = alpha), FontWeight.Medium),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
