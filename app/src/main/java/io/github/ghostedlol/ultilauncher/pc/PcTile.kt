package io.github.ghostedlol.ultilauncher.pc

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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.components.Tile
import io.github.ghostedlol.ultilauncher.ui.components.TileHeader
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/**
 * The half-width PC link tile. Pure: all state in, all actions out, so the home tile engine
 * can host it anywhere (home, shade, workspace) without a ViewModel.
 */
@Composable
fun PcLinkTileView(
    state: PcLinkState,
    onOpen: () -> Unit,
    onClipboard: () -> Unit,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = LauncherTheme.type
    val online = state is PcLinkState.Online
    Tile(modifier.clickable(onClickLabel = "Open PC link", role = Role.Button, onClick = onOpen)) {
        Column(Modifier.fillMaxSize().padding(14.dp)) {
            TileHeader(
                when (state) {
                    PcLinkState.NotPaired -> "PC link"
                    is PcLinkState.Checking -> state.name
                    is PcLinkState.Online -> state.name
                    is PcLinkState.Offline -> state.name
                },
                LineIcons.MONITOR,
                LauncherColors.Accent,
            )
            Row(
                Modifier.padding(top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val (color, text) = when (state) {
                    PcLinkState.NotPaired -> LauncherColors.Offline to "Not paired"
                    is PcLinkState.Checking -> LauncherColors.Offline to "Checking..."
                    is PcLinkState.Online -> LauncherColors.Online to "Online · ${state.pingMs} ms"
                    is PcLinkState.Offline -> LauncherColors.Offline to "Offline"
                }
                Box(Modifier.size(6.dp).clip(CircleShape).background(color))
                Text(text, style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                TileAction("Clipboard", LineIcons.CLIPBOARD, enabled = online, onClick = onClipboard)
                TileAction("Send", LineIcons.SEND, enabled = online, onClick = onSend)
                // Mirror arrives with phase 7 (scrcpy); shown greyed, not faked.
                TileAction("Mirror", LineIcons.PHONE, enabled = false, onClick = {})
            }
        }
    }
}

@Composable
private fun TileAction(label: String, icon: String, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .width(44.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .then(if (enabled) Modifier.clickable(onClickLabel = label, role = Role.Button, onClick = onClick) else Modifier.semantics { disabled() }),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        LineIcon(icon, LauncherColors.IconLight, size = 20.dp, strokeWidth = 1.7f)
        Text(label, style = LauncherTheme.type.ui(10.sp, LauncherColors.TextMuted, FontWeight.Normal), maxLines = 1)
    }
}
