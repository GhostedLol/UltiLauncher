package io.github.ghostedlol.ultilauncher.ui.authenticator

import android.security.keystore.UserNotAuthenticatedException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.ghostedlol.ultilauncher.data.authenticator.AuthenticatorStore
import io.github.ghostedlol.ultilauncher.data.authenticator.AuthenticatorUnreadable
import io.github.ghostedlol.ultilauncher.data.authenticator.OtpAccount
import io.github.ghostedlol.ultilauncher.data.authenticator.OtpImporter
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class AuthenticatorUiState(
    /** Secrets are decrypted in memory (only while the viewer is open and unlocked). */
    val unlocked: Boolean = false,
    val accounts: List<OtpAccount> = emptyList(),
    /** True when nothing has ever been saved, so there is nothing to unlock yet. */
    val empty: Boolean = true,
    val unreadable: Boolean = false,
    val message: String? = null,
)

@HiltViewModel
class AuthenticatorViewModel @Inject constructor(private val store: AuthenticatorStore) : ViewModel() {

    private val _state = MutableStateFlow(AuthenticatorUiState(empty = !store.hasData()))
    val state: StateFlow<AuthenticatorUiState> = _state.asStateFlow()

    private val _authRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Emits when the Keystore wants a fresh biometric / screen-lock check before it will decrypt or encrypt. */
    val authRequests: SharedFlow<Unit> = _authRequests

    private var pending: (suspend () -> Unit)? = null

    /** Runs [op]; if the key needs authentication, asks the UI to prompt and re-runs [op] afterwards. */
    private fun run(op: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                op()
            } catch (_: UserNotAuthenticatedException) {
                pending = op
                _authRequests.emit(Unit)
            } catch (_: AuthenticatorUnreadable) {
                _state.value = _state.value.copy(unreadable = true, unlocked = false, accounts = emptyList())
            } catch (_: Exception) {
                _state.value = _state.value.copy(message = "Couldn't save. Try again.")
            }
        }
    }

    /** Decrypts the saved accounts (prompting first if needed). */
    fun unlock() = run { ensureLoaded() }

    fun authenticated() {
        val op = pending ?: return
        pending = null
        run(op)
    }

    fun authenticationFailed(message: String?) {
        pending = null
        if (message != null) _state.value = _state.value.copy(message = message)
    }

    /** Forgets the decrypted secrets (screen closed, app backgrounded). */
    fun lock() {
        pending = null
        _state.value = AuthenticatorUiState(empty = !store.hasData(), unreadable = _state.value.unreadable)
    }

    fun messageShown() {
        _state.value = _state.value.copy(message = null)
    }

    /** Handles the text of a scanned QR code. */
    fun importScanned(text: String) {
        val parsed = OtpImporter.parse(text)
        if (parsed == null || (parsed.accounts.isEmpty() && parsed.skipped == 0)) {
            _state.value = _state.value.copy(message = "That isn't an authenticator QR code")
            return
        }
        run {
            ensureLoaded()
            val existing = _state.value.accounts
            val known = existing.mapTo(HashSet()) { it.identity }
            val fresh = parsed.accounts.filter { known.add(it.identity) }
            if (fresh.isNotEmpty()) {
                val merged = existing + fresh
                store.save(merged)
                _state.value = _state.value.copy(accounts = merged, empty = false)
            }
            val note = buildString {
                append(
                    when {
                        fresh.isNotEmpty() -> "Added ${fresh.size} account${if (fresh.size == 1) "" else "s"}"
                        parsed.accounts.isNotEmpty() -> "Already imported"
                        else -> "Nothing could be imported"
                    },
                )
                if (parsed.skipped > 0) append(" (${parsed.skipped} unsupported)")
                if (parsed.hasMoreBatches) append(". Scan the next code (${parsed.batchIndex + 2} of ${parsed.batchSize})")
            }
            _state.value = _state.value.copy(message = note)
        }
    }

    fun remove(account: OtpAccount) = run {
        ensureLoaded()
        val rest = _state.value.accounts.filterNot { it.identity == account.identity }
        store.save(rest)
        _state.value = _state.value.copy(accounts = rest, empty = rest.isEmpty())
    }

    /** HOTP: moves to the next counter value and saves it. */
    fun nextCounter(account: OtpAccount) = run {
        ensureLoaded()
        val updated = _state.value.accounts.map { if (it.identity == account.identity) it.withCounter(it.counter + 1) else it }
        store.save(updated)
        _state.value = _state.value.copy(accounts = updated)
    }

    /** Deletes everything when the key can no longer decrypt the file. */
    fun reset() {
        store.reset()
        _state.value = AuthenticatorUiState(empty = true, message = "Authenticator data cleared")
    }

    private suspend fun ensureLoaded() {
        if (_state.value.unlocked) return
        val accounts = store.load()
        _state.value = _state.value.copy(unlocked = true, accounts = accounts, empty = accounts.isEmpty(), unreadable = false)
    }
}
