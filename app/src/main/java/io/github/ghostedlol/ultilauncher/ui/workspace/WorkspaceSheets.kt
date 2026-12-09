package io.github.ghostedlol.ultilauncher.ui.workspace

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceItem
import io.github.ghostedlol.ultilauncher.data.surface.WorkspaceEngine
import io.github.ghostedlol.ultilauncher.ui.components.IconChip
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.home.edit.Sheet
import io.github.ghostedlol.ultilauncher.ui.home.edit.SheetTitle
import io.github.ghostedlol.ultilauncher.ui.home.edit.SaveRow
import io.github.ghostedlol.ultilauncher.ui.home.edit.look
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/**
 * "Also open...": choose which other workspace tiles open together with [tileId]
 * (see [WorkspaceEngine]). Saves the chosen ids; an empty choice clears the link.
 */
@Composable
fun AlsoOpenSheet(
    tileId: String,
    items: List<SurfaceItem>,
    onSave: (Set<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    val type = LauncherTheme.type
    val me = items.firstOrNull { it.id == tileId }
    val others = items.filter { it.id != tileId }
    var chosen by remember { mutableStateOf(me?.let { WorkspaceEngine.relatedIds(it, items) }.orEmpty().toSet()) }
    Sheet(onDismiss) {
        SheetTitle("Also open…")
        Text(
            "When you open ${me?.tile?.let(::windowTitle) ?: "this tile"} from the chip row, these open with it.",
            style = type.ui(12.sp, LauncherColors.TextMuted),
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
        )
        if (others.isEmpty()) {
            Text(
                "Add more tiles to the workspace first.",
                style = type.ui(14.sp, LauncherColors.TextMuted),
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp),
            )
        } else {
            LazyColumn(Modifier.heightIn(max = 380.dp), contentPadding = PaddingValues(horizontal = 12.dp)) {
                items(others, key = { it.id }) { other ->
                    val selected = other.id in chosen
                    val (icon, color) = other.tile.type.look()
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(LauncherShapes.Input)
                            .semantics { toggleableState = ToggleableState(selected) }
                            .clickable(role = Role.Checkbox) { chosen = if (selected) chosen - other.id else chosen + other.id }
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        IconChip(icon, color, size = 36.dp, iconSize = 18.dp)
                        Column(Modifier.weight(1f)) {
                            Text(windowTitle(other.tile), style = type.ui(14.sp))
                            if (other.placement.minimised) Text("Minimised", style = type.ui(11.sp, LauncherColors.TextMuted))
                        }
                        Box(
                            Modifier.size(22.dp).clip(CircleShape)
                                .background(if (selected) LauncherColors.Accent else Color.Transparent)
                                .border(1.5.dp, if (selected) LauncherColors.Accent else LauncherColors.InputBorder, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) LineIcon(LineIcons.CHECK, LauncherColors.OnAccent, size = 14.dp, strokeWidth = 2.4f)
                        }
                    }
                }
            }
            SaveRow { onSave(chosen) }
        }
    }
}
