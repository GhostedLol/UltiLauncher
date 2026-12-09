package io.github.ghostedlol.ultilauncher.shell.overlay

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dagger.hilt.android.AndroidEntryPoint
import io.github.ghostedlol.ultilauncher.MainActivity
import io.github.ghostedlol.ultilauncher.shell.ShellController
import io.github.ghostedlol.ultilauncher.shell.ShellSurface
import io.github.ghostedlol.ultilauncher.shell.ui.ShellBarHeight
import io.github.ghostedlol.ultilauncher.shell.ui.ShellTabBar
import io.github.ghostedlol.ultilauncher.ui.theme.UltiLauncherTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Optional, opt-in helper that draws the tab bar over other apps.
 *
 * Why it exists: Android gives a launcher no way to change another app's navigation bar or
 * gestures. An accessibility service is the one non-root way to (a) learn exactly which app is
 * in front (`TYPE_WINDOW_STATE_CHANGED`) and (b) add a window of type
 * `TYPE_ACCESSIBILITY_OVERLAY` above it without the "draw over other apps" permission.
 *
 * What it does not do: it does not read screen content (`canRetrieveWindowContent` is off in
 * `accessibility_service_config.xml`), does not hide or replace the system navigation bar or
 * gesture area (the overlay sits just above it and covers [ShellBarHeight] of the app), and
 * does nothing until the user turns it on in Settings, which the launcher only suggests from
 * Launcher options with an explanation.
 *
 * Not verified on a device in this repository's CI; the pure parts are unit-tested.
 */
@AndroidEntryPoint
class ShellAccessibilityService : AccessibilityService() {

    @Inject lateinit var shell: ShellController

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val windowManager get() = getSystemService(WindowManager::class.java)
    private var overlay: ComposeView? = null
    private var owner: OverlayOwner? = null
    private val frontApp = MutableStateFlow<String?>(null)
    private val revealed = MutableStateFlow(false)
    private var strip: View? = null
    private var topStrip: View? = null

    private enum class Mode { Off, Strip, Bar }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        shell.setOverlayRunning(true)
        scope.launch {
            // Re-evaluate whenever the setting, the open tabs or the front app change.
            combine(shell.barEnabled, shell.tabs, frontApp, revealed, shell.systemUiHidden) { enabled, tabs, front, open, hidden ->
                // While Android's own navigation is off, the bar (with Home) is always reachable.
                val eligible = enabled && (tabs.isNotEmpty() || hidden) && front != null && front != packageName && shell.apps.trackable(front)
                when {
                    !eligible -> Mode.Off
                    open -> Mode.Bar
                    else -> Mode.Strip
                }
            }.collect { mode ->
                when (mode) {
                    Mode.Off -> { hideOverlay(); hideStrip() }
                    Mode.Strip -> { hideOverlay(); showStrip() }
                    Mode.Bar -> { hideStrip(); showOverlay() }
                }
            }
        }
        // Android's pull-down is off while hiding: a swipe down from the top edge opens ours.
        scope.launch {
            combine(shell.systemUiHidden, frontApp) { hidden, front -> hidden && front != null && front != packageName }
                .collect { if (it) showTopStrip() else hideTopStrip() }
        }
        // The bar tucks away again a few seconds after a swipe reveals it.
        scope.launch {
            revealed.collectLatest { open ->
                if (open) {
                    delay(5_000)
                    revealed.value = false
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        // Keyboards, system dialogs and our own overlay are not "apps": trackable() filters them
        // and only real apps change what is considered to be in front.
        if (pkg == packageName || shell.apps.trackable(pkg)) {
            frontApp.value = pkg
            shell.apps.onForeground(pkg)
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        hideOverlay()
        hideStrip()
        hideTopStrip()
        shell.setOverlayRunning(false)
        instance = null
        scope.cancel()
        return super.onUnbind(intent)
    }

    private fun showOverlay() {
        if (overlay != null) return
        val lifecycleOwner = OverlayOwner().also { owner = it }
        val view = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setContent {
                UltiLauncherTheme {
                    val tabs by shell.tabs.collectAsState()
                    val surface by shell.surface.collectAsState()
                    ShellTabBar(
                        tabs = tabs,
                        activeTabId = (surface as? ShellSurface.InLauncher)?.tabId,
                        homeActive = false,
                        onHome = { performGlobalAction(GLOBAL_ACTION_HOME) },
                        onOpen = { id ->
                            revealed.value = false
                            val tab = tabs.firstOrNull { it.id == id }
                            if (tab != null && shell.isInLauncher(tab.sourceId)) {
                                shell.open(id)
                                startActivity(
                                    Intent(this@ShellAccessibilityService, MainActivity::class.java)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
                                )
                            } else {
                                shell.open(id)
                            }
                        },
                        onClose = shell::close,
                        onReorder = shell::commitOrder,
                    )
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM
            // Sit just above the system navigation bar / gesture pill rather than under it.
            y = windowManager.currentWindowMetrics.windowInsets
                .getInsetsIgnoringVisibility(android.view.WindowInsets.Type.navigationBars()).bottom
            title = "UltiLauncher tab bar"
        }
        runCatching { windowManager.addView(view, params) }.onSuccess {
            overlay = view
            lifecycleOwner.start()
        }
    }

    /** Thin invisible strip along the bottom: a short swipe up reveals the bar. */
    private fun showStrip() {
        if (strip != null) return
        val height = (28 * resources.displayMetrics.density).toInt()
        val threshold = 24 * resources.displayMetrics.density
        val view = View(this).apply {
            var startY = 0f
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> startY = event.rawY
                    MotionEvent.ACTION_MOVE -> if (startY - event.rawY > threshold) {
                        revealed.value = true
                        startY = Float.MAX_VALUE
                    }
                }
                true
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM
            title = "UltiLauncher tab bar edge"
        }
        runCatching { windowManager.addView(view, params) }.onSuccess { strip = view }
    }

    /** Invisible strip over the status bar: a swipe down opens the launcher's quick panel. */
    private fun showTopStrip() {
        if (topStrip != null) return
        val insets = windowManager.currentWindowMetrics.windowInsets
            .getInsetsIgnoringVisibility(android.view.WindowInsets.Type.statusBars())
        val height = maxOf(insets.top, (24 * resources.displayMetrics.density).toInt())
        val threshold = 32 * resources.displayMetrics.density
        val view = View(this).apply {
            var startY = 0f
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> startY = event.rawY
                    MotionEvent.ACTION_MOVE -> if (event.rawY - startY > threshold) {
                        startY = Float.MAX_VALUE
                        runCatching {
                            startActivity(
                                io.github.ghostedlol.ultilauncher.quicksettings.LauncherCommands.intent(
                                    this@ShellAccessibilityService,
                                    io.github.ghostedlol.ultilauncher.quicksettings.LauncherCommand.OpenShade,
                                ),
                            )
                        }
                    }
                }
                true
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            height,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            title = "UltiLauncher quick panel edge"
        }
        runCatching { windowManager.addView(view, params) }.onSuccess { topStrip = view }
    }

    private fun hideTopStrip() {
        val view = topStrip ?: return
        runCatching { windowManager.removeView(view) }
        topStrip = null
    }

    private fun hideStrip() {
        val view = strip ?: return
        runCatching { windowManager.removeView(view) }
        strip = null
    }

    private fun hideOverlay() {
        val view = overlay ?: return
        owner?.stop()
        runCatching { windowManager.removeView(view) }
        overlay = null
        owner = null
    }

    companion object {
        @Volatile var instance: ShellAccessibilityService? = null
            private set

        /** Locks the phone like the power button (double tap on home). False when the service is off. */
        fun lockScreen(): Boolean = instance?.performGlobalAction(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN) == true

        /** True when the user has switched this service on in system settings. */
        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                ?: return false
            val mine = ComponentName(context, ShellAccessibilityService::class.java)
            return enabled.split(':').any { ComponentName.unflattenFromString(it) == mine }
        }
    }
}

/** Minimal lifecycle/saved-state owner so Compose can run in a window the service adds. */
private class OverlayOwner : SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val controller = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = controller.savedStateRegistry

    init {
        controller.performAttach()
        controller.performRestore(null)
    }

    fun start() {
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun stop() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}
