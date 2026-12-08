package io.github.ghostedlol.ultilauncher.browser.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ghostedlol.ultilauncher.browser.BrowserController
import io.github.ghostedlol.ultilauncher.browser.BrowserTab
import io.github.ghostedlol.ultilauncher.browser.Urls
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import java.text.DateFormat
import java.util.Date

/** Grid of open tabs with thumbnails (private tabs show none). Tap to switch, X to close. */
@Composable
internal fun TabSwitcher(
    tabs: List<BrowserTab>,
    activeId: String,
    controller: BrowserController,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val thumbnails by controller.thumbnails.collectAsStateWithLifecycle()
    Column(modifier) {
        PanelHeader("${tabs.size} tabs", onBack = onClose) {
            BarIcon(LineIcons.PLUS, "New tab", onClick = {
                controller.newTab(false)
                onClose()
            })
            BarIcon(BrowserIcons.INCOGNITO, "New private tab", tint = LauncherColors.IconPurple, onClick = {
                controller.newTab(true)
                onClose()
            })
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(tabs.sortedByDescending { it.lastUsed }, key = { it.id }) { tab ->
                val thumb = thumbnails[tab.id]
                Column(
                    Modifier
                        .clip(LauncherShapes.Input)
                        .background(LauncherColors.Tile)
                        .then(if (tab.id == activeId) Modifier.border(2.dp, LauncherColors.Accent, LauncherShapes.Input) else Modifier)
                        .clickable(onClickLabel = "Open tab") {
                            controller.select(tab.id)
                            onClose()
                        },
                ) {
                    Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (tab.incognito) {
                            LineIcon(BrowserIcons.INCOGNITO, LauncherColors.IconPurple, size = 14.dp)
                            Box(Modifier.padding(start = 6.dp))
                        }
                        Text(
                            if (tab.incognito) "Private tab" else Urls.title(tab.title, tab.url).ifBlank { "New tab" },
                            style = LauncherTheme.type.ui(12.sp, weight = FontWeight.Medium),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        BarIcon(LineIcons.CLOSE, "Close tab", onClick = { controller.close(tab.id) })
                    }
                    Box(
                        Modifier.fillMaxWidth().height(150.dp).padding(start = 8.dp, end = 8.dp, bottom = 8.dp)
                            .clip(RoundedCornerShape(12.dp)).background(LauncherColors.Input),
                        contentAlignment = Alignment.TopCenter,
                    ) {
                        if (thumb != null && !tab.incognito) {
                            Image(thumb.asImageBitmap(), contentDescription = null, contentScale = ContentScale.FillWidth, modifier = Modifier.fillMaxWidth())
                        } else {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                LineIcon(
                                    if (tab.incognito) BrowserIcons.INCOGNITO else LineIcons.GLOBE,
                                    LauncherColors.Placeholder,
                                    size = 28.dp,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BookmarksPanel(controller: BrowserController, onOpen: (String) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val bookmarks by controller.bookmarks.collectAsStateWithLifecycle()
    Column(modifier) {
        PanelHeader("Bookmarks", onBack = onClose)
        if (bookmarks.isEmpty()) {
            Empty("No bookmarks yet. Use Add bookmark in the page menu.")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(bookmarks, key = { it.url }) { b ->
                    PageRow(
                        BrowserIcons.STAR, Urls.title(b.title, b.url), Urls.display(b.url),
                        onClick = { onOpen(b.url) },
                        trailing = { BarIcon(LineIcons.TRASH, "Remove bookmark", onClick = { controller.removeBookmark(b.url) }) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun HistoryPanel(controller: BrowserController, onOpen: (String) -> Unit, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val history by controller.history.collectAsStateWithLifecycle()
    val format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
    Column(modifier) {
        PanelHeader("History", onBack = onClose) {
            if (history.isNotEmpty()) {
                Text(
                    "Clear all",
                    style = LauncherTheme.type.ui(13.sp, LauncherColors.Accent, FontWeight.Medium),
                    modifier = Modifier.clip(LauncherShapes.Pill).clickable(onClickLabel = "Clear history", onClick = controller::clearHistory)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                )
            }
        }
        if (history.isEmpty()) {
            Empty("Pages you visit show up here. Private tabs are never recorded.")
        } else {
            LazyColumn(Modifier.fillMaxSize()) {
                items(history, key = { "${it.url}@${it.visited}" }) { entry ->
                    PageRow(
                        LineIcons.CLOCK, Urls.title(entry.title, entry.url),
                        "${Urls.display(entry.url)} · ${format.format(Date(entry.visited))}",
                        onClick = { onOpen(entry.url) },
                        trailing = { BarIcon(LineIcons.CLOSE, "Remove from history", onClick = { controller.removeHistory(entry) }) },
                    )
                }
            }
        }
    }
}

@Composable
private fun Empty(text: String) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.TopCenter) {
        Text(text, style = LauncherTheme.type.ui(13.sp, LauncherColors.TextMuted), modifier = Modifier.padding(top = 48.dp))
    }
}
