package io.github.ghostedlol.ultilauncher.browser.passwords.ui

import android.widget.Toast
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import io.github.ghostedlol.ultilauncher.ui.components.AccentPill

/** "Import cookies": the workable alternative to reading Chrome's cookie jar, which Android doesn't allow. */
@Composable
fun CookieImportScreen(state: PasswordsUiState, vm: PasswordsViewModel, actions: PasswordsActions) {
    val context = LocalContext.current
    LaunchedEffect(state.message) {
        state.message?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            vm.consumeMessage()
        }
    }
    ScreenFrame("Import cookies", actions.back) {
        Note(
            "Chrome on Android keeps its cookies private: no other app can read them, and without root there is no way " +
                "to sync them. What works is a cookie export file from a desktop browser.",
        )
        Spacer12()
        Note(
            "On a computer, use an \"Export cookies\" extension (Netscape cookies.txt or JSON) while signed in, " +
                "copy the file to this phone, then pick it here. The cookies go into the launcher's browser only.",
        )
        Spacer12()
        Note(
            "The file contains live session cookies: anyone who has it can use your logged-in sessions. " +
                "Delete it after importing. The launcher offers to do it for you.",
        )
        Spacer12()
        Note("Google sign-in blocks embedded browsers, so cookies imported for google.com may still be rejected.")
        Spacer12()
        AccentPill(if (state.busy) "Importing" else "Choose cookie file", actions.pickCookies)
    }
    state.offerDelete?.let {
        ConfirmDialog(
            title = "Delete the ${state.offerDeleteWhat}?",
            text = "It holds live session cookies in plain text. Deleting it is strongly recommended.",
            action = "Delete file",
            dismissLabel = "Keep",
            onConfirm = { vm.deleteSource(true) },
            onDismiss = { vm.deleteSource(false) },
        )
    }
}
