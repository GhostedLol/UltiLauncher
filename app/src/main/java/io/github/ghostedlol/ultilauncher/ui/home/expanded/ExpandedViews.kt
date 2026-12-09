package io.github.ghostedlol.ultilauncher.ui.home.expanded

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.google.GoogleStatus
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.system.Packages
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill
import io.github.ghostedlol.ultilauncher.ui.components.AppIcon
import io.github.ghostedlol.ultilauncher.ui.components.IconChip
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.home.tiles.AccessPrompt
import io.github.ghostedlol.ultilauncher.ui.home.tiles.CalendarState
import io.github.ghostedlol.ultilauncher.ui.home.tiles.DismissButton
import io.github.ghostedlol.ultilauncher.ui.home.tiles.EmptyLine
import io.github.ghostedlol.ultilauncher.ui.home.tiles.GoogleRow
import io.github.ghostedlol.ultilauncher.ui.home.tiles.GoogleRowModel
import io.github.ghostedlol.ultilauncher.ui.home.tiles.NotificationRow
import io.github.ghostedlol.ultilauncher.ui.home.tiles.StockRow
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.home.tiles.authenticatorRow
import io.github.ghostedlol.ultilauncher.ui.home.tiles.driveFileRow
import io.github.ghostedlol.ultilauncher.ui.home.tiles.driveRow
import io.github.ghostedlol.ultilauncher.ui.home.tiles.eventTime
import io.github.ghostedlol.ultilauncher.ui.home.tiles.gmail
import io.github.ghostedlol.ultilauncher.ui.home.tiles.googleCreateItems
import io.github.ghostedlol.ultilauncher.ui.home.tiles.hostOf
import io.github.ghostedlol.ultilauncher.ui.home.tiles.messages
import io.github.ghostedlol.ultilauncher.ui.home.tiles.messagingShortcuts
import io.github.ghostedlol.ultilauncher.ui.home.tiles.symbols
import io.github.ghostedlol.ultilauncher.ui.home.tiles.webUrl
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import io.github.ghostedlol.ultilauncher.ui.web.LocalWebTabs
import io.github.ghostedlol.ultilauncher.ui.web.WebTab
import io.github.ghostedlol.ultilauncher.ui.web.WebTabView

/** What the full views need beyond the tile actions. */
data class ExpandedCallbacks(
    val close: () -> Unit = {},
    val openSearch: () -> Unit = {},
    val openInBrowser: (String) -> Unit = {},
    val saveSettings: (TileConfig, Map<String, String>) -> Unit = { _, _ -> },
)

const val CLAUDE_TAB_ID = "mini-claude"
const val CLAUDE_HOME = "https://claude.ai/new"

/**
 * Full view of an expanded tile. [attachWeb] is false while the expand animation runs,
 * so a WebView never gets resized every frame.
 */
@Composable
fun ExpandedTile(
    config: TileConfig,
    data: TileData,
    actions: TileActions,
    callbacks: ExpandedCallbacks,
    attachWeb: Boolean,
    modifier: Modifier = Modifier,
) {
    Box(modifier.fillMaxSize().background(LauncherColors.Background)) {
        when (config.type) {
            TileType.Claude -> MiniClaude(actions, callbacks, attachWeb)
            TileType.Google -> GoogleFull(data, actions, callbacks)
            TileType.PcLink -> PcLinkFull(callbacks)
            TileType.Web -> WebFull(config, callbacks, attachWeb)
            TileType.Communication -> MessagesFull(data, actions, callbacks)
            TileType.Notifications -> NotificationsFull(data, actions, callbacks)
            TileType.Stocks -> StocksFull(config, data, callbacks)
            else -> Frame("", callbacks) {}
        }
    }
}

/** Status-bar-aware page with the Home pill on the left. */
@Composable
private fun Frame(
    title: String,
    callbacks: ExpandedCallbacks,
    trailing: @Composable RowScope.() -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets(top = 8.dp)))) {
        Row(
            Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            HomePill(callbacks.close)
            Text(
                title,
                style = LauncherTheme.type.ui(16.sp, weight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            trailing()
        }
        content()
    }
}

@Composable
private fun HomePill(onClick: () -> Unit) {
    Row(
        Modifier
            .height(36.dp)
            .clip(LauncherShapes.Pill)
            .background(LauncherColors.SearchPill)
            .clickable(onClickLabel = "Back to home", role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        LineIcon(LineIcons.HOME, LauncherColors.IconLight, size = 15.dp)
        Text("Home", style = LauncherTheme.type.ui(13.sp))
    }
}

@Composable
private fun BarButton(icon: String, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape)
            .clickable(enabled = enabled, onClickLabel = label, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(icon, LauncherColors.IconLight.copy(alpha = if (enabled) 1f else 0.35f), size = 17.dp, contentDescription = label)
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = LauncherTheme.type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.weight(1f).semantics { heading() })
        trailing()
    }
}

@Composable
private fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier.fillMaxWidth().clip(LauncherShapes.Tile).background(LauncherColors.Tile).padding(horizontal = 16.dp, vertical = 8.dp),
        content = content,
    )
}

@Composable
private fun WebBody(tab: WebTab?, attach: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(Color.White)) {
        if (tab != null && attach) {
            WebTabView(tab, Modifier.fillMaxSize())
        } else {
            Box(Modifier.fillMaxSize().background(LauncherColors.Input))
        }
        if (tab != null && tab.progress in 1..99) {
            LinearProgressIndicator(
                progress = { tab.progress / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = LauncherColors.Accent,
                trackColor = Color.Transparent,
            )
        }
    }
}

// Claude

/**
 * Mini Claude: claude.ai in a tab that lives inside the launcher. It uses your Claude
 * login (email sign-in; Google sign-in is blocked inside embedded browsers by Google).
 */
@Composable
private fun MiniClaude(actions: TileActions, callbacks: ExpandedCallbacks, attach: Boolean) {
    val tab = LocalWebTabs.current?.get(CLAUDE_TAB_ID, CLAUDE_HOME)
    Frame("Claude", callbacks, trailing = {
        BarButton(LineIcons.PLUS, "New chat") { tab?.load(CLAUDE_HOME) }
        BarButton(LineIcons.REFRESH, "Reload") { tab?.reload() }
        BarButton(LineIcons.OPEN_EXTERNAL, "Open the Claude app") { actions.openApp(Packages.CLAUDE) }
    }) {
        WebBody(tab, attach, Modifier.weight(1f).windowInsetsPadding(WindowInsets.navigationBars))
    }
}

// Web tab

@Composable
private fun WebFull(config: TileConfig, callbacks: ExpandedCallbacks, attach: Boolean) {
    val tab = LocalWebTabs.current?.get(config.id, config.webUrl())
    var address by remember(tab?.url) { mutableStateOf(tab?.url ?: config.webUrl()) }
    val focus = LocalFocusManager.current
    Frame(tab?.title?.ifBlank { null } ?: hostOf(config.webUrl()), callbacks, trailing = {
        BarButton(LineIcons.OPEN_EXTERNAL, "Open in browser") { callbacks.openInBrowser(tab?.url ?: config.webUrl()) }
    }) {
        Row(
            Modifier.padding(horizontal = 12.dp).fillMaxWidth().height(48.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            BarButton(LineIcons.ARROW_LEFT, "Back", enabled = tab?.canGoBack == true) { tab?.back() }
            BarButton(LineIcons.ARROW_RIGHT, "Forward", enabled = tab?.canGoForward == true) { tab?.forward() }
            Box(
                Modifier.weight(1f).height(40.dp).clip(LauncherShapes.Pill).background(LauncherColors.SearchPill).padding(horizontal = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                BasicTextField(
                    value = address,
                    onValueChange = { address = it },
                    singleLine = true,
                    textStyle = LauncherTheme.type.ui(14.sp),
                    cursorBrush = SolidColor(LauncherColors.Accent),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                    keyboardActions = KeyboardActions(onGo = {
                        tab?.load(address)
                        focus.clearFocus()
                    }),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Address" },
                )
            }
            BarButton(LineIcons.REFRESH, "Reload") { tab?.reload() }
        }
        WebBody(tab, attach, Modifier.weight(1f).windowInsetsPadding(WindowInsets.navigationBars))
    }
}

// Google

private data class CreateAction(val label: String, val color: Color, val icon: String, val onClick: () -> Unit)

private data class GoogleApp(val label: String, val pkg: String)

private val googleApps = listOf(
    GoogleApp("Chrome", "com.android.chrome"),
    GoogleApp("Play Store", Packages.PLAY_STORE),
    GoogleApp("Photos", "com.google.android.apps.photos"),
    GoogleApp("Maps", "com.google.android.apps.maps"),
    GoogleApp("Gemini", "com.google.android.apps.bard"),
    GoogleApp("Wallet", "com.google.android.apps.walletnfcrel"),
    GoogleApp("Tasks", "com.google.android.apps.tasks"),
    GoogleApp("Translate", "com.google.android.apps.translate"),
)

@Composable
private fun GoogleFull(data: TileData, actions: TileActions, callbacks: ExpandedCallbacks) {
    val type = LauncherTheme.type
    Frame("Google", callbacks) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 24.dp),
        ) {
            Row(
                Modifier.padding(top = 4.dp).fillMaxWidth().height(52.dp).clip(LauncherShapes.Pill).background(LauncherColors.SearchPill)
                    .clickable(onClickLabel = "Search", role = Role.Button, onClick = callbacks.openSearch).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                LineIcon(LineIcons.SEARCH, LauncherColors.Placeholder, size = 17.dp)
                Text("Search Google", style = type.search)
            }

            SectionTitle("Today")
            Card {
                when (val c = data.calendar) {
                    CalendarState.NeedsPermission -> GoogleRow(
                        GoogleRowModel(LineIcons.CALENDAR, LauncherColors.IconBlue, "Allow calendar access to see events", "Allow", actions.requestCalendar),
                    )
                    CalendarState.Loading -> GoogleRow(GoogleRowModel(LineIcons.CALENDAR, LauncherColors.IconBlue, "Loading…", "", {}))
                    is CalendarState.Ready -> if (c.events.isEmpty()) {
                        GoogleRow(GoogleRowModel(LineIcons.CALENDAR, LauncherColors.IconBlue, "Nothing this week", "New event", actions.newCalendarEvent))
                    } else {
                        c.events.forEachIndexed { i, e ->
                            if (i > 0) HorizontalDivider(thickness = 1.dp, color = LauncherColors.Divider)
                            GoogleRow(GoogleRowModel(LineIcons.CALENDAR, LauncherColors.IconBlue, e.title, eventTime(e)) { actions.openCalendarEvent(e) })
                        }
                    }
                }
            }

            val google = data.google
            val summary = google.mail.takeIf { google.status == GoogleStatus.Ready }
            val mail = data.gmail()
            SectionTitle(
                when {
                    summary != null -> "Inbox · ${summary.unread} unread"
                    data.notificationAccess -> "Inbox · ${mail.size} new"
                    else -> "Inbox"
                },
            ) {
                Text(
                    "Open Gmail",
                    style = type.ui(12.sp, LauncherColors.Accent),
                    modifier = Modifier.clickable(role = Role.Button) { actions.openApp(Packages.GMAIL) },
                )
            }
            Card {
                when {
                    summary != null -> GoogleRow(
                        GoogleRowModel(
                            LineIcons.MAIL, LauncherColors.IconRed,
                            if (summary.unread == 0) "Inbox zero" else listOfNotNull(summary.sender, summary.subject).joinToString(" — ").ifEmpty { "Unread mail" },
                            if (summary.unread == 0) "" else "${summary.unread} unread",
                        ) { actions.openApp(Packages.GMAIL) },
                    )
                    !data.notificationAccess -> Box(Modifier.padding(vertical = 8.dp)) { AccessPrompt("See new mail", actions) }
                    mail.isEmpty() -> Box(Modifier.padding(vertical = 10.dp)) { EmptyLine("No new mail") }
                    else -> mail.take(5).forEach { NotificationRow(it, data, actions, Modifier.padding(vertical = 8.dp)) }
                }
            }

            SectionTitle("Recent files") {
                Text(
                    "Open Drive",
                    style = type.ui(12.sp, LauncherColors.Accent),
                    modifier = Modifier.clickable(role = Role.Button) { actions.openApp(Packages.DRIVE) },
                )
            }
            Card {
                if (google.status == GoogleStatus.Ready && google.files.isNotEmpty()) {
                    google.files.forEachIndexed { i, file ->
                        if (i > 0) HorizontalDivider(thickness = 1.dp, color = LauncherColors.Divider)
                        GoogleRow(driveFileRow(file, actions))
                    }
                } else {
                    GoogleRow(driveRow(data, actions))
                }
            }
            if (google.status == GoogleStatus.Error && google.error != null) {
                Text(google.error, style = type.ui(12.sp, LauncherColors.Placeholder), modifier = Modifier.padding(top = 6.dp))
            }

            SectionTitle("Create")
            val create = googleCreateItems.map { item -> CreateAction(item.label, item.color, item.icon) { actions.openUrl(item.url) } } +
                listOf(
                    CreateAction("Event", LauncherColors.IconBlue, LineIcons.EVENT, actions.newCalendarEvent),
                    CreateAction("Note", LauncherColors.IconYellow, LineIcons.BULB) { actions.openApp("com.google.android.keep") },
                )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                create.forEach { c ->
                    Column(
                        Modifier.width(52.dp).clickable(onClickLabel = "New ${c.label}", role = Role.Button, onClick = c.onClick),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        IconChip(c.icon, c.color, size = 44.dp, iconSize = 20.dp)
                        Text(c.label, style = type.ui(11.sp, LauncherColors.IconLight))
                    }
                }
            }

            SectionTitle("Authenticator")
            Card { GoogleRow(authenticatorRow(actions)) }

            SectionTitle("Apps")
            googleApps.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    row.forEach { app ->
                        val entry = data.app(app.pkg)
                        Column(
                            Modifier.width(76.dp).clickable(onClickLabel = if (entry == null) "Get ${app.label}" else "Open ${app.label}", role = Role.Button) {
                                if (entry != null) actions.launch(entry) else actions.openApp(app.pkg)
                            },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            if (entry != null) AppIcon(entry, size = 48.dp) else IconChip(LineIcons.PLUS, LauncherColors.Accent, size = 48.dp, iconSize = 20.dp)
                            Text(
                                if (entry == null) "${app.label} · Get" else app.label,
                                style = type.ui(11.sp, if (entry == null) LauncherColors.Accent else LauncherColors.IconLight),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
            Text(
                when (google.status) {
                    GoogleStatus.NotConfigured -> "Google sign-in isn't configured in this build. See docs/setup.md to add your own Google Cloud client ID."
                    GoogleStatus.SignedOut -> "Connect Google in Launcher options to see unread mail and recent Drive files here."
                    else -> google.account?.let { "Connected as ${it.email}" }.orEmpty()
                },
                style = type.ui(12.sp, LauncherColors.Placeholder),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

// PC link

private val pcActions = listOf(
    Triple("Mirror phone", "Phone on PC", LineIcons.PHONE),
    Triple("Control PC", "Stream to phone", LineIcons.MONITOR),
    Triple("Send files", "Phone ⇄ PC", LineIcons.SEND),
    Triple("Clipboard", "Sync", LineIcons.CLIPBOARD),
    Triple("Media", "Play · volume", LineIcons.MUSIC),
    Triple("Open on PC", "Send this tab", LineIcons.OPEN_EXTERNAL),
)

@Composable
private fun PcLinkFull(callbacks: ExpandedCallbacks) {
    val type = LauncherTheme.type
    Frame("PC link", callbacks) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Card(Modifier.padding(top = 8.dp)) {
                Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    IconChip(LineIcons.MONITOR, LauncherColors.Accent, size = 44.dp, iconSize = 22.dp)
                    Column(Modifier.weight(1f)) {
                        Text("No PC paired", style = type.serif(20.sp))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(LauncherColors.Offline))
                            Text("Offline", style = type.ui(12.sp, LauncherColors.TextMuted))
                        }
                    }
                }
                Text(
                    "Pairing with the UltiLauncher companion for Windows arrives in phase 6. It stays on your network: no cloud relay.",
                    style = type.ui(13.sp, LauncherColors.TextMuted),
                    modifier = Modifier.padding(bottom = 10.dp),
                )
            }
            SectionTitle("Quick actions")
            pcActions.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp).alpha(0.45f), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (name, sub, icon) ->
                        Row(
                            Modifier.weight(1f).clip(LauncherShapes.Input).background(LauncherColors.Tile).padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            LineIcon(icon, LauncherColors.IconLight, size = 20.dp)
                            Column {
                                Text(name, style = type.ui(13.sp, weight = FontWeight.Medium))
                                Text(sub, style = type.ui(11.sp, LauncherColors.TextMuted))
                            }
                        }
                    }
                }
            }
        }
    }
}

// Messages and notifications

@Composable
private fun MessagesFull(data: TileData, actions: TileActions, callbacks: ExpandedCallbacks) {
    val messages = data.messages()
    Frame("Messages", callbacks) {
        val shortcuts = data.messagingShortcuts()
        if (shortcuts.isNotEmpty()) {
            Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                shortcuts.take(6).forEach { app ->
                    AppIcon(app, Modifier.clickable(onClickLabel = "Open ${app.label}", role = Role.Button) { actions.launch(app) }, size = 44.dp)
                }
            }
        }
        NotificationList(messages, data, actions, empty = "No new messages")
    }
}

@Composable
private fun NotificationsFull(data: TileData, actions: TileActions, callbacks: ExpandedCallbacks) {
    Frame("Notifications", callbacks, trailing = {
        if (data.notifications.isNotEmpty()) {
            Text(
                "Clear all",
                style = LauncherTheme.type.ui(13.sp, LauncherColors.Accent),
                modifier = Modifier.clickable(role = Role.Button, onClick = actions.dismissAllNotifications).padding(8.dp),
            )
        }
    }) {
        NotificationList(data.notifications, data, actions, empty = "You're all caught up")
    }
}

@Composable
private fun NotificationList(
    items: List<io.github.ghostedlol.ultilauncher.notifications.NotificationItem>,
    data: TileData,
    actions: TileActions,
    empty: String,
) {
    if (!data.notificationAccess) {
        Box(Modifier.padding(16.dp)) { AccessPrompt("See them here", actions) }
        return
    }
    if (items.isEmpty()) {
        Box(Modifier.padding(16.dp)) { EmptyLine(empty) }
        return
    }
    LazyColumn(contentPadding = PaddingValues(start = 16.dp, end = 8.dp, bottom = 32.dp)) {
        items(items, key = { it.key }) { item ->
            NotificationRow(item, data, actions, Modifier.padding(vertical = 10.dp), iconSize = 36.dp) {
                DismissButton { actions.dismissNotification(item) }
            }
        }
    }
}

// Stocks

@Composable
private fun StocksFull(config: TileConfig, data: TileData, callbacks: ExpandedCallbacks) {
    val type = LauncherTheme.type
    var symbols by remember(config.id) { mutableStateOf(config.setting(TileDefaults.SYMBOLS).orEmpty()) }
    Frame("Stocks", callbacks) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            Card {
                config.symbols().forEach { s ->
                    StockRow(s, data.quotes[s], data.quotes.containsKey(s), Modifier.padding(vertical = 8.dp))
                }
            }
            SectionTitle("Watchlist")
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.weight(1f).height(44.dp).clip(LauncherShapes.Pill).background(LauncherColors.SearchPill)
                        .border(1.dp, LauncherColors.InputBorder, LauncherShapes.Pill).padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        value = symbols,
                        onValueChange = { symbols = it },
                        singleLine = true,
                        textStyle = type.ui(14.sp),
                        cursorBrush = SolidColor(LauncherColors.Accent),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
                        modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Symbols, comma separated" },
                    )
                }
                AccentPill("Save", onClick = { callbacks.saveSettings(config, mapOf(TileDefaults.SYMBOLS to symbols)) })
            }
            Text(
                "Comma separated, as on Yahoo Finance: AAPL, ^GSPC, BTC-USD, VOD.L. Prices may be delayed.",
                style = type.ui(12.sp, LauncherColors.Placeholder),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

