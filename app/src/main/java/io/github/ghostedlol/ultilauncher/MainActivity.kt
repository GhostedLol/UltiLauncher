package io.github.ghostedlol.ultilauncher

import android.content.Intent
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
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import dagger.hilt.android.AndroidEntryPoint
import io.github.ghostedlol.ultilauncher.data.apps.AppIconLoader
import io.github.ghostedlol.ultilauncher.quicksettings.LauncherCommands
import io.github.ghostedlol.ultilauncher.ui.components.LocalAppIconLoader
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
        LauncherCommands.fromIntent(intent)?.let(LauncherCommands::post)
        // The header draws its own clock and the top edge opens the quick panel,
        // so the status bar stays hidden; a swipe from the top edge still reveals it.
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.statusBars())
        }
        // The launcher draws its own bottom tab bar, so the system navigation bar is hidden on
        // this window (a swipe from the edge reveals it briefly). Safe mode turns this off.
        // This only affects this window: other apps keep Android's navigation.
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                shell.barEnabled.collect { applyNavigationBar(it) }
            }
        }
        // Back on the home screen itself has nowhere to go; screens on top handle it first.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = Unit
        })
        setContent {
            val theme by homeViewModel.theme.collectAsStateWithLifecycle()
            UltiLauncherTheme(theme = theme, sans = fonts.sans, serif = fonts.serif) {
                CompositionLocalProvider(LocalAppIconLoader provides iconLoader) {
                    HomeScreen(homeViewModel)
                }
            }
        }
    }

    private fun applyNavigationBar(hidden: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (hidden) controller.hide(WindowInsetsCompat.Type.navigationBars())
        else controller.show(WindowInsetsCompat.Type.navigationBars())
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        // Dialogs, the keyboard and system panels can bring the bar back; hide it again.
        if (hasFocus) applyNavigationBar(shell.barEnabled.value)
    }

    override fun onResume() {
        super.onResume()
        shell.onLauncherResumed()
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
