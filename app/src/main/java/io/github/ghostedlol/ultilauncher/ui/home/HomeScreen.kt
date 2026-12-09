package io.github.ghostedlol.ultilauncher.ui.home

import io.github.ghostedlol.ultilauncher.ui.components.LocalHaptics
import io.github.ghostedlol.ultilauncher.ui.components.HapticEvent
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.drop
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
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.foundation.clickable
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
import io.github.ghostedlol.ultilauncher.data.google.GoogleStatus
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.notifications.LauncherNotificationListener
import io.github.ghostedlol.ultilauncher.pc.readPhoneClipboard
import io.github.ghostedlol.ultilauncher.system.Packages
import io.github.ghostedlol.ultilauncher.ui.apps.AppActions
import io.github.ghostedlol.ultilauncher.ui.apps.AppDrawer
import io.github.ghostedlol.ultilauncher.shell.ShellSurface
import io.github.ghostedlol.ultilauncher.shell.ShellViewModel
import io.github.ghostedlol.ultilauncher.shell.claude.ClaudeTabSource
import io.github.ghostedlol.ultilauncher.shell.overlay.ShellAccessibilityService
import io.github.ghostedlol.ultilauncher.shell.system.GuardState
import io.github.ghostedlol.ultilauncher.shell.shizuku.ShizukuState
import io.github.ghostedlol.ultilauncher.shell.ui.LocalShellBarShown
import io.github.ghostedlol.ultilauncher.shell.ui.ShellStatusRow
import io.github.ghostedlol.ultilauncher.shell.ui.ShellTabBar
import io.github.ghostedlol.ultilauncher.claude.summary.ClaudeSummaryHost
import io.github.ghostedlol.ultilauncher.quicksettings.LauncherCommand
import io.github.ghostedlol.ultilauncher.ui.shade.LocalNotificationSummary
import io.github.ghostedlol.ultilauncher.quicksettings.LauncherCommands
import io.github.ghostedlol.ultilauncher.ui.claude.ClaudeScreen
import io.github.ghostedlol.ultilauncher.ui.claude.ClaudeTileInfo
import io.github.ghostedlol.ultilauncher.ui.claude.ClaudeViewModel
import io.github.ghostedlol.ultilauncher.ui.claude.LocalClaudeTile
import io.github.ghostedlol.ultilauncher.ui.home.edit.AddTileSheet
import io.github.ghostedlol.ultilauncher.ui.home.edit.CategorySheet
import io.github.ghostedlol.ultilauncher.ui.home.edit.TileSettingsSheet
import io.github.ghostedlol.ultilauncher.ui.claude.ClaudeSender
import io.github.ghostedlol.ultilauncher.ui.home.expanded.CLAUDE_HOME
import io.github.ghostedlol.ultilauncher.ui.home.expanded.CLAUDE_TAB_ID
import io.github.ghostedlol.ultilauncher.ui.home.expanded.ExpandedCallbacks
import io.github.ghostedlol.ultilauncher.ui.home.expanded.ExpandedTile
import io.github.ghostedlol.ultilauncher.ui.authenticator.AuthenticatorScreen
import io.github.ghostedlol.ultilauncher.ui.google.rememberGoogleController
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
import io.github.ghostedlol.ultilauncher.ui.theme.Motion
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceId
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeCallbacks
import io.github.ghostedlol.ultilauncher.ui.workspace.AlsoOpenSheet
import io.github.ghostedlol.ultilauncher.ui.feed.FeedPage
import io.github.ghostedlol.ultilauncher.ui.setup.PermissionsTour
import io.github.ghostedlol.ultilauncher.ui.foryou.ForYouCallbacks
import io.github.ghostedlol.ultilauncher.ui.foryou.ForYouPage
import io.github.ghostedlol.ultilauncher.pc.remote.PcRemoteScreen
import io.github.ghostedlol.ultilauncher.pc.remote.SendableTab
import android.provider.AlarmClock
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeContent
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeHost
import io.github.ghostedlol.ultilauncher.ui.shade.ShadeState
import io.github.ghostedlol.ultilauncher.ui.shade.verticalDragWithVelocity
import io.github.ghostedlol.ultilauncher.ui.shade.rememberShadeState
import io.github.ghostedlol.ultilauncher.ui.surface.EdgeDrop
import io.github.ghostedlol.ultilauncher.ui.surface.SurfaceDragState
import io.github.ghostedlol.ultilauncher.ui.surface.SurfaceEdge
import io.github.ghostedlol.ultilauncher.ui.surface.SurfaceViewModel
import io.github.ghostedlol.ultilauncher.ui.web.LocalWebTabs
import io.github.ghostedlol.ultilauncher.ui.web.WebTabs
import kotlinx.coroutines.launch
import android.app.role.RoleManager
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.animateDpAsState
import io.github.ghostedlol.ultilauncher.data.settings.DoubleTapAction
import io.github.ghostedlol.ultilauncher.ui.home.edit.HiddenAppsSheet
import io.github.ghostedlol.ultilauncher.ui.welcome.WelcomeCallbacks
import io.github.ghostedlol.ultilauncher.ui.welcome.WelcomeScreen
import io.github.ghostedlol.ultilauncher.ui.welcome.WelcomeState

/** Mini Claude opened from search when there is no Claude tile to grow out of. */
private val standaloneClaude = TileConfig("standalone-claude", TileType.Claude, TileSize.Medium)
private val standaloneNotifications = TileConfig("standalone-notifications", TileType.Notifications, TileSize.Small)

/** How soft home gets behind a fully open quick panel. */
private val ShadeBlur = 28.dp

/** Pager pages, left to right: Workspace, Home (the start page), Apps. */
private const val FEED_PAGE = 0
private const val FOR_YOU_PAGE = 1
private const val HOME_PAGE = 2
private const val APPS_PAGE = 3
private const val PAGE_COUNT = 4

/** Root: feed, for you, home and apps in a pager, with search, full views and options on top. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun HomeScreen(
    homeViewModel: HomeViewModel = hiltViewModel(),
    searchViewModel: SearchViewModel = hiltViewModel(),
    shellViewModel: ShellViewModel = hiltViewModel(),
    browserViewModel: BrowserViewModel = hiltViewModel(),
    surfaceViewModel: SurfaceViewModel = hiltViewModel(),
    claudeViewModel: ClaudeViewModel = hiltViewModel(),
) {
    val shell = shellViewModel.shell
    val shellTabs by shell.tabs.collectAsStateWithLifecycle()
    val surface by shell.surface.collectAsStateWithLifecycle()
    val barEnabled by shell.barEnabled.collectAsStateWithLifecycle()
    val hideSystemUi by shell.hideSystemUi.collectAsStateWithLifecycle()
    val systemUiState by shell.systemUiState.collectAsStateWithLifecycle()
    val usagePrompt by shell.usagePrompt.collectAsStateWithLifecycle()
    val claudeOpen by shell.claude.open.collectAsStateWithLifecycle()
    val header by homeViewModel.header.collectAsStateWithLifecycle()
    val favourites by homeViewModel.favourites.collectAsStateWithLifecycle()
    val showFavourites by homeViewModel.showFavourites.collectAsStateWithLifecycle()
    val hapticsOn by homeViewModel.haptics.collectAsStateWithLifecycle()
    val drawer by homeViewModel.drawer.collectAsStateWithLifecycle()
    val allApps by homeViewModel.allApps.collectAsStateWithLifecycle()
    val tiles by homeViewModel.tiles.collectAsStateWithLifecycle()
    val rawTileData by homeViewModel.tileData.collectAsStateWithLifecycle()
    val theme by homeViewModel.theme.collectAsStateWithLifecycle()
    val claudeKey by claudeViewModel.engine.hasKey.collectAsStateWithLifecycle()
    val claudeModel by claudeViewModel.engine.model.collectAsStateWithLifecycle()
    val claudeEffort by claudeViewModel.engine.effort.collectAsStateWithLifecycle()
    val claudeProjects by claudeViewModel.engine.projects.collectAsStateWithLifecycle()
    val shadeItems by surfaceViewModel.shade.collectAsStateWithLifecycle()
    val workspaceItems by surfaceViewModel.workspace.collectAsStateWithLifecycle()
    val quick by surfaceViewModel.quick.collectAsStateWithLifecycle()
    val tileData = remember(rawTileData, quick, claudeKey, theme, shellTabs, favourites) {
        rawTileData.copy(quick = quick, claudeKey = claudeKey == true, themeName = theme.label, openTabs = shellTabs, favourites = favourites.orEmpty())
    }
    val doubleTap by homeViewModel.doubleTap.collectAsStateWithLifecycle()
    val onboarded by homeViewModel.onboarded.collectAsStateWithLifecycle()
    val hiddenApps by homeViewModel.hiddenApps.collectAsStateWithLifecycle()
    val recentApps by homeViewModel.recentApps.collectAsStateWithLifecycle()
    val battery by homeViewModel.battery.collectAsStateWithLifecycle()
    val look by homeViewModel.look.collectAsStateWithLifecycle()
    var hiddenSheetOpen by remember { mutableStateOf(false) }
    var lockInfoOpen by remember { mutableStateOf(false) }
    var welcomeOpen by rememberSaveable { mutableStateOf(false) }
    val query by searchViewModel.query.collectAsStateWithLifecycle()
    val results by searchViewModel.results.collectAsStateWithLifecycle()

    val pager = rememberPagerState(initialPage = HOME_PAGE) { PAGE_COUNT }
    var forYouEditing by rememberSaveable { mutableStateOf(false) }
    var pcRemoteOpen by rememberSaveable { mutableStateOf(false) }
    var tourOpen by rememberSaveable { mutableStateOf(false) }
    val tourDone by homeViewModel.tourDone.collectAsStateWithLifecycle()
    var alsoOpenTileId by remember { mutableStateOf<String?>(null) }
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var expandedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var optionsOpen by rememberSaveable { mutableStateOf(false) }
    var addSheetFor by remember { mutableStateOf<SurfaceId?>(null) }
    val shade = rememberShadeState()
    var shadeEditing by rememberSaveable { mutableStateOf(false) }
    var windowBrightness by remember { mutableStateOf(false) }
    var authenticatorOpen by rememberSaveable { mutableStateOf(false) }
    var settingsTileId by remember { mutableStateOf<String?>(null) }
    var categoryApp by remember { mutableStateOf<AppEntry?>(null) }
    var overlayInfoOpen by remember { mutableStateOf(false) }
    var resumes by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current

    val expandedTile: TileConfig? = expandedId?.let { id ->
        if (id == standaloneClaude.id) standaloneClaude
        else if (id == standaloneNotifications.id) standaloneNotifications
        else tiles?.firstOrNull { it.id == id } ?: shadeItems?.firstOrNull { it.id == id }?.tileForDrawing()
            ?: workspaceItems?.firstOrNull { it.id == id }?.tileForDrawing()
    }

    val density = LocalDensity.current
    shade.heightPx = with(density) { LocalConfiguration.current.screenHeightDp.dp.toPx() }
    // A half-open shade only makes sense with notifications (and a notification tile) to show.
    shade.semiAvailable = tileData.notificationAccess && tileData.notifications.isNotEmpty() &&
        shadeItems.orEmpty().any { it.tile.type == TileType.NotificationList || it.tile.type == TileType.Notifications }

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
    val google = rememberGoogleController(onMessage = ::toast)

    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        shell.onLauncherResumed()
        homeViewModel.recheckPermissions()
        resumed = true
        resumes++
        onPauseOrDispose { resumed = false }
    }
    // Poll the PC only while home, the workspace, the shade or mini Claude is on screen; not behind
    // another app or a browser tab.
    val pcSurfaceVisible = surface !is ShellSurface.InLauncher ||
        (surface as ShellSurface.InLauncher).tabId == ClaudeTabSource.TAB_ID
    DisposableEffect(resumed, pcSurfaceVisible) {
        homeViewModel.setPcPolling(resumed && pcSurfaceVisible)
        onDispose { homeViewModel.setPcPolling(false) }
    }
    LaunchedEffect(Unit) {
        homeViewModel.homePresses.collect {
            shell.showHome()
            browserViewModel.controller.hide()
            closeSearch()
            expandedId = null
            optionsOpen = false
            authenticatorOpen = false
            editing = false
            forYouEditing = false
            pcRemoteOpen = false
            shadeEditing = false
            shade.close(scope)
            pager.animateScrollToPage(HOME_PAGE)
        }
    }
    LaunchedEffect(Unit) {
        homeViewModel.messages.collect { toast(it) }
    }
    val haptics = LocalHaptics.current
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.drop(1).collect { haptics.perform(HapticEvent.Switch) }
    }
    LaunchedEffect(shade) {
        snapshotFlow { shade.isOpen }.drop(1).collect { haptics.perform(HapticEvent.Switch) }
    }
    // A link or web search opened the browser: the search overlay has done its job.
    LaunchedEffect(browserVisible) { if (browserVisible) closeSearch() }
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
    BackHandler(enabled = authenticatorOpen || searchOpen || optionsOpen || expandedId != null || editing || forYouEditing || pager.currentPage != HOME_PAGE) {
        when {
            authenticatorOpen -> authenticatorOpen = false
            optionsOpen -> optionsOpen = false
            searchOpen -> closeSearch()
            expandedId != null -> expandedId = null
            editing -> editing = false
            forYouEditing -> forYouEditing = false
            else -> scope.launch { pager.animateScrollToPage(HOME_PAGE) }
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
    // Pause pages (timers, media, network) whenever the launcher is not in front.
    LifecycleResumeEffect(webTabs) {
        webTabs.setPaused(false)
        onPauseOrDispose { webTabs.setPaused(true) }
    }
    LaunchedEffect(tiles, shadeItems, workspaceItems, claudeOpen) {
        tiles?.let { list ->
            val shadeWeb = shadeItems.orEmpty().filter { it.tile.type == TileType.Web }.map { it.id }
            val workspaceWeb = workspaceItems.orEmpty().filter { it.tile.type == TileType.Web }.map { it.id }
            val keep = list.filter { it.type == TileType.Web }.mapTo(HashSet()) { it.id } + shadeWeb + workspaceWeb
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
    val photosPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        homeViewModel.recheckPermissions()
        if (!granted) toast("Photos stay hidden. You can allow them later in Launcher options.")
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
        claudeViewModel.show(ClaudeScreen.Web)
        val tab = webTabs.get(CLAUDE_TAB_ID, url)
        if (!prompt.isNullOrBlank()) claudeSender.send(tab, CLAUDE_HOME, prompt) else tab.load(url)
        val homeFrom = from?.takeIf { f -> tiles?.any { it.id == f.id } == true }
        expandedId = (homeFrom ?: tiles?.firstOrNull { it.type == TileType.Claude } ?: standaloneClaude).id
    }

    /** API chat when a key is set (blank prompt opens the Claude home); otherwise claude.ai as before. */
    fun askClaudeApi(from: TileConfig?, prompt: String): Boolean {
        if (claudeKey != true) return false
        if (prompt.isBlank()) claudeViewModel.show(ClaudeScreen.Home) else claudeViewModel.ask(prompt)
        val homeFrom = from?.takeIf { f -> tiles?.any { it.id == f.id } == true }
        expandedId = (homeFrom ?: tiles?.firstOrNull { it.type == TileType.Claude } ?: standaloneClaude).id
        return true
    }
    fun openClaudeSettings() {
        claudeViewModel.show(ClaudeScreen.Settings)
        optionsOpen = false
        expandedId = (tiles?.firstOrNull { it.type == TileType.Claude } ?: standaloneClaude).id
    }
    // Commands from Quick Settings tiles and the screenshot flow (see quicksettings/LauncherCommands.kt).
    val command by LauncherCommands.pending.collectAsStateWithLifecycle()
    LaunchedEffect(command, claudeKey, tiles) {
        val c = command ?: return@LaunchedEffect
        if (tiles == null || claudeKey == null) return@LaunchedEffect // wait until loaded
        LauncherCommands.consume(c)
        scope.launch { pager.scrollToPage(HOME_PAGE) }
        when (c) {
            LauncherCommand.AskClaude -> if (!askClaudeApi(null, "")) openClaude(null, CLAUDE_HOME)
            LauncherCommand.CodeTask -> openClaude(null, "https://claude.ai/code")
            LauncherCommand.OpenOptions -> optionsOpen = true
            LauncherCommand.OpenShade -> shade.open(scope)
            LauncherCommand.OpenClaudeSettings -> openClaudeSettings()
            LauncherCommand.SummariseNotifications ->
                expandedId = (tiles?.firstOrNull { it.type == TileType.Notifications } ?: standaloneNotifications).id
            is LauncherCommand.AskAboutScreen -> if (claudeKey == true) {
                claudeViewModel.engine.ensureBlank(null)
                claudeViewModel.engine.attach(c.uri)
                askClaudeApi(null, "")
            } else {
                toast("Add an Anthropic API key to ask Claude about your screen")
                openClaudeSettings()
            }
        }
    }
    val claudeInfo = ClaudeTileInfo(
        hasKey = claudeKey,
        model = claudeModel,
        effort = claudeEffort,
        projects = claudeProjects.orEmpty(),
        setModelEffort = claudeViewModel.engine::setModelAndEffort,
        openSettings = ::openClaudeSettings,
        openProjects = {
            claudeViewModel.show(ClaudeScreen.Projects)
            expandedId = (tiles?.firstOrNull { it.type == TileType.Claude } ?: standaloneClaude).id
        },
        openProject = { id ->
            claudeViewModel.show(ClaudeScreen.ProjectEditor(id))
            expandedId = (tiles?.firstOrNull { it.type == TileType.Claude } ?: standaloneClaude).id
        },
    )

    val summaryCard: @Composable (() -> Unit) -> Unit = remember { { onGrant -> ClaudeSummaryHost(onGrantAccess = onGrant) } }
    val opener = homeViewModel.opener
    fun connectMicrosoft() {
        if (!homeViewModel.microsoft.setupInfo.clientIdPresent) {
            optionsOpen = true
            toast("Microsoft sign-in isn't set up yet. Copy this build's hash below and follow docs/setup.md.")
        } else {
            homeViewModel.connectMicrosoft(context as? Activity)
        }
    }
    fun microsoftOption() {
        val ms = homeViewModel.microsoft
        when {
            !ms.setupInfo.clientIdPresent -> {
                val info = ms.setupInfo
                val clip = context.getSystemService(android.content.ClipboardManager::class.java)
                clip?.setPrimaryClip(
                    android.content.ClipData.newPlainText(
                        "Microsoft app setup",
                        "Package: ${info.packageName}\nSignature hash: ${info.signatureHash ?: "unavailable"}",
                    ),
                )
                toast("Copied package name and signature hash")
            }
            ms.accountName != null -> homeViewModel.disconnectMicrosoft()
            else -> connectMicrosoft()
        }
    }
    val pcFilePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { homeViewModel.pcUpload(it) }
    val backupExport = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(homeViewModel::exportBackup)
    }
    val backupImport = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(homeViewModel::importBackup)
    }
    val roleManager = remember { context.getSystemService(RoleManager::class.java) }
    val homeRole = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { resumes++ }
    fun requestDefaultHome() {
        val rm = roleManager
        if (rm != null && rm.isRoleAvailable(RoleManager.ROLE_HOME) && !rm.isRoleHeld(RoleManager.ROLE_HOME)) {
            runCatching { homeRole.launch(rm.createRequestRoleIntent(RoleManager.ROLE_HOME)) }
                .onFailure { opener.start(Intent(Settings.ACTION_HOME_SETTINGS)) }
        } else {
            opener.start(Intent(Settings.ACTION_HOME_SETTINGS))
        }
    }
    val tileActions = TileActions(
        connectMicrosoft = ::connectMicrosoft,
        openApp = opener::openApp,
        openUrl = { opener.openUrl(it) },
        launch = homeViewModel::launch,
        expand = { expandedId = it.id },
        askClaude = { tile, text ->
            if (!askClaudeApi(tile, text.trim())) openClaude(tile, CLAUDE_HOME, text)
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
        mediaSeek = homeViewModel::mediaSeek,
        mediaCustomAction = homeViewModel::mediaCustomAction,
        mediaQueueItem = homeViewModel::mediaQueueItem,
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
        pcClipboard = { homeViewModel.pcPushClipboard(readPhoneClipboard(context)) },
        pcSend = { pcFilePicker.launch(arrayOf("*/*")) },
        codeStart = { folder, task, model -> homeViewModel.codeStart(folder, task, model) },
        codeOpenSessions = { io.github.ghostedlol.ultilauncher.pc.CodeSessionsActivity.open(context) },
        googleConnect = google.connect,
        openAuthenticator = { authenticatorOpen = true },
        openTab = shell::open,
        replyNotification = { item, text ->
            if (LauncherNotificationListener.reply(context, item, text)) toast("Sent") else toast("Couldn't send. Opening the chat.").also { opener.openApp(item.packageName) }
        },
        openPcRemote = { pcRemoteOpen = true },
        openSystemSettings = { shortcut ->
            if (!opener.start(shortcut.intent())) opener.start(shortcut.fallbackIntent())
        },
        startTimer = { seconds ->
            val intent = if (seconds > 0) {
                Intent(AlarmClock.ACTION_SET_TIMER)
                    .putExtra(AlarmClock.EXTRA_LENGTH, seconds)
                    .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            } else {
                Intent(AlarmClock.ACTION_SHOW_TIMERS)
            }
            if (opener.start(intent)) {
                if (seconds > 0) toast("Timer set for ${formatTimer(seconds)}")
            } else {
                toast("No clock app can set timers")
            }
        },
        openClock = { if (!opener.start(Intent(AlarmClock.ACTION_SHOW_ALARMS))) toast("No clock app found") },
        requestPhotos = { photosPermission.launch(homeViewModel.photosRepository.permission) },
        openPhoto = { uri ->
            val intent = if (uri != null) {
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } else {
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY)
            }
            if (!opener.start(intent)) toast("No gallery app found")
        },
    )
    val editActions = TileEditActions(
        moveUp = { homeViewModel.moveTile(it, -1) },
        moveDown = { homeViewModel.moveTile(it, 1) },
        resize = homeViewModel::cycleSize,
        remove = homeViewModel::removeTile,
        moveToSurface = { surfaceViewModel.moveToSurface(SurfaceId.HOME, SurfaceId.SHADE, it.id) },
        moveToSurfaceLabel = "Move to Shade",
        moveToWorkspace = { surfaceViewModel.moveToSurface(SurfaceId.HOME, SurfaceId.WORKSPACE, it.id) },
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
        moveToWorkspace = { surfaceViewModel.moveToSurface(SurfaceId.SHADE, SurfaceId.WORKSPACE, it.id) },
    )
    val forYouCallbacks = ForYouCallbacks(
        openPcRemote = { pcRemoteOpen = true },
        addTile = { addSheetFor = SurfaceId.WORKSPACE },
        moveTile = { id, rect -> surfaceViewModel.move(SurfaceId.WORKSPACE, id, rect) },
        resizeTile = { id, size -> surfaceViewModel.resizeTo(SurfaceId.WORKSPACE, id, size) },
        restoreTile = surfaceViewModel::openWindow,
        openTileSettings = { settingsTileId = it.id },
    )
    val forYouEditActions = TileEditActions(
        moveUp = { surfaceViewModel.shift(SurfaceId.WORKSPACE, it.id, -1) },
        moveDown = { surfaceViewModel.shift(SurfaceId.WORKSPACE, it.id, 1) },
        resize = { surfaceViewModel.cycleSize(SurfaceId.WORKSPACE, it.id) },
        remove = { surfaceViewModel.remove(SurfaceId.WORKSPACE, it.id) },
        moveToSurface = { surfaceViewModel.moveToSurface(SurfaceId.WORKSPACE, SurfaceId.HOME, it.id) },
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
        pinTab = { shell.pinnedTabs.pin(it.label, it.packageName); Toast.makeText(context, "Pinned ${it.label} to the tab bar", Toast.LENGTH_SHORT).show() },
        openWindow = {
            val dm = context.resources.displayMetrics
            val w = dm.widthPixels; val h = dm.heightPixels
            shell.apps.launchWindowed(it.packageName, android.graphics.Rect(w / 8, h / 6, w * 7 / 8, h * 5 / 6))
        },
        hide = { homeViewModel.setHidden(it, true) },
    )
    val callbacks = HomeCallbacks(
        openApp = opener::openApp,
        openUrl = { opener.openUrl(it) },
        openSearch = { searchOpen = true },
        openDrawer = { scope.launch { pager.animateScrollToPage(APPS_PAGE) } },
        voiceSearch = { startVoice(null) },
        openOptions = { optionsOpen = true },
        startEditing = { editing = true },
        stopEditing = { editing = false },
        addTile = { addSheetFor = SurfaceId.HOME },
        openTileSettings = { settingsTileId = it.id },
        appActions = appActions,
        openShade = { shade.open(scope) },
        shadeDrag = { dy -> shade.dragBy(dy) },
        shadeSettle = { velocity ->
            shade.settle(scope, velocity)
        },
        moveTile = { id, rect -> surfaceViewModel.move(SurfaceId.HOME, id, rect) },
        resizeTile = { id, size -> surfaceViewModel.resizeTo(SurfaceId.HOME, id, size) },
        edgeDrop = EdgeDrop(SurfaceEdge.Top, "Drop to move to Shade") { surfaceViewModel.moveToSurface(SurfaceId.HOME, SurfaceId.SHADE, it) },
        doubleTap = {
            when (doubleTap) {
                DoubleTapAction.Off -> Unit
                DoubleTapAction.Lock -> if (!ShellAccessibilityService.lockScreen()) lockInfoOpen = true
                DoubleTapAction.Search -> searchOpen = true
                DoubleTapAction.Claude -> if (!askClaudeApi(null, "")) openClaude(null, CLAUDE_HOME)
                DoubleTapAction.Shade -> shade.open(scope)
            }
        },
    )

    val inLauncherTabId = (surface as? ShellSurface.InLauncher)?.tabId?.takeIf { it != ClaudeTabSource.TAB_ID }
    val inLauncherRenderer = shellTabs.firstOrNull { it.id == inLauncherTabId }?.let { shell.renderers[it.sourceId] }
    val barVisible = barEnabled && shellTabs.isNotEmpty() && !searchOpen && !optionsOpen && !editing
    // The status row (time, notifications, signal, battery) replaces the hidden system status bar.
    val statusRowVisible = barEnabled && !searchOpen && !optionsOpen && !editing
    val statusRowHeight = with(density) {
        maxOf(
            WindowInsets.statusBarsIgnoringVisibility.getTop(density),
            WindowInsets.displayCutout.getTop(density),
            24.dp.roundToPx(),
        ).toDp()
    }

    CompositionLocalProvider(
        LocalWebTabs provides webTabs,
        LocalClaudeTile provides claudeInfo,
        LocalNotificationSummary provides summaryCard,
        LocalShellBarShown provides barVisible,
    ) {
      // With the wallpaper on, a flat dim over it keeps text readable; otherwise the theme colour.
      val rootColor = if (look.wallpaper) Color.Black.copy(alpha = look.wallpaperDim) else LauncherColors.Background
      Box(Modifier.fillMaxSize().background(rootColor)) {
      Column(Modifier.fillMaxSize()) {
        // Status row: time and notification icons left, signal and battery right. Pull it down for the shade.
        if (statusRowVisible) {
            ShellStatusRow(
                notificationPackages = remember(tileData.notifications) { tileData.notifications.map { it.packageName }.distinct() },
                height = statusRowHeight,
                modifier = Modifier
                    .verticalDragWithVelocity(onDelta = { shade.dragBy(it) }, onEnd = { shade.settle(scope, it) })
                    .clickable(interactionSource = null, indication = null) { if (shade.visible) shade.close(scope) else shade.openHalf(scope) },
            )
        }
        // The shell bar sits right under it, in the row where Home and the open view's name used to be.
        AnimatedVisibility(barVisible, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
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
        Box(
            Modifier
                .weight(1f)
                // The bar already sits below the status bar and cutout: pages under it must not pad again.
                .then(if (statusRowVisible) Modifier.consumeWindowInsets(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top)) else Modifier),
        ) {
        SharedTransitionLayout(Modifier.fillMaxSize()) {
            val expanded = expandedTile != null
            val homeScale by animateFloatAsState(if (expanded) 0.94f else 1f, tween(EXPAND_MS, easing = ExpandEasing), label = "home-scale")
            val homeAlpha by animateFloatAsState(if (expanded) 0f else 1f, tween(EXPAND_MS, easing = ExpandEasing), label = "home-alpha")
            val liveWeb = !expanded && !isTransitionActive
            // Search floats over a softly blurred home instead of replacing it.
            val homeBlur by animateDpAsState(if (searchOpen) 24.dp else 0.dp, tween(Motion.SHADE_MS, easing = ExpandEasing), label = "home-blur")

            HorizontalPager(
                pager,
                beyondViewportPageCount = 1,
                userScrollEnabled = !editing && !forYouEditing,
                modifier = Modifier
                    .graphicsLayer {
                        scaleX = homeScale
                        scaleY = homeScale
                        alpha = homeAlpha
                        // Read here (draw phase), so dragging the shade never recomposes home.
                        val radius = maxOf(homeBlur.toPx(), shade.progress * ShadeBlur.toPx())
                        renderEffect = if (radius > 0.5f) BlurEffect(radius, radius, TileMode.Clamp) else null
                    },
            ) { page ->
                when (page) {
                    FEED_PAGE -> FeedPage(
                        data = tileData,
                        actions = tileActions,
                        visible = pager.currentPage == FEED_PAGE && resumed,
                        openVideo = { opener.openUrl(it) },
                        openLink = { opener.openUrl(it) },
                    )
                    FOR_YOU_PAGE -> ForYouPage(
                        items = workspaceItems,
                        data = tileData,
                        actions = tileActions,
                        callbacks = forYouCallbacks,
                        edit = forYouEditActions,
                        editing = forYouEditing,
                        onEditingChange = { forYouEditing = it },
                    )
                    HOME_PAGE -> HomeContent(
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
                        battery = battery,
                    )
                    else -> AppDrawer(drawer, favouriteKeys, appActions, onOptions = { optionsOpen = true }, recent = recentApps)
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

        androidx.compose.animation.AnimatedVisibility(
            searchOpen,
            enter = fadeIn(tween(Motion.SHADE_MS)) + slideInVertically(tween(Motion.SHADE_MS, easing = ExpandEasing)) { -it / 24 },
            exit = fadeOut(tween(Motion.FADE_OUT_MS)),
        ) {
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
                        if (!askClaudeApi(null, q.trim())) openClaude(null, CLAUDE_HOME, q)
                    },
                    onVideo = searchViewModel::searchVideo,
                    onWeb = searchViewModel::searchWeb,
                    onCopyAnswer = { answer ->
                        context.getSystemService(android.content.ClipboardManager::class.java)
                            ?.setPrimaryClip(android.content.ClipData.newPlainText("Answer", answer))
                        haptics.perform(HapticEvent.Confirm)
                        toast("Copied $answer")
                    },
                    onSystemShortcut = { shortcut ->
                        closeSearch()
                        searchViewModel.openSetting(shortcut)
                    },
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
                        startEditing = { shadeEditing = true; shade.open(scope) },
                        stopEditing = { shadeEditing = false },
                        addTile = { addSheetFor = SurfaceId.SHADE },
                        openOptions = { optionsOpen = true },
                        openTileSettings = { settingsTileId = it.id },
                        moveTile = { id, rect -> surfaceViewModel.move(SurfaceId.SHADE, id, rect) },
                        resizeTile = { id, size -> surfaceViewModel.resizeTo(SurfaceId.SHADE, id, size) },
                    ),
                    editing = shadeEditing,
                    edit = shadeEditActions,
                    nestedScrollModifier = nested,
                    handleModifier = handle,
                    semi = shade.semi,
                    semiBottomPad = (LocalConfiguration.current.screenHeightDp * (1f - ShadeState.SEMI_PROGRESS)).dp,
                    dragState = shadeDrag,
                    edgeDrop = EdgeDrop(SurfaceEdge.Bottom, "Drop to move to Home") { surfaceViewModel.moveToSurface(SurfaceId.SHADE, SurfaceId.HOME, it) },
                )
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            optionsOpen,
            enter = fadeIn(tween(250)) + slideInVertically(tween(350, easing = ExpandEasing)) { it / 8 },
            exit = fadeOut(tween(200)) + slideOutVertically(tween(250)) { it / 8 },
        ) {
            val granted = { permission: String ->
                ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
            }
            val shizukuState by shell.apps.shizuku.state.collectAsStateWithLifecycle()
            val shizukuConnected by shell.apps.shizuku.connected.collectAsStateWithLifecycle()
            OptionsScreen(
                state = remember(theme, showFavourites, hapticsOn, tileData.notificationAccess, tileData.microsoft, tileData.google, resumes, barEnabled, hideSystemUi, systemUiState, shizukuState, shizukuConnected, claudeKey, claudeModel, claudeEffort, look, doubleTap, hiddenApps) {
                    OptionsState(
                        theme = theme,
                        showFavourites = showFavourites != false,
                        haptics = hapticsOn,
                        shellBar = barEnabled,
                        usageAccess = shell.hasUsageAccess,
                        overlayAccess = ShellAccessibilityService.isEnabled(context),
                        hideSystemUi = hideSystemUi,
                        hideSystemUiStatus = when (systemUiState) {
                            GuardState.NotInstalled -> "Install Shizuku, start it, then turn this on"
                            GuardState.NotRunning -> "Start Shizuku (Wireless debugging), then turn this on"
                            GuardState.NeedsPermission -> "Tap to allow UltiLauncher in Shizuku"
                            GuardState.Ready, GuardState.Active -> when {
                                !hideSystemUi -> "Shizuku is ready"
                                ShellAccessibilityService.isEnabled(context) -> "On here and in other apps (swipe down from the top for the quick panel)"
                                else -> "On in the launcher only. Turn on UltiLauncher controls to replace them in other apps too"
                            }
                        },
                        shizuku = shizukuSubtitle(shizukuState, shizukuConnected),
                        shizukuConnected = shizukuConnected,
                        notificationAccess = tileData.notificationAccess,
                        calendarAccess = granted(Manifest.permission.READ_CALENDAR),
                        locationAccess = granted(Manifest.permission.ACCESS_COARSE_LOCATION),
                        microsoftAccount = homeViewModel.microsoft.accountName,
                        microsoftConfigured = homeViewModel.microsoft.setupInfo.clientIdPresent,
                        googleConfigured = tileData.google.status != GoogleStatus.NotConfigured,
                        googleEmail = tileData.google.account?.email,
                        claudeSummary = if (claudeKey == true) "Key saved · ${claudeModel.label} ${claudeEffort.label}" else "Add a key to chat in the launcher",
                        version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty(),
                        look = look,
                        doubleTap = doubleTap,
                        hiddenCount = hiddenApps.size,
                    )
                },
                callbacks = OptionsCallbacks(
                    close = { optionsOpen = false },
                    setTheme = homeViewModel::setTheme,
                    setShowFavourites = homeViewModel::setShowFavourites,
                    setHaptics = homeViewModel::setHaptics,
                    googleAccount = { if (tileData.google.account == null) google.connect() else google.disconnect() },
                    authenticator = { authenticatorOpen = true },
                    claudeSettings = ::openClaudeSettings,
                    editTiles = {
                        optionsOpen = false
                        editing = true
                        scope.launch { pager.scrollToPage(HOME_PAGE) }
                    },
                    addTile = { addSheetFor = SurfaceId.HOME },
                    resetTiles = {
                        homeViewModel.resetTiles()
                        toast("Home layout reset")
                    },
                    notificationAccess = ::requestNotificationAccess,
                    calendarAccess = { calendarPermission.launch(Manifest.permission.READ_CALENDAR) },
                    permissionsTour = { tourOpen = true },
                    openSystemSettings = tileActions.openSystemSettings,
                    locationAccess = { locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                    microsoftAccount = ::microsoftOption,
                    defaultHome = ::requestDefaultHome,
                    toggleShellBar = { shell.setBarEnabled(!barEnabled) },
                    usageAccess = {
                        shell.markUsagePrompted()
                        opener.start(shell.apps.usageAccessIntent()) || opener.start(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    },
                    overlayAccess = { overlayInfoOpen = true },
                    toggleHideSystemUi = { shell.setHideSystemUi(!hideSystemUi) },
                    shizuku = shell.apps.shizuku::nextStep,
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
                    setWallpaper = homeViewModel::setWallpaper,
                    setWallpaperDim = homeViewModel::setWallpaperDim,
                    setIconShape = homeViewModel::setIconShape,
                    setNotificationDots = homeViewModel::setNotificationDots,
                    setDoubleTap = homeViewModel::setDoubleTap,
                    hiddenApps = { hiddenSheetOpen = true },
                    exportBackup = { backupExport.launch("ultilauncher-backup-${java.time.LocalDate.now()}.json") },
                    importBackup = { backupImport.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) },
                    showWelcome = { optionsOpen = false; welcomeOpen = true },
                    systemWallpaper = {
                        opener.start(Intent(Intent.ACTION_SET_WALLPAPER)) || opener.start(Intent(Settings.ACTION_DISPLAY_SETTINGS))
                    },
                ),
            )
        }

        // PC remote: pulled down from For you, or from its tile.
        androidx.compose.animation.AnimatedVisibility(
            pcRemoteOpen,
            enter = fadeIn(tween(200)) + slideInVertically(tween(320, easing = ExpandEasing)) { -it / 6 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(240)) { -it / 6 },
        ) {
            PcRemoteScreen(
                onClose = { pcRemoteOpen = false },
                openTabs = shellTabs.mapNotNull { tab -> tab.url?.let { SendableTab(tab.title, it) } },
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

        }
      }
    }

    // The permissions tour: on first run, and again from Launcher options.
    AnimatedVisibility(tourOpen || tourDone == false, enter = fadeIn(tween(200)), exit = fadeOut(tween(150))) {
        PermissionsTour(onDone = {
            tourOpen = false
            homeViewModel.setTourDone(true)
            homeViewModel.recheckPermissions()
        })
    }

    // Full-screen overlay above the shell bar; closes on Back and Home.
    AnimatedVisibility(authenticatorOpen, enter = fadeIn(tween(200)), exit = fadeOut(tween(150))) {
        AuthenticatorScreen(onClose = { authenticatorOpen = false })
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
                        "turn \"UltiLauncher controls\" on in Accessibility settings.",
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

    addSheetFor?.let { target ->
        AddTileSheet(
            onAdd = { type ->
                addSheetFor = null
                if (target != SurfaceId.HOME) {
                    surfaceViewModel.addTile(target, type)
                } else {
                    homeViewModel.addTile(type)
                    optionsOpen = false
                    editing = true
                    scope.launch { pager.scrollToPage(HOME_PAGE) }
                }
            },
            onDismiss = { addSheetFor = null },
            title = if (target == SurfaceId.WORKSPACE) "Add to For you" else "Add a tile",
        )
    }
    alsoOpenTileId?.let { id ->
        AlsoOpenSheet(
            tileId = id,
            items = workspaceItems.orEmpty(),
            onSave = { related ->
                surfaceViewModel.setRelated(id, related)
                alsoOpenTileId = null
            },
            onDismiss = { alsoOpenTileId = null },
        )
    }
    val settingsSurface = when {
        tiles?.any { it.id == settingsTileId } == true -> SurfaceId.HOME
        shadeItems?.any { it.id == settingsTileId } == true -> SurfaceId.SHADE
        else -> SurfaceId.WORKSPACE
    }
    (tiles?.firstOrNull { it.id == settingsTileId } ?: shadeItems?.firstOrNull { it.id == settingsTileId }?.tileForDrawing()
        ?: workspaceItems?.firstOrNull { it.id == settingsTileId }?.tileForDrawing())?.let { tile ->
        TileSettingsSheet(
            tile = tile,
            apps = allApps.orEmpty(),
            onSave = { values ->
                if (settingsSurface != SurfaceId.HOME) surfaceViewModel.setSettings(settingsSurface, tile.id, values) else homeViewModel.setTileSettings(tile, values)
                values[io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults.URL]?.takeIf { it.isNotBlank() }?.let { url ->
                    webTabs.peek(tile.id)?.load(url)
                }
                settingsTileId = null
            },
            onDismiss = { settingsTileId = null },
            onSize = { cols, rows -> surfaceViewModel.resizeTo(settingsSurface, tile.id, io.github.ghostedlol.ultilauncher.data.surface.TileFootprint(cols, rows)) },
            onAuto = { on ->
                val values = mapOf(io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults.AUTO to if (on) "1" else "0")
                if (settingsSurface != SurfaceId.HOME) surfaceViewModel.setSettings(settingsSurface, tile.id, values) else homeViewModel.setTileSettings(tile, values)
            },
        )
    }
    if (hiddenSheetOpen) {
        HiddenAppsSheet(
            apps = hiddenApps,
            onUnhide = { homeViewModel.setHidden(it, false) },
            onDismiss = { hiddenSheetOpen = false },
        )
    }
    if (lockInfoOpen) {
        AlertDialog(
            onDismissRequest = { lockInfoOpen = false },
            title = { Text("Double tap to lock") },
            text = {
                Text(
                    "Android only lets an app lock the screen through an accessibility service. Turn on " +
                        "\"UltiLauncher controls\" in Accessibility settings; it doesn't read your screen. " +
                        "The same service also shows the tab bar over other apps while the custom tab bar is on. " +
                        "Or change what a double tap does in Launcher options → Gestures.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    lockInfoOpen = false
                    opener.start(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }) { Text("Open Accessibility settings") }
            },
            dismissButton = {
                TextButton(onClick = {
                    lockInfoOpen = false
                    homeViewModel.setDoubleTap(DoubleTapAction.Off)
                }) { Text("Turn double tap off") }
            },
        )
    }
    // First run (and "Welcome tour" in options): above everything, closes into home.
    AnimatedVisibility(onboarded == false || welcomeOpen, enter = fadeIn(tween(250)), exit = fadeOut(tween(Motion.EXPAND_MS, easing = ExpandEasing))) {
        val granted = { permission: String ->
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }
        WelcomeScreen(
            state = remember(resumes, theme, look, tileData.notificationAccess, claudeKey, header) {
                WelcomeState(
                    partOfDay = header?.partOfDay ?: "evening",
                    isDefaultHome = roleManager?.isRoleHeld(RoleManager.ROLE_HOME) == true,
                    theme = theme,
                    wallpaper = look.wallpaper,
                    notificationAccess = tileData.notificationAccess,
                    calendarAccess = granted(Manifest.permission.READ_CALENDAR),
                    locationAccess = granted(Manifest.permission.ACCESS_COARSE_LOCATION),
                    claudeKey = claudeKey == true,
                )
            },
            callbacks = WelcomeCallbacks(
                setDefaultHome = ::requestDefaultHome,
                setTheme = homeViewModel::setTheme,
                setWallpaper = homeViewModel::setWallpaper,
                notificationAccess = ::requestNotificationAccess,
                calendarAccess = { calendarPermission.launch(Manifest.permission.READ_CALENDAR) },
                locationAccess = { locationPermission.launch(Manifest.permission.ACCESS_COARSE_LOCATION) },
                claudeKey = {
                    homeViewModel.finishOnboarding()
                    welcomeOpen = false
                    openClaudeSettings()
                },
                finish = {
                    homeViewModel.finishOnboarding()
                    welcomeOpen = false
                },
            ),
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

private fun formatTimer(seconds: Int): String = when {
    seconds % 3600 == 0 -> "${seconds / 3600} h"
    seconds >= 3600 -> "${seconds / 3600} h ${(seconds % 3600) / 60} min"
    seconds % 60 == 0 -> "${seconds / 60} min"
    else -> "$seconds s"
}

/** What the Shizuku options row says, by setup step. */
private fun shizukuSubtitle(state: ShizukuState, connected: Boolean): String = when (state) {
    ShizukuState.NotInstalled -> "Optional: real app tabs (exact window, real close). Tap to get Shizuku"
    ShizukuState.NotRunning -> "Installed, not running. Tap to open Shizuku and start it (needed after every reboot)"
    ShizukuState.NeedsPermission -> "Running. Tap to allow UltiLauncher"
    ShizukuState.Ready -> if (connected) "Connected: tabs switch to and close real app windows" else "Allowed, connecting…"
}
