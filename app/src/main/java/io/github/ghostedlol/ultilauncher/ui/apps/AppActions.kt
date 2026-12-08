package io.github.ghostedlol.ultilauncher.ui.apps

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** What can be done to an app from the drawer, favourites or search. */
data class AppActions(
    val launch: (AppEntry) -> Unit = {},
    val addFavourite: (AppEntry) -> Unit = {},
    val removeFavourite: (AppEntry) -> Unit = {},
    val openInfo: (AppEntry) -> Unit = {},
    val uninstall: (AppEntry) -> Unit = {},
    /** Opens the category picker; null hides "Move to category…". */
    val moveToCategory: ((AppEntry) -> Unit)? = null,
)

/** Tap launches; long-press opens a small menu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppPressable(
    entry: AppEntry,
    actions: AppActions,
    isFavourite: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    val type = LauncherTheme.type
    Box(
        modifier.combinedClickable(
            role = Role.Button,
            onClickLabel = "Open ${entry.label}",
            onLongClickLabel = "Options for ${entry.label}",
            onLongClick = { menuOpen = true },
            onClick = { actions.launch(entry) },
        ),
    ) {
        content()
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            containerColor = LauncherColors.Input,
            shape = RoundedCornerShape(14.dp),
        ) {
            val items = buildList {
                if (isFavourite) add("Remove from favourites" to actions.removeFavourite)
                else add("Add to favourites" to actions.addFavourite)
                actions.moveToCategory?.let { add("Move to category…" to it) }
                add("App info" to actions.openInfo)
                add("Uninstall" to actions.uninstall)
            }
            items.forEach { (label, action) ->
                DropdownMenuItem(
                    text = { Text(label, style = type.ui(14.sp)) },
                    onClick = {
                        menuOpen = false
                        action(entry)
                    },
                )
            }
        }
    }
}
