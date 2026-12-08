package io.github.ghostedlol.ultilauncher.shell.claude

import io.github.ghostedlol.ultilauncher.shell.ShellTab
import io.github.ghostedlol.ultilauncher.shell.ShellTabSource
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mini Claude as a shell tab ("claude:main"). The tab exists while the session is open
 * (opened from the Claude tile or search, closed with the tab's X). The page itself is the
 * WebView in `ui/web/WebTab.kt`; the surface that shows it is the expanded Claude tile, which
 * keeps its grow-out-of-the-tile transformation.
 */
@Singleton
class ClaudeTabSource @Inject constructor() : ShellTabSource {

    override val id = SOURCE_ID

    private val _open = MutableStateFlow(false)
    val open: StateFlow<Boolean> = _open

    override val tabs: Flow<List<ShellTab>> = _open.map { open ->
        if (open) listOf(ShellTab(id = TAB_ID, sourceId = SOURCE_ID, title = "Claude", icon = LineIcons.CHAT)) else emptyList()
    }

    fun markOpen() {
        _open.value = true
    }

    /** The in-launcher page is brought forward by the shell; nothing else to do. */
    override fun activate(tabId: String) = markOpen()

    override fun close(tabId: String) {
        _open.value = false
    }

    companion object {
        const val SOURCE_ID = "claude"
        const val TAB_ID = "claude:main"
    }
}
