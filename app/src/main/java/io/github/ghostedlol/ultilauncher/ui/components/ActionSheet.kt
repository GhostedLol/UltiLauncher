package io.github.ghostedlol.ultilauncher.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors

/**
 * A bottom sheet for menus, in place of a floating dropdown: the Claude app opens its menus this
 * way. Same shape as `DropdownMenu` (expanded flag, dismiss callback, rows as content) so a menu
 * can be swapped over by renaming it; [containerColor] and [shape] are accepted for that reason
 * and the sheet keeps its own look.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActionSheet(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    @Suppress("UNUSED_PARAMETER") containerColor: Color = Color.Unspecified,
    @Suppress("UNUSED_PARAMETER") shape: Shape? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (!expanded) return
    ModalBottomSheet(
        onDismissRequest = onDismissRequest,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = LauncherColors.Tile,
        contentColor = LauncherColors.Text,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(modifier.padding(bottom = 24.dp), content = content)
    }
}

/** One row of an [ActionSheet]: at least 52dp tall, label on the left. */
@Composable
fun ActionSheetItem(
    text: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        text()
    }
}
