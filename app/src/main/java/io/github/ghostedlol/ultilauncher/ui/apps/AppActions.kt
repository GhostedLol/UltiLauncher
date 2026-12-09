package io.github.ghostedlol.ultilauncher.ui.apps

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import io.github.ghostedlol.ultilauncher.ui.components.ActionSheet
import io.github.ghostedlol.ultilauncher.ui.components.ActionSheetItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import io.github.ghostedlol.ultilauncher.system.LaunchOrigin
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
    /** Hides the app from the drawer and search; null hides the menu item. */
    val hide: ((AppEntry) -> Unit)? = null,
    /** Pins the app as a permanent tab in the bar; null hides the menu item. */
    val pinTab: ((AppEntry) -> Unit)? = null,
    /** Opens the app in a window on the desktop (Workspace); null hides the menu item. */
    val openWindow: ((AppEntry) -> Unit)? = null,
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
    val view = LocalView.current
    val haptics = io.github.ghostedlol.ultilauncher.ui.components.LocalHaptics.current
    var bounds by remember { mutableStateOf<android.graphics.Rect?>(null) }
    Box(
        modifier
            .then(io.github.ghostedlol.ultilauncher.ui.components.PressScaleIcon)
            .onGloballyPositioned { coords ->
                val r = coords.boundsInWindow()
                bounds = android.graphics.Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
            }
            .combinedClickable(
                role = Role.Button,
                onClickLabel = "Open ${entry.label}",
                onLongClickLabel = "Options for ${entry.label}",
                onLongClick = {
                    haptics.perform(io.github.ghostedlol.ultilauncher.ui.components.HapticEvent.LongPress)
                    menuOpen = true
                },
                onClick = {
                    bounds?.let { LaunchOrigin.mark(view, it) }
                    actions.launch(entry)
                },
            ),
    ) {
        content()
        ActionSheet(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            containerColor = LauncherColors.Input,
            shape = RoundedCornerShape(14.dp),
        ) {
            val items = buildList {
                if (isFavourite) add("Remove from favourites" to actions.removeFavourite)
                else add("Add to favourites" to actions.addFavourite)
                actions.moveToCategory?.let { add("Move to category…" to it) }
                actions.pinTab?.let { add("Pin as tab" to it) }
                actions.openWindow?.let { add("Open in a window" to it) }
                actions.hide?.let { add("Hide from apps" to it) }
                add("App info" to actions.openInfo)
                add("Uninstall" to actions.uninstall)
            }
            items.forEach { (label, action) ->
                ActionSheetItem(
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
