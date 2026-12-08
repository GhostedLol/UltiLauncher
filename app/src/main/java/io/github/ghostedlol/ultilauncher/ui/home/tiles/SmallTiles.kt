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

/** Microsoft tile. Rows open the apps; unread counts and meetings need Microsoft sign-in (phase 8). */
@Composable
fun MicrosoftTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    val outlook = data.notifications.count { it.packageName == Packages.OUTLOOK }
    val teams = data.notifications.count { it.packageName == Packages.TEAMS }
    Tile(modifier) {
        Column(Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            TileHeader("Microsoft", LineIcons.GRID, LauncherColors.IconBlue)
            val wide = config.size == TileSize.Wide
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SmallRow(LineIcons.MAIL, LauncherColors.IconBlue, if (outlook > 0) "Outlook · $outlook" else "Outlook", Modifier.weight(1f)) {
                    actions.openApp(Packages.OUTLOOK)
                }
                if (wide) {
                    SmallRow(LineIcons.PEOPLE, LauncherColors.IconPurple, if (teams > 0) "Teams · $teams" else "Teams", Modifier.weight(1f)) {
                        actions.openApp(Packages.TEAMS)
                    }
                }
            }
            if (!wide) {
                SmallRow(LineIcons.PEOPLE, LauncherColors.IconPurple, if (teams > 0) "Teams · $teams" else "Teams") {
                    actions.openApp(Packages.TEAMS)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(verticalAlignment = Alignment.CenterVertically) {
                listOf("Word" to Packages.WORD, "Excel" to Packages.EXCEL, "OneDrive" to Packages.ONEDRIVE)
                    .forEachIndexed { i, (label, pkg) ->
                        if (i > 0) Text(" · ", style = type.ui(12.sp, LauncherColors.TextMuted))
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
