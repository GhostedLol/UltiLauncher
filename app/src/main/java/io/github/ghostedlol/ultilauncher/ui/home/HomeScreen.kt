package io.github.ghostedlol.ultilauncher.ui.home

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ghostedlol.ultilauncher.R
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.favourites.FavouritesRepository
import io.github.ghostedlol.ultilauncher.system.Packages
import io.github.ghostedlol.ultilauncher.ui.apps.AppActions
import io.github.ghostedlol.ultilauncher.ui.apps.AppDrawer
import io.github.ghostedlol.ultilauncher.ui.apps.AppPressable
import io.github.ghostedlol.ultilauncher.ui.components.AppIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.home.tiles.ClaudeTile
import io.github.ghostedlol.ultilauncher.ui.home.tiles.GoogleTile
import io.github.ghostedlol.ultilauncher.ui.home.tiles.MicrosoftTile
import io.github.ghostedlol.ultilauncher.ui.home.tiles.PcLinkTile
import io.github.ghostedlol.ultilauncher.ui.search.SearchCallbacks
import io.github.ghostedlol.ultilauncher.ui.search.SearchScreen
import io.github.ghostedlol.ultilauncher.ui.search.SearchViewModel
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import kotlinx.coroutines.launch

/** Root: page 1 (home) and page 2 (apps) in a pager, with search on top. */
@Composable
fun HomeScreen(
    homeViewModel: HomeViewModel = hiltViewModel(),
    searchViewModel: SearchViewModel = hiltViewModel(),
) {
    val header by homeViewModel.header.collectAsStateWithLifecycle()
    val favourites by homeViewModel.favourites.collectAsStateWithLifecycle()
    val drawer by homeViewModel.drawer.collectAsStateWithLifecycle()
    val allApps by homeViewModel.allApps.collectAsStateWithLifecycle()
    val query by searchViewModel.query.collectAsStateWithLifecycle()
    val results by searchViewModel.results.collectAsStateWithLifecycle()

    val pager = rememberPagerState { 2 }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    fun closeSearch() {
        searchOpen = false
        searchViewModel.clear()
    }

    LaunchedEffect(Unit) {
        homeViewModel.homePresses.collect {
            closeSearch()
            pager.animateScrollToPage(0)
        }
    }
    LaunchedEffect(Unit) {
        homeViewModel.messages.collect { Toast.makeText(context, it, Toast.LENGTH_SHORT).show() }
    }
    BackHandler(enabled = searchOpen || pager.currentPage != 0) {
        if (searchOpen) closeSearch() else scope.launch { pager.animateScrollToPage(0) }
    }

    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (!spoken.isNullOrBlank()) {
            searchViewModel.setQuery(spoken)
            searchOpen = true
        }
    }

    val favouriteKeys = favourites?.mapTo(HashSet()) { it.key }.orEmpty()
    val appActions = AppActions(
        launch = homeViewModel::launch,
        addFavourite = homeViewModel::addFavourite,
        removeFavourite = homeViewModel::removeFavourite,
        openInfo = homeViewModel::openAppInfo,
        uninstall = homeViewModel::uninstall,
    )
    val callbacks = HomeCallbacks(
        openApp = homeViewModel.opener::openApp,
        openUrl = { homeViewModel.opener.openUrl(it) },
        openSearch = { searchOpen = true },
        openDrawer = { scope.launch { pager.animateScrollToPage(1) } },
        voiceSearch = {
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH)
            try {
                voice.launch(intent)
            } catch (_: ActivityNotFoundException) {
                searchOpen = true
            }
        },
        appActions = appActions,
    )

    Box(Modifier.fillMaxSize().background(LauncherColors.Background)) {
        HorizontalPager(pager, beyondViewportPageCount = 1) { page ->
            when (page) {
                0 -> HomeContent(header, favourites, callbacks)
                else -> AppDrawer(drawer, favouriteKeys, appActions)
            }
        }
        AnimatedVisibility(searchOpen, enter = fadeIn(), exit = fadeOut()) {
            SearchScreen(
                query = query,
                results = results,
                playStore = allApps?.firstOrNull { it.packageName == Packages.PLAY_STORE },
                callbacks = SearchCallbacks(
                    onQueryChange = searchViewModel::setQuery,
                    onClose = ::closeSearch,
                    onSubmit = searchViewModel::submit,
                    onLaunch = searchViewModel::launch,
                    onPlayStore = searchViewModel::openPlayStore,
                    onAskClaude = searchViewModel::askClaude,
                    onVideo = searchViewModel::searchVideo,
                    onWeb = searchViewModel::searchWeb,
                ),
            )
        }
    }
}

/** Everything page 1 can trigger. Defaults are no-ops for previews and screenshot tests. */
data class HomeCallbacks(
    val openApp: (String) -> Unit = {},
    val openUrl: (String) -> Unit = {},
    val openSearch: () -> Unit = {},
    val openDrawer: () -> Unit = {},
    val voiceSearch: () -> Unit = {},
    val appActions: AppActions = AppActions(),
)

/** Home page 1 (docs/mockups/FinalHome.dc.html). [favourites] is null while loading. */
@Composable
fun HomeContent(header: HeaderState?, favourites: List<AppEntry>?, callbacks: HomeCallbacks) {
    Box(
        Modifier
            .fillMaxSize()
            .background(LauncherColors.Background)
            .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal)),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).union(WindowInsets(bottom = 16.dp)),
                ),
        ) {
            HomeHeader(
                header,
                Modifier
                    .padding(top = 22.dp, start = 20.dp, end = 20.dp)
                    .fillMaxWidth()
                    .height(64.dp),
            )
            val tiles = Modifier.padding(horizontal = 16.dp).fillMaxWidth()
            ClaudeTile(
                partOfDay = header?.partOfDay ?: "evening",
                onOpenClaude = { callbacks.openApp(Packages.CLAUDE) },
                modifier = tiles.padding(top = 10.dp).height(192.dp),
            )
            GoogleTile(
                onOpenApp = callbacks.openApp,
                onOpenUrl = callbacks.openUrl,
                modifier = tiles.padding(top = 12.dp).height(272.dp),
            )
            Row(tiles.padding(top = 12.dp).height(128.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                MicrosoftTile(callbacks.openApp, Modifier.weight(1f).fillMaxHeight())
                PcLinkTile(Modifier.weight(1f).fillMaxHeight())
            }
            Spacer(Modifier.weight(1f))
            FavouritesRow(favourites, callbacks, Modifier.padding(horizontal = 26.dp).fillMaxWidth())
            SearchRow(callbacks, Modifier.padding(top = 12.dp, start = 16.dp, end = 16.dp))
        }
        GrabHandle(Modifier.align(Alignment.TopCenter))
    }
}

/**
 * 40×4 handle, 6dp from the top. When the camera punch-hole sits over it, it moves just
 * below the hole (the hole itself, not the whole status-bar-height safe area).
 */
@Composable
private fun GrabHandle(modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val view = LocalView.current
    // Reading the cutout inset recomposes this when the window's insets arrive or change.
    val cutoutInset = WindowInsets.displayCutout.getTop(density)
    val top = remember(cutoutInset, view.width) {
        val rect = view.rootWindowInsets?.displayCutout?.boundingRectTop
        val centre = view.width / 2
        if (rect == null || rect.isEmpty || centre !in rect.left..rect.right) {
            6.dp
        } else {
            with(density) { rect.bottom.toDp() } + 4.dp
        }
    }
    val description = stringResource(R.string.cd_quick_settings)
    Box(
        modifier
            .padding(top = top)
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

/** Five favourite slots; empty slots open the app drawer, where long-press adds a favourite. */
@Composable
private fun FavouritesRow(favourites: List<AppEntry>?, callbacks: HomeCallbacks, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.SpaceBetween) {
        repeat(FavouritesRepository.MAX) { index ->
            val app = favourites?.getOrNull(index)
            when {
                app != null -> AppPressable(app, callbacks.appActions, isFavourite = true) { AppIcon(app) }
                favourites == null -> Box(Modifier.size(52.dp).clip(RoundedCornerShape(15.dp)).background(LauncherColors.IconTile))
                else -> Box(
                    Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(15.dp))
                        .background(LauncherColors.Tile)
                        .clickable(onClickLabel = "Add a favourite from all apps", role = Role.Button, onClick = callbacks.openDrawer),
                    contentAlignment = Alignment.Center,
                ) {
                    LineIcon(LineIcons.PLUS, LauncherColors.Placeholder, size = 18.dp)
                }
            }
        }
    }
}

@Composable
private fun SearchRow(callbacks: HomeCallbacks, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier
                .weight(1f)
                .height(52.dp)
                .clip(LauncherShapes.Pill)
                .background(LauncherColors.SearchPill)
                .clickable(onClickLabel = "Search", role = Role.Button, onClick = callbacks.openSearch)
                .padding(start = 18.dp, end = 6.dp),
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
            Box(
                Modifier
                    .size(44.dp)
                    .clip(LauncherShapes.Pill)
                    .clickable(role = Role.Button, onClick = callbacks.voiceSearch),
                contentAlignment = Alignment.Center,
            ) {
                LineIcon(
                    LineIcons.MIC,
                    tint = LauncherColors.IconMuted,
                    size = 17.dp,
                    contentDescription = stringResource(R.string.cd_voice_search),
                )
            }
        }
        AllAppsButton(callbacks.openDrawer)
    }
}

@Composable
private fun AllAppsButton(onClick: () -> Unit) {
    val description = stringResource(R.string.cd_all_apps)
    Box(
        Modifier
            .size(52.dp)
            .clip(LauncherShapes.Pill)
            .background(LauncherColors.SearchPill)
            .clickable(role = Role.Button, onClick = onClick)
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
