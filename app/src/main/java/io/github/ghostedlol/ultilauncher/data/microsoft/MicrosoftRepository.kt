package io.github.ghostedlol.ultilauncher.data.microsoft

import android.app.Activity
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/** Microsoft account state plus Outlook unread count and next Teams meeting. */
@Singleton
class MicrosoftRepository @Inject constructor(
    private val auth: MicrosoftAuth,
    private val graph: GraphClient,
) {
    private val _state = MutableStateFlow<MicrosoftState>(
        if (auth.isConfigured) MicrosoftState.SignedOut else MicrosoftState.NotConfigured,
    )
    val state: StateFlow<MicrosoftState> = _state.asStateFlow()

    val setupInfo: MicrosoftSetupInfo get() = auth.setupInfo

    private val mutex = Mutex()
    private var lastRefresh = 0L

    /** Signed-in account name for the options row, null when signed out. */
    val accountName: String?
        get() = when (val s = _state.value) {
            is MicrosoftState.Ready -> s.account
            is MicrosoftState.Loading -> s.account.ifEmpty { null }
            else -> null
        }

    /**
     * Reloads unread count and next meeting using a silent token. Called on resume, so it skips
     * the work when the last refresh was under a minute ago unless [force]d.
     */
    suspend fun refresh(force: Boolean = false) {
        if (!auth.isConfigured) return
        mutex.withLock {
            val now = System.currentTimeMillis()
            if (!force && now - lastRefresh < MIN_INTERVAL_MS) return
            val account = auth.currentAccount()
            if (account == null) {
                _state.value = MicrosoftState.SignedOut
                return
            }
            if (_state.value !is MicrosoftState.Ready) _state.value = MicrosoftState.Loading(account.username)
            when (val token = auth.silentToken()) {
                is TokenResult.Token -> load(token)
                TokenResult.SignInRequired -> _state.value = MicrosoftState.SignedOut
                is TokenResult.Failed -> keepOrFail(account.username)
            }
            lastRefresh = System.currentTimeMillis()
        }
    }

    private suspend fun load(token: TokenResult.Token) {
        val (unread, meeting) = coroutineScope {
            val u = async { graph.unreadCount(token.accessToken) }
            val m = async { graph.nextMeeting(token.accessToken) }
            u.await() to m.await()
        }
        _state.value = MicrosoftState.Ready(
            account = token.account,
            unread = unread,
            meeting = meeting.getOrNull(),
            failed = unread == null && meeting.isFailure,
        )
    }

    private fun keepOrFail(account: String) {
        val current = _state.value
        _state.value = if (current is MicrosoftState.Ready) current.copy(failed = true) else MicrosoftState.Ready(account, null, null, failed = true)
    }

    /** Interactive sign-in from a user tap. Returns a message to show, or null on success. */
    suspend fun connect(activity: Activity): String? {
        if (!auth.isConfigured) return "Microsoft sign-in isn't configured. See Launcher options."
        return when (val result = auth.signIn(activity)) {
            is TokenResult.Token -> {
                _state.value = MicrosoftState.Loading(result.account)
                refresh(force = true)
                null
            }
            TokenResult.SignInRequired -> null // cancelled
            is TokenResult.Failed -> "Microsoft sign-in failed: ${result.message}"
        }
    }

    suspend fun disconnect() {
        auth.signOut()
        lastRefresh = 0L
        _state.value = if (auth.isConfigured) MicrosoftState.SignedOut else MicrosoftState.NotConfigured
    }

    private companion object {
        const val MIN_INTERVAL_MS = 60_000L
    }
}
