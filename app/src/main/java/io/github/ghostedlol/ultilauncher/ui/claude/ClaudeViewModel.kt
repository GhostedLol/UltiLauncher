package io.github.ghostedlol.ultilauncher.ui.claude

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeEffort
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeEngine
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeModel
import io.github.ghostedlol.ultilauncher.data.claude.Project
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

/** Where the expanded Claude view is. */
sealed interface ClaudeScreen {
    data object Home : ClaudeScreen
    data object Chat : ClaudeScreen
    data object Projects : ClaudeScreen
    data class ProjectEditor(val id: String) : ClaudeScreen
    data object Settings : ClaudeScreen

    /** claude.ai in a launcher tab, the secondary option. */
    data object Web : ClaudeScreen
}

@HiltViewModel
class ClaudeViewModel @Inject constructor(val engine: ClaudeEngine) : ViewModel() {

    private val _screen = MutableStateFlow<ClaudeScreen>(ClaudeScreen.Home)
    val screen: StateFlow<ClaudeScreen> = _screen.asStateFlow()

    /** Where Back from Settings goes (the chat that sent you there, or home). */
    private var settingsReturn: ClaudeScreen = ClaudeScreen.Home

    fun show(screen: ClaudeScreen) {
        if (screen == ClaudeScreen.Settings) settingsReturn = _screen.value.takeIf { it != ClaudeScreen.Settings } ?: ClaudeScreen.Home
        _screen.value = screen
    }

    fun back() {
        _screen.update { current ->
            when (current) {
                ClaudeScreen.Settings -> settingsReturn
                is ClaudeScreen.ProjectEditor -> ClaudeScreen.Projects
                else -> ClaudeScreen.Home
            }
        }
    }

    /** Starts a chat with [prompt] and shows it. Blank opens an empty new chat. */
    fun ask(prompt: String, projectId: String? = null) {
        if (prompt.isBlank()) engine.newChat(projectId) else engine.ask(prompt, projectId)
        _screen.value = ClaudeScreen.Chat
    }

    /** Home composer: sends into a blank chat (keeping attachments chosen there) and shows it. */
    fun sendFromHome(text: String, projectId: String?) {
        engine.ensureBlank(projectId)
        engine.send(text)
        _screen.value = ClaudeScreen.Chat
    }

    fun openChat(id: String) {
        engine.open(id)
        _screen.value = ClaudeScreen.Chat
    }

    fun newProject(name: String) {
        engine.createProject(name) { _screen.value = ClaudeScreen.ProjectEditor(it.id) }
    }

    fun chatInProject(project: Project) {
        engine.newChat(project.id)
        _screen.value = ClaudeScreen.Chat
    }
}

/** What the home tile needs to know about Claude chat. Defaults are an honest "nothing yet" for previews and tests. */
@Immutable
data class ClaudeTileInfo(
    /** Null while the key store loads. */
    val hasKey: Boolean? = false,
    val model: ClaudeModel = ClaudeModel.Default,
    val effort: ClaudeEffort = ClaudeEffort.Default,
    val projects: List<Project> = emptyList(),
    val setModelEffort: (ClaudeModel, ClaudeEffort) -> Unit = { _, _ -> },
    val openSettings: () -> Unit = {},
    val openProjects: () -> Unit = {},
    val openProject: (String) -> Unit = {},
) {
    val chip: String get() = "${model.label} ${effort.label}"
}

val LocalClaudeTile = staticCompositionLocalOf { ClaudeTileInfo() }
