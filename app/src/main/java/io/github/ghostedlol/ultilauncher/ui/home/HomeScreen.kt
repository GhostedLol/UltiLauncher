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
import android.view.WindowManager
import android.content.Context
import android.content.ContextWrapper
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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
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
import io.github.ghostedlol.ultilauncher.ui.home.edit.AddTileSheet
import io.github.ghostedlol.ultilauncher.ui.home.edit.CategorySheet
import io.github.ghostedlol.ultilauncher.ui.home.edit.TileSettingsSheet
import io.github.ghostedlol.ultilauncher.ui.home.expanded.CLAUDE_HOME
import io.github.ghostedlol.ultilauncher.ui.home.expanded.CLAUDE_TAB_ID
import io.github.ghostedlol.ultilauncher.ui.home.expanded.ExpandedCallbacks
import io.github.ghostedlol.ultilauncher.ui.home.expanded.ExpandedTile
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileEditActions
import io.github.ghostedlol.ultilauncher.ui.options.OptionsCallbacks
import io.github.ghostedlol.ultilauncher.ui.options.OptionsScreen
import io.github.ghostedlol.ultilauncher.ui.options.OptionsState
import io.github.ghostedlol.ultilauncher.ui.search.SearchCallbacks
import io.github.ghostedlol.ultilauncher.ui.search.SearchScreen
import io.github.ghostedlol.ultilauncher.ui.search.SearchViewModel
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceId
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeCallbacks
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeContent
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeHost
import io.github.ghostedlol.ultilauncher.ui.shade.rememberShadeState
import io.github.ghostedlol.ultilauncher.ui.surface.EdgeDrop
import io.github.ghostedlol.ultilauncher.ui.surface.SurfaceDragState
import io.github.ghostedlol.ultilauncher.ui.surface.SurfaceEdge
import io.github.ghostedlol.ultilauncher.ui.surface.SurfaceViewModel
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
    surfaceViewModel: SurfaceViewModel = hiltViewModel(),
) {
    val header by homeViewModel.header.collectAsStateWithLifecycle()
    val favourites by homeViewModel.favourites.collectAsStateWithLifecycle()
    val drawer by homeViewModel.drawer.collectAsStateWithLifecycle()
    val allApps by homeViewModel.allApps.collectAsStateWithLifecycle()
    val tiles by homeViewModel.tiles.collectAsStateWithLifecycle()
    val rawTileData by homeViewModel.tileData.collectAsStateWithLifecycle()
    val theme by homeViewModel.theme.collectAsStateWithLifecycle()
    val shadeItems by surfaceViewModel.shade.collectAsStateWithLifecycle()
    val quick by surfaceViewModel.quick.collectAsStateWithLifecycle()
    val claudeKey by surfaceViewModel.hasClaudeKey.collectAsStateWithLifecycle()
    val tileData = remember(rawTileData, quick, claudeKey, theme) {
        rawTileData.copy(quick = quick, claudeKey = claudeKey, themeName = theme.label)
    }
    val query by searchViewModel.query.collectAsStateWithLifecycle()
    val results by searchViewModel.results.collectAsStateWithLifecycle()

    val pager = rememberPagerState { 2 }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var optionsOpen by rememberSaveable { mutableStateOf(false) }
    var addSheetFor by remember { mutableStateOf<SurfaceId?>(null) }
    val shade = rememberShadeState()
    var shadeEditing by rememberSaveable { mutableStateOf(false) }
    var windowBrightness by remember { mutableStateOf(false) }
    var settingsTileId by remember { mutableStateOf<String?>(null) }
    var categoryApp by remember { mutableStateOf<AppEntry?>(null) }
    var resumes by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val expandedTile: TileConfig? = expandedId?.let { id ->
        if (id == standaloneClaude.id) standaloneClaude
        else tiles?.firstOrNull { it.id == id } ?: shadeItems?.firstOrNull { it.id == id }?.tileForDrawing()
    }

    val density = LocalDensity.current
    shade.heightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }

    fun closeSearch() {
        searchOpen = false
        searchViewModel.clear()
    }

    fun toast(text: String) = Toast.makeText(context, text, Toast.LENGTH_SHORT).show()

    LifecycleResumeEffect(Unit) {
        homeViewModel.recheckPermissions()
        resumes++
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        homeViewModel.homePresses.collect {
            closeSearch()
            expandedId = null
            optionsOpen = false
            editing = false
            shadeEditing = false
            shade.close(scope)
            pager.animateScrollToPage(0)
        }
    }
    LaunchedEffect(Unit) {
        homeViewModel.messages.collect { toast(it) }
    }
    LaunchedEffect(Unit) {
        surfaceViewModel.messages.collect { toast(it) }
    }
    // Window-level brightness (the fallback without "Modify system settings") only lasts while the shade is open.
    LaunchedEffect(shade.visible) {
        if (!shade.visible && windowBrightness) {
            context.findActivity()?.window?.let { w ->
                w.attributes = w.attributes.apply { screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
            }
            windowBrightness = false
        }
        if (!shade.visible) shadeEditing = false
    }
    BackHandler(enabled = searchOpen || optionsOpen || expandedId != null || editing || pager.currentPage != 0) {
        when {
            optionsOpen -> optionsOpen = false
            searchOpen -> closeSearch()
            expandedId != null -> expandedId = null
            editing -> editing = false
            else -> scope.launch { pager.animateScrollToPage(0) }
        }
    }

    BackHandler(enabled = shade.visible && !optionsOpen && !searchOpen && addSheetFor == null) {
        if (shadeEditing) shadeEditing = false else shade.close(scope)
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
    LaunchedEffect(tiles, shadeItems) {
        tiles?.let { list ->
            val shadeWeb = shadeItems.orEmpty().filter { it.tile.type == TileType.Web }.map { it.id }
            webTabs.retainOnly(list.filter { it.type == TileType.Web }.mapTo(HashSet()) { it.id } + shadeWeb + CLAUDE_TAB_ID)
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

    fun openClaude(from: TileConfig?, url: String) {
        val existing = webTabs.peek(CLAUDE_TAB_ID)
        if (existing == null) webTabs.get(CLAUDE_TAB_ID, url) else existing.load(url)
        val homeFrom = from?.takeIf { f -> tiles?.any { it.id == f.id } == true }
        expandedId = (homeFrom ?: tiles?.firstOrNull { it.type == TileType.Claude } ?: standaloneClaude).id
    }

    val opener = homeViewModel.opener
    val tileActions = TileActions(
        openApp = opener::openApp,
        openUrl = { opener.openUrl(it) },
        launch = homeViewModel::launch,
        expand = { expandedId = it.id },
        askClaude = { tile, text ->
            openClaude(tile, if (text.isBlank()) CLAUDE_HOME else "https://claude.ai/new?q=${Uri.encode(text)}")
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
        quickToggle = surfaceViewModel::toggle,
        setBrightness = { level ->
            if (!surfaceViewModel.setSystemBrightness(level)) {
                context.findActivity()?.window?.let { w ->
                    w.attributes = w.attributes.apply { screenBrightness = level.coerceIn(0.01f, 1f) }
                    windowBrightness = true
                }
            }
        },
        allowSystemBrightness = surfaceViewModel::allowSystemBrightness,
        openOptions = { optionsOpen = true },
        editLayout = { editing = true },
        toast = ::toast,
    )
    val editActions = TileEditActions(
        moveUp = { homeViewModel.moveTile(it, -1) },
        moveDown = { homeViewModel.moveTile(it, 1) },
        resize = homeViewModel::cycleSize,
        remove = homeViewModel::removeTile,
        moveToSurface = { surfaceViewModel.moveToSurface(SurfaceId.HOME, SurfaceId.SHADE, it.id) },
        moveToSurfaceLabel = "Move to Shade",
    )
    // The shade closes first when something it opens takes over the screen.
    val shadeActions = tileActions.copy(
        expand = { shade.close(scope); tileActions.expand(it) },
        askClaude = { tile, text -> shade.close(scope); tileActions.askClaude(tile, text) },
        openClaudePath = { tile, path -> shade.close(scope); tileActions.openClaudePath(tile, path) },
        editLayout = { shadeEditing = true },
    )
    val shadeEditActions = TileEditActions(
        moveUp = { surfaceViewModel.shift(SurfaceId.SHADE, it.id, -1) },
        moveDown = { surfaceViewModel.shift(SurfaceId.SHADE, it.id, 1) },
        resize = { surfaceViewModel.cycleSize(SurfaceId.SHADE, it.id) },
        remove = { surfaceViewModel.remove(SurfaceId.SHADE, it.id) },
        moveToSurface = { surfaceViewModel.moveToSurface(SurfaceId.SHADE, SurfaceId.HOME, it.id) },
        moveToSurfaceLabel = "Move to Home",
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
        addTile = { addSheetFor = SurfaceId.HOME },
        openTileSettings = { settingsTileId = it.id },
        appActions = appActions,
        openShade = { shade.open(scope) },
        shadeDrag = shade::dragBy,
        shadeSettle = { shade.settle(scope, it) },
        moveTile = { id, rect -> surfaceViewModel.move(SurfaceId.HOME, id, rect) },
        edgeDrop = EdgeDrop(SurfaceEdge.Top, "Drop to move to Shade") { surfaceViewModel.moveToSurface(SurfaceId.HOME, SurfaceId.SHADE, it) },
    )

    CompositionLocalProvider(LocalWebTabs provides webTabs) {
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
                    onAskClaude = { q ->
                        closeSearch()
                        openClaude(null, "https://claude.ai/new?q=${Uri.encode(q)}")
                    },
                    onVideo = searchViewModel::searchVideo,
                    onWeb = searchViewModel::searchWeb,
                ),
            )
        }

        if (shade.visible) {
            val shadeDrag = remember { SurfaceDragState() }
            ShadeHost(shade, shadeEditing) { nested, handle ->
                ShadeContent(
                    header = header,
                    items = shadeItems,
                    data = tileData,
                    actions = shadeActions,
                    callbacks = ShadeCallbacks(
                        close = { shade.close(scope) },
                        startEditing = { shadeEditing = true },
                        stopEditing = { shadeEditing = false },
                        addTile = { addSheetFor = SurfaceId.SHADE },
                        openOptions = { optionsOpen = true },
                        openTileSettings = { settingsTileId = it.id },
                        moveTile = { id, rect -> surfaceViewModel.move(SurfaceId.SHADE, id, rect) },
                    ),
                    editing = shadeEditing,
                    edit = shadeEditActions,
                    nestedScrollModifier = nested,
                    handleModifier = handle,
                    dragState = shadeDrag,
                    edgeDrop = EdgeDrop(SurfaceEdge.Bottom, "Drop to move to Home") { surfaceViewModel.moveToSurface(SurfaceId.SHADE, SurfaceId.HOME, it) },
                )
            }
        }

        AnimatedVisibility(
            optionsOpen,
            enter = fadeIn(tween(250)) + slideInVertically(tween(350, easing = ExpandEasing)) { it / 8 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(250)) { it / 8 },
        ) {
            val granted = { permission: String ->
                ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
            }
            OptionsScreen(
                state = remember(theme, tileData.notificationAccess, resumes) {
                    OptionsState(
                        theme = theme,
                        notificationAccess = tileData.notificationAccess,
                        calendarAccess = granted(Manifest.permission.READ_CALENDAR),
                        locationAccess = granted(Manifest.permission.ACCESS_COARSE_LOCATION),
                        version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty(),
                    )
                },
                callbacks = OptionsCallbacks(
                    close = { optionsOpen = false },
                    setTheme = homeViewModel::setTheme,
                    editTiles = {
                        optionsOpen = false
                        editing = true
                        scope.launch { pager.scrollToPage(0) }
                    },
                    addTile = { addSheetFor = SurfaceId.HOME },
                    resetTiles = {
                        homeViewModel.resetTiles()
                        toast("Home layout reset")
                    },
                    notificationAccess = ::requestNotificationAccess,
                    calendarAccess = { calendarPermission.launch(Manifest.permission.READ_CALENDAR) },
                    locationAccess = { locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                    defaultHome = { opener.start(Intent(Settings.ACTION_HOME_SETTINGS)) },
                    appInfo = {
                        opener.start(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)))
                    },
                ),
            )
        }
    }

    addSheetFor?.let { target ->
        AddTileSheet(
            onAdd = { type ->
                addSheetFor = null
                if (target == SurfaceId.SHADE) {
                    surfaceViewModel.addTile(SurfaceId.SHADE, type)
                } else {
                    homeViewModel.addTile(type)
                    optionsOpen = false
                    editing = true
                    scope.launch { pager.scrollToPage(0) }
                }
            },
            onDismiss = { addSheetFor = null },
        )
    }
    val settingsOnShade = tiles?.none { it.id == settingsTileId } == true
    (tiles?.firstOrNull { it.id == settingsTileId } ?: shadeItems?.firstOrNull { it.id == settingsTileId }?.tileForDrawing())?.let { tile ->
        TileSettingsSheet(
            tile = tile,
            apps = allApps.orEmpty(),
            onSave = { values ->
                if (settingsOnShade) surfaceViewModel.setSettings(SurfaceId.SHADE, tile.id, values) else homeViewModel.setTileSettings(tile, values)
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

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
