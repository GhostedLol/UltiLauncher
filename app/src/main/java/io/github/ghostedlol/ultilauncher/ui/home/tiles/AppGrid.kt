package io.github.ghostedlol.ultilauncher.ui.home.tiles

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.ui.components.AppIcon
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** How many columns and rows of [iconSize] icons fit in a [width] by [height] area. */
fun appGridFit(width: Dp, height: Dp, iconSize: Dp, labels: Boolean): Pair<Int, Int> {
    val cellW = if (labels) maxOf(iconSize + 16.dp, 56.dp) else iconSize + 12.dp
    val cellH = iconSize + (if (labels) 18.dp else 0.dp) + 6.dp
    val cols = (width.value / cellW.value).toInt().coerceAtLeast(1)
    val rows = (height.value / cellH.value).toInt().coerceAtLeast(1)
    return cols to rows
}

/**
 * App icons that fill whatever space the tile has: a thin, wide tile gets one row, a narrow, tall
 * one gets several. [apps] beyond what fits are left out (the tile is the preview, not the list).
 */
@Composable
fun AppGrid(
    apps: List<AppEntry>,
    onLaunch: (AppEntry) -> Unit,
    modifier: Modifier = Modifier,
    iconSize: Dp = 40.dp,
    onLongPress: ((AppEntry) -> Unit)? = null,
) {
    val type = LauncherTheme.type
    BoxWithConstraints(modifier) {
        // Labels only when each cell is wide enough for a short name.
        val labels = maxWidth >= 150.dp
        val (cols, rows) = appGridFit(maxWidth, maxHeight, iconSize, labels)
        val shown = apps.take(cols * rows)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
            shown.chunked(cols).forEach { row ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    row.forEach { app ->
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(role = Role.Button, onClickLabel = "Open ${app.label}") { onLaunch(app) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            AppIcon(app, size = iconSize)
                            if (labels) {
                                Text(
                                    app.label,
                                    style = type.ui(10.sp, LauncherColors.TextMuted),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(top = 3.dp),
                                )
                            }
                        }
                    }
                    // Keep the last row's icons in the same columns as the rows above.
                    repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}
