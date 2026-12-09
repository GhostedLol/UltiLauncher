package io.github.ghostedlol.ultilauncher.browser.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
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
import io.github.ghostedlol.ultilauncher.ui.components.IconChip
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** Round icon button used in the browser's bars. */
@Composable
internal fun BarIcon(icon: String, label: String, modifier: Modifier = Modifier, enabled: Boolean = true, tint: Color = LauncherColors.IconLight, onClick: () -> Unit) {
    Box(
        modifier.minimumInteractiveComponentSize().size(40.dp).clip(CircleShape).clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, tint.copy(alpha = if (enabled) 1f else 0.35f), size = 19.dp, contentDescription = label)
    }
}

/** Header of a full-screen browser panel: back arrow, title and optional trailing actions. */
@Composable
internal fun PanelHeader(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 8.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIcon(LineIcons.ARROW_LEFT, "Back", onClick = onBack)
        Text(title, style = LauncherTheme.type.ui(17.sp, weight = FontWeight.SemiBold), modifier = Modifier.weight(1f).padding(start = 6.dp))
        trailing()
    }
}

/** One row in a list of pages (bookmarks, history, suggestions). */
@Composable
internal fun PageRow(
    icon: String,
    title: String,
    subtitle: String?,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        LineIcon(icon, LauncherColors.TextMuted, size = 18.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = LauncherTheme.type.ui(14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(subtitle, style = LauncherTheme.type.ui(12.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        trailing()
    }
}

/** A row in the page menu and the settings sheet. */
@Composable
internal fun MenuRow(
    icon: String,
    iconColor: Color,
    title: String,
    subtitle: String? = null,
    enabled: Boolean = true,
    trailing: @Composable () -> Unit = {},
    toggled: Boolean? = null,
    onClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(LauncherShapes.Input)
            .clickable(enabled = enabled, role = if (toggled != null) Role.Switch else Role.Button, onClick = onClick)
            .semantics { if (toggled != null) toggleableState = ToggleableState(toggled) }
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        IconChip(icon, iconColor, size = 36.dp, iconSize = 18.dp)
        Column(Modifier.weight(1f)) {
            Text(title, style = LauncherTheme.type.ui(15.sp, weight = FontWeight.Medium))
            if (subtitle != null) Text(subtitle, style = LauncherTheme.type.ui(12.sp, LauncherColors.TextMuted))
        }
        trailing()
    }
}

/** Small text pill, e.g. the "Private" tag in the address bar. */
@Composable
internal fun Tag(text: String, color: Color) {
    Text(
        text,
        style = LauncherTheme.type.ui(11.sp, color, FontWeight.Medium),
        modifier = Modifier.clip(CircleShape).background(color.copy(alpha = 0.16f)).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}
