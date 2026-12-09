package io.github.ghostedlol.ultilauncher.data.microsoft

import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import com.microsoft.identity.client.AcquireTokenSilentParameters
import com.microsoft.identity.client.AuthenticationCallback
import com.microsoft.identity.client.IAccount
import com.microsoft.identity.client.IAuthenticationResult
import com.microsoft.identity.client.IPublicClientApplication
import com.microsoft.identity.client.ISingleAccountPublicClientApplication
import com.microsoft.identity.client.PublicClientApplication
import com.microsoft.identity.client.SignInParameters
import com.microsoft.identity.client.exception.MsalException
import com.microsoft.identity.client.exception.MsalUiRequiredException
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** Why a token couldn't be had. */
sealed interface TokenResult {
    data class Token(val accessToken: String, val account: String) : TokenResult

    /** Nobody is signed in, or the user must sign in again (interactive). */
    data object SignInRequired : TokenResult

    data class Failed(val message: String) : TokenResult
}

/**
 * Single-account MSAL wrapper. The client ID comes from the build (`MS_CLIENT_ID`); the redirect
 * URI is derived at runtime from this install's signing certificate, so debug, preview and
 * release builds each work once their hash is registered in Azure.
 */
@Singleton
class MicrosoftAuth @Inject constructor(@ApplicationContext private val context: Context) {

    val isConfigured: Boolean get() = BuildConfig.MS_CLIENT_ID.isNotEmpty()

    val setupInfo: MicrosoftSetupInfo by lazy {
        val hash = signatureHash()
        MicrosoftSetupInfo(
            packageName = context.packageName,
            signatureHash = hash,
            redirectUri = hash?.let { MicrosoftConfig.redirectUri(context.packageName, it) },
            clientIdPresent = isConfigured,
        )
    }

    private val mutex = Mutex()
    private var app: ISingleAccountPublicClientApplication? = null

    @Suppress("DEPRECATION")
    private fun signatureHash(): String? = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val signer = info.signingInfo?.apkContentsSigners?.firstOrNull() ?: return null
        MicrosoftConfig.signatureHash(signer.toByteArray())
    }.getOrNull()

    private suspend fun client(): ISingleAccountPublicClientApplication = mutex.withLock {
        app?.let { return it }
        val redirect = setupInfo.redirectUri ?: error("signing certificate unavailable")
        val file = File(context.noBackupFilesDir, "msal_config.json")
        withContext(Dispatchers.IO) { file.writeText(MicrosoftConfig.json(BuildConfig.MS_CLIENT_ID, redirect)) }
        suspendCancellableCoroutine { cont ->
            PublicClientApplication.createSingleAccountPublicClientApplication(
                context,
                file,
                object : IPublicClientApplication.ISingleAccountApplicationCreatedListener {
                    override fun onCreated(application: ISingleAccountPublicClientApplication) {
                        app = application
                        cont.resume(application)
                    }

                    override fun onError(exception: MsalException) {
                        if (cont.isActive) cont.resumeWith(Result.failure(exception))
                    }
                },
            )
        }
    }

    /** The signed-in account's sign-in name (email), or null. */
    suspend fun currentAccount(): IAccount? = withContext(Dispatchers.IO) {
        runCatching { client().currentAccount?.currentAccount }.getOrNull()
    }

    /** Silent token for Graph; never shows UI. */
    suspend fun silentToken(): TokenResult = withContext(Dispatchers.IO) {
        try {
            val c = client()
            val account = c.currentAccount?.currentAccount ?: return@withContext TokenResult.SignInRequired
            val result = c.acquireTokenSilent(
                AcquireTokenSilentParameters.Builder()
                    .withScopes(MicrosoftConfig.SCOPES)
                    .forAccount(account)
                    .fromAuthority(account.authority)
                    .build(),
            )
            TokenResult.Token(result.accessToken, account.username)
        } catch (_: MsalUiRequiredException) {
            TokenResult.SignInRequired
        } catch (e: Exception) {
            TokenResult.Failed(e.message ?: "Microsoft sign-in failed")
        }
    }

    /** Interactive sign-in in a Custom Tab. Only call from a user tap. */
    suspend fun signIn(activity: Activity): TokenResult {
        val c = try {
            client()
        } catch (e: Exception) {
            return TokenResult.Failed(e.message ?: "Microsoft sign-in failed")
        }
        return suspendCancellableCoroutine { cont ->
            c.signIn(
                SignInParameters.builder()
                    .withActivity(activity)
                    .withScopes(MicrosoftConfig.SCOPES)
                    .withCallback(
                        object : AuthenticationCallback {
                            override fun onSuccess(result: IAuthenticationResult) {
                                cont.resume(TokenResult.Token(result.accessToken, result.account.username))
                            }

                            override fun onError(exception: MsalException) {
                                cont.resume(TokenResult.Failed(exception.message ?: "Microsoft sign-in failed"))
                            }

                            override fun onCancel() {
                                cont.resume(TokenResult.SignInRequired)
                            }
                        },
                    )
                    .build(),
            )
        }
    }

    suspend fun signOut() {
        runCatching {
            val c = client()
            suspendCancellableCoroutine { cont ->
                c.signOut(
                    object : ISingleAccountPublicClientApplication.SignOutCallback {
                        override fun onSignOut() = cont.resume(Unit)
                        override fun onError(exception: MsalException) = cont.resume(Unit)
                    },
                )
            }
        }
    }
}
