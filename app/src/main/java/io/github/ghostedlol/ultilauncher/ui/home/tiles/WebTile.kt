package io.github.ghostedlol.ultilauncher.ui.home.tiles

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.ui.components.IconChip
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.components.Tile
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import io.github.ghostedlol.ultilauncher.ui.web.LocalWebTabs
import io.github.ghostedlol.ultilauncher.ui.web.WebTabView

fun TileConfig.webUrl() = setting(TileDefaults.URL)?.ifBlank { null } ?: "https://www.google.com"

fun hostOf(url: String) = runCatching { url.toUri().host }.getOrNull()?.removePrefix("www.") ?: url

/**
 * One live browser tab on the home screen: scroll and tap it in place, or expand it for
 * an address bar, back/forward and full screen. Long-press the header to edit home.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun WebTile(config: TileConfig, actions: TileActions, live: Boolean, onLongPress: () -> Unit, modifier: Modifier = Modifier) {
    val tabs = LocalWebTabs.current
    val tab = tabs?.get(config.id, config.webUrl())
    val type = LauncherTheme.type
    Tile(modifier) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .combinedClickable(onClickLabel = "Open tab", role = Role.Button, onLongClick = onLongPress) { actions.expand(config) }
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IconChip(LineIcons.GLOBE, LauncherColors.IconBlue, size = 26.dp, iconSize = 15.dp)
                Column(Modifier.weight(1f)) {
                    Text(
                        tab?.title?.ifBlank { null } ?: hostOf(config.webUrl()),
                        style = type.ui(13.sp, weight = FontWeight.SemiBold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(hostOf(tab?.url ?: config.webUrl()), style = type.ui(11.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                LineIcon(LineIcons.EXPAND, LauncherColors.TextMuted, size = 16.dp, contentDescription = "Expand tab")
            }
            Box(
                Modifier
                    .padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                    .fillMaxSize()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.White),
            ) {
                if (tab != null && live) {
                    WebTabView(tab, Modifier.fillMaxSize())
                    if (tab.progress in 1..99) {
                        LinearProgressIndicator(
                            progress = { tab.progress / 100f },
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = LauncherColors.Accent,
                            trackColor = Color.Transparent,
                        )
                    }
                } else {
                    Box(Modifier.fillMaxSize().background(LauncherColors.Input), contentAlignment = Alignment.Center) {
                        LineIcon(LineIcons.GLOBE, LauncherColors.Placeholder, size = 28.dp, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
    }
}
