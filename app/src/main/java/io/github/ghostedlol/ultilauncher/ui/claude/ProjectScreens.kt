package io.github.ghostedlol.ultilauncher.ui.claude

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.ghostedlol.ultilauncher.data.claude.ChatSummary
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeEngine
import io.github.ghostedlol.ultilauncher.data.claude.Project
import io.github.ghostedlol.ultilauncher.ui.components.LineIcon
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui

private const val PROJECT_NOTE =
    "Projects here live on this phone only: a name, instructions and pinned files sent with every chat in the project. " +
        "claude.ai projects can't be synced because Anthropic has no public API for them."

@Composable
internal fun ProjectListScreen(
    projects: List<Project>?,
    onOpen: (Project) -> Unit,
    onNew: (String) -> Unit,
    openClaudeProjects: () -> Unit,
) {
    val type = LauncherTheme.type
    var naming by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 32.dp)) {
        Row(Modifier.padding(vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillText("+ New project", filled = true) { naming = true }
            PillText("claude.ai projects", onClick = openClaudeProjects)
        }
        when {
            projects == null -> Unit
            projects.isEmpty() -> Text("No projects yet.", style = type.ui(14.sp, LauncherColors.Placeholder), modifier = Modifier.padding(vertical = 12.dp))
            else -> projects.forEach { p ->
                Row(
                    Modifier.fillMaxWidth().height(56.dp).clickable(role = Role.Button) { onOpen(p) },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LineIcon(LineIcons.PROJECTS, LauncherColors.IconLight, size = 20.dp)
                    Column(Modifier.weight(1f).padding(start = 14.dp)) {
                        Text(p.name, style = type.ui(15.sp), maxLines = 1)
                        Text(
                            if (p.files.isEmpty()) "No files" else "${p.files.size} pinned file${if (p.files.size == 1) "" else "s"}",
                            style = type.ui(12.sp, LauncherColors.TextMuted),
                        )
                    }
                    Text(formatDate(p.updatedAt), style = type.ui(13.sp, LauncherColors.Placeholder))
                }
                HorizontalDivider(color = LauncherColors.Divider)
            }
        }
        Text(PROJECT_NOTE, style = type.ui(12.sp, LauncherColors.TextMuted), modifier = Modifier.padding(top = 20.dp))
    }
    if (naming) {
        NameDialog(onDone = { name ->
            naming = false
            if (name != null) onNew(name)
        })
    }
}

@Composable
private fun NameDialog(onDone: (String?) -> Unit) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { onDone(null) },
        containerColor = LauncherColors.Tile,
        title = { Text("New project", style = LauncherTheme.type.ui(17.sp)) },
        text = { ClaudeField(name, { name = it }, "Project name", placeholder = "Project name") },
        confirmButton = { TextButton(onClick = { onDone(name) }, enabled = name.isNotBlank()) { Text("Create", color = LauncherColors.Accent) } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text("Cancel", color = LauncherColors.TextMuted) } },
    )
}

@Composable
internal fun ProjectEditorScreen(
    project: Project?,
    chats: List<ChatSummary>,
    engine: ClaudeEngine,
    onChat: (Project) -> Unit,
    onOpenChat: (String) -> Unit,
    onDeleted: () -> Unit,
) {
    val type = LauncherTheme.type
    if (project == null) {
        Text("Project not found.", style = type.ui(14.sp, LauncherColors.Placeholder), modifier = Modifier.padding(16.dp))
        return
    }
    var name by remember(project.id) { mutableStateOf(project.name) }
    var instructions by remember(project.id) { mutableStateOf(project.instructions) }
    var confirmDelete by remember { mutableStateOf(false) }
    val pin = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { engine.pinFile(project, it) } }
    val mine = chats.filter { it.projectId == project.id }
    val dirty = name != project.name || instructions != project.instructions

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 32.dp)) {
        Text("Name", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(top = 8.dp, bottom = 6.dp))
        ClaudeField(name, { name = it }, "Project name")
        Text("Instructions", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
        ClaudeField(
            instructions, { instructions = it }, "Project instructions",
            placeholder = "How should Claude behave in this project?", singleLine = false, minHeight = 140.dp,
        )
        Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            PillText("Save", filled = true, enabled = dirty && name.isNotBlank()) {
                engine.saveProject(project.copy(name = name.trim(), instructions = instructions))
            }
            PillText("Start chat", onClick = { onChat(project) })
        }

        Text("Pinned files", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(top = 22.dp, bottom = 6.dp))
        if (project.files.isEmpty()) {
            Text("None. Pinned files are sent with every request in this project.", style = type.ui(13.sp, LauncherColors.TextMuted))
        }
        project.files.forEach { f ->
            Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
                LineIcon(LineIcons.FILE, LauncherColors.IconLight, size = 16.dp)
                Text(f.name, style = type.ui(14.sp), maxLines = 1, modifier = Modifier.weight(1f).padding(start = 12.dp))
                Text("Unpin", style = type.ui(12.sp, LauncherColors.Down), modifier = Modifier.clickable(role = Role.Button) { engine.unpinFile(project, f) }.padding(8.dp))
            }
        }
        Row(Modifier.padding(top = 8.dp)) {
            PillText("Pin a file") { pin.launch(arrayOf("application/pdf", "image/*", "text/*", "application/json", "application/xml", "application/octet-stream")) }
        }
        Text(
            "Text, PDF and images only. Every pinned file is sent with every message, so large files cost more.",
            style = type.ui(12.sp, LauncherColors.TextMuted),
            modifier = Modifier.padding(top = 8.dp),
        )

        Text("Chats in this project", style = type.ui(13.sp, LauncherColors.Placeholder), modifier = Modifier.padding(top = 22.dp, bottom = 6.dp))
        if (mine.isEmpty()) Text("None yet.", style = type.ui(13.sp, LauncherColors.TextMuted))
        mine.forEach { c -> RecentRow(c.title.ifBlank { "Untitled" }, formatDate(c.updatedAt)) { onOpenChat(c.id) } }

        Text(PROJECT_NOTE, style = type.ui(12.sp, LauncherColors.TextMuted), modifier = Modifier.padding(top = 22.dp))
        Text(
            "Delete project",
            style = type.ui(13.sp, LauncherColors.Down),
            modifier = Modifier.padding(top = 16.dp).clickable(role = Role.Button) { confirmDelete = true }.padding(vertical = 6.dp),
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = LauncherColors.Tile,
            title = { Text("Delete “${project.name}”?", style = type.ui(17.sp)) },
            text = { Text("Its chats stay in Recents. Pinned files are deleted from this phone.", style = type.ui(14.sp, LauncherColors.TextMuted)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    engine.deleteProject(project.id)
                    onDeleted()
                }) { Text("Delete", color = LauncherColors.Down) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel", color = LauncherColors.TextMuted) } },
        )
    }
}

@Composable
internal fun RecentRow(title: String, date: String, onClick: () -> Unit) {
    val type = LauncherTheme.type
    Row(
        Modifier.fillMaxWidth().height(46.dp).clickable(role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = type.ui(15.sp), maxLines = 1, modifier = Modifier.weight(1f).padding(end = 12.dp))
        Text(date, style = type.ui(13.sp, LauncherColors.Placeholder))
    }
    HorizontalDivider(color = LauncherColors.Divider)
}
