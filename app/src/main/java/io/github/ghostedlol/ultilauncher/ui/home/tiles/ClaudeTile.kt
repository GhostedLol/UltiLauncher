package io.github.ghostedlol.ultilauncher.ui.home.tiles

import io.github.ghostedlol.ultilauncher.ui.components.LocalHaptics
import io.github.ghostedlol.ultilauncher.ui.components.HapticEvent
import io.github.ghostedlol.ultilauncher.ui.theme.Motion
import androidx.compose.foundation.layout.heightIn
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import io.github.ghostedlol.ultilauncher.ui.components.ActionSheet
import io.github.ghostedlol.ultilauncher.ui.components.ActionSheetItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.pc.CodeModel
import io.github.ghostedlol.ultilauncher.pc.PcLinkState
import io.github.ghostedlol.ultilauncher.ui.claude.LocalClaudeTile
import io.github.ghostedlol.ultilauncher.ui.claude.ModelEffortSheet
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.components.Tile
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import kotlinx.coroutines.launch

enum class ClaudeTab(val label: String) { Projects("Projects"), Chat("Chat"), Code("Code") }

/** Things to start, as on the Claude app's home. Each pre-fills the composer. */
private data class Starter(val label: String, val color: Color, val icon: String, val prompt: String)

private val starters = listOf(
    Starter("Docs", LauncherColors.IconBlue, LineIcons.FILE, "Write a document about "),
    Starter("Slides", LauncherColors.IconOrange, LineIcons.SLIDES, "Make a slide deck about "),
    Starter("Design", LauncherColors.IconPurple, LineIcons.PALETTE, "Design "),
    Starter("Sheets", LauncherColors.IconGreen, LineIcons.SHEET, "Make a spreadsheet for "),
    Starter("Data", LauncherColors.IconRed, LineIcons.DATA, "Analyse this data: "),
    Starter("Board", LauncherColors.IconPink, LineIcons.BOARD, "Make a whiteboard for "),
)

/**
 * Claude tile: Projects · Chat · Code in a pager (swipe or tap a tab). Chat is a real
 * composer; sending opens mini Claude (claude.ai) inside the launcher with your message.
 */
@Composable
fun ClaudeTile(config: TileConfig, data: TileData, actions: TileActions, modifier: Modifier = Modifier) {
    val pager = rememberPagerState(initialPage = ClaudeTab.Chat.ordinal) { ClaudeTab.entries.size }
    val scope = rememberCoroutineScope()
    Tile(modifier) {
        Column(Modifier.fillMaxSize().padding(start = 16.dp, top = 14.dp, end = 14.dp, bottom = 14.dp)) {
            Row(Modifier.height(24.dp), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                ClaudeTab.entries.forEach { t ->
                    TabLabel(t.label, selected = pager.currentPage == t.ordinal) {
                        scope.launch { pager.animateScrollToPage(t.ordinal, animationSpec = Motion.page()) }
                    }
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .size(24.dp)
                        .clickable(onClickLabel = "Open mini Claude", role = Role.Button) { actions.expand(config) },
                    contentAlignment = Alignment.Center,
                ) {
                    LineIcon(LineIcons.EXPAND, LauncherColors.TextMuted, size = 16.dp, contentDescription = "Open mini Claude")
                }
            }
            HorizontalPager(pager, Modifier.padding(top = 12.dp).weight(1f), pageSpacing = 16.dp) { page ->
                when (ClaudeTab.entries[page]) {
                    ClaudeTab.Chat -> ChatPage(config, data, actions)
                    ClaudeTab.Projects -> ProjectsPage(config, actions)
                    ClaudeTab.Code -> CodePage(config, data, actions)
                }
            }
        }
    }
}

@Composable
private fun TabLabel(label: String, selected: Boolean, onClick: () -> Unit) {
    val type = LauncherTheme.type
    val accent = LauncherColors.Accent
    Text(
        label,
        style = type.ui(
            14.sp,
            color = if (selected) LauncherColors.Text else LauncherColors.Placeholder,
            weight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        ),
        modifier = Modifier
            .heightIn(min = 24.dp)
            .semantics { this.selected = selected }
            .clickable(role = Role.Tab, onClick = onClick)
            .drawBehind {
                if (selected) {
                    val y = size.height - 1.dp.toPx()
                    drawLine(accent, Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
                }
            },
    )
}

@Composable
private fun ChatPage(config: TileConfig, data: TileData, actions: TileActions) {
    var text by rememberSaveable(config.id) { mutableStateOf("") }
    val haptics = LocalHaptics.current
    val send = {
        if (text.isNotBlank()) haptics.perform(HapticEvent.Confirm)
        actions.askClaude(config, text.trim())
        text = ""
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val compact = config.size == TileSize.Wide
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(LauncherShapes.Input)
                .background(LauncherColors.Input)
                .border(1.dp, LauncherColors.InputBorder, LauncherShapes.Input)
                .padding(start = 16.dp, top = if (compact) 8.dp else 14.dp, end = 10.dp, bottom = if (compact) 8.dp else 10.dp),
        ) {
            if (compact) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    ComposerField(text, { text = it }, data.partOfDay, send, Modifier.weight(1f))
                    MicButton { actions.voiceInput { spoken -> text = spoken } }
                    SendButton(enabled = true, onClick = send)
                }
            } else {
                ComposerField(text, { text = it }, data.partOfDay, send, Modifier.fillMaxWidth().weight(1f))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(
                        Modifier.size(30.dp).clip(CircleShape).clickable(onClickLabel = "New chat with attachments", role = Role.Button) {
                            actions.askClaude(config, "")
                        },
                        contentAlignment = Alignment.Center,
                    ) {
                        LineIcon(LineIcons.PLUS, LauncherColors.IconLight, size = 18.dp, contentDescription = "New chat with attachments")
                    }
                    MicButton { actions.voiceInput { spoken -> text = spoken } }
                    Spacer(Modifier.weight(1f))
                    ModelChip()
                    SendButton(enabled = true, onClick = send)
                }
            }
        }
        if (config.size == TileSize.Large) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                starters.forEach { s ->
                    Row(
                        Modifier
                            .height(32.dp)
                            .clip(LauncherShapes.Pill)
                            .background(LauncherColors.Input)
                            .clickable(role = Role.Button) { text = s.prompt }
                            .padding(horizontal = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        LineIcon(s.icon, s.color, size = 15.dp)
                        Text(s.label, style = LauncherTheme.type.ui(12.sp, LauncherColors.IconLight))
                    }
                }
            }
        }
    }
}

/** "Opus 5.5 High" (opens the model picker) when API chat is on; "claude.ai" (opens Claude settings) otherwise. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ModelChip() {
    val claude = LocalClaudeTile.current
    var picker by remember { mutableStateOf(false) }
    val api = claude.hasKey == true
    Text(
        if (api) claude.chip else "claude.ai",
        style = LauncherTheme.type.ui(12.sp, LauncherColors.TextMuted),
        maxLines = 1,
        modifier = Modifier
            .clip(LauncherShapes.Pill)
            .clickable(onClickLabel = if (api) "Choose model and effort" else "Add an API key to chat here", role = Role.Button) {
                if (api) picker = true else claude.openSettings()
            }
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
    if (picker) ModelEffortSheet(claude.model, claude.effort, onPick = claude.setModelEffort, onDismiss = { picker = false })
}

@Composable
private fun ComposerField(
    text: String,
    onChange: (String) -> Unit,
    partOfDay: String,
    onSend: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val type = LauncherTheme.type
    Box(modifier) {
        if (text.isEmpty()) {
            Text("How can I help you this $partOfDay?", style = type.ui(15.sp, LauncherColors.Placeholder), maxLines = 1)
        }
        BasicTextField(
            value = text,
            onValueChange = onChange,
            textStyle = type.ui(15.sp),
            cursorBrush = SolidColor(LauncherColors.Accent),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { onSend() }),
            modifier = Modifier.fillMaxSize().semantics { contentDescription = "Message Claude" },
        )
    }
}

@Composable
private fun MicButton(onClick: () -> Unit) {
    Box(
        Modifier.size(30.dp).clip(CircleShape).clickable(onClickLabel = "Speak your message", role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(LineIcons.MIC, LauncherColors.IconLight, size = 17.dp, contentDescription = "Speak your message")
    }
}

@Composable
private fun SendButton(enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .padding(start = 4.dp)
            .size(30.dp)
            .clip(CircleShape)
            .background(LauncherColors.Accent)
            .clickable(enabled = enabled, onClickLabel = "Send to Claude", role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        LineIcon(LineIcons.ARROW_UP, LauncherColors.OnAccent, size = 15.dp, strokeWidth = 2.4f, contentDescription = "Send to Claude")
    }
}

@Composable
private fun ProjectsPage(config: TileConfig, actions: TileActions) {
    val type = LauncherTheme.type
    val claude = LocalClaudeTile.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (claude.projects.isEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LineIcon(LineIcons.FOLDER, LauncherColors.Accent, size = 16.dp)
                Text("No projects yet", style = type.ui(14.sp, LauncherColors.TextMuted))
            }
        } else {
            claude.projects.take(3).forEach { p ->
                Row(
                    Modifier.fillMaxWidth().height(28.dp).clickable(role = Role.Button) { claude.openProject(p.id) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    LineIcon(LineIcons.FOLDER, LauncherColors.Accent, size = 16.dp)
                    Text(p.name, style = type.ui(14.sp), maxLines = 1, modifier = Modifier.weight(1f))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccentPill("+ New project", onClick = claude.openProjects)
            AccentPill("On claude.ai", onClick = { actions.openClaudePath(config, "projects") })
        }
    }
}

@Composable
private fun CodePage(config: TileConfig, data: TileData, actions: TileActions) {
    val type = LauncherTheme.type
    val pc = data.pc
    val code = data.code
    val pcName = when (pc) {
        is PcLinkState.Online -> pc.name
        is PcLinkState.Offline -> pc.name
        is PcLinkState.Checking -> pc.name
        PcLinkState.NotPaired -> ""
    }
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            pc == PcLinkState.NotPaired -> CodeNotice(
                "Pair a PC in PC link to run Claude Code on it from here.",
                "Open Claude Code on the web",
            ) { actions.openClaudePath(config, "code") }
            pc !is PcLinkState.Online -> CodeNotice(
                if (pc is PcLinkState.Offline) "$pcName isn't reachable right now." else "Checking $pcName...",
                "Open Claude Code on the web",
            ) { actions.openClaudePath(config, "code") }
            code.supported == false -> CodeNotice(
                "Claude Code isn't set up on $pcName. Install it there, log in with `claude`, and update the companion.",
                "Open Claude Code on the web",
            ) { actions.openClaudePath(config, "code") }
            code.supported == null -> Text("Asking $pcName about Claude Code...", style = type.ui(13.sp, LauncherColors.TextMuted))
            code.folders.isEmpty() -> CodeNotice(
                "No code folders yet. On the PC, tray menu, Code folders, add a repo folder.",
                "View sessions",
                actions.codeOpenSessions,
            )
            else -> CodeComposer(config, data, actions, pcName)
        }
    }
}

@Composable
private fun CodeNotice(message: String, action: String, onAction: () -> Unit) {
    val type = LauncherTheme.type
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        LineIcon(LineIcons.CODE, LauncherColors.Accent, size = 16.dp)
        Text(message, style = type.ui(13.sp, LauncherColors.TextMuted), maxLines = 3)
    }
    Text(
        action,
        style = type.ui(13.sp, LauncherColors.Accent, FontWeight.Medium),
        modifier = Modifier.clickable(role = Role.Button, onClick = onAction).padding(vertical = 6.dp),
    )
}

@Composable
private fun ColumnScope.CodeComposer(config: TileConfig, data: TileData, actions: TileActions, pcName: String) {
    val type = LauncherTheme.type
    val folders = data.code.folders
    var task by rememberSaveable(config.id, "code-task") { mutableStateOf("") }
    var folderPath by rememberSaveable(config.id, "code-folder") { mutableStateOf("") }
    var model by rememberSaveable(config.id, "code-model") { mutableStateOf(CodeModel.Opus.name) }
    var menu by remember { mutableStateOf(false) }
    val folder = folders.firstOrNull { it.path == folderPath } ?: folders.first()
    val chosenModel = CodeModel.valueOf(model)
    val haptics = LocalHaptics.current
    val send = {
        if (task.isNotBlank()) {
            haptics.perform(HapticEvent.Confirm)
            actions.codeStart(folder.path, task.trim(), chosenModel)
            task = ""
        }
    }
    Column(
        Modifier
            .fillMaxWidth()
            .weight(1f)
            .clip(LauncherShapes.Input)
            .background(LauncherColors.Input)
            .border(1.dp, LauncherColors.InputBorder, LauncherShapes.Input)
            .padding(start = 16.dp, top = 10.dp, end = 10.dp, bottom = 8.dp),
    ) {
        Box(Modifier.fillMaxWidth().weight(1f)) {
            if (task.isEmpty()) {
                Text("New session in ${folder.name}", style = type.ui(15.sp, LauncherColors.Placeholder), maxLines = 1)
            }
            BasicTextField(
                value = task,
                onValueChange = { task = it },
                textStyle = type.ui(15.sp),
                cursorBrush = SolidColor(LauncherColors.Accent),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                modifier = Modifier.fillMaxSize().semantics { contentDescription = "Describe the coding task" },
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box {
                Row(
                    Modifier
                        .height(30.dp)
                        .clip(LauncherShapes.Pill)
                        .clickable(onClickLabel = "Choose folder", role = Role.Button) { menu = true }
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    LineIcon(LineIcons.FOLDER, LauncherColors.IconLight, size = 15.dp)
                    Text(folder.name, style = type.ui(12.sp, LauncherColors.IconLight), maxLines = 1, modifier = Modifier.widthIn(max = 110.dp))
                }
                ActionSheet(expanded = menu, onDismissRequest = { menu = false }, containerColor = LauncherColors.Tile) {
                    folders.forEach { f ->
                        ActionSheetItem(
                            text = { Text(f.name, style = type.ui(13.sp)) },
                            onClick = { folderPath = f.path; menu = false },
                        )
                    }
                }
            }
            Text(
                chosenModel.chip,
                style = type.ui(12.sp, LauncherColors.TextMuted),
                maxLines = 1,
                modifier = Modifier
                    .clip(LauncherShapes.Pill)
                    .clickable(onClickLabel = "Change model", role = Role.Button) { model = chosenModel.next().name }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            )
            Spacer(Modifier.weight(1f))
            SendButton(enabled = task.isNotBlank(), onClick = send)
        }
    }
    val running = data.code.running
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = "Open Code sessions", role = Role.Button, onClick = actions.codeOpenSessions).padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(6.dp).clip(RoundedCornerShape(3.dp)).background(if (running.isEmpty()) LauncherColors.Offline else LauncherColors.Online))
        Text(
            when {
                running.isEmpty() -> "No session running on $pcName"
                running.size == 1 -> "${running.first().title} running on $pcName"
                else -> "${running.size} sessions running on $pcName"
            },
            style = type.ui(12.sp, LauncherColors.TextMuted),
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        Text("Sessions", style = type.ui(12.sp, LauncherColors.Accent))
    }
}
