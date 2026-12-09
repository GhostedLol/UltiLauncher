package io.github.ghostedlol.ultilauncher.ui.claude

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import io.github.ghostedlol.ultilauncher.ui.components.ActionSheet
import io.github.ghostedlol.ultilauncher.ui.components.ActionSheetItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ghostedlol.ultilauncher.data.claude.ChatSummary
import io.github.ghostedlol.ultilauncher.data.claude.DateLabel
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.system.Packages
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.home.expanded.ExpandedCallbacks
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.serif
import io.github.ghostedlol.ultilauncher.ui.theme.ui

internal fun formatDate(millis: Long) = DateLabel.format(millis)

private data class Starter(val label: String, val color: Color, val icon: String, val prompt: String)

private val starters = listOf(
    Starter("Docs", LauncherColors.IconBlue, LineIcons.FILE, "Write a document about "),
    Starter("Slides", LauncherColors.IconOrange, LineIcons.SLIDES, "Make an outline for a slide deck about "),
    Starter("Design", LauncherColors.IconPurple, LineIcons.PALETTE, "Design "),
    Starter("Sheets", LauncherColors.IconGreen, LineIcons.SHEET, "Plan the columns and formulas for a spreadsheet for "),
    Starter("Data", LauncherColors.IconRed, LineIcons.DATA, "Analyse this data: "),
    Starter("Board", LauncherColors.IconPink, LineIcons.BOARD, "Brainstorm a whiteboard layout for "),
)

/**
 * The expanded Claude view with API chat: home (greeting, composer, projects, recents),
 * chat, projects, settings, and claude.ai in a tab ([web]) as the secondary option.
 * Self-contained: the host only passes what it already has.
 */
@Composable
fun ClaudeFull(
    config: TileConfig,
    data: TileData,
    actions: TileActions,
    callbacks: ExpandedCallbacks,
    web: @Composable () -> Unit,
    vm: ClaudeViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val screen by vm.screen.collectAsStateWithLifecycle()
    val chatState by vm.engine.state.collectAsStateWithLifecycle()
    val hasKey by vm.engine.hasKey.collectAsStateWithLifecycle()
    val model by vm.engine.model.collectAsStateWithLifecycle()
    val effort by vm.engine.effort.collectAsStateWithLifecycle()
    val chats by vm.engine.chats.collectAsStateWithLifecycle()
    val projects by vm.engine.projects.collectAsStateWithLifecycle()
    var picker by remember { mutableStateOf(false) }
    val chip = "${(chatState.chat?.takeIf { screen == ClaudeScreen.Chat }?.model ?: model).label} ${(chatState.chat?.takeIf { screen == ClaudeScreen.Chat }?.effort ?: effort).label}"

    LaunchedEffect(Unit) { vm.engine.messages.collect { Toast.makeText(context, it, Toast.LENGTH_LONG).show() } }
    BackHandler(enabled = screen != ClaudeScreen.Home) { vm.back() }

    fun openClaudeApp() {
        if (data.isInstalled(Packages.CLAUDE)) actions.openApp(Packages.CLAUDE) else actions.openUrl("https://claude.ai/new")
    }

    Box(Modifier.fillMaxSize()) {
        when (val s = screen) {
            ClaudeScreen.Web -> Box(Modifier.fillMaxSize()) { web() }
            ClaudeScreen.Home -> ClaudeFrame("Claude", null, callbacks.close, trailing = {
                TopButton(LineIcons.PLUS, "New chat") { vm.ask("") }
                TopButton(LineIcons.SETTINGS, "Claude settings") { vm.show(ClaudeScreen.Settings) }
            }) {
                HomeBody(config, vm, data, actions, hasKey, chatState, chip, chats, projects.orEmpty(), onChip = { picker = true }, openClaudeApp = ::openClaudeApp)
            }
            ClaudeScreen.Chat -> ClaudeFrame(
                chatState.chat?.title?.ifBlank { null } ?: "New chat",
                onBack = vm::back,
                onHome = callbacks.close,
                trailing = {
                    TopButton(LineIcons.PLUS, "New chat") { vm.ask("") }
                    TopButton(LineIcons.OPEN_EXTERNAL, "Open in the Claude app", onClick = ::openClaudeApp)
                    if (chatState.chat?.messages?.isNotEmpty() == true) {
                        TopButton(LineIcons.TRASH, "Delete chat") {
                            chatState.chat?.id?.let(vm.engine::deleteChat)
                            vm.back()
                        }
                    }
                },
            ) {
                if (hasKey == false) {
                    NoKey(vm, Modifier.padding(16.dp))
                } else {
                    ChatScreen(
                        state = chatState,
                        chip = chip,
                        onSend = vm.engine::send,
                        onStop = vm.engine::stop,
                        onRetry = vm.engine::retry,
                        onAttach = vm.engine::attach,
                        onRemovePending = vm.engine::removePending,
                        onMic = { target -> actions.voiceInput(target) },
                        onChip = { picker = true },
                        onOpenSettings = { vm.show(ClaudeScreen.Settings) },
                    )
                }
            }
            ClaudeScreen.Projects -> ClaudeFrame("Projects", vm::back, callbacks.close) {
                ProjectListScreen(
                    projects = projects,
                    onOpen = { vm.show(ClaudeScreen.ProjectEditor(it.id)) },
                    onNew = vm::newProject,
                    openClaudeProjects = {
                        actions.openClaudePath(config, "projects")
                        vm.show(ClaudeScreen.Web)
                    },
                )
            }
            is ClaudeScreen.ProjectEditor -> ClaudeFrame("Project", vm::back, callbacks.close) {
                ProjectEditorScreen(
                    project = projects?.firstOrNull { it.id == s.id },
                    chats = chats.orEmpty(),
                    engine = vm.engine,
                    onChat = vm::chatInProject,
                    onOpenChat = vm::openChat,
                    onDeleted = vm::back,
                )
            }
            ClaudeScreen.Settings -> ClaudeFrame("Claude settings", vm::back, callbacks.close) {
                ClaudeSettingsScreen(vm.engine, hasKey, model, effort, openUrl = actions.openUrl)
            }
        }
    }
    if (picker) {
        val current = chatState.chat?.takeIf { screen == ClaudeScreen.Chat }
        ModelEffortSheet(current?.model ?: model, current?.effort ?: effort, onPick = vm.engine::setModelAndEffort, onDismiss = { picker = false })
    }
}

@Composable
private fun NoKey(vm: ClaudeViewModel, modifier: Modifier = Modifier) {
    val type = LauncherTheme.type
    Column(
        modifier.fillMaxWidth().background(LauncherColors.Tile, androidx.compose.foundation.shape.RoundedCornerShape(22.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Chat with Claude here", style = type.serif(20.sp))
        Text(
            "Add your Anthropic API key to chat inside the launcher. Usage is billed to your Anthropic account; the key stays encrypted on this phone.",
            style = type.ui(13.sp, LauncherColors.TextMuted),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillText("Add API key", filled = true) { vm.show(ClaudeScreen.Settings) }
            PillText("Use claude.ai instead") { vm.show(ClaudeScreen.Web) }
        }
    }
}

@Composable
private fun HomeBody(
    config: TileConfig,
    vm: ClaudeViewModel,
    data: TileData,
    actions: TileActions,
    hasKey: Boolean?,
    chatState: io.github.ghostedlol.ultilauncher.data.claude.ChatState,
    chip: String,
    chats: List<ChatSummary>?,
    projects: List<io.github.ghostedlol.ultilauncher.data.claude.Project>,
    onChip: () -> Unit,
    openClaudeApp: () -> Unit,
) {
    val type = LauncherTheme.type
    var text by remember { mutableStateOf("") }
    var projectId by remember { mutableStateOf<String?>(null) }
    var projectMenu by remember { mutableStateOf(false) }
    val project = projects.firstOrNull { it.id == projectId }
    val blank = chatState.chat?.messages.isNullOrEmpty()

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)).padding(bottom = 24.dp),
    ) {
        Text(
            "How can I help you this ${data.partOfDay}?",
            style = type.serif(30.sp, lineHeight = 36.sp),
            modifier = Modifier.padding(top = 16.dp),
        )
        if (hasKey == false) {
            NoKey(vm, Modifier.padding(top = 18.dp))
        } else {
            ClaudeComposer(
                text = text,
                onText = { text = it },
                placeholder = "Message Claude",
                pending = if (blank) chatState.pending else emptyList(),
                chip = chip,
                streaming = false,
                onSend = {
                    vm.sendFromHome(text, projectId)
                    text = ""
                },
                onStop = {},
                onAttach = {
                    vm.engine.ensureBlank(projectId)
                    vm.engine.attach(it)
                },
                onRemovePending = vm.engine::removePending,
                onMic = { actions.voiceInput { spoken -> text = spoken } },
                onChip = onChip,
                big = true,
                modifier = Modifier.padding(top = 18.dp),
            )
            Row(Modifier.padding(top = 10.dp, start = 8.dp, end = 8.dp).height(24.dp), verticalAlignment = Alignment.CenterVertically) {
                Box {
                    Text(
                        (project?.name ?: "No project") + " ⌄",
                        style = type.ui(13.sp, LauncherColors.IconLight),
                        modifier = Modifier.clickable(onClickLabel = "Choose a project for this chat", role = Role.Button) { projectMenu = true },
                    )
                    ActionSheet(projectMenu, { projectMenu = false }, containerColor = LauncherColors.Tile) {
                        ActionSheetItem(text = { Text("No project", style = type.ui(14.sp)) }, onClick = { projectId = null; projectMenu = false })
                        projects.forEach { p ->
                            ActionSheetItem(text = { Text(p.name, style = type.ui(14.sp)) }, onClick = { projectId = p.id; projectMenu = false })
                        }
                    }
                }
                Box(Modifier.weight(1f))
                Text(
                    "Open in Claude app",
                    style = type.ui(13.sp, LauncherColors.TextMuted),
                    modifier = Modifier.clickable(role = Role.Button, onClick = openClaudeApp),
                )
            }

            Row(Modifier.fillMaxWidth().padding(top = 22.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                starters.forEach { s ->
                    Column(
                        Modifier.width(56.dp).clickable(onClickLabel = s.label, role = Role.Button) { text = s.prompt },
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LineIcon(s.icon, s.color, size = 22.dp, strokeWidth = 1.6f)
                        Text(s.label, style = type.ui(12.sp, LauncherColors.IconLight))
                    }
                }
            }
        }

        Column(Modifier.padding(top = 20.dp)) {
            NavRow(LineIcons.PROJECTS, "Projects", "${projects.size}", LauncherColors.TextMuted) { vm.show(ClaudeScreen.Projects) }
            NavRow(LineIcons.ARTIFACT, "Artifacts", "On claude.ai", LauncherColors.TextMuted) {
                vm.show(ClaudeScreen.Web)
                actions.openClaudePath(config, "artifacts")
            }
            NavRow(LineIcons.CLOCK, "Scheduled", "Not in API chat", LauncherColors.Placeholder, null)
            // Claude Code runs on the paired PC; the sessions screen lists and drives them.
            val paired = data.pc !is io.github.ghostedlol.ultilauncher.pc.PcLinkState.NotPaired
            NavRow(
                LineIcons.CODE, "Code sessions",
                if (paired) "On your PC" else "Pair a PC first",
                if (paired) LauncherColors.TextMuted else LauncherColors.Placeholder,
                if (paired) actions.codeOpenSessions else null,
            )
        }

        Row(Modifier.padding(top = 20.dp).fillMaxWidth()) {
            Text("Recents", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.weight(1f))
            Text(
                "claude.ai in launcher",
                style = type.ui(12.sp, LauncherColors.Accent),
                modifier = Modifier.clickable(role = Role.Button) { vm.show(ClaudeScreen.Web) },
            )
        }
        Column(Modifier.padding(top = 4.dp)) {
            when {
                chats == null -> Unit
                chats.isEmpty() -> Text("No chats yet. They are saved on this phone.", style = type.ui(13.sp, LauncherColors.TextMuted), modifier = Modifier.padding(vertical = 12.dp))
                else -> chats.take(12).forEach { c -> RecentRow(c.title.ifBlank { "Untitled" }, formatDate(c.updatedAt)) { vm.openChat(c.id) } }
            }
        }
    }
}

@Composable
private fun NavRow(icon: String, title: String, trailing: String, trailingColor: Color, onClick: (() -> Unit)?) {
    val type = LauncherTheme.type
    Row(
        Modifier.fillMaxWidth().height(48.dp).then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        LineIcon(icon, LauncherColors.IconLight, size = 20.dp, strokeWidth = 1.6f)
        Text(title, style = type.ui(15.sp, if (onClick == null) LauncherColors.TextMuted else LauncherColors.Text), modifier = Modifier.weight(1f))
        Text(trailing, style = type.ui(14.sp, trailingColor))
    }
    HorizontalDivider(color = LauncherColors.Divider)
}
