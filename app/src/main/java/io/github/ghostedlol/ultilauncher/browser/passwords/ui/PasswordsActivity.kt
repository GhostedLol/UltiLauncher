package io.github.ghostedlol.ultilauncher.browser.passwords.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.view.autofill.AutofillManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.viewModels
import dagger.hilt.android.AndroidEntryPoint
import io.github.ghostedlol.ultilauncher.browser.passwords.BiometricUnlock
import io.github.ghostedlol.ultilauncher.data.settings.SettingsRepository
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherFonts
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherThemeChoice
import io.github.ghostedlol.ultilauncher.ui.theme.UltiLauncherTheme
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Passwords and cookie import. Hosts both screens; it is also the autofill service's settings
 * activity. FragmentActivity because BiometricPrompt needs one.
 */
@AndroidEntryPoint
class PasswordsActivity : FragmentActivity() {

    @Inject lateinit var fonts: LauncherFonts

    @Inject lateinit var settings: SettingsRepository

    @Inject lateinit var unlock: BiometricUnlock

    private val viewModel: PasswordsViewModel by viewModels()

    /** True while a file picker is in front, so leaving for it doesn't lock the vault. */
    private var external = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Keep secrets out of screenshots and the recents thumbnail.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val start = if (intent.getStringExtra(EXTRA_SCREEN) == SCREEN_COOKIES) Screen.Cookies else Screen.Passwords
        setContent {
            val theme by settings.theme.collectAsStateWithLifecycle(LauncherThemeChoice.Default)
            val state by viewModel.state.collectAsStateWithLifecycle()
            var screen by rememberSaveable { mutableStateOf(start) }
            val scope = rememberCoroutineScope()

            val pickCsv = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { external = false; it?.let(viewModel::importCsv) }
            val pickCookies = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { external = false; it?.let(viewModel::importCookies) }
            val createCsv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { external = false; it?.let(viewModel::exportCsv) }

            val actions = PasswordsActions(
                unlock = {
                    scope.launch {
                        if (unlock.unlock(this@PasswordsActivity)) viewModel.refresh()
                    }
                },
                pickCsv = { external = true; pickCsv.launch(arrayOf("text/*", "application/vnd.ms-excel", "application/octet-stream")) },
                pickCookies = { external = true; pickCookies.launch(arrayOf("text/*", "application/json", "application/octet-stream")) },
                exportCsv = {
                    // Always a fresh prompt for the plaintext export.
                    scope.launch {
                        viewModel.lockVaultOnly()
                        if (unlock.unlock(this@PasswordsActivity, "Export passwords", "Writes a plain-text file")) {
                            viewModel.refresh()
                            external = true
                            createCsv.launch("ultilauncher-passwords.csv")
                        }
                    }
                },
                autofillEnabled = { autofillEnabled(this@PasswordsActivity) },
                setAutofill = {
                    startActivity(
                        Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE, Uri.parse("package:$packageName")),
                    )
                },
                back = { if (screen == Screen.Cookies && start == Screen.Passwords) screen = Screen.Passwords else finish() },
                openCookies = { screen = Screen.Cookies },
            )
            BackHandler { actions.back() }
            UltiLauncherTheme(theme = theme, sans = fonts.sans, serif = fonts.serif) {
                when (screen) {
                    Screen.Passwords -> PasswordsScreen(state, viewModel, actions, deviceSecure = viewModel.deviceSecure())
                    Screen.Cookies -> CookieImportScreen(state, viewModel, actions)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        // Window may still be open when coming back quickly; otherwise the screen stays locked.
        viewModel.refreshIfUnlocked()
    }

    override fun onStop() {
        // Leaving the screen (not a rotation) locks the vault.
        if (!isChangingConfigurations && !external) viewModel.lock()
        super.onStop()
    }

    enum class Screen { Passwords, Cookies }

    companion object {
        const val EXTRA_SCREEN = "screen"
        const val SCREEN_COOKIES = "cookies"

        fun passwordsIntent(context: Context) = Intent(context, PasswordsActivity::class.java)

        fun cookiesIntent(context: Context) = passwordsIntent(context).putExtra(EXTRA_SCREEN, SCREEN_COOKIES)

        fun autofillEnabled(context: Context): Boolean =
            context.getSystemService(AutofillManager::class.java)?.hasEnabledAutofillServices() == true
    }
}

class PasswordsActions(
    val unlock: () -> Unit,
    val pickCsv: () -> Unit,
    val pickCookies: () -> Unit,
    val exportCsv: () -> Unit,
    val autofillEnabled: () -> Boolean,
    val setAutofill: () -> Unit,
    val back: () -> Unit,
    val openCookies: () -> Unit,
)
