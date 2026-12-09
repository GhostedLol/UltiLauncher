package io.github.ghostedlol.ultilauncher.browser.ui

import io.github.ghostedlol.ultilauncher.shell.ui.LocalShellBarShown
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.minimumInteractiveComponentSize
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ghostedlol.ultilauncher.browser.BrowserController
import io.github.ghostedlol.ultilauncher.browser.BrowserTab
import io.github.ghostedlol.ultilauncher.browser.IncognitoProfile
import io.github.ghostedlol.ultilauncher.browser.Urls
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import io.github.ghostedlol.ultilauncher.ui.web.LocalWebTabs
import io.github.ghostedlol.ultilauncher.ui.web.WebTab
import io.github.ghostedlol.ultilauncher.ui.web.WebTabOptions
import io.github.ghostedlol.ultilauncher.ui.web.WebTabView
import kotlinx.coroutines.delay

private enum class Panel { None, Menu, Tabs, Bookmarks, History }

/**
 * Draws one browser tab: address bar with suggestions, page, progress, bottom toolbar, the page
 * menu (bookmarks, history, find in page, desktop site, ...) and the tab switcher.
 *
 * Shell integration (phase 3.2): the browser's [io.github.ghostedlol.ultilauncher.browser.BrowserTabsSource]
 * reports tabs with ids `browser:<tabId>`. When the shell's surface is
 * `ShellSurface.InLauncher(tabId)` and the id starts with `browser:`, its renderer registry should
 * call `BrowserTabScreen(tabId = surface.tabId, onHome = { shell.showHome() })`; both the prefixed and the
 * bare id are accepted. The shell's tab bar replaces this screen's own tab switcher, which can then
 * be hidden by passing `showTabSwitcher = false`. Page content comes from the shared pool in
 * `LocalWebTabs`, which must be provided above this composable (HomeScreen does that today).
 * The shell draws it through [io.github.ghostedlol.ultilauncher.browser.BrowserTabRenderer].
 *
 * @param onHome leaves the browser without closing the tab.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowserTabScreen(
    tabId: String,
    onHome: () -> Unit,
    modifier: Modifier = Modifier,
    showTabSwitcher: Boolean = true,
    viewModel: BrowserViewModel = hiltViewModel(),
) {
    val controller = viewModel.controller
    val localId = tabId.removePrefix("${BrowserController.SOURCE_ID}:")
    val tabs by controller.tabs.collectAsStateWithLifecycle()
    val model = tabs.firstOrNull { it.id == localId }
    val prefs by viewModel.prefs.collectAsStateWithLifecycle()
    val bookmarks by controller.bookmarks.collectAsStateWithLifecycle()
    val pool = LocalWebTabs.current
    val context = LocalContext.current
    val focus = LocalFocusManager.current

    if (model == null) {
        LaunchedEffect(Unit) { onHome() }
        return
    }
    val webTab = pool?.get(
        model.id,
        model.url,
        WebTabOptions(browser = true, incognito = model.incognito, desktop = model.desktop),
        viewModel.delegate,
    )
    var panel by remember(localId) { mutableStateOf(Panel.None) }
    var focused by remember(localId) { mutableStateOf(false) }
    var field by remember(localId) { mutableStateOf(TextFieldValue("")) }
    val focusRequester = remember { FocusRequester() }
    var findText by remember(localId) { mutableStateOf("") }

    val currentUrl = webTab?.url ?: model.url
    val blank = currentUrl.isBlank()
    val bookmarked = bookmarks.any { it.url == currentUrl }

    // A new blank tab starts with the address bar ready to type in.
    LaunchedEffect(localId) {
        if (blank && webTab?.isLive != true) {
            delay(150)
            runCatching { focusRequester.requestFocus() }
        }
    }

    fun go(text: String) {
        val value = text.trim()
        if (value.isEmpty()) return
        focus.clearFocus()
        webTab?.load(Urls.normalize(value, prefs.engine, prefs.searchTemplate))
    }

    BackHandler {
        when {
            panel != Panel.None -> panel = Panel.None
            webTab?.findActive == true -> webTab.clearFind()
            focused -> focus.clearFocus()
            webTab != null && webTab.canGoBack -> webTab.back()
            else -> onHome()
        }
    }

    Box(modifier.fillMaxSize()) {
    Column(
        Modifier
            .fillMaxSize()
            .background(LauncherColors.Background)
            .pointerInput(Unit) {} // swallow touches so the home page underneath never sees them
            .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets(top = 8.dp)))
            .imePadding(),
    ) {
        if (webTab?.findActive == true) {
            FindBar(
                text = findText,
                onText = {
                    findText = it
                    webTab.find(it)
                },
                index = webTab.findIndex,
                count = webTab.findCount,
                onNext = { webTab.findNext(true) },
                onPrevious = { webTab.findNext(false) },
                onClose = { webTab.clearFind() },
            )
        } else {
            AddressBar(
                incognito = model.incognito,
                url = currentUrl,
                focused = focused,
                field = field,
                focusRequester = focusRequester,
                loading = (webTab?.progress ?: 100) in 1..99,
                onFocusChange = { isFocused ->
                    focused = isFocused
                    if (isFocused) field = TextFieldValue(currentUrl, TextRange(0, currentUrl.length))
                },
                onField = { field = it },
                onGo = { go(field.text) },
                onReload = { if ((webTab?.progress ?: 100) in 1..99) webTab?.stop() else webTab?.reload() },
                onHome = onHome,
            )
        }
        val progress = webTab?.progress ?: 100
        Box(Modifier.fillMaxWidth().height(2.dp)) {
            if (progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth().height(2.dp),
                    color = LauncherColors.Accent,
                    trackColor = Color.Transparent,
                )
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                pool == null || webTab == null -> Centered("The browser needs the launcher's web view pool.")
                blank -> StartPage(model, viewModel, onOpen = ::go)
                else -> WebTabView(webTab, Modifier.fillMaxSize())
            }
            if (focused) {
                Suggestions(
                    text = field.text,
                    viewModel = viewModel,
                    onPick = { go(it) },
                    modifier = Modifier.fillMaxSize().background(LauncherColors.Background),
                )
            }
            webTab?.blockedPopup?.let { blockedUrl ->
                BlockedPopupBar(
                    host = Urls.display(blockedUrl),
                    onAllow = {
                        webTab.blockedPopup = null
                        viewModel.controller.open(blockedUrl, incognito = model.incognito)
                    },
                    onDismiss = { webTab.blockedPopup = null },
                    modifier = Modifier.align(Alignment.BottomCenter),
                )
            }
        }

        if (!focused) {
            Toolbar(
                canBack = webTab?.canGoBack == true,
                canForward = webTab?.canGoForward == true,
                tabCount = tabs.size,
                showTabs = showTabSwitcher,
                onBack = { webTab?.back() },
                onForward = { webTab?.forward() },
                onNewTab = { controller.newTab(incognito = model.incognito) },
                onTabs = { panel = Panel.Tabs },
                onMenu = { panel = Panel.Menu },
                modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars),
            )
        }
    }

    when (panel) {
        Panel.None -> Unit
        Panel.Menu -> ModalBottomSheet(
            onDismissRequest = { panel = Panel.None },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = LauncherColors.Tile,
            contentColor = LauncherColors.Text,
        ) {
            PageMenu(
                model = model,
                webTab = webTab,
                bookmarked = bookmarked,
                canBookmark = Urls.isWeb(currentUrl),
                adBlockOn = prefs.adBlock,
                onAction = { action ->
                    panel = Panel.None
                    when (action) {
                        MenuAction.NewTab -> controller.newTab(false)
                        MenuAction.NewPrivateTab -> controller.newTab(true)
                        MenuAction.Bookmark -> controller.toggleBookmark(currentUrl, Urls.title(webTab?.title.orEmpty(), currentUrl))
                        MenuAction.Bookmarks -> panel = Panel.Bookmarks
                        MenuAction.History -> panel = Panel.History
                        MenuAction.Find -> webTab?.find("")
                        MenuAction.Desktop -> {
                            val next = !(webTab?.desktop ?: model.desktop)
                            webTab?.useDesktopSite(next)
                            controller.setDesktop(model.id, next)
                        }
                        MenuAction.Share -> share(context, currentUrl)
                        MenuAction.Downloads -> context.startActivity(
                            Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                        MenuAction.Settings -> controller.openSettings()
                        MenuAction.CloseTab -> controller.close(model.id)
                    }
                },
            )
        }
        Panel.Tabs -> TabSwitcher(
            tabs = tabs,
            activeId = model.id,
            controller = controller,
            onClose = { panel = Panel.None },
            modifier = Modifier.fillMaxSize().background(LauncherColors.Background).pointerInput(Unit) {}
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets(top = 8.dp)))
                .windowInsetsPadding(WindowInsets.navigationBars),
        )
        Panel.Bookmarks -> BookmarksPanel(
            controller = controller,
            onOpen = { url ->
                panel = Panel.None
                webTab?.load(url)
            },
            onClose = { panel = Panel.None },
            modifier = Modifier.fillMaxSize().background(LauncherColors.Background).pointerInput(Unit) {}
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets(top = 8.dp)))
                .windowInsetsPadding(WindowInsets.navigationBars),
        )
        Panel.History -> HistoryPanel(
            controller = controller,
            onOpen = { url ->
                panel = Panel.None
                webTab?.load(url)
            },
            onClose = { panel = Panel.None },
            modifier = Modifier.fillMaxSize().background(LauncherColors.Background).pointerInput(Unit) {}
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets(top = 8.dp)))
                .windowInsetsPadding(WindowInsets.navigationBars),
        )
    }
    }
}

private fun share(context: android.content.Context, url: String) {
    if (url.isBlank()) return
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, url)
    context.startActivity(Intent.createChooser(send, "Share link").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

@Composable
private fun Centered(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, style = LauncherTheme.type.ui(13.sp, LauncherColors.TextMuted))
    }
}

// Address bar

@Composable
private fun AddressBar(
    incognito: Boolean,
    url: String,
    focused: Boolean,
    field: TextFieldValue,
    focusRequester: FocusRequester,
    loading: Boolean,
    onFocusChange: (Boolean) -> Unit,
    onField: (TextFieldValue) -> Unit,
    onGo: () -> Unit,
    onReload: () -> Unit,
    onHome: () -> Unit,
) {
    val type = LauncherTheme.type
    Row(
        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        if (!LocalShellBarShown.current) BarIcon(LineIcons.HOME, "Back to home", onClick = onHome)
        Row(
            Modifier.weight(1f).height(42.dp).clip(LauncherShapes.Pill).background(LauncherColors.SearchPill).padding(start = 14.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (incognito) Tag("Private", LauncherColors.IconPurple)
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                val shown = if (focused) field else TextFieldValue(if (url.isBlank()) "" else Urls.display(url))
                BasicTextField(
                    value = shown,
                    onValueChange = onField,
                    singleLine = true,
                    textStyle = type.ui(14.sp),
                    cursorBrush = SolidColor(LauncherColors.Accent),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = { onGo() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { onFocusChange(it.isFocused) }
                        .semantics { contentDescription = "Address" },
                )
                if (!focused && url.isBlank()) {
                    Text("Search or type a URL", style = type.ui(14.sp, LauncherColors.Placeholder))
                }
            }
            if (url.startsWith("http://", ignoreCase = true) && !focused) {
                Tag("Not secure", LauncherColors.IconOrange)
            }
            if (url.isNotBlank() && !focused) {
                BarIcon(if (loading) LineIcons.CLOSE else LineIcons.REFRESH, if (loading) "Stop" else "Reload", onClick = onReload)
            }
        }
    }
}

@Composable
private fun FindBar(
    text: String,
    onText: (String) -> Unit,
    index: Int,
    count: Int,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    onClose: () -> Unit,
) {
    val type = LauncherTheme.type
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    Row(
        Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            Modifier.weight(1f).height(42.dp).clip(LauncherShapes.Pill).background(LauncherColors.SearchPill).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                BasicTextField(
                    value = text,
                    onValueChange = onText,
                    singleLine = true,
                    textStyle = type.ui(14.sp),
                    cursorBrush = SolidColor(LauncherColors.Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onNext() }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester).semantics { contentDescription = "Find in page" },
                )
                if (text.isEmpty()) Text("Find in page", style = type.ui(14.sp, LauncherColors.Placeholder))
            }
            if (text.isNotEmpty()) Text("$index/$count", style = type.ui(12.sp, LauncherColors.TextMuted))
        }
        BarIcon(LineIcons.CHEVRON_UP, "Previous match", enabled = count > 0, onClick = onPrevious)
        BarIcon(LineIcons.CHEVRON_DOWN, "Next match", enabled = count > 0, onClick = onNext)
        BarIcon(LineIcons.CLOSE, "Close find", onClick = onClose)
    }
}

// Suggestions

@Composable
private fun Suggestions(text: String, viewModel: BrowserViewModel, onPick: (String) -> Unit, modifier: Modifier = Modifier) {
    val controller = viewModel.controller
    val bookmarks by controller.bookmarks.collectAsStateWithLifecycle()
    val history by controller.history.collectAsStateWithLifecycle()
    var web by remember { mutableStateOf<List<String>>(emptyList()) }
    val query = text.trim()
    LaunchedEffect(query) {
        if (query.isEmpty() || query.startsWith("http")) {
            web = emptyList()
            return@LaunchedEffect
        }
        delay(200)
        web = viewModel.suggest(query)
    }
    val local = remember(query, bookmarks, history) {
        if (query.length < 2) {
            emptyList()
        } else {
            val bm = bookmarks.filter { it.url.contains(query, true) || it.title.contains(query, true) }.take(3).map { it.url to it.title }
            val hist = history.filter { it.url.contains(query, true) || it.title.contains(query, true) }.map { it.url to it.title }
            (bm + hist).distinctBy { it.first }.take(5)
        }
    }
    LazyColumn(modifier) {
        if (query.isNotEmpty()) {
            item(key = "go") {
                val isUrl = Urls.normalize(query) != Urls.searchUrl(query)
                PageRow(
                    icon = if (isUrl) LineIcons.GLOBE else LineIcons.SEARCH,
                    title = query,
                    subtitle = if (isUrl) "Go to site" else "Search the web",
                    onClick = { onPick(query) },
                )
            }
        }
        items(local, key = { "local-${it.first}" }) { (url, title) ->
            PageRow(LineIcons.CLOCK, Urls.title(title, url), Urls.display(url), onClick = { onPick(url) })
        }
        items(web, key = { "web-$it" }) { s ->
            PageRow(LineIcons.SEARCH, s, null, onClick = { onPick(s) })
        }
    }
}

// Start page

@Composable
private fun StartPage(model: BrowserTab, viewModel: BrowserViewModel, onOpen: (String) -> Unit) {
    val bookmarks by viewModel.controller.bookmarks.collectAsStateWithLifecycle()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp)) {
        if (model.incognito) {
            item {
                Column(
                    Modifier.fillMaxWidth().clip(LauncherShapes.Tile).background(LauncherColors.Tile).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Private tab", style = LauncherTheme.type.ui(16.sp, weight = FontWeight.SemiBold))
                    Text("Pages you open here are not saved to history or the tab list, and the tab is gone after a restart.", style = LauncherTheme.type.ui(13.sp, LauncherColors.TextMuted))
                    Text(
                        if (IncognitoProfile.isolated()) {
                            "Cookies and site data are kept apart from your normal tabs and deleted when the last private tab closes."
                        } else {
                            "This phone's WebView can't isolate cookies: sites you sign in to in a private tab stay signed in for normal tabs too, and cookies from normal tabs are visible here."
                        },
                        style = LauncherTheme.type.ui(13.sp, LauncherColors.TextMuted),
                    )
                    Text("Your network and the sites you visit can still see your activity.", style = LauncherTheme.type.ui(13.sp, LauncherColors.TextMuted))
                }
            }
        }
        if (bookmarks.isEmpty()) {
            item {
                Text(
                    "Bookmarks you add from the page menu show up here.",
                    style = LauncherTheme.type.ui(13.sp, LauncherColors.Placeholder),
                    modifier = Modifier.padding(top = 16.dp, start = 4.dp),
                )
            }
        } else {
            item { Text("Bookmarks", style = LauncherTheme.type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(top = 16.dp, bottom = 4.dp, start = 4.dp)) }
            items(bookmarks.take(12), key = { it.url }) { b ->
                PageRow(BrowserIcons.STAR, Urls.title(b.title, b.url), Urls.display(b.url), onClick = { onOpen(b.url) })
            }
        }
    }
}

// Bars

@Composable
private fun Toolbar(
    canBack: Boolean,
    canForward: Boolean,
    tabCount: Int,
    showTabs: Boolean,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onNewTab: () -> Unit,
    onTabs: () -> Unit,
    onMenu: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BarIcon(LineIcons.ARROW_LEFT, "Back", enabled = canBack, onClick = onBack)
        BarIcon(LineIcons.ARROW_RIGHT, "Forward", enabled = canForward, onClick = onForward)
        BarIcon(LineIcons.PLUS, "New tab", onClick = onNewTab)
        if (showTabs) {
            Box(
                Modifier.minimumInteractiveComponentSize().size(40.dp)
                    .clickable(onClickLabel = "Show tabs", role = Role.Button, onClick = onTabs)
                    .semantics { contentDescription = "Tabs, $tabCount open" },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(22.dp).border(1.8.dp, LauncherColors.IconLight, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$tabCount", style = LauncherTheme.type.ui(11.sp, weight = FontWeight.SemiBold))
                }
            }
        }
        BarIcon(LineIcons.DOTS, "Page menu", onClick = onMenu)
    }
}

@Composable
private fun BlockedPopupBar(host: String, onAllow: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.padding(12.dp).fillMaxWidth().clip(LauncherShapes.Input).background(LauncherColors.Tile).padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Pop-up from $host blocked", style = LauncherTheme.type.ui(13.sp), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(
            "Allow",
            style = LauncherTheme.type.ui(13.sp, LauncherColors.Accent, FontWeight.Medium),
            modifier = Modifier.clip(LauncherShapes.Pill).clickable(role = Role.Button, onClick = onAllow).padding(horizontal = 12.dp, vertical = 12.dp),
        )
        BarIcon(LineIcons.CLOSE, "Dismiss", onClick = onDismiss)
    }
}

// Menu

private enum class MenuAction { NewTab, NewPrivateTab, Bookmark, Bookmarks, History, Find, Desktop, Share, Downloads, Settings, CloseTab }

@Composable
private fun PageMenu(
    model: BrowserTab,
    webTab: WebTab?,
    bookmarked: Boolean,
    canBookmark: Boolean,
    adBlockOn: Boolean,
    onAction: (MenuAction) -> Unit,
) {
    val desktop = webTab?.desktop ?: model.desktop
    val hasPage = webTab != null && webTab.url.isNotBlank()
    Column(Modifier.padding(horizontal = 12.dp).padding(bottom = 28.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (adBlockOn && hasPage) {
            Text(
                "${webTab?.blockedCount ?: 0} requests blocked on this page",
                style = LauncherTheme.type.ui(12.sp, LauncherColors.TextMuted),
                modifier = Modifier.padding(start = 8.dp, bottom = 6.dp),
            )
        }
        MenuRow(LineIcons.PLUS, LauncherColors.IconGreen, "New tab", onClick = { onAction(MenuAction.NewTab) })
        MenuRow(BrowserIcons.INCOGNITO, LauncherColors.IconPurple, "New private tab", onClick = { onAction(MenuAction.NewPrivateTab) })
        MenuRow(
            BrowserIcons.STAR, LauncherColors.IconYellow,
            if (bookmarked) "Remove bookmark" else "Add bookmark",
            enabled = canBookmark, onClick = { onAction(MenuAction.Bookmark) },
        )
        MenuRow(LineIcons.BOOK, LauncherColors.IconYellow, "Bookmarks", onClick = { onAction(MenuAction.Bookmarks) })
        MenuRow(LineIcons.CLOCK, LauncherColors.IconBlue, "History", onClick = { onAction(MenuAction.History) })
        MenuRow(LineIcons.SEARCH, LauncherColors.IconTeal, "Find in page", enabled = hasPage, onClick = { onAction(MenuAction.Find) })
        MenuRow(
            LineIcons.MONITOR, LauncherColors.IconOrange, "Desktop site",
            subtitle = if (desktop) "On: asking sites for their desktop version" else "Off",
            onClick = { onAction(MenuAction.Desktop) },
        )
        MenuRow(BrowserIcons.SHARE, LauncherColors.IconBlue, "Share link", enabled = canBookmark, onClick = { onAction(MenuAction.Share) })
        MenuRow(BrowserIcons.DOWNLOAD, LauncherColors.IconGreen, "Downloads", onClick = { onAction(MenuAction.Downloads) })
        MenuRow(LineIcons.SETTINGS, LauncherColors.IconLightStatic, "Browser settings", onClick = { onAction(MenuAction.Settings) })
        MenuRow(LineIcons.CLOSE, LauncherColors.IconRed, "Close this tab", onClick = { onAction(MenuAction.CloseTab) })
    }
}
