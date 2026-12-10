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
import io.github.ghostedlol.ultilauncher.data.quick.QuickOutcome
import io.github.ghostedlol.ultilauncher.data.quick.QuickSettings
import io.github.ghostedlol.ultilauncher.data.quick.QuickState
import io.github.ghostedlol.ultilauncher.notifications.LauncherNotificationListener
import io.github.ghostedlol.ultilauncher.notifications.NotificationRepository
import io.github.ghostedlol.ultilauncher.quicksettings.LauncherCommand
import io.github.ghostedlol.ultilauncher.quicksettings.LauncherCommands
import io.github.ghostedlol.ultilauncher.shell.ui.ShellStatusRow
import io.github.ghostedlol.ultilauncher.shell.system.GuardState
import io.github.ghostedlol.ultilauncher.data.settings.DoubleTapAction
import io.github.ghostedlol.ultilauncher.data.settings.SettingsRepository
import kotlinx.coroutines.flow.distinctUntilChanged
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceEngine
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceId
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceItem
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceRepository
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceSpec
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherFonts
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherThemeChoice
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.Alignment
import androidx.compose.runtime.remember
import androidx.compose.ui.input.pointer.pointerInput
import android.widget.Toast
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.flow.collectLatest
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
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var fonts: LauncherFonts
    @Inject lateinit var surfaces: SurfaceRepository
    @Inject lateinit var shizuku: io.github.ghostedlol.ultilauncher.shell.shizuku.ShizukuManager

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val windowManager get() = getSystemService(WindowManager::class.java)
    private var overlay: ComposeView? = null
    private var owner: OverlayOwner? = null
    private val frontApp = MutableStateFlow<String?>(null)
    private val locked = MutableStateFlow(false)

    /** True while the app in front hides the status bar (video, games): the bar and shade step aside. */
    private val immersive = MutableStateFlow(false)

    /** What the overlay's window insets say about the status bar. Not trusted on its own, see [immersive]. */
    private val statusBarHidden = MutableStateFlow(false)

    /** Whether the bar should be on screen right now; the overlay is put back if the system drops it. */
    private var wantOverlay = false

    /** Height of the system status bar, in dp: the status row covers it exactly. */
    private val statusHeightDp = mutableStateOf(DEFAULT_STATUS_DP.dp)

    /** Counts touches outside the overlay window (anywhere else on screen): the tabs tuck away on those. */
    private val outsideTouches = mutableStateOf(0)
    private var overlayParams: WindowManager.LayoutParams? = null
    private val edgeSwipe by lazy { EdgeSwipeWindow(this, windowManager) }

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
                // Over the lock screen only the status row is drawn; in every other app at least the
                // top strip is there (so the shade can be pulled down), with the tabs where the app can be one.
                val show = enabled && (isLocked || (front != null && front != packageName))
                shell.setOverlayStatus(
                    when {
                        show && isLocked -> "Showing the status row on the lock screen"
                        show -> "Showing over $front"
                        !enabled -> "Hidden: the tab bar is off in Launcher options"
                        front == null -> "Hidden: waiting to see which app is open"
                        front == packageName -> "Hidden: the launcher is in front"
                        else -> "Hidden: $front can't be a tab"
                    },
                )
                show
            }.collect { show ->
                wantOverlay = show
                if (show) showOverlay() else hideOverlay()
            }
        }
        scope.launch {
            // On the lock screen the row is only a display: touches go through to the lock screen.
            locked.collect { isLocked -> applyTouchable(isLocked) }
        }
        scope.launch {
            combine(settings.edgeSwipe, shizuku.connected) { action, ready -> (action != DoubleTapAction.Off) to ready }
                .distinctUntilChanged()
                .collect { (wanted, ready) -> if (ready) claimRightEdge(wanted) }
        }
        scope.launch {
            combine(settings.edgeSwipe, frontApp, locked) { action, front, isLocked ->
                action.takeIf { it != DoubleTapAction.Off && !isLocked && front != null && front != packageName }
            }.distinctUntilChanged().collect { action ->
                if (action == null) edgeSwipe.hide() else edgeSwipe.show { runEdgeAction(action) }
            }
        }
        scope.launch {
            // Android's own status bar can report "hidden" for reasons other than a fullscreen app:
            // while the launcher has switched its icons off, or for a moment while a popup opens.
            // So the insets only count when the launcher is not hiding Android's bar itself, and only
            // after they have said so for a short while.
            combine(statusBarHidden, shell.systemUiState) { hidden, guard -> hidden && guard != GuardState.Active }
                .collectLatest { hidden ->
                    if (hidden) delay(IMMERSIVE_DELAY_MS)
                    immersive.value = hidden
                }
        }
    }

    private fun keyguardLocked() = getSystemService(KeyguardManager::class.java)?.isKeyguardLocked == true

    /** On the lock screen the overlay is only drawn, never touched; elsewhere it takes touches again. */
    private fun applyTouchable(isLocked: Boolean) {
        val view = overlay ?: return
        val params = overlayParams ?: return
        val flag = WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        val updated = if (isLocked) params.flags or flag else params.flags and flag.inv()
        if (updated == params.flags) return
        params.flags = updated
        runCatching { windowManager.updateViewLayout(view, params) }
    }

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
        // Our own overlay (bar, shade) and toasts fire window events under our package name. Only the
        // launcher's real activity counts as "the launcher is in front"; otherwise opening the shade
        // would hide the bar until the next app change.
        if (pkg == packageName && !className.endsWith("Activity")) return
        if (pkg == packageName || shell.apps.trackable(pkg)) {
            if (locked.value) locked.value = keyguardLocked()
            frontApp.value = pkg
            shell.apps.onForeground(pkg)
        }
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        wantOverlay = false
        edgeSwipe.hide()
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
                statusBarHidden.value = !insets.isVisible(WindowInsetsCompat.Type.statusBars())
                insets
            }
            setContent {
                // The launcher's own theme and fonts, so the bar and shade look like the launcher.
                val theme by settings.theme.collectAsState(initial = LauncherThemeChoice.Default)
                UltiLauncherTheme(theme = theme, sans = fonts.sans, serif = fonts.serif) {
                    val tabs by shell.tabs.collectAsState()
                    val front by frontApp.collectAsState()
                    val isImmersive by immersive.collectAsState()
                    val notifications by notificationRepository.notifications.collectAsState()
                    val quick by quickSettings.state.collectAsState(initial = QuickState())
                    val shadeLayout by surfaces.layout(SurfaceId.SHADE).collectAsState(initial = null)
                    val statusHeight by statusHeightDp
                    val isLocked by locked.collectAsState()
                    val shade = rememberShadeState()
                    val shadeScope = rememberCoroutineScope()
                    shade.heightPx = resources.displayMetrics.heightPixels.toFloat()
                    shade.semiAvailable = notifications.isNotEmpty()
                    // The toggles and brightness slider from the launcher's shade, reflowed for this panel.
                    val panelTiles: List<SurfaceItem> = remember(shadeLayout) {
                        SurfaceEngine.flow(
                            shadeLayout.orEmpty().filter { it.tile.type == TileType.Toggle || it.tile.type == TileType.Brightness },
                            SurfaceSpec.Shade,
                        )
                    }
                    val data = remember(quick, notifications) { TileData(notificationAccess = true, notifications = notifications, quick = quick) }
                    val actions = remember {
                        TileActions(
                            quickToggle = { kind ->
                                when (val outcome = quickSettings.toggle(kind)) {
                                    is QuickOutcome.OpenedSettings -> { shade.snapTo(0f); toast(outcome.message) }
                                    is QuickOutcome.NeedsGrant -> { shade.snapTo(0f); toast(outcome.message) }
                                    is QuickOutcome.Unavailable -> toast(outcome.message)
                                    QuickOutcome.Toggled -> Unit
                                }
                            },
                            setBrightness = { level ->
                                if (!quickSettings.setSystemBrightness(level)) toast("Allow \"Modify system settings\" to change brightness here")
                            },
                            allowSystemBrightness = {
                                shade.snapTo(0f)
                                quickSettings.requestWriteSettings()
                            },
                        )
                    }
                    // Another app came to the front, or the phone locked: the shade goes away at once.
                    LaunchedEffect(front, isLocked) { if (shade.visible) shade.snapTo(0f) }
                    // Auto-collapse: after 3 idle seconds, or on a tap anywhere outside the bar, only the status
                    // row stays so the app's own buttons under the tabs are reachable. A tap on the status row
                    // or a new app brings the tabs back.
                    val collapsed = remember { mutableStateOf(false) }
                    val touches = remember { mutableStateOf(0) }
                    LaunchedEffect(front, touches.value, shade.visible) {
                        collapsed.value = false
                        if (!shade.visible) {
                            delay(AUTO_COLLAPSE_MS)
                            collapsed.value = true
                        }
                    }
                    val outside by outsideTouches
                    LaunchedEffect(outside) { if (outside > 0 && !shade.visible) collapsed.value = true }
                    // Tabs only where the app in front can be one and isn't fullscreen.
                    val cardShown = front?.let { shell.apps.trackable(it) } == true && !isImmersive
                    Box(Modifier.fillMaxWidth()) {
                        if (shade.visible && !isLocked) {
                            OverlayShadePanel(
                                state = shade,
                                notifications = notifications,
                                data = data,
                                actions = actions,
                                tiles = panelTiles,
                                topInset = statusHeight,
                                screenHeight = LocalConfiguration.current.screenHeightDp.dp,
                                onOpenNotification = { item ->
                                    shade.snapTo(0f)
                                    if (!LauncherNotificationListener.open(this@ShellAccessibilityService, item)) openApp(item.packageName)
                                },
                                onDismiss = { LauncherNotificationListener.dismiss(it.key) },
                                onDismissAll = { LauncherNotificationListener.dismissAll() },
                                onOpenLauncherShade = {
                                    shade.snapTo(0f)
                                    openLauncherCommand(LauncherCommand.OpenShade)
                                },
                                onAskClaude = {
                                    shade.snapTo(0f)
                                    openLauncherCommand(LauncherCommand.AskClaude)
                                },
                            )
                        }
                        if (isLocked) {
                            // Lock screen: the same time, signal and battery row, display only.
                            ShellStatusRow(
                                notificationPackages = emptyList(),
                                height = statusHeight,
                                background = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.35f),
                            )
                        } else if (cardShown) {
                            // One rounded, slightly raised card: status row and tabs. Only the status row at
                            // the very top pulls the shade.
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(bottomStart = OverlayCorner, bottomEnd = OverlayCorner))
                                    .background(LauncherColors.Background)
                                    // Any touch on the bar counts as activity (observed, never consumed).
                                    .pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                                touches.value++
                                            }
                                        }
                                    },
                            ) {
                                ShellStatusRow(
                                    notificationPackages = notifications.map { it.packageName }.distinct(),
                                    height = statusHeight,
                                    // Pull down anywhere on the row (or tap it) for the shade.
                                    modifier = Modifier
                                        .verticalDragWithVelocity(onDelta = { shade.dragBy(it) }, onEnd = { shade.settle(shadeScope, it) })
                                        .clickable(interactionSource = null, indication = null) {
                                            when {
                                                collapsed.value -> collapsed.value = false
                                                shade.visible -> shade.close(shadeScope)
                                                else -> shade.openHalf(shadeScope)
                                            }
                                        },
                                )
                                if (!collapsed.value) ShellTabBar(
                                    tabs = tabs,
                                    // The app in front is the active tab.
                                    activeTabId = tabs.firstOrNull { it.packageName != null && it.packageName == front }?.id,
                                    homeActive = false,
                                    onHome = { goHome() },
                                    onOpen = { id -> openTab(id, tabs, front) },
                                    onClose = shell::close,
                                    onReorder = shell::commitOrder,
                                )
                            }
                        } else {
                            // No tabs here (the app can't be a tab, or it is fullscreen): just an invisible strip
                            // the height of the status bar. Pulling down on it, and only it, brings the shade.
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(statusHeight)
                                    .verticalDragWithVelocity(onDelta = { shade.dragBy(it) }, onEnd = { shade.settle(shadeScope, it) }),
                            )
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
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            y = 0
            title = "UltiLauncher tab bar"
        }
        // If the system drops the window (it can, e.g. around a lock screen or display change) put it back.
        view.addOnAttachStateChangeListener(object : android.view.View.OnAttachStateChangeListener {
            override fun onViewAttachedToWindow(v: android.view.View) = Unit

            override fun onViewDetachedFromWindow(v: android.view.View) {
                if (overlay !== v) return
                overlay = null
                owner?.stop()
                owner = null
                if (wantOverlay) scope.launch {
                    delay(RESTORE_DELAY_MS)
                    if (wantOverlay && overlay == null) showOverlay()
                }
            }
        })
        view.setOnTouchListener { _, event ->
            if (event.actionMasked == android.view.MotionEvent.ACTION_OUTSIDE) outsideTouches.value++
            false
        }
        runCatching { windowManager.addView(view, params) }.onSuccess {
            overlay = view
            overlayParams = params
            applyTouchable(locked.value)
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

    private fun openLauncherCommand(command: LauncherCommand) {
        runCatching { startActivity(LauncherCommands.intent(this, command)) }
    }

    /**
     * Turns Android's back gesture off on the right edge while a shortcut is set there, and puts the
     * previous width back when it isn't. The left edge keeps going back.
     */
    private suspend fun claimRightEdge(claim: Boolean) {
        val saved = getSharedPreferences("edge_swipe", MODE_PRIVATE)
        val previous = saved.getString("previous", null)
        if (claim) {
            val old = shizuku.swapRightBackScale("0") ?: return
            // "0" means it was already off (we did it earlier): keep what was remembered then.
            if (old.toFloatOrNull() != 0f) saved.edit().putString("previous", old).apply()
        } else if (previous != null && shizuku.swapRightBackScale(previous) != null) {
            saved.edit().remove("previous").apply()
        }
    }

    private fun runEdgeAction(action: DoubleTapAction) {
        when (action) {
            DoubleTapAction.Off -> Unit
            DoubleTapAction.Lock -> performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
            DoubleTapAction.Search -> openLauncherCommand(LauncherCommand.OpenSearch)
            DoubleTapAction.Claude -> openLauncherCommand(LauncherCommand.AskClaude)
            DoubleTapAction.Shade -> openLauncherCommand(LauncherCommand.OpenShade)
        }
    }

    /** Home button: bring the launcher forward directly (Android's own Home key may be switched off). */
    private fun goHome() {
        shell.showHome()
        val started = runCatching {
            startActivity(Intent(this, MainActivity::class.java).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
        }.isSuccess
        if (!started) performGlobalAction(GLOBAL_ACTION_HOME)
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()

    private fun hideOverlay() {
        val view = overlay ?: return
        overlay = null
        owner?.stop()
        owner = null
        runCatching { windowManager.removeView(view) }
    }

    companion object {
        private const val DEFAULT_STATUS_DP = 32
        private const val MIN_STATUS_DP = 24f
        private const val SWITCH_VERIFY_MS = 900L

        /** How long the status bar must stay hidden before the app counts as fullscreen. */
        private const val IMMERSIVE_DELAY_MS = 700L
        private const val RESTORE_DELAY_MS = 300L
        private const val AUTO_COLLAPSE_MS = 3000L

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
