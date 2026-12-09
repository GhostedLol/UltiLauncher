package io.github.ghostedlol.ultilauncher.ui.apps

import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import io.github.ghostedlol.ultilauncher.ui.components.IconChip
import io.github.ghostedlol.ultilauncher.ui.components.Tile
import io.github.ghostedlol.ultilauncher.ui.home.edit.look
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.apps.AppCategory
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.search.AppSearch
import io.github.ghostedlol.ultilauncher.ui.components.AppIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui

/** Page 2: every app in category cards, with a filter field. [groups] is null while loading. */
@Composable
fun AppDrawer(
    groups: List<Pair<AppCategory, List<AppEntry>>>?,
    favouriteKeys: Set<String>,
    actions: AppActions,
    modifier: Modifier = Modifier,
    onOptions: () -> Unit = {},
    recent: List<AppEntry> = emptyList(),
) {
    val type = LauncherTheme.type
    var filter by rememberSaveable { mutableStateOf("") }
    // Recent repeats apps that are also in their category: leave it out of the count and the filter.
    val all = remember(groups) { groups?.filter { it.first != AppCategory.Recent }?.flatMap { it.second }.orEmpty() }
    val shown: List<Pair<AppCategory?, List<AppEntry>>>? = remember(groups, filter) {
        when {
            groups == null -> null
            filter.isBlank() -> groups
            else -> listOf(null to AppSearch.rank(all, filter, limit = Int.MAX_VALUE))
        }
    }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp

    Column(
        modifier
            .fillMaxSize()
            .background(io.github.ghostedlol.ultilauncher.ui.components.pageBackground())
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
            .padding(top = 22.dp),
    ) {
        Row(Modifier.padding(start = 20.dp, end = 12.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Apps", style = type.serif(28.sp), modifier = Modifier.semantics { heading() })
            if (groups != null) {
                Text("${all.size}", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(start = 10.dp, top = 6.dp))
            }
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.minimumInteractiveComponentSize().size(40.dp).clip(CircleShape).clickable(onClickLabel = "Launcher options", role = Role.Button, onClick = onOptions),
                contentAlignment = Alignment.Center,
            ) {
                LineIcon(LineIcons.SETTINGS, LauncherColors.IconMuted, size = 18.dp, strokeWidth = 1.6f, contentDescription = "Launcher options")
            }
        }
        FilterField(filter, { filter = it }, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
        LazyColumn(
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = bottom),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.weight(1f),
        ) {
            if (shown == null) {
                item { SkeletonCard() }
            } else {
                if (filter.isBlank() && recent.isNotEmpty()) {
                    item(key = "recent") { CategoryCard(null, recent, actions, favouriteKeys, title = "Recent", look = LineIcons.CLOCK to LauncherColors.Accent) }
                }
                items(shown, key = { (category, _) -> category?.name ?: "results" }) { (category, apps) ->
                    CategoryCard(category, apps, actions, favouriteKeys)
                }
                if (filter.isNotBlank() && shown.all { it.second.isEmpty() }) {
                    item {
                        Text(
                            "No apps match “$filter”",
                            style = type.ui(14.sp, LauncherColors.TextMuted),
                            modifier = Modifier.padding(start = 12.dp, top = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CategoryCard(
    category: AppCategory?,
    apps: List<AppEntry>,
    actions: AppActions,
    favouriteKeys: Set<String>,
    title: String? = null,
    look: Pair<String, androidx.compose.ui.graphics.Color>? = null,
) {
    if (apps.isEmpty()) return
    val type = LauncherTheme.type
    val (icon, color) = look ?: category?.look() ?: (LineIcons.SEARCH to LauncherColors.Accent)
    Tile(Modifier.fillMaxWidth(), pressable = false) {
        Column(Modifier.padding(top = 12.dp, bottom = 4.dp)) {
            Row(
                Modifier.padding(horizontal = 14.dp).height(28.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                IconChip(icon, color, size = 26.dp, iconSize = 14.dp)
                Text(
                    title ?: category?.label ?: "Results",
                    style = type.ui(14.sp, weight = FontWeight.SemiBold),
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (title == null) Text("${apps.size}", style = type.ui(12.sp, LauncherColors.Placeholder))
            }
            apps.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
                    row.forEach { app ->
                        Box(Modifier.weight(1f)) { AppCell(app, actions, isFavourite = app.key in favouriteKeys) }
                    }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
private fun SkeletonCard() {
    Tile(Modifier.fillMaxWidth(), pressable = false) {
        Column(Modifier.padding(vertical = 12.dp)) {
            repeat(2) {
                Row(Modifier.fillMaxWidth()) { repeat(4) { Box(Modifier.weight(1f)) { SkeletonCell() } } }
            }
        }
    }
}

@Composable
private fun FilterField(value: String, onChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    Row(
        modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(LauncherShapes.Pill)
            .background(LauncherColors.SearchPill)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        LineIcon(LineIcons.SEARCH, LauncherColors.Placeholder, size = 16.dp, strokeWidth = 1.9f)
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Filter apps", style = type.ui(15.sp, LauncherColors.Placeholder))
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = type.ui(15.sp),
                cursorBrush = SolidColor(LauncherColors.Accent),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Filter apps" },
            )
        }
    }
}

@Composable
private fun AppCell(app: AppEntry, actions: AppActions, isFavourite: Boolean) {
    val type = LauncherTheme.type
    AppPressable(app, actions, isFavourite, Modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            AppIcon(app, showBadge = true)
            Text(
                app.label,
                style = type.ui(12.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}

@Composable
private fun SkeletonCell() {
    Column(Modifier.padding(vertical = 8.dp).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(52.dp).clip(RoundedCornerShape(15.dp)).background(LauncherColors.IconTile))
        Box(
            Modifier.padding(top = 10.dp).size(width = 48.dp, height = 8.dp)
                .clip(RoundedCornerShape(4.dp)).background(LauncherColors.IconTile),
        )
    }
}

