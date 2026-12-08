package io.github.ghostedlol.ultilauncher.ui.apps

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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

/** Page 2: every app, grouped by category, with a filter field. [groups] is null while loading. */
@Composable
fun AppDrawer(
    groups: List<Pair<AppCategory, List<AppEntry>>>?,
    favouriteKeys: Set<String>,
    actions: AppActions,
    modifier: Modifier = Modifier,
) {
    val type = LauncherTheme.type
    var filter by rememberSaveable { mutableStateOf("") }
    val all = remember(groups) { groups?.flatMap { it.second }.orEmpty() }
    val shown: List<Pair<String, List<AppEntry>>>? = remember(groups, filter) {
        when {
            groups == null -> null
            filter.isBlank() -> groups.map { (category, apps) -> category.label to apps }
            else -> listOf("Results" to AppSearch.rank(all, filter, limit = Int.MAX_VALUE))
        }
    }
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding() + 16.dp

    Column(
        modifier
            .fillMaxSize()
            .background(LauncherColors.Background)
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal))
            .padding(top = 22.dp),
    ) {
        Row(Modifier.padding(horizontal = 20.dp).height(40.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Apps", style = type.serif(28.sp), modifier = Modifier.weight(1f).semantics { heading() })
            if (groups != null) Text("${all.size}", style = type.ui(13.sp, LauncherColors.Placeholder))
        }
        FilterField(filter, { filter = it }, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 4.dp, bottom = bottom),
            modifier = Modifier.weight(1f),
        ) {
            if (shown == null) {
                items(12) { SkeletonCell() }
            } else {
                shown.forEach { (label, apps) ->
                    item(key = "header-$label", span = { GridItemSpan(maxLineSpan) }) {
                        Text(
                            label,
                            style = type.ui(13.sp, LauncherColors.Placeholder),
                            modifier = Modifier.padding(start = 12.dp, top = 18.dp, bottom = 6.dp).semantics { heading() },
                        )
                    }
                    items(apps, key = { "$label-${it.key}" }) { app ->
                        AppCell(app, actions, isFavourite = app.key in favouriteKeys)
                    }
                }
                if (filter.isNotBlank() && shown.all { it.second.isEmpty() }) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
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
            AppIcon(app)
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

