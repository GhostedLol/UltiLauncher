package io.github.ghostedlol.ultilauncher.shell

import android.content.Context
import android.content.Intent
import android.widget.Toast
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.di.ApplicationScope
import io.github.ghostedlol.ultilauncher.pc.PcRepository
import io.github.ghostedlol.ultilauncher.shell.ui.TabDrop
import io.github.ghostedlol.ultilauncher.shell.apps.AppManager
import io.github.ghostedlol.ultilauncher.shell.system.GuardState
import io.github.ghostedlol.ultilauncher.shell.system.SystemUiGuard
import io.github.ghostedlol.ultilauncher.shell.system.SystemUiHides
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Single owner of the shell: merges every [ShellTabSource], remembers the user's order and
 * decides what is in front ([surface]). The Compose bar, the home screen and the optional
 * accessibility overlay all read and drive this one object.
 */
@Singleton
class ShellController @Inject constructor(
    private val sources: @JvmSuppressWildcards Set<ShellTabSource>,
    val renderers: Map<String, @JvmSuppressWildcards InLauncherTabRenderer>,
    private val store: ShellStore,
    val apps: AppManager,
    private val systemUi: SystemUiGuard,
    @ApplicationScope private val scope: CoroutineScope,
    @ApplicationContext private val context: Context,
    private val pc: PcRepository,
) {

    /** Every tab, in bar order. */
    val tabs: StateFlow<List<ShellTab>> = run {
        val all: Flow<List<ShellTab>> =
            if (sources.isEmpty()) flowOf(emptyList())
            else combine(sources.map { it.tabs }) { lists -> lists.toList().flatten() }
        combine(all, store.order) { tabs, order -> mergeShellTabs(tabs, order) }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _surface = MutableStateFlow<ShellSurface>(ShellSurface.Home)

    /** What is in front: the home pages or an in-launcher tab. */
    val surface: StateFlow<ShellSurface> = _surface

    /** False in safe mode: the system bar is left alone and no bar is drawn. */
    val barEnabled: StateFlow<Boolean> = store.barEnabled.stateIn(scope, SharingStarted.Eagerly, true)

    private val launcherInFront = MutableStateFlow(false)

    /** The user's "hide Android's own navigation" choice. Always off in safe mode. */
    val hideSystemUi: StateFlow<Boolean> = store.hideSystemUi.stateIn(scope, SharingStarted.Eagerly, false)

    val systemUiState: StateFlow<GuardState> = systemUi.state

    init {
        // Apply or clear the Shizuku restrictions whenever the choice or safe mode changes.
        // Only while the launcher itself is in front: in any other app Android's own navigation
        // must work, or a missing or broken overlay would leave no way home.
        scope.launch {
            combine(hideSystemUi, barEnabled, launcherInFront) { hide, enabled, front -> hide && enabled && front }.collect { on ->
                systemUi.apply(if (on) SystemUiHides() else SystemUiHides(shade = false, recents = false, navigationBar = false, statusIcons = false))
            }
        }
    }

    fun setHideSystemUi(hide: Boolean) {
        scope.launch { store.setHideSystemUi(hide) }
        if (hide) {
            systemUi.refresh()
            if (systemUi.state.value == GuardState.NeedsPermission) systemUi.requestPermission()
        }
    }

    fun refreshSystemUi() = systemUi.refresh()

    private val usagePrompted: StateFlow<Boolean> = store.usagePrompted.stateIn(scope, SharingStarted.Eagerly, true)
    private val accessChecks = MutableStateFlow(0)

    /**
     * True when apps have been opened, usage access is off and the user hasn't been asked yet:
     * the bar then shows a one-line explanation with a button to Settings.
     */
    val usagePrompt: StateFlow<Boolean> = combine(apps.open, usagePrompted, accessChecks) { open, prompted, _ ->
        open.isNotEmpty() && !prompted && !apps.hasUsageAccess()
    }.stateIn(scope, SharingStarted.Eagerly, false)

    fun isInLauncher(sourceId: String) = sourceId in renderers

    /** Call when the launcher comes to the front: re-read usage events and the permission. */
    fun onLauncherResumed() {
        launcherInFront.value = true
        apps.syncUsage()
        accessChecks.value++
    }

    /** The launcher went behind another app (or the screen turned off): give navigation back. */
    fun onLauncherPaused() {
        launcherInFront.value = false
    }

    fun showHome() {
        _surface.value = ShellSurface.Home
    }

    /**
     * Brings an in-launcher tab to the front without going through its source, for sources
     * that opened the tab themselves (a link or search opening a browser tab). The tab may
     * reach [tabs] a moment later; the renderer is looked up from [tabs] on recomposition.
     */
    fun showInLauncher(tabId: String) {
        _surface.value = ShellSurface.InLauncher(tabId)
    }

    /** Tap on a tab: in-launcher tabs come to the front here, apps are relaunched. */
    fun open(tabId: String) {
        val tab = tabs.value.firstOrNull { it.id == tabId } ?: return
        val source = sources.firstOrNull { it.id == tab.sourceId } ?: return
        source.activate(tab.id)
        if (isInLauncher(tab.sourceId)) _surface.value = ShellSurface.InLauncher(tab.id)
    }

    /** X or swipe-up. */
    fun close(tabId: String) {
        val tab = tabs.value.firstOrNull { it.id == tabId } ?: return
        sources.firstOrNull { it.id == tab.sourceId }?.close(tab.id)
        if ((_surface.value as? ShellSurface.InLauncher)?.tabId == tab.id) showHome()
    }

    /**
     * A tab dragged up out of the bar and dropped on a zone. Web tabs go to the PC's browser or,
     * for the tablet, to Android's share sheet (Quick Share / Nearby Share reaches the tablet).
     * App tabs have no address, so they go as a Play Store link to the tablet and can't go to the PC.
     */
    fun drop(tabId: String, target: TabDrop) {
        val tab = tabs.value.firstOrNull { it.id == tabId } ?: return
        when (target) {
            TabDrop.Close -> close(tabId)
            TabDrop.Pc -> {
                val url = tab.url
                val client = pc.client()
                when {
                    url == null -> toast("Only web tabs can be sent to the PC")
                    client == null -> toast("Pair a PC first")
                    else -> scope.launch {
                        val sent = withContext(Dispatchers.IO) { runCatching { client.openUrl(url) } }
                        toast(if (sent.isSuccess) "Opened on the PC" else "Couldn't reach the PC")
                    }
                }
            }
            TabDrop.Tablet -> {
                val link = tab.url ?: tab.packageName?.let { "https://play.google.com/store/apps/details?id=$it" }
                if (link == null) {
                    toast("This tab has nothing to send")
                    return
                }
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link).putExtra(Intent.EXTRA_SUBJECT, tab.title)
                runCatching {
                    context.startActivity(Intent.createChooser(send, "Send to tablet").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }.onFailure { toast("No way to share found") }
            }
        }
    }

    private fun toast(text: String) {
        scope.launch(Dispatchers.Main) { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
    }

    /** Saves the order the user dragged the visible tabs into. */
    fun commitOrder(visibleIds: List<String>) {
        scope.launch { store.setOrder(nextSavedOrder(visibleIds, store.order.first())) }
    }

    fun markUsagePrompted() {
        scope.launch { store.setUsagePrompted() }
    }

    fun setBarEnabled(enabled: Boolean) {
        scope.launch { store.setBarEnabled(enabled) }
    }

    val hasUsageAccess: Boolean get() = apps.hasUsageAccess()
}
