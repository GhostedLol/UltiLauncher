package io.github.ghostedlol.ultilauncher.ui.google

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.ghostedlol.ultilauncher.data.google.AuthorizeResult
import io.github.ghostedlol.ultilauncher.data.google.GoogleAuth
import io.github.ghostedlol.ultilauncher.data.google.GoogleRepository
import io.github.ghostedlol.ultilauncher.data.google.SignInResult
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GoogleViewModel @Inject constructor(val auth: GoogleAuth, val repository: GoogleRepository) : ViewModel()

/** What the UI can ask of Google: [connect] signs in if needed, then asks for Gmail/Drive access; [disconnect] forgets the account. */
class GoogleController(val connect: () -> Unit, val disconnect: () -> Unit)

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/** Handles Credential Manager sign-in and the AuthorizationClient consent screen (a PendingIntent resolved via ActivityResult). */
@Composable
fun rememberGoogleController(onMessage: (String) -> Unit, viewModel: GoogleViewModel = hiltViewModel()): GoogleController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val message = rememberUpdatedState(onMessage)

    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        val token = if (result.resultCode == Activity.RESULT_OK) viewModel.auth.tokenFromIntent(result.data) else null
        if (token != null) viewModel.repository.onAuthorized(token) else message.value("Google access wasn't granted")
        viewModel.repository.refresh(force = true)
    }

    return remember(viewModel) {
        GoogleController(
            connect = {
                scope.launch {
                    val auth = viewModel.auth
                    if (!auth.configured) {
                        message.value("Google sign-in isn't configured. See docs/setup.md.")
                        return@launch
                    }
                    if (auth.load() == null) {
                        val activity = context.findActivity() ?: return@launch
                        when (val result = auth.signIn(activity)) {
                            is SignInResult.Success -> viewModel.repository.onSignedIn()
                            SignInResult.Cancelled -> return@launch
                            is SignInResult.Failed -> {
                                message.value(result.message)
                                return@launch
                            }
                        }
                    }
                    when (val result = auth.authorize()) {
                        is AuthorizeResult.Token -> viewModel.repository.onAuthorized(result.accessToken)
                        is AuthorizeResult.NeedsResolution -> consent.launch(IntentSenderRequest.Builder(result.intent).build())
                        is AuthorizeResult.Failed -> message.value(result.message)
                    }
                }
            },
            disconnect = {
                scope.launch {
                    viewModel.repository.signOut()
                    message.value("Google account disconnected from this phone")
                }
            },
        )
    }
}
