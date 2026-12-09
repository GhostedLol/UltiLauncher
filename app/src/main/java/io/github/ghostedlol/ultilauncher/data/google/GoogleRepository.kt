package io.github.ghostedlol.ultilauncher.data.google

import io.github.ghostedlol.ultilauncher.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Gmail unread + latest sender and recent Drive files for the signed-in Google account.
 * [refresh] is cheap to call often (resume, periodic): it skips the network if the data is fresh.
 */
@Singleton
class GoogleRepository @Inject constructor(
    private val auth: GoogleAuth,
    private val api: GoogleApi,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(GoogleState(if (auth.configured) GoogleStatus.SignedOut else GoogleStatus.NotConfigured))
    val state: StateFlow<GoogleState> = _state.asStateFlow()

    private val mutex = Mutex()
    private var lastSuccess = 0L

    init {
        refresh(force = true)
    }

    fun refresh(force: Boolean = false) {
        scope.launch { doRefresh(force) }
    }

    /** After the consent screen returned a token. */
    fun onAuthorized(token: String) {
        scope.launch { mutex.withLock { fetch(token) } }
    }

    fun onSignedIn() = refresh(force = true)

    suspend fun signOut() {
        auth.signOut()
        mutex.withLock {
            lastSuccess = 0
            _state.value = GoogleState(if (auth.configured) GoogleStatus.SignedOut else GoogleStatus.NotConfigured)
        }
    }

    private suspend fun doRefresh(force: Boolean) = mutex.withLock {
        if (!auth.configured) {
            _state.value = GoogleState(GoogleStatus.NotConfigured)
            return
        }
        val account = auth.load()
        if (account == null) {
            _state.value = GoogleState(GoogleStatus.SignedOut)
            return
        }
        val current = _state.value
        val fresh = current.status == GoogleStatus.Ready && System.currentTimeMillis() - lastSuccess < FRESH_MS
        if (!force && fresh && current.account == account) return
        if (current.status != GoogleStatus.Ready) _state.value = current.copy(status = GoogleStatus.Loading, account = account, error = null)
        when (val result = auth.authorize()) {
            is AuthorizeResult.Token -> fetch(result.accessToken)
            is AuthorizeResult.NeedsResolution -> _state.value = GoogleState(GoogleStatus.NeedsAuthorization, account)
            is AuthorizeResult.Failed -> _state.value = _state.value.copy(status = GoogleStatus.Error, account = account, error = result.message)
        }
    }

    private suspend fun fetch(token: String) {
        val account = auth.account.value ?: return
        val previous = _state.value
        var failure: Int? = null
        var failureText: String? = null
        val mail = runCatching { api.mail(token) }.onFailure { e ->
            failure = (e as? GoogleApiException)?.code
            failureText = e.message
        }.getOrNull()
        val files = runCatching { api.recentFiles(token) }.onFailure { e ->
            failure = failure ?: (e as? GoogleApiException)?.code
            failureText = failureText ?: e.message
        }.getOrNull()
        if (mail == null && files == null) {
            _state.value = previous.copy(status = GoogleStatus.Error, account = account, error = describe(failure, failureText))
            return
        }
        lastSuccess = System.currentTimeMillis()
        _state.value = GoogleState(
            status = GoogleStatus.Ready,
            account = account,
            mail = mail ?: previous.mail,
            files = files ?: previous.files,
            error = if (mail == null || files == null) describe(failure, failureText) else null,
        )
    }

    private fun describe(code: Int?, text: String?): String = when (code) {
        401 -> "Google rejected the sign-in. Disconnect and connect again."
        403 -> "Gmail or Drive access was refused. Check the APIs are enabled (docs/setup.md)."
        null -> "Couldn't reach Google. Check your connection."
        else -> text ?: "Google returned an error ($code)."
    }

    private companion object {
        const val FRESH_MS = 2 * 60_000L
    }
}
