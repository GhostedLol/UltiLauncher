package io.github.ghostedlol.ultilauncher.shell.overlay

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import io.github.ghostedlol.ultilauncher.data.quick.QuickKind
import io.github.ghostedlol.ultilauncher.data.quick.QuickSettings
import io.github.ghostedlol.ultilauncher.data.quick.QuickState
import io.github.ghostedlol.ultilauncher.notifications.LauncherNotificationListener
import io.github.ghostedlol.ultilauncher.notifications.NotificationRepository
import io.github.ghostedlol.ultilauncher.quicksettings.LauncherCommand
import io.github.ghostedlol.ultilauncher.quicksettings.LauncherCommands
import io.github.ghostedlol.ultilauncher.shell.ui.ShellStatusRow
import io.github.ghostedlol.ultilauncher.ui.shade.rememberShadeState
import io.github.ghostedlol.ultilauncher.ui.shade.verticalDragWithVelocity
import kotlinx.coroutines.delay
import android.view.inputmethod.InputMethodManager
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.content.ContextCompat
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
import io.github.ghostedlol.ultilauncher.shell.ui.ShellBarHeight
import io.github.ghostedlol.ultilauncher.shell.ui.ShellTabBar
import io.github.ghostedlol.ultilauncher.ui.theme.UltiLauncherTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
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
 * gesture area (the overlay sits just under the status bar and covers [ShellBarHeight] of the app), and
 * does nothing until the user turns it on in Settings, which the launcher only suggests from
 * Launcher options with an explanation.
 *
 * Not verified on a device in this repository's CI; the pure parts are unit-tested.
 */
@AndroidEntryPoint
class ShellAccessibilityService : AccessibilityService() {

    @Inject lateinit var shell: ShellController
    @Inject lateinit var notificationRepository: NotificationRepository
    @Inject lateinit var quickSettings: QuickSettings

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val windowManager get() = getSystemService(WindowManager::class.java)
    private var overlay: ComposeView? = null
    private var owner: OverlayOwner? = null
    private val frontApp = MutableStateFlow<String?>(null)
    private val locked = MutableStateFlow(false)

    /** True while the app in front hides the status bar (video, games): the bar and shade step aside. */
    private val immersive = MutableStateFlow(false)

    /** Height of the system status bar, in dp: the status row covers it exactly. */
    private val statusHeightDp = mutableStateOf(DEFAULT_STATUS_DP.dp)

    /** Keyboards fire window events too; they are never "the app in front". */
    private val keyboardPackages: Set<String> by lazy {
        runCatching {
            getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName }.toSet()
        }.getOrDefault(emptySet())
    }

    /** Screen off / unlocked: never draw the bar over the lock screen. */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            locked.value = when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> true
                Intent.ACTION_USER_PRESENT -> false
                else -> keyguardLocked()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        shell.setOverlayRunning(true)
        locked.value = keyguardLocked()
        ContextCompat.registerReceiver(
            this,
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scope.launch {
            // The bar sits at the very top (over the system status bar) in every app, so you can switch
            // from anywhere. It shows even with no tabs yet: the status row and shade are useful alone.
            combine(shell.barEnabled, frontApp, locked) { enabled, front, isLocked ->
                enabled && !isLocked && front != null && front != packageName && shell.apps.trackable(front)
            }.collect { show -> if (show) showOverlay() else hideOverlay() }
        }
    }

    private fun keyguardLocked() = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        // Rotation or a cutout change moves the status bar: keep the row the same height.
        statusHeightDp.value = statusBarDp()
    }

    /** Height of the status bar and cutout at the top, in dp. */
    private fun statusBarDp(): Dp {
        val px = windowManager.currentWindowMetrics.windowInsets
            .getInsetsIgnoringVisibility(android.view.WindowInsets.Type.statusBars() or android.view.WindowInsets.Type.displayCutout()).top
        return maxOf(px / resources.displayMetrics.density, MIN_STATUS_DP).dp
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        val className = event.className?.toString().orEmpty()
        // Keyboards, popups, system dialogs and our own overlay are not "apps": only real screens
        // change what is considered to be in front.
        if (pkg in keyboardPackages || className.startsWith("android.widget.Popup") || className.startsWith("android.inputmethodservice")) return
        if (pkg == packageName || shell.apps.trackable(pkg)) {
            if (locked.value) locked.value = keyguardLocked()
            frontApp.value = pkg
            shell.apps.onForeground(pkg)
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        hideOverlay()
        shell.setOverlayRunning(false)
        instance = null
        runCatching { unregisterReceiver(screenReceiver) }
        scope.cancel()
        return super.onUnbind(intent)
    }

    private fun showOverlay() {
        if (overlay != null) return
        statusHeightDp.value = statusBarDp()
        val lifecycleOwner = OverlayOwner().also { owner = it }
        val view = ComposeView(this).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            // Learn when the app in front hides the status bar (fullscreen video): the bar then steps aside.
            ViewCompat.setOnApplyWindowInsetsListener(this) { _, insets ->
                immersive.value = !insets.isVisible(WindowInsetsCompat.Type.statusBars())
                insets
            }
            setContent {
                UltiLauncherTheme {
                    val tabs by shell.tabs.collectAsState()
                    val front by frontApp.collectAsState()
                    val isImmersive by immersive.collectAsState()
                    val notifications by notificationRepository.notifications.collectAsState()
                    val quick by quickSettings.state.collectAsState(initial = QuickState())
                    val statusHeight by statusHeightDp
                    val shade = rememberShadeState()
                    val shadeScope = rememberCoroutineScope()
                    shade.heightPx = resources.displayMetrics.heightPixels.toFloat()
                    shade.semiAvailable = notifications.isNotEmpty()
                    // Another app came to the front (or went fullscreen): the shade goes away at once.
                    LaunchedEffect(front, isImmersive) { if (shade.visible) shade.snapTo(0f) }
                    Box(Modifier.fillMaxWidth()) {
                        if (shade.visible && !isImmersive) {
                            OverlayShadePanel(
                                state = shade,
                                notifications = notifications,
                                quick = quick,
                                topInset = statusHeight,
                                screenHeight = LocalConfiguration.current.screenHeightDp.dp,
                                onToggle = { kind: QuickKind -> quickSettings.toggle(kind) },
                                onOpenNotification = { item ->
                                    shade.snapTo(0f)
                                    if (!LauncherNotificationListener.open(this@ShellAccessibilityService, item)) openApp(item.packageName)
                                },
                                onDismiss = { LauncherNotificationListener.dismiss(it.key) },
                                onDismissAll = { LauncherNotificationListener.dismissAll() },
                                onOpenLauncherShade = {
                                    shade.snapTo(0f)
                                    openLauncherShade()
                                },
                            )
                        }
                        if (!isImmersive) {
                            Column(Modifier.fillMaxWidth()) {
                                ShellStatusRow(
                                    notificationPackages = notifications.map { it.packageName }.distinct(),
                                    height = statusHeight,
                                    // Pull down anywhere on the row (or tap it) for the shade.
                                    modifier = Modifier
                                        .verticalDragWithVelocity(onDelta = { shade.dragBy(it) }, onEnd = { shade.settle(shadeScope, it) })
                                        .clickable(interactionSource = null, indication = null) {
                                            if (shade.visible) shade.close(shadeScope) else shade.openHalf(shadeScope)
                                        },
                                )
                                ShellTabBar(
                                    tabs = tabs,
                                    // The app in front is the active tab.
                                    activeTabId = tabs.firstOrNull { it.packageName != null && it.packageName == front }?.id,
                                    homeActive = false,
                                    onHome = { performGlobalAction(GLOBAL_ACTION_HOME) },
                                    onOpen = { id -> openTab(id, tabs, front) },
                                    onClose = shell::close,
                                    onReorder = shell::commitOrder,
                                )
                            }
                        }
                    }
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            // LAYOUT_IN_SCREEN with NO_LIMITS: y counts from the very top of the screen and the window
            // draws over the system status bar, which the status row replaces.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            y = 0
            title = "UltiLauncher tab bar"
        }
        runCatching { windowManager.addView(view, params) }.onSuccess {
            overlay = view
            lifecycleOwner.start()
        }
    }

    /**
     * Tap on a tab. Launcher tabs come to the front in the launcher; apps switch to their task, and
     * if the app is still not in front shortly after (Android refused or the task was gone) the
     * app is relaunched from its launcher entry. A tap on the app already in front does nothing.
     */
    private fun openTab(id: String, tabs: List<io.github.ghostedlol.ultilauncher.shell.ShellTab>, front: String?) {
        val tab = tabs.firstOrNull { it.id == id } ?: return
        if (shell.isInLauncher(tab.sourceId)) {
            shell.open(id)
            startActivity(
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT),
            )
            return
        }
        val pkg = tab.packageName
        if (pkg != null && pkg == front) return
        shell.open(id)
        if (pkg == null) return
        scope.launch {
            delay(SWITCH_VERIFY_MS)
            if (frontApp.value != pkg) shell.apps.relaunch(id)
        }
    }

    private fun openApp(packageName: String) {
        packageManager.getLaunchIntentForPackage(packageName)?.let {
            runCatching { startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
    }

    private fun openLauncherShade() {
        runCatching { startActivity(LauncherCommands.intent(this, LauncherCommand.OpenShade)) }
    }

    private fun hideOverlay() {
        val view = overlay ?: return
        owner?.stop()
        runCatching { windowManager.removeView(view) }
        overlay = null
        owner = null
    }

    companion object {
        private const val DEFAULT_STATUS_DP = 32
        private const val MIN_STATUS_DP = 24f
        private const val SWITCH_VERIFY_MS = 900L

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
