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

    private enum class Mode { Off, Strip, Bar }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        scope.launch {
            // Re-evaluate whenever the setting, the open tabs or the front app change.
            combine(shell.barEnabled, shell.tabs, frontApp, revealed) { enabled, tabs, front, open ->
                val eligible = enabled && tabs.isNotEmpty() && front != null && front != packageName && shell.apps.trackable(front)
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
                        onDrop = shell::drop,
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

    /**
     * A strip just above Android's gesture area (not inside it, where Android takes swipes
     * first): a short swipe up, or a quick flick, reveals the bar. A faint line shows where it is.
     */
    private fun showStrip() {
        if (strip != null) return
        val density = resources.displayMetrics.density
        val height = (22 * density).toInt()
        val threshold = 10 * density
        val view = object : View(this) {
            private val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(70, 255, 255, 255)
                strokeWidth = 3 * density
                strokeCap = android.graphics.Paint.Cap.ROUND
            }

            override fun onDraw(canvas: android.graphics.Canvas) {
                val y = height - 5 * density
                canvas.drawLine(width / 2f - 28 * density, y, width / 2f + 28 * density, y, paint)
            }
        }.apply {
            var startY = 0f
            var startTime = 0L
            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startY = event.rawY
                        startTime = event.eventTime
                    }
                    MotionEvent.ACTION_MOVE -> if (startY - event.rawY > threshold) {
                        revealed.value = true
                        startY = Float.MAX_VALUE
                    }
                    MotionEvent.ACTION_UP -> {
                        // A flick that ended before a MOVE crossed the threshold still counts.
                        val quick = event.eventTime - startTime < 250
                        if (startY != Float.MAX_VALUE && quick && startY - event.rawY > threshold / 2) revealed.value = true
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
            y = windowManager.currentWindowMetrics.windowInsets
                .getInsetsIgnoringVisibility(android.view.WindowInsets.Type.navigationBars() or android.view.WindowInsets.Type.systemGestures()).bottom
            title = "UltiLauncher tab bar edge"
        }
        runCatching { windowManager.addView(view, params) }.onSuccess { strip = view }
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
