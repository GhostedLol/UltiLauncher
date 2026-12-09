package io.github.ghostedlol.ultilauncher.ui.search

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.search.SearchResults
import io.github.ghostedlol.ultilauncher.data.search.SystemShortcut
import io.github.ghostedlol.ultilauncher.data.search.VideoProvider
import io.github.ghostedlol.ultilauncher.ui.components.AppIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** Callbacks from the search screen. */
data class SearchCallbacks(
    val onQueryChange: (String) -> Unit = {},
    val onClose: () -> Unit = {},
    val onSubmit: () -> Unit = {},
    val onLaunch: (AppEntry) -> Unit = {},
    val onPlayStore: (String) -> Unit = {},
    val onAskClaude: (String) -> Unit = {},
    val onVideo: (VideoProvider, String) -> Unit = { _, _ -> },
    val onWeb: (String) -> Unit = {},
    /** Copies a calculator answer to the clipboard. */
    val onCopyAnswer: (String) -> Unit = {},
    val onSystemShortcut: (SystemShortcut) -> Unit = {},
)

/** Full-screen universal search (docs/mockups/FinalSearch.dc.html). */
@Composable
fun SearchScreen(
    query: String,
    results: SearchResults,
    playStore: AppEntry?,
    callbacks: SearchCallbacks,
    autoFocus: Boolean = true,
) {
    val type = LauncherTheme.type
    val focus = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { focus.requestFocus() }

    Column(
        Modifier
            .fillMaxSize()
            .background(LauncherColors.Background.copy(alpha = 0.84f))
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .imePadding()
            .padding(start = 20.dp, end = 20.dp, top = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(LauncherShapes.Pill)
                    .background(LauncherColors.SearchPill)
                    .border(1.5.dp, LauncherColors.Accent, LauncherShapes.Pill)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LineIcon(LineIcons.SEARCH, LauncherColors.IconMuted, size = 17.dp, strokeWidth = 1.9f)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) {
                        Text("Search apps, Play Store, web", style = type.ui(16.sp, LauncherColors.Placeholder), maxLines = 1)
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = callbacks.onQueryChange,
                        singleLine = true,
                        textStyle = type.ui(16.sp),
                        cursorBrush = SolidColor(LauncherColors.Accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { callbacks.onSubmit() }),
                        modifier = Modifier
                            .fillMaxWidth()
                            .focusRequester(focus)
                            .semantics { contentDescription = "Search" },
                    )
                }
                if (query.isNotEmpty()) {
                    Box(
                        Modifier.size(32.dp).clickable(onClickLabel = "Clear", role = Role.Button) { callbacks.onQueryChange("") },
                        contentAlignment = Alignment.Center,
                    ) {
                        LineIcon(LineIcons.CLOSE, LauncherColors.TextMuted, size = 16.dp, strokeWidth = 2f, contentDescription = "Clear")
                    }
                }
            }
            Text(
                "Cancel",
                style = type.ui(14.sp, LauncherColors.IconLight),
                modifier = Modifier.clickable(role = Role.Button, onClick = callbacks.onClose).padding(vertical = 12.dp).minimumInteractiveComponentSize(),
            )
        }

        LazyColumn(Modifier.weight(1f)) {
            if (!results.isEmpty) results(results, playStore, callbacks)
        }
    }
}

private fun LazyListScope.results(results: SearchResults, playStore: AppEntry?, callbacks: SearchCallbacks) {
    val q = results.query
    results.answer?.let { answer ->
        item(key = "answer") { AnswerCard(q, answer) { callbacks.onCopyAnswer(answer) } }
    }
    if (results.apps.isNotEmpty()) {
        item { SectionLabel("Apps", top = 18) }
        items(results.apps, key = { it.key }) { app -> InstalledRow(app) { callbacks.onLaunch(app) } }
    }
    if (results.settings.isNotEmpty()) {
        item { SectionLabel("Settings", top = 18) }
        items(results.settings, key = { "settings-${it.name}" }) { shortcut ->
            LinkRow(onClick = { callbacks.onSystemShortcut(shortcut) }, height = 52) {
                Box(
                    Modifier.size(34.dp).clip(RoundedCornerShape(10.dp)).background(LauncherColors.IconTile),
                    contentAlignment = Alignment.Center,
                ) {
                    LineIcon(LineIcons.SETTINGS, LauncherColors.IconLight, size = 17.dp, strokeWidth = 1.7f)
                }
                Text(shortcut.label, style = LauncherTheme.type.ui(15.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                LineIcon(LineIcons.ARROW_UP_RIGHT, LauncherColors.Placeholder, size = 14.dp, strokeWidth = 2f)
            }
        }
    }
    if (results.showPlayStore) {
        item { SectionLabel("Not installed · from Play Store", top = 18) }
        item { PlayStoreRow(q, playStore) { callbacks.onPlayStore(q) } }
    }
    item {
        LinkRow(onClick = { callbacks.onAskClaude(q) }, height = 48) {
            LineIcon(LineIcons.CHAT, LauncherColors.Accent, size = 18.dp, strokeWidth = 1.7f)
            Text(
                "Ask Claude about “$q”",
                style = LauncherTheme.type.ui(15.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            LineIcon(LineIcons.CHEVRON_RIGHT, LauncherColors.Placeholder, size = 14.dp, strokeWidth = 2f)
        }
    }
    item { SectionLabel("Watch", top = 14) }
    items(results.video, key = { "video-${it.name}" }) { provider ->
        LinkRow(onClick = { callbacks.onVideo(provider, q) }, height = 44) {
            Box(
                Modifier.size(width = 48.dp, height = 28.dp).clip(RoundedCornerShape(6.dp)).background(LauncherColors.IconTile),
                contentAlignment = Alignment.Center,
            ) {
                LineIcon(LineIcons.PLAY, LauncherColors.IconRed, size = 11.dp, filled = true)
            }
            Text(q, style = LauncherTheme.type.ui(14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            Text(provider.label, style = LauncherTheme.type.ui(12.sp, LauncherColors.TextMuted))
        }
    }
    item { SectionLabel("Web", top = 14) }
    items(results.web, key = { "web-$it" }) { text ->
        LinkRow(onClick = { callbacks.onWeb(text) }, height = 44) {
            LineIcon(LineIcons.SEARCH, LauncherColors.TextMuted, size = 16.dp, strokeWidth = 1.9f)
            Text(text, style = LauncherTheme.type.ui(14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            LineIcon(LineIcons.ARROW_UP_RIGHT, LauncherColors.Placeholder, size = 14.dp, strokeWidth = 2f)
        }
    }
}

@Composable
private fun SectionLabel(text: String, top: Int) {
    Text(
        text,
        style = LauncherTheme.type.ui(13.sp, LauncherColors.Placeholder),
        modifier = Modifier.padding(top = top.dp, bottom = 2.dp).semantics { heading() },
    )
}

@Composable
private fun LinkRow(onClick: () -> Unit, height: Int, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Column {
        Row(
            Modifier.fillMaxWidth().height(height.dp).clickable(role = Role.Button, onClick = onClick),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            content = content,
        )
        HorizontalDivider(thickness = 1.dp, color = LauncherColors.Divider)
    }
}

@Composable
private fun InstalledRow(app: AppEntry, onClick: () -> Unit) {
    val type = LauncherTheme.type
    LinkRow(onClick = onClick, height = 72) {
        AppIcon(app, showBadge = true)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(app.label, style = type.ui(16.sp, weight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(app.category.label, style = type.ui(12.sp, LauncherColors.TextMuted))
        }
    }
}

@Composable
private fun PlayStoreRow(query: String, playStore: AppEntry?, onInstall: () -> Unit) {
    val type = LauncherTheme.type
    LinkRow(onClick = onInstall, height = 72) {
        if (playStore != null) {
            AppIcon(playStore)
        } else {
            Box(Modifier.size(52.dp).clip(RoundedCornerShape(15.dp)).background(LauncherColors.IconTile))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(query, style = type.ui(16.sp, weight = FontWeight.Medium), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Search Google Play", style = type.ui(12.sp, LauncherColors.TextMuted))
        }
        Box(
            Modifier
                .height(34.dp)
                .clip(LauncherShapes.Pill)
                .background(LauncherColors.Accent)
                .clickable(onClickLabel = "Install from Play Store", role = Role.Button, onClick = onInstall)
                .padding(horizontal = 18.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text("Install", style = type.ui(13.sp, LauncherColors.OnAccent, FontWeight.SemiBold))
        }
    }
}

/** Calculator result, Spotlight style: the sum small, the answer large in serif. Tap copies. */
@Composable
private fun AnswerCard(expression: String, answer: String, onCopy: () -> Unit) {
    val type = LauncherTheme.type
    Column(
        Modifier
            .padding(top = 18.dp)
            .fillMaxWidth()
            .clip(LauncherShapes.Tile)
            .background(LauncherColors.Tile)
            .clickable(onClickLabel = "Copy $answer", role = Role.Button, onClick = onCopy)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(expression, style = type.ui(13.sp, LauncherColors.TextMuted), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("= $answer", style = type.serif(34.sp, LauncherColors.Text), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("Tap to copy", style = type.ui(11.sp, LauncherColors.Placeholder))
    }
}
