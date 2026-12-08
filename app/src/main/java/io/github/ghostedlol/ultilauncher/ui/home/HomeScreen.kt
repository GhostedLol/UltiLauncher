package io.github.ghostedlol.ultilauncher.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ghostedlol.ultilauncher.R
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.UltiLauncherTheme

@Composable
fun HomeScreen(viewModel: HomeViewModel = hiltViewModel()) {
    val header by viewModel.header.collectAsStateWithLifecycle()
    HomeContent(header)
}

/** Home page 1, phase 1: header, grab handle and search row. Tiles arrive in phase 2. */
@Composable
fun HomeContent(header: HeaderState?) {
    Box(
        Modifier
            .fillMaxSize()
            .background(LauncherColors.Background)
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)),
    ) {
        GrabHandle(Modifier.align(Alignment.TopCenter))
        HomeHeader(
            header,
            Modifier
                .padding(top = 22.dp, start = 20.dp, end = 20.dp)
                .fillMaxWidth()
                .height(64.dp),
        )
        SearchRow(
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets(bottom = 16.dp)))
                .padding(horizontal = 16.dp),
        )
    }
}

/** 40×4 handle, 6dp from the top; moved below a camera cutout when there is one. */
@Composable
private fun GrabHandle(modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val cutoutTop = with(density) { WindowInsets.displayCutout.getTop(density).toDp() }
    val description = stringResource(R.string.cd_quick_settings)
    Box(
        modifier
            .padding(top = if (cutoutTop > 0.dp) cutoutTop + 4.dp else 6.dp)
            .size(width = 40.dp, height = 4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(LauncherColors.Handle)
            .semantics { contentDescription = description },
    )
}

@Composable
private fun HomeHeader(state: HeaderState?, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    Row(
        modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (state == null) return@Row
        Text(state.day, style = type.dayNumber)
        Column {
            Text(state.weekday, style = type.dateLabel)
            Text(state.month, style = type.dateLabel.copy(color = LauncherColors.TextMuted))
        }
        Spacer(Modifier.weight(1f))
        Text(
            state.time,
            style = type.clock,
            modifier = Modifier
                .align(Alignment.Top)
                .padding(top = 6.dp),
        )
    }
}

/** Search pill and all-apps button. Wired up in phase 2. */
@Composable
private fun SearchRow(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .weight(1f)
                .height(52.dp)
                .clip(LauncherShapes.Pill)
                .background(LauncherColors.SearchPill)
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            LineIcon(LineIcons.SEARCH, tint = LauncherColors.Placeholder, size = 17.dp, strokeWidth = 1.9f)
            Text(
                stringResource(R.string.search_hint),
                style = LauncherTheme.type.search,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            LineIcon(
                LineIcons.MIC,
                tint = LauncherColors.IconMuted,
                size = 17.dp,
                contentDescription = stringResource(R.string.cd_voice_search),
            )
        }
        AllAppsButton()
    }
}

@Composable
private fun AllAppsButton() {
    val description = stringResource(R.string.cd_all_apps)
    Box(
        Modifier
            .size(52.dp)
            .clip(LauncherShapes.Pill)
            .background(LauncherColors.SearchPill)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(19.dp)) {
            val unit = size.minDimension / 24f
            for (y in listOf(6f, 12f, 18f)) for (x in listOf(6f, 12f, 18f)) {
                drawCircle(LauncherColors.IconLight, radius = 1.7f * unit, center = Offset(x * unit, y * unit))
            }
        }
    }
}

@Preview(widthDp = 412, heightDp = 915)
@Composable
private fun HomePreview() {
    UltiLauncherTheme {
        HomeContent(HeaderState(day = "8", weekday = "Tuesday", month = "December", time = "18:09"))
    }
}
