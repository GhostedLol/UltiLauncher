package io.github.ghostedlol.ultilauncher.data.google

import android.accounts.Account
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetCredentialResponse
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import com.google.android.gms.tasks.Task
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.BuildConfig
import io.github.ghostedlol.ultilauncher.data.secrets.SecretKeys
import io.github.ghostedlol.ultilauncher.data.secrets.SecretStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface SignInResult {
    data class Success(val account: GoogleAccount) : SignInResult
    data object Cancelled : SignInResult
    data class Failed(val message: String) : SignInResult
}

sealed interface AuthorizeResult {
    data class Token(val accessToken: String) : AuthorizeResult

    /** Google needs to show its consent screen: launch [intent] and pass the result to [GoogleAuth.tokenFromIntent]. */
    data class NeedsResolution(val intent: PendingIntent) : AuthorizeResult
    data class Failed(val message: String) : AuthorizeResult
}

/**
 * Google account (Credential Manager "Sign in with Google") and API authorization
 * (AuthorizationClient). Only the account's email and display name are stored (in [SecretStore]);
 * access tokens are never persisted: AuthorizationClient hands back its own cached token silently.
 */
@Singleton
class GoogleAuth @Inject constructor(
    @ApplicationContext private val context: Context,
    private val secrets: SecretStore,
) {
    /** False when no Web client ID was built in; sign-in cannot work then. */
    val configured: Boolean get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    private val _account = MutableStateFlow<GoogleAccount?>(null)
    val account: StateFlow<GoogleAccount?> = _account.asStateFlow()

    private var loaded = false

    /** Loads the saved account once. */
    suspend fun load(): GoogleAccount? {
        if (!loaded) {
            loaded = true
            _account.value = secrets.get(SecretKeys.GOOGLE_ACCOUNT)?.let { json ->
                runCatching {
                    JSONObject(json).let { GoogleAccount(it.getString("email"), it.optString("name").takeIf { n -> n.isNotEmpty() }) }
                }.getOrNull()
            }
        }
        return _account.value
    }

    suspend fun signIn(activity: Activity): SignInResult {
        if (!configured) return SignInResult.Failed("Google sign-in isn't configured")
        return try {
            val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
            val request = GetCredentialRequest.Builder().addCredentialOption(option).build()
            val response: GetCredentialResponse = CredentialManager.create(activity).getCredential(activity, request)
            val credential = response.credential
            if (credential is CustomCredential && credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                val google = GoogleIdTokenCredential.createFrom(credential.data)
                val account = GoogleAccount(google.id, google.displayName)
                secrets.put(
                    SecretKeys.GOOGLE_ACCOUNT,
                    JSONObject().put("email", account.email).put("name", account.name.orEmpty()).toString(),
                )
                loaded = true
                _account.value = account
                SignInResult.Success(account)
            } else {
                SignInResult.Failed("Google returned an unexpected sign-in result")
            }
        } catch (_: GetCredentialCancellationException) {
            SignInResult.Cancelled
        } catch (_: NoCredentialException) {
            SignInResult.Failed("No Google account found on this phone. Add one in Settings → Passwords & accounts.")
        } catch (e: GetCredentialException) {
            SignInResult.Failed(e.message ?: "Google sign-in failed")
        } catch (e: Exception) {
            SignInResult.Failed(e.message ?: "Google sign-in failed")
        }
    }

    /** Silent when permission was already granted; otherwise [AuthorizeResult.NeedsResolution]. */
    suspend fun authorize(): AuthorizeResult {
        val account = load() ?: return AuthorizeResult.Failed("Not signed in")
        return try {
            val request = AuthorizationRequest.Builder()
                .setRequestedScopes(GOOGLE_SCOPES.map { Scope(it) })
                .setAccount(Account(account.email, "com.google"))
                .build()
            val result = Identity.getAuthorizationClient(context).authorize(request).await()
            val pending = result.pendingIntent
            val token = result.accessToken
            when {
                result.hasResolution() && pending != null -> AuthorizeResult.NeedsResolution(pending)
                token != null -> AuthorizeResult.Token(token)
                else -> AuthorizeResult.Failed("Google gave no access token")
            }
        } catch (e: Exception) {
            AuthorizeResult.Failed(e.message ?: "Authorization failed")
        }
    }

    /** Finishes the consent screen: the data from the launched [AuthorizeResult.NeedsResolution] intent. */
    fun tokenFromIntent(data: Intent?): String? = runCatching {
        Identity.getAuthorizationClient(context).getAuthorizationResultFromIntent(data).accessToken
    }.getOrNull()

    /** Forgets the account on this phone. (Revoke the app's access in your Google account settings.) */
    suspend fun signOut() {
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
        secrets.remove(SecretKeys.GOOGLE_ACCOUNT)
        loaded = true
        _account.value = null
    }
}

private suspend fun <T> Task<T>.await(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { cont.resume(it) }
    addOnFailureListener { cont.resumeWithException(it) }
    addOnCanceledListener { cont.cancel() }
}
