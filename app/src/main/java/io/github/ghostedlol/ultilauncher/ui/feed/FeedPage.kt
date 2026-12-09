package io.github.ghostedlol.ultilauncher.ui.feed

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ghostedlol.ultilauncher.data.feed.FeedItem
import io.github.ghostedlol.ultilauncher.data.feed.FeedKind
import io.github.ghostedlol.ultilauncher.data.feed.FeedSource
import io.github.ghostedlol.ultilauncher.notifications.NotificationItem
import io.github.ghostedlol.ultilauncher.shell.ui.PackageIcon
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.components.RemoteImage
import io.github.ghostedlol.ultilauncher.ui.components.Tile
import io.github.ghostedlol.ultilauncher.ui.components.TileHeader
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui

private const val NOTIFICATIONS_COLLAPSED = 4

/**
 * The far-left page: notifications on top, then the latest videos from the YouTube channels
 * you follow, then posts from subreddits and news feeds. [openVideo] hands links to the
 * YouTube app; [openLink] uses the launcher's browser.
 */
@Composable
fun FeedPage(
    data: TileData,
    actions: TileActions,
    visible: Boolean,
    openVideo: (String) -> Unit,
    openLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FeedViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val type = LauncherTheme.type
    val state by viewModel.state.collectAsStateWithLifecycle()
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    var editing by remember { mutableStateOf(false) }
    var allNotifications by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(visible, sources) { if (visible && sources != null) viewModel.refresh() }
    LaunchedEffect(Unit) { viewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() } }

    val videos = remember(state.items) { state.items.filter { it.kind == FeedKind.YouTube } }
    val posts = remember(state.items) { state.items.filter { it.kind != FeedKind.YouTube } }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 24.dp

    LazyColumn(
        modifier.fillMaxSize().background(LauncherColors.Background).windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 16.dp, bottom = bottom),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            Row(Modifier.fillMaxWidth().padding(start = 8.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Feed", style = type.serif(28.sp), modifier = Modifier.weight(1f).semantics { heading() })
                if (state.loading) Text("Updating…", style = type.ui(12.sp, LauncherColors.Placeholder), modifier = Modifier.padding(end = 6.dp))
                HeaderButton(LineIcons.REFRESH, "Refresh feed") { viewModel.refresh(force = true) }
                HeaderButton(LineIcons.PLUS, "Channels and feeds") { editing = true }
            }
        }

        item(key = "notifications") {
            NotificationsCard(data, actions, expanded = allNotifications, onToggle = { allNotifications = !allNotifications })
        }

        if (sources?.isEmpty() == true) {
            item(key = "empty") {
                Tile(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        TileHeader("Follow things", LineIcons.TV, LauncherColors.IconRed)
                        Text(
                            "Add YouTube channels (@name), subreddits (r/name) or any news feed link. New videos and posts show up here.",
                            style = type.ui(13.sp, LauncherColors.TextMuted),
                        )
                        AccentPill("Add channels and feeds", { editing = true })
                    }
                }
            }
        }

        if (videos.isNotEmpty()) {
            item(key = "videos-title") { SectionTitle("Videos") }
            item(key = "videos") {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
                    items(videos.take(30), key = { it.url }) { video -> VideoCard(video) { openVideo(video.url) } }
                }
            }
        }

        if (posts.isNotEmpty()) {
            item(key = "posts-title") { SectionTitle("Posts and news") }
            items(posts, key = { "post:" + it.url }) { post -> PostRow(post) { openLink(post.url) } }
        }

        if (state.failed.isNotEmpty()) {
            item(key = "failed") {
                Text(
                    "Couldn't load: ${state.failed.joinToString()}",
                    style = type.ui(12.sp, LauncherColors.Placeholder),
                    modifier = Modifier.padding(horizontal = 8.dp),
                )
            }
        }
    }

    if (editing) SourcesDialog(sources.orEmpty(), onAdd = viewModel::add, onRemove = viewModel::remove, onDismiss = { editing = false })
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = LauncherTheme.type.ui(13.sp, LauncherColors.Placeholder),
        modifier = Modifier.padding(start = 8.dp, top = 6.dp).semantics { heading() },
    )
}

@Composable
private fun HeaderButton(icon: String, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(40.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, LauncherColors.IconMuted, size = 18.dp, contentDescription = label)
    }
}

@Composable
private fun NotificationsCard(data: TileData, actions: TileActions, expanded: Boolean, onToggle: () -> Unit) {
    val type = LauncherTheme.type
    val list = data.notifications.sortedByDescending { it.postTime }
    Tile(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 12.dp)) {
            TileHeader("Notifications", LineIcons.BELL, LauncherColors.IconYellow, modifier = Modifier.padding(horizontal = 14.dp)) {
                if (list.isNotEmpty()) {
                    Text(
                        "Clear all",
                        style = type.ui(12.sp, LauncherColors.Accent),
                        modifier = Modifier.clickable(role = Role.Button, onClick = actions.dismissAllNotifications).padding(6.dp),
                    )
                }
            }
            when {
                !data.notificationAccess -> {
                    Text(
                        "Allow notification access to see them here.",
                        style = type.ui(13.sp, LauncherColors.TextMuted),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    )
                    AccentPill("Allow", actions.requestNotificationAccess, Modifier.padding(horizontal = 14.dp))
                }
                list.isEmpty() -> Text(
                    "You're all caught up",
                    style = type.ui(13.sp, LauncherColors.TextMuted),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                )
                else -> {
                    val shown = if (expanded) list else list.take(NOTIFICATIONS_COLLAPSED)
                    shown.forEach { item -> NotificationRow(item, actions) }
                    if (list.size > NOTIFICATIONS_COLLAPSED) {
                        Text(
                            if (expanded) "Show less" else "Show all ${list.size}",
                            style = type.ui(12.sp, LauncherColors.Accent),
                            modifier = Modifier.padding(horizontal = 14.dp).clickable(role = Role.Button, onClick = onToggle).padding(vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(item: NotificationItem, actions: TileActions) {
    val type = LauncherTheme.type
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClickLabel = "Open ${item.title}") { actions.openNotification(item) }
            .padding(start = 14.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PackageIcon(item.packageName, 28.dp)
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.title.ifBlank { "Notification" }, style = type.ui(13.sp, weight = FontWeight.SemiBold), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Text("  " + ageLabel(item.postTime), style = type.ui(11.sp, LauncherColors.Placeholder))
            }
            if (item.text.isNotBlank()) Text(item.text, style = type.ui(12.sp, LauncherColors.TextMuted), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier.size(36.dp).clip(CircleShape).clickable(role = Role.Button, onClickLabel = "Dismiss") { actions.dismissNotification(item) },
            contentAlignment = Alignment.Center,
        ) {
            LineIcon(LineIcons.CLOSE, LauncherColors.Placeholder, size = 12.dp, strokeWidth = 2f, contentDescription = "Dismiss ${item.title}")
        }
    }
}

@Composable
private fun VideoCard(video: FeedItem, onClick: () -> Unit) {
    val type = LauncherTheme.type
    Column(
        Modifier.width(232.dp).clip(LauncherShapes.Tile).background(LauncherColors.Tile).clickable(role = Role.Button, onClickLabel = "Play ${video.title}", onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).background(LauncherColors.IconTile)) {
            RemoteImage(video.thumbnail, contentDescription = null, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(video.title, style = type.ui(13.sp, weight = FontWeight.Medium), maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.height(36.dp))
            Text(
                listOf(video.author ?: video.sourceLabel, ageLabel(video.publishedMillis)).filter { it.isNotBlank() }.joinToString(" · "),
                style = type.ui(11.sp, LauncherColors.TextMuted),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun PostRow(post: FeedItem, onClick: () -> Unit) {
    val type = LauncherTheme.type
    Tile(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open ${post.title}", onClick = onClick).padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    listOf(post.sourceLabel, ageLabel(post.publishedMillis)).filter { it.isNotBlank() }.joinToString(" · "),
                    style = type.ui(11.sp, if (post.kind == FeedKind.Reddit) LauncherColors.IconOrange else LauncherColors.TextMuted),
                    maxLines = 1,
                )
                Text(post.title, style = type.ui(14.sp), maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            if (post.thumbnail != null) {
                RemoteImage(post.thumbnail, contentDescription = null, modifier = Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)).background(LauncherColors.IconTile))
            }
        }
    }
}

@Composable
private fun SourcesDialog(sources: List<FeedSource>, onAdd: (String, () -> Unit) -> Unit, onRemove: (FeedSource) -> Unit, onDismiss: () -> Unit) {
    val type = LauncherTheme.type
    var input by remember { mutableStateOf("") }
    val submit = { if (input.isNotBlank()) onAdd(input) { input = "" } }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LauncherColors.Tile,
        title = { Text("Channels and feeds", style = type.ui(16.sp, weight = FontWeight.SemiBold)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    Modifier.fillMaxWidth().clip(LauncherShapes.Input).background(LauncherColors.Input).padding(start = 12.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.weight(1f).padding(vertical = 10.dp)) {
                        if (input.isEmpty()) Text("@channel, r/subreddit or feed link", style = type.ui(14.sp, LauncherColors.Placeholder))
                        BasicTextField(
                            value = input,
                            onValueChange = { input = it },
                            singleLine = true,
                            textStyle = type.ui(14.sp),
                            cursorBrush = SolidColor(LauncherColors.Accent),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submit() }),
                            modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Channel, subreddit or feed to add" },
                        )
                    }
                    HeaderButton(LineIcons.PLUS, "Add", submit)
                }
                if (sources.isEmpty()) {
                    Text("Nothing followed yet.", style = type.ui(12.sp, LauncherColors.TextMuted))
                }
                sources.forEach { source ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LineIcon(
                            when (source.kind) {
                                FeedKind.YouTube -> LineIcons.TV
                                FeedKind.Reddit -> LineIcons.CHAT
                                FeedKind.Rss -> LineIcons.BOOK
                            },
                            LauncherColors.IconMuted,
                            size = 16.dp,
                        )
                        Text(source.label, style = type.ui(14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                        HeaderButton(LineIcons.TRASH, "Remove ${source.label}") { onRemove(source) }
                    }
                }
                Spacer(Modifier.height(2.dp))
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = LauncherColors.Accent) } },
    )
}
