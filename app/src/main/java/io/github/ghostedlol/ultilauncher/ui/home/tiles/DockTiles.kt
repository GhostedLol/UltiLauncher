package io.github.ghostedlol.ultilauncher.ui.home.tiles

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.pc.PcApp
import io.github.ghostedlol.ultilauncher.pc.remote.PcRemoteViewModel
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.components.Tile
import io.github.ghostedlol.ultilauncher.ui.components.TileHeader
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** The apps you chose, in the same layout as the Recent tile. */
@Composable
fun DockTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val keys = config.folderKeys()
    val apps = remember(keys, data.apps) { keys.mapNotNull { key -> data.apps.firstOrNull { it.key == key } } }
    Tile(modifier) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TileHeader("Dock", LineIcons.GRID, LauncherColors.IconBlue) {
                SettingsButton { actions.openTileSettings(config) }
            }
            if (apps.isEmpty()) {
                AccentPill("Choose apps", onClick = { actions.openTileSettings(config) })
            } else {
                AppGrid(apps, actions.launch, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

/** The PC programs a tile was set up with. */
fun TileConfig.pcApps(): List<PcApp> = setting(TileDefaults.PC_APPS)?.split('\n').orEmpty().mapNotNull { line ->
    val tab = line.indexOf('\t')
    if (tab <= 0) null else PcApp(line.substring(0, tab), line.substring(tab + 1))
}

/** Buttons that open chosen programs on the paired PC. */
@Composable
fun PcAppsTile(config: TileConfig, actions: TileActions, modifier: Modifier = Modifier) {
    val apps = config.pcApps()
    Tile(modifier) {
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TileHeader("PC apps", LineIcons.GRID, LauncherColors.IconTeal) {
                SettingsButton { actions.openTileSettings(config) }
            }
            if (apps.isEmpty()) {
                AccentPill("Choose PC apps", onClick = { actions.openTileSettings(config) })
            } else {
                PcAppButtons(apps, Modifier.weight(1f).fillMaxWidth())
            }
        }
    }
}

@Composable
private fun PcAppButtons(apps: List<PcApp>, modifier: Modifier) {
    val viewModel: PcRemoteViewModel = hiltViewModel()
    val context = LocalContext.current
    val type = LauncherTheme.type
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    BoxWithConstraints(modifier) {
        val (cols, rows) = appGridFit(maxWidth, maxHeight, 36.dp, labels = true)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
            apps.take(cols * rows).chunked(cols).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { app ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Button, onClickLabel = "Open ${app.name} on the PC") { viewModel.launch(app) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            // The PC sends no icons: the first letter stands in.
                            Box(Modifier.size(36.dp).clip(RoundedCornerShape(10.dp)).background(LauncherColors.Input), contentAlignment = Alignment.Center) {
                                Text(app.name.take(1).uppercase(), style = type.ui(16.sp, weight = FontWeight.SemiBold))
                            }
                            Text(
                                app.name,
                                style = type.ui(10.sp, LauncherColors.TextMuted),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(top = 3.dp),
                            )
                        }
                    }
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
