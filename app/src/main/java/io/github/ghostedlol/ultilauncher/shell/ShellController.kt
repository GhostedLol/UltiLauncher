package io.github.ghostedlol.ultilauncher.shell

import io.github.ghostedlol.ultilauncher.di.ApplicationScope
import io.github.ghostedlol.ultilauncher.shell.apps.AppManager
import io.github.ghostedlol.ultilauncher.shell.claude.ClaudeTabSource
import io.github.ghostedlol.ultilauncher.shell.system.GuardState
import io.github.ghostedlol.ultilauncher.shell.system.SystemUiGuard
import io.github.ghostedlol.ultilauncher.shell.system.SystemUiHides
import kotlinx.coroutines.CoroutineScope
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
    val pinnedTabs: PinnedTabsSource,
    val claude: ClaudeTabSource,
    private val systemUi: SystemUiGuard,
    @ApplicationScope private val scope: CoroutineScope,
) {

    /** Every tab, in bar order. */
    val tabs: StateFlow<List<ShellTab>> = run {
        val all: Flow<List<ShellTab>> =
            if (sources.isEmpty()) flowOf(emptyList())
            else combine(sources.map { it.tabs }) { lists -> lists.toList().flatten() }
        // A pinned app replaces its plain app tab so it never shows twice.
        combine(all, store.order, store.pinned) { tabs, order, pinned ->
            val pinnedPackages = pinned.mapNotNull { if (it.uri == null) it.packageName else null }.toSet()
            mergeShellTabs(tabs.filterNot { it.sourceId == AppManager.SOURCE_ID && it.packageName in pinnedPackages }, order)
        }
    }.stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _surface = MutableStateFlow<ShellSurface>(ShellSurface.Home)

    /** What is in front: the home pages or an in-launcher tab. */
    val surface: StateFlow<ShellSurface> = _surface

    /** False in safe mode: the system bar is left alone and no bar is drawn. */
    val barEnabled: StateFlow<Boolean> = store.barEnabled.stateIn(scope, SharingStarted.Eagerly, true)

    /** The user's "hide Android's own navigation" choice. Always off in safe mode. */
    val hideSystemUi: StateFlow<Boolean> = store.hideSystemUi.stateIn(scope, SharingStarted.Eagerly, false)

    val systemUiState: StateFlow<GuardState> = systemUi.state

    /** True while the launcher activity is started (on screen). */
    private val launcherInFront = MutableStateFlow(false)

    /** True while the accessibility overlay is running, so other apps get our bar and edge swipes. */
    private val overlayRunning = MutableStateFlow(false)

    /**
     * Whether Android's own shade, recents and navigation are switched off right now. Never while
     * nothing of ours replaces them: only with the launcher on screen, or in other apps while the
     * overlay draws the tab bar (with Home) and the top-edge swipe for the quick panel.
     */
    val systemUiHidden: StateFlow<Boolean> = combine(hideSystemUi, barEnabled, launcherInFront, overlayRunning) { hide, enabled, front, overlay ->
        hide && enabled && (front || overlay)
    }.stateIn(scope, SharingStarted.Eagerly, false)

    init {
        // Apply or clear the Shizuku restrictions whenever any of the above changes.
        scope.launch {
            systemUiHidden.collect { on ->
                systemUi.apply(if (on) SystemUiHides() else SystemUiHides(shade = false, recents = false, navigationBar = false, statusIcons = false))
            }
        }
    }

    fun onLauncherStarted() {
        launcherInFront.value = true
    }

    fun onLauncherStopped() {
        launcherInFront.value = false
    }

    fun setOverlayRunning(running: Boolean) {
        overlayRunning.value = running
        if (!running) _overlayStatus.value = "Off: the accessibility service isn't running"
    }

    private val _overlayStatus = MutableStateFlow("Off: the accessibility service isn't running")

    /** One line saying whether the bar is drawn over other apps right now, and if not, why. */
    val overlayStatus: StateFlow<String> = _overlayStatus

    fun setOverlayStatus(status: String) {
        _overlayStatus.value = status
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

    fun isInLauncher(sourceId: String) = sourceId == ClaudeTabSource.SOURCE_ID || sourceId in renderers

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

    /** Saves the order the user dragged the visible tabs into. */
    fun commitOrder(visibleIds: List<String>) {
        scope.launch { store.setOrder(nextSavedOrder(visibleIds, store.order.first())) }
    }

    /** Claude's expanded tile appeared: make sure its tab is in the bar and in front. */
    fun claudeShown() {
        claude.markOpen()
        _surface.value = ShellSurface.InLauncher(ClaudeTabSource.TAB_ID)
    }

    /** Claude's expanded tile went away (back or Home); the tab stays in the bar. */
    fun claudeHidden() {
        if ((_surface.value as? ShellSurface.InLauncher)?.tabId == ClaudeTabSource.TAB_ID) showHome()
    }

    fun markUsagePrompted() {
        scope.launch { store.setUsagePrompted() }
    }

    fun setBarEnabled(enabled: Boolean) {
        scope.launch { store.setBarEnabled(enabled) }
    }

    val hasUsageAccess: Boolean get() = apps.hasUsageAccess()
}
