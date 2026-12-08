package io.github.ghostedlol.ultilauncher.ui.home

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.speech.RecognizerIntent
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.notifications.LauncherNotificationListener
import io.github.ghostedlol.ultilauncher.system.Packages
import io.github.ghostedlol.ultilauncher.ui.apps.AppActions
import io.github.ghostedlol.ultilauncher.ui.apps.AppDrawer
import io.github.ghostedlol.ultilauncher.shell.ShellSurface
import io.github.ghostedlol.ultilauncher.shell.ShellViewModel
import io.github.ghostedlol.ultilauncher.shell.claude.ClaudeTabSource
import io.github.ghostedlol.ultilauncher.shell.overlay.ShellAccessibilityService
import io.github.ghostedlol.ultilauncher.shell.ui.ShellTabBar
import io.github.ghostedlol.ultilauncher.ui.home.edit.AddTileSheet
import io.github.ghostedlol.ultilauncher.ui.home.edit.CategorySheet
import io.github.ghostedlol.ultilauncher.ui.home.edit.TileSettingsSheet
import io.github.ghostedlol.ultilauncher.ui.claude.ClaudeSender
import io.github.ghostedlol.ultilauncher.ui.home.expanded.CLAUDE_HOME
import io.github.ghostedlol.ultilauncher.ui.home.expanded.CLAUDE_TAB_ID
import io.github.ghostedlol.ultilauncher.ui.home.expanded.ExpandedCallbacks
import io.github.ghostedlol.ultilauncher.ui.home.expanded.ExpandedTile
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileEditActions
import io.github.ghostedlol.ultilauncher.browser.BrowserController
import io.github.ghostedlol.ultilauncher.browser.ui.BrowserViewModel
import io.github.ghostedlol.ultilauncher.browser.passwords.ui.PasswordsActivity
import io.github.ghostedlol.ultilauncher.ui.options.OptionsCallbacks
import io.github.ghostedlol.ultilauncher.ui.options.OptionsScreen
import io.github.ghostedlol.ultilauncher.ui.options.OptionsState
import io.github.ghostedlol.ultilauncher.ui.search.SearchCallbacks
import io.github.ghostedlol.ultilauncher.ui.search.SearchScreen
import io.github.ghostedlol.ultilauncher.ui.search.SearchViewModel
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.web.LocalWebTabs
import io.github.ghostedlol.ultilauncher.ui.web.WebTabs
import kotlinx.coroutines.launch

/** Mini Claude opened from search when there is no Claude tile to grow out of. */
private val standaloneClaude = TileConfig("standalone-claude", TileType.Claude, TileSize.Medium)

/** Root: page 1 (home) and page 2 (apps) in a pager, with search, full views and options on top. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun HomeScreen(
    homeViewModel: HomeViewModel = hiltViewModel(),
    searchViewModel: SearchViewModel = hiltViewModel(),
    shellViewModel: ShellViewModel = hiltViewModel(),
    browserViewModel: BrowserViewModel = hiltViewModel(),
) {
    val shell = shellViewModel.shell
    val shellTabs by shell.tabs.collectAsStateWithLifecycle()
    val surface by shell.surface.collectAsStateWithLifecycle()
    val barEnabled by shell.barEnabled.collectAsStateWithLifecycle()
    val usagePrompt by shell.usagePrompt.collectAsStateWithLifecycle()
    val claudeOpen by shell.claude.open.collectAsStateWithLifecycle()
    val header by homeViewModel.header.collectAsStateWithLifecycle()
    val favourites by homeViewModel.favourites.collectAsStateWithLifecycle()
    val showFavourites by homeViewModel.showFavourites.collectAsStateWithLifecycle()
    val drawer by homeViewModel.drawer.collectAsStateWithLifecycle()
    val allApps by homeViewModel.allApps.collectAsStateWithLifecycle()
    val tiles by homeViewModel.tiles.collectAsStateWithLifecycle()
    val tileData by homeViewModel.tileData.collectAsStateWithLifecycle()
    val theme by homeViewModel.theme.collectAsStateWithLifecycle()
    val query by searchViewModel.query.collectAsStateWithLifecycle()
    val results by searchViewModel.results.collectAsStateWithLifecycle()

    val pager = rememberPagerState { 2 }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var optionsOpen by rememberSaveable { mutableStateOf(false) }
    var addSheetOpen by remember { mutableStateOf(false) }
    var settingsTileId by remember { mutableStateOf<String?>(null) }
    var categoryApp by remember { mutableStateOf<AppEntry?>(null) }
    var overlayInfoOpen by remember { mutableStateOf(false) }
    var resumes by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val expandedTile: TileConfig? = expandedId?.let { id ->
        if (id == standaloneClaude.id) standaloneClaude else tiles?.firstOrNull { it.id == id }
    }

    fun closeSearch() {
        searchOpen = false
        searchViewModel.clear()
    }

    // Mini Claude is a shell tab: showing its expanded tile opens the tab, and the bar's tab,
    // Home button and X drive the tile back.
    val claudeShown = expandedTile?.type == TileType.Claude
    LaunchedEffect(claudeShown) { if (claudeShown) shell.claudeShown() else shell.claudeHidden() }
    // The browser draws inside the shell: when it comes forward (link, search, new tab) its tab
    // takes the front; when the shell moves away from a browser tab, the browser hides.
    val browserVisible by browserViewModel.controller.visible.collectAsStateWithLifecycle()
    val browserActive by browserViewModel.controller.activeId.collectAsStateWithLifecycle()
    LaunchedEffect(browserVisible, browserActive) {
        val front = shell.surface.value as? ShellSurface.InLauncher
        if (browserVisible && browserActive != null) {
            shell.showInLauncher("${BrowserController.SOURCE_ID}:$browserActive")
        } else if (front != null && front.tabId.startsWith("${BrowserController.SOURCE_ID}:")) {
            shell.showHome()
        }
    }
    LaunchedEffect(surface) {
        val front = shell.surface.value as? ShellSurface.InLauncher
        if (front == null || !front.tabId.startsWith("${BrowserController.SOURCE_ID}:")) browserViewModel.controller.hide()
    }
    LaunchedEffect(surface) {
        val front = surface
        if (front is ShellSurface.InLauncher && front.tabId == ClaudeTabSource.TAB_ID && !claudeShown) {
            expandedId = (tiles?.firstOrNull { it.type == TileType.Claude } ?: standaloneClaude).id
        } else if (front is ShellSurface.Home && claudeShown) {
            expandedId = null
        }
    }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    LifecycleResumeEffect(Unit) {
        shell.onLauncherResumed()
        homeViewModel.recheckPermissions()
        resumes++
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        homeViewModel.homePresses.collect {
            shell.showHome()
            browserViewModel.controller.hide()
            closeSearch()
            expandedId = null
            optionsOpen = false
            editing = false
            pager.animateScrollToPage(0)
        }
    }
    LaunchedEffect(Unit) {
        homeViewModel.messages.collect { toast(it) }
    }
    // A link or web search opened the browser: the search overlay has done its job.
    LaunchedEffect(browserVisible) { if (browserVisible) closeSearch() }
    BackHandler(enabled = searchOpen || optionsOpen || expandedId != null || editing || pager.currentPage != 0) {
        when {
            optionsOpen -> optionsOpen = false
            searchOpen -> closeSearch()
            expandedId != null -> expandedId = null
            editing -> editing = false
            else -> scope.launch { pager.animateScrollToPage(0) }
        }
    }

    // Web tabs (Web tiles and mini Claude), with file uploads through the system picker.
    var pendingUpload by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }
    val uploadPicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        pendingUpload?.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result.resultCode, result.data))
        pendingUpload = null
    }
    val webTabs = remember {
        WebTabs(context) { callback, params ->
            pendingUpload?.onReceiveValue(null)
            pendingUpload = callback
            try {
                uploadPicker.launch(params.createIntent())
                true
            } catch (_: ActivityNotFoundException) {
                pendingUpload = null
                false
            }
        }
    }
    DisposableEffect(Unit) { onDispose { webTabs.destroyAll() } }
    LaunchedEffect(tiles, claudeOpen) {
        tiles?.let { list ->
            val keep = list.filter { it.type == TileType.Web }.mapTo(HashSet()) { it.id }
            webTabs.retainOnly(if (claudeOpen) keep + CLAUDE_TAB_ID else keep)
        }
    }

    // Voice input: search by default, or whichever composer asked for it.
    var voiceTarget by remember { mutableStateOf<((String) -> Unit)?>(null) }
    val voice = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        val target = voiceTarget
        voiceTarget = null
        if (result.resultCode != Activity.RESULT_OK || spoken.isNullOrBlank()) return@rememberLauncherForActivityResult
        if (target != null) {
            target(spoken)
        } else {
            searchViewModel.setQuery(spoken)
            searchOpen = true
        }
    }
    fun startVoice(target: ((String) -> Unit)?) {
        voiceTarget = target
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        try {
            voice.launch(intent)
        } catch (_: ActivityNotFoundException) {
            voiceTarget = null
            if (target == null) searchOpen = true else toast("No voice input app found")
        }
    }

    // Runtime permissions, asked only when a tile needs them.
    val calendarPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        homeViewModel.recheckPermissions()
        if (!granted) toast("Calendar stays hidden. You can allow it later in Launcher options.")
    }
    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        homeViewModel.recheckPermissions()
        if (!granted) toast("Weather needs your approximate location.")
    }
    fun requestNotificationAccess() {
        val component = LauncherNotificationListener.component(context).flattenToString()
        val detail = Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, component)
        if (!homeViewModel.opener.start(detail)) homeViewModel.opener.start(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        toast("Turn on notification access for UltiLauncher, then come back")
    }

    val claudeSender = remember { ClaudeSender(context, scope) }
    /** Opens mini Claude on a new chat; a non-blank [prompt] is typed into the composer and sent. */
    fun openClaude(from: TileConfig?, url: String, prompt: String? = null) {
        val tab = webTabs.get(CLAUDE_TAB_ID, url)
        if (!prompt.isNullOrBlank()) claudeSender.send(tab, CLAUDE_HOME, prompt) else tab.load(url)
        expandedId = (from ?: tiles?.firstOrNull { it.type == TileType.Claude } ?: standaloneClaude).id
    }

    val opener = homeViewModel.opener
    val tileActions = TileActions(
        openApp = opener::openApp,
        openUrl = { opener.openUrl(it) },
        launch = homeViewModel::launch,
        expand = { expandedId = it.id },
        askClaude = { tile, text ->
            openClaude(tile, CLAUDE_HOME, text)
        },
        openClaudePath = { tile, path -> openClaude(tile, "https://claude.ai/$path") },
        voiceInput = { target -> startVoice(target) },
        openNotification = { item ->
            if (!LauncherNotificationListener.open(context, item)) opener.openApp(item.packageName)
        },
        dismissNotification = { LauncherNotificationListener.dismiss(it.key) },
        dismissAllNotifications = { LauncherNotificationListener.dismissAll() },
        requestNotificationAccess = ::requestNotificationAccess,
        requestCalendar = { calendarPermission.launch(Manifest.permission.READ_CALENDAR) },
        openCalendarEvent = { opener.start(homeViewModel.calendarViewIntent(it)) || opener.start(homeViewModel.calendarNewIntent()) },
        newCalendarEvent = { if (!opener.start(homeViewModel.calendarNewIntent())) opener.openApp(Packages.CALENDAR) },
        requestLocation = { locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
        refreshWeather = homeViewModel::refreshWeather,
        mediaPlayPause = homeViewModel::mediaPlayPause,
        mediaNext = homeViewModel::mediaNext,
        mediaPrevious = homeViewModel::mediaPrevious,
        mediaOpen = homeViewModel::mediaOpen,
        setTileSetting = homeViewModel::setTileSettingDebounced,
        openTileSettings = { settingsTileId = it.id },
    )
    val editActions = TileEditActions(
        moveUp = { homeViewModel.moveTile(it, -1) },
        moveDown = { homeViewModel.moveTile(it, 1) },
        resize = homeViewModel::cycleSize,
        remove = homeViewModel::removeTile,
    )

    val favouriteKeys = favourites?.mapTo(HashSet()) { it.key }.orEmpty()
    val appActions = AppActions(
        launch = homeViewModel::launch,
        addFavourite = homeViewModel::addFavourite,
        removeFavourite = homeViewModel::removeFavourite,
        openInfo = homeViewModel::openAppInfo,
        uninstall = homeViewModel::uninstall,
        moveToCategory = { categoryApp = it },
    )
    val callbacks = HomeCallbacks(
        openApp = opener::openApp,
        openUrl = { opener.openUrl(it) },
        openSearch = { searchOpen = true },
        openDrawer = { scope.launch { pager.animateScrollToPage(1) } },
        voiceSearch = { startVoice(null) },
        openOptions = { optionsOpen = true },
        startEditing = { editing = true },
        stopEditing = { editing = false },
        addTile = { addSheetOpen = true },
        openTileSettings = { settingsTileId = it.id },
        appActions = appActions,
    )

    val inLauncherTabId = (surface as? ShellSurface.InLauncher)?.tabId?.takeIf { it != ClaudeTabSource.TAB_ID }
    val inLauncherRenderer = shellTabs.firstOrNull { it.id == inLauncherTabId }?.let { shell.renderers[it.sourceId] }
    val barVisible = barEnabled && shellTabs.isNotEmpty() && !searchOpen && !optionsOpen && !editing

    CompositionLocalProvider(LocalWebTabs provides webTabs) {
      Column(Modifier.fillMaxSize().background(LauncherColors.Background)) {
        Box(Modifier.weight(1f)) {
        SharedTransitionLayout(Modifier.fillMaxSize().background(LauncherColors.Background)) {
            val expanded = expandedTile != null
            val homeScale by animateFloatAsState(if (expanded) 0.94f else 1f, tween(EXPAND_MS, easing = ExpandEasing), label = "home-scale")
            val homeAlpha by animateFloatAsState(if (expanded) 0f else 1f, tween(EXPAND_MS, easing = ExpandEasing), label = "home-alpha")
            val liveWeb = !expanded && !isTransitionActive

            HorizontalPager(
                pager,
                beyondViewportPageCount = 1,
                userScrollEnabled = !editing,
                modifier = Modifier.graphicsLayer {
                    scaleX = homeScale
                    scaleY = homeScale
                    alpha = homeAlpha
                },
            ) { page ->
                when (page) {
                    0 -> HomeContent(
                        header = header,
                        favourites = favourites,
                        showFavourites = showFavourites == true,
                        tiles = tiles,
                        data = tileData,
                        callbacks = callbacks,
                        tileActions = tileActions,
                        editing = editing,
                        edit = editActions,
                        expandedId = expandedId,
                        liveWeb = liveWeb,
                        sharedScope = this@SharedTransitionLayout,
                    )
                    else -> AppDrawer(drawer, favouriteKeys, appActions, onOptions = { optionsOpen = true })
                }
            }

            AnimatedContent(
                targetState = expandedTile,
                contentKey = { it?.id },
                transitionSpec = {
                    fadeIn(tween(EXPAND_MS, easing = ExpandEasing)) togetherWith fadeOut(tween(EXPAND_MS / 2))
                },
                label = "expanded",
            ) { tile ->
                if (tile != null) {
                    val settled = transition.currentState == EnterExitState.Visible && transition.targetState == EnterExitState.Visible
                    ExpandedTile(
                        config = tile,
                        data = tileData,
                        actions = tileActions,
                        callbacks = ExpandedCallbacks(
                            close = { expandedId = null },
                            openSearch = { searchOpen = true },
                            openInBrowser = { opener.openUrl(it) },
                            saveSettings = { config, values -> homeViewModel.setTileSettings(config, values) },
                        ),
                        attachWeb = settled,
                        modifier = Modifier.sharedBounds(
                            rememberSharedContentState(sharedKey(tile.id)),
                            animatedVisibilityScope = this@AnimatedContent,
                            boundsTransform = ExpandBounds,
                            clipInOverlayDuringTransition = OverlayClip(LauncherShapes.Tile),
                        ),
                    )
                }
            }
        }

        androidx.compose.animation.AnimatedVisibility(searchOpen, enter = fadeIn(), exit = fadeOut()) {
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
                    onAskClaude = { q ->
                        closeSearch()
                        openClaude(null, CLAUDE_HOME, q)
                    },
                    onVideo = searchViewModel::searchVideo,
                    onWeb = searchViewModel::searchWeb,
                ),
            )
        }

        androidx.compose.animation.AnimatedVisibility(
            optionsOpen,
            enter = fadeIn(tween(250)) + slideInVertically(tween(350, easing = ExpandEasing)) { it / 8 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(250)) { it / 8 },
        ) {
            val granted = { permission: String ->
                ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
            }
            OptionsScreen(
                state = remember(theme, showFavourites, tileData.notificationAccess, resumes, barEnabled) {
                    OptionsState(
                        theme = theme,
                        showFavourites = showFavourites != false,
                        shellBar = barEnabled,
                        usageAccess = shell.hasUsageAccess,
                        overlayAccess = ShellAccessibilityService.isEnabled(context),
                        notificationAccess = tileData.notificationAccess,
                        calendarAccess = granted(Manifest.permission.READ_CALENDAR),
                        locationAccess = granted(Manifest.permission.ACCESS_COARSE_LOCATION),
                        version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty(),
                    )
                },
                callbacks = OptionsCallbacks(
                    close = { optionsOpen = false },
                    setTheme = homeViewModel::setTheme,
                    setShowFavourites = homeViewModel::setShowFavourites,
                    editTiles = {
                        optionsOpen = false
                        editing = true
                        scope.launch { pager.scrollToPage(0) }
                    },
                    addTile = { addSheetOpen = true },
                    resetTiles = {
                        homeViewModel.resetTiles()
                        toast("Home layout reset")
                    },
                    notificationAccess = ::requestNotificationAccess,
                    calendarAccess = { calendarPermission.launch(Manifest.permission.READ_CALENDAR) },
                    locationAccess = { locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                    defaultHome = { opener.start(Intent(Settings.ACTION_HOME_SETTINGS)) },
                    toggleShellBar = { shell.setBarEnabled(!barEnabled) },
                    usageAccess = {
                        shell.markUsagePrompted()
                        opener.start(shell.apps.usageAccessIntent()) || opener.start(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    },
                    overlayAccess = { overlayInfoOpen = true },
                    safeMode = {
                        shell.setBarEnabled(false)
                        opener.start(Intent(Settings.ACTION_HOME_SETTINGS))
                        toast("Custom bar is off. Choose Pixel Launcher as your home app.")
                    },
                    browserSettings = { browserViewModel.controller.openSettings() },
                    passwords = { context.startActivity(PasswordsActivity.passwordsIntent(context)) },
                    importCookies = { context.startActivity(PasswordsActivity.cookiesIntent(context)) },
                    appInfo = {
                        opener.start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    },
                ),
            )
        }

        // In-launcher tabs from other sources (browser…) draw their page above home.
        if (inLauncherTabId != null && inLauncherRenderer != null) {
            Box(Modifier.fillMaxSize().background(LauncherColors.Background)) {
                inLauncherRenderer.Render(inLauncherTabId, Modifier.fillMaxSize())
            }
            BackHandler { shell.showHome() }
        }
        }

        AnimatedVisibility(barVisible, enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            ShellTabBar(
                tabs = shellTabs,
                activeTabId = (surface as? ShellSurface.InLauncher)?.tabId,
                homeActive = surface is ShellSurface.Home,
                onHome = {
                    shell.showHome()
                    homeViewModel.onHomePressed()
                },
                onOpen = shell::open,
                onClose = shell::close,
                onReorder = shell::commitOrder,
                usagePrompt = usagePrompt,
                onUsageAllow = {
                    shell.markUsagePrompted()
                    opener.start(shell.apps.usageAccessIntent()) || opener.start(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                },
                onUsageDismiss = shell::markUsagePrompted,
            )
        }
      }
    }

    if (overlayInfoOpen) {
        AlertDialog(
            onDismissRequest = { overlayInfoOpen = false },
            title = { Text("Show the tab bar over other apps?") },
            text = {
                Text(
                    "This uses an Android accessibility service. It only learns which app is in front and draws " +
                        "the bar on top of it; it does not read your screen. Android still shows its own navigation " +
                        "in other apps, and the bar covers a strip at the bottom of them. It stays off until you " +
                        "turn \"UltiLauncher tab bar\" on in Accessibility settings.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    overlayInfoOpen = false
                    opener.start(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }) { Text("Open Accessibility settings") }
            },
            dismissButton = { TextButton(onClick = { overlayInfoOpen = false }) { Text("Not now") } },
        )
    }

    if (addSheetOpen) {
        AddTileSheet(
            onAdd = { type ->
                homeViewModel.addTile(type)
                addSheetOpen = false
                optionsOpen = false
                editing = true
                scope.launch { pager.scrollToPage(0) }
            },
            onDismiss = { addSheetOpen = false },
        )
    }
    tiles?.firstOrNull { it.id == settingsTileId }?.let { tile ->
        TileSettingsSheet(
            tile = tile,
            apps = allApps.orEmpty(),
            onSave = { values ->
                homeViewModel.setTileSettings(tile, values)
                values[io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults.URL]?.takeIf { it.isNotBlank() }?.let { url ->
                    webTabs.peek(tile.id)?.load(url)
                }
                settingsTileId = null
            },
            onDismiss = { settingsTileId = null },
        )
    }
    categoryApp?.let { app ->
        CategorySheet(
            app = app,
            onPick = { category ->
                homeViewModel.setCategory(app, category)
                categoryApp = null
            },
            onDismiss = { categoryApp = null },
        )
    }
}
