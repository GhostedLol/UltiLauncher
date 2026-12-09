package io.github.ghostedlol.ultilauncher

import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.WindowManager
import io.github.ghostedlol.ultilauncher.ui.components.LocalAppBadges
import io.github.ghostedlol.ultilauncher.ui.components.LocalLook
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.combine
import androidx.compose.ui.graphics.toArgb
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.ghostedlol.ultilauncher.shell.ShellController
import io.github.ghostedlol.ultilauncher.shell.system.GuardState
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dagger.hilt.android.AndroidEntryPoint
import io.github.ghostedlol.ultilauncher.data.apps.AppIconLoader
import io.github.ghostedlol.ultilauncher.quicksettings.LauncherCommands
import io.github.ghostedlol.ultilauncher.ui.components.LocalAppIconLoader
import io.github.ghostedlol.ultilauncher.ui.components.LocalHaptics
import io.github.ghostedlol.ultilauncher.ui.components.rememberHaptics
import io.github.ghostedlol.ultilauncher.ui.display.RefreshRate
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.runtime.remember
import io.github.ghostedlol.ultilauncher.ui.components.asComposeFeedback
import io.github.ghostedlol.ultilauncher.ui.home.HomeScreen
import io.github.ghostedlol.ultilauncher.ui.home.HomeViewModel
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherFonts
import io.github.ghostedlol.ultilauncher.ui.theme.UltiLauncherTheme
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    @Inject lateinit var fonts: LauncherFonts

    @Inject lateinit var iconLoader: AppIconLoader

    @Inject lateinit var shell: ShellController

    private val homeViewModel: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Before the first frame: last theme colour and wallpaper choice, so a cold start (after
        // Android trimmed the launcher) shows the same colour home will draw, not a different one.
        windowLook.let { (color, wallpaper) -> applyWindow(color, wallpaper) }
        LauncherCommands.fromIntent(intent)?.let(LauncherCommands::post)
        // The header draws its own clock and the top edge opens the quick panel, so the status
        // bar is hidden (see applySystemBars).
        applySystemBars(shell.barEnabled.value, shell.systemUiState.value == GuardState.Active)
        // The launcher draws its own bottom tab bar, so the system navigation bar is hidden on
        // this window (a swipe from the edge reveals it briefly). Safe mode turns this off.
        // This only affects this window: other apps keep Android's navigation.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                kotlinx.coroutines.flow.combine(shell.barEnabled, shell.systemUiState) { bar, guard -> bar to (guard == GuardState.Active) }
                    .collect { (bar, guarded) -> applySystemBars(bar, guarded) }
            }
        }
        // Wallpaper behind home is opt-in: the window only shows it (and drops its solid
        // background) while the option is on, so the default never flashes the wallpaper.
        lifecycleScope.launch {
            combine(homeViewModel.theme, homeViewModel.look) { theme, look -> theme.palette.background.toArgb() to look.wallpaper }
                .distinctUntilChanged()
                .collect { (color, wallpaper) ->
                    applyWindow(color, wallpaper)
                    windowLook = color to wallpaper
                }
        }
        // Back on the home screen itself has nowhere to go; screens on top handle it first.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })
        setContent {
            val theme by homeViewModel.theme.collectAsStateWithLifecycle()
            UltiLauncherTheme(theme = theme, sans = fonts.sans, serif = fonts.serif) {
                val look by homeViewModel.look.collectAsStateWithLifecycle()
                val badges by homeViewModel.badges.collectAsStateWithLifecycle()
                val hapticsOn by homeViewModel.haptics.collectAsStateWithLifecycle()
                val haptics = rememberHaptics(LocalView.current, hapticsOn)
                val composeHaptics = remember(haptics) { haptics.asComposeFeedback() }
                CompositionLocalProvider(
                    LocalAppIconLoader provides iconLoader,
                    LocalHaptics provides haptics,
                    LocalHapticFeedback provides composeHaptics,
                    LocalLook provides look,
                    LocalAppBadges provides badges,
                ) {
                    HomeScreen(homeViewModel)
                }
            }
        }
    }

    private fun applyWindow(color: Int, wallpaper: Boolean) {
        if (wallpaper) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
            window.setBackgroundDrawable(ColorDrawable(color))
        }
    }

    /** Small synchronous cache of the window colour and wallpaper flag (DataStore is async). */
    private var windowLook: Pair<Int, Boolean>
        get() {
            val prefs = getSharedPreferences("window_look", MODE_PRIVATE)
            return prefs.getInt("color", getColor(R.color.background)) to prefs.getBoolean("wallpaper", false)
        }
        set(value) {
            getSharedPreferences("window_look", MODE_PRIVATE).edit()
                .putInt("color", value.first).putBoolean("wallpaper", value.second).apply()
        }

    /**
     * Normally the bars are hidden and an edge swipe shows them briefly. While "Hide Android's
     * navigation" is active, Shizuku empties the status bar and switches off home/recents, so the
     * bars stay shown (transparent and empty): an edge swipe then has nothing to pop in.
     */
    private fun applySystemBars(barEnabled: Boolean, guarded: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (guarded) {
            controller.show(WindowInsetsCompat.Type.systemBars())
            return
        }
        controller.hide(WindowInsetsCompat.Type.statusBars())
        if (barEnabled) controller.hide(WindowInsetsCompat.Type.navigationBars())
        else controller.show(WindowInsetsCompat.Type.navigationBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Dialogs, the keyboard and system panels can bring the bar back; hide it again.
        if (hasFocus) applySystemBars(shell.barEnabled.value, shell.systemUiState.value == GuardState.Active)
    }

    override fun onStart() {
        super.onStart()
        shell.onLauncherStarted()
    }

    override fun onStop() {
        // Leaving the launcher: Android's own navigation comes back unless our overlay replaces it.
        shell.onLauncherStopped()
        super.onStop()
    }

    override fun onResume() {
        super.onResume()
        shell.onLauncherResumed()
        // Ask for the fastest mode while visible; the panel/ROM still decides the real rate.
        RefreshRate.request(window, display)
    }

    override fun onPause() {
        shell.onLauncherPaused()
        // Give the choice back so the system can lower the rate when we are not in front.
        RefreshRate.clear(window)
        super.onPause()
    }

    /** Home pressed while the launcher is already in front: return to page 1. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        LauncherCommands.fromIntent(intent)?.let(LauncherCommands::post)
        if (intent.action == Intent.ACTION_MAIN && intent.hasCategory(Intent.CATEGORY_HOME)) {
            homeViewModel.onHomePressed()
        }
    }
}
