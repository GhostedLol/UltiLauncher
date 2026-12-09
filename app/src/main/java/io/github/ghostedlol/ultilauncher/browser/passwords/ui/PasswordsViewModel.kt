package io.github.ghostedlol.ultilauncher.browser.passwords.ui

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.browser.cookies.CookieImporter
import io.github.ghostedlol.ultilauncher.browser.cookies.CookieParseException
import io.github.ghostedlol.ultilauncher.browser.cookies.CookieParsers
import io.github.ghostedlol.ultilauncher.browser.passwords.ChromeCsv
import io.github.ghostedlol.ultilauncher.browser.passwords.PasswordVault
import io.github.ghostedlol.ultilauncher.browser.passwords.VaultEntry
import io.github.ghostedlol.ultilauncher.browser.passwords.VaultLockedException
import io.github.ghostedlol.ultilauncher.browser.passwords.VaultMerge
import io.github.ghostedlol.ultilauncher.browser.passwords.VaultUnavailableException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class PasswordsUiState(
    val locked: Boolean = true,
    val entries: List<VaultEntry> = emptyList(),
    val query: String = "",
    val message: String? = null,
    /** The vault key is gone or the device has no screen lock. */
    val unavailable: String? = null,
    val keyLost: Boolean = false,
    /** A source file the user may want to delete now that it has been imported (plaintext!). */
    val offerDelete: Uri? = null,
    val offerDeleteWhat: String = "",
    val busy: Boolean = false,
) {
    val visible: List<VaultEntry>
        get() = if (query.isBlank()) entries.sortedBy { it.title.lowercase() } else {
            val q = query.trim().lowercase()
            entries.filter { q in it.title.lowercase() || q in it.url.lowercase() || q in it.username.lowercase() }
                .sortedBy { it.title.lowercase() }
        }
}

@HiltViewModel
class PasswordsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val vault: PasswordVault,
    private val cookies: CookieImporter,
) : ViewModel() {

    private val _state = MutableStateFlow(PasswordsUiState())
    val state: StateFlow<PasswordsUiState> = _state.asStateFlow()

    private var lockJob: Job? = null

    fun deviceSecure() = vault.isDeviceSecure()

    fun setQuery(q: String) = _state.update { it.copy(query = q) }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    /** Called after a successful unlock prompt (or when the window is still open). */
    fun refresh() {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            try {
                val list = vault.load()
                _state.update { it.copy(locked = false, entries = list, busy = false, unavailable = null) }
                scheduleLock()
            } catch (_: VaultLockedException) {
                lock()
            } catch (e: VaultUnavailableException) {
                _state.update { it.copy(busy = false, unavailable = e.message, keyLost = e.keyLost) }
            }
        }
    }

    /** Drops the unlock window without touching what's on screen (before a fresh export prompt). */
    fun lockVaultOnly() = vault.lock()

    fun refreshIfUnlocked() {
        if (vault.isUnlocked) refresh()
    }

    fun lock() {
        lockJob?.cancel()
        vault.lock()
        _state.update { it.copy(locked = true, entries = emptyList(), busy = false) }
    }

    private fun scheduleLock() {
        lockJob?.cancel()
        lockJob = viewModelScope.launch {
            delay((PasswordVault.WINDOW_SECONDS - 5) * 1000L)
            lock()
        }
    }

    fun resetVault() {
        viewModelScope.launch {
            vault.reset()
            _state.update { PasswordsUiState(locked = true, message = "Vault reset") }
        }
    }

    private fun lockedMessage() = _state.update { it.copy(locked = true, entries = emptyList(), message = "Locked. Unlock and try again.") }

    fun save(entry: VaultEntry) = mutate("Saved") { list ->
        val now = System.currentTimeMillis()
        if (list.any { it.id == entry.id }) list.map { if (it.id == entry.id) entry.copy(updatedAt = now) else it }
        else list + entry.copy(createdAt = now, updatedAt = now)
    }

    fun delete(id: String) = mutate("Deleted") { list -> list.filterNot { it.id == id } }

    private fun mutate(done: String, change: (List<VaultEntry>) -> List<VaultEntry>) {
        viewModelScope.launch {
            try {
                val next = vault.update { current -> change(current).let { it to it } }
                _state.update { it.copy(entries = next, message = done) }
            } catch (_: VaultLockedException) {
                lockedMessage()
            } catch (e: VaultUnavailableException) {
                _state.update { it.copy(message = e.message) }
            }
        }
    }

    fun importCsv(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) }
                } ?: error("Could not open the file")
                val parsed = ChromeCsv.parse(text)
                if (parsed.entries.isEmpty()) {
                    _state.update { it.copy(busy = false, message = "No passwords found. Expected columns: name, url, username, password.") }
                    return@launch
                }
                val result = vault.update { current -> VaultMerge.merge(current, parsed.entries).let { it.entries to it } }
                _state.update {
                    it.copy(
                        busy = false,
                        entries = result.entries,
                        message = "Imported ${result.added} new, ${result.updated} updated, ${result.duplicates} already saved" +
                            if (parsed.skippedRows > 0) ", ${parsed.skippedRows} skipped" else "",
                        offerDelete = uri,
                        offerDeleteWhat = "password file",
                    )
                }
            } catch (_: VaultLockedException) {
                lockedMessage()
            } catch (e: VaultUnavailableException) {
                _state.update { it.copy(busy = false, message = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, message = "Import failed: ${e.javaClass.simpleName}") }
            }
        }
    }

    fun exportCsv(uri: Uri) {
        viewModelScope.launch {
            try {
                val list = vault.load()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(ChromeCsv.export(list).toByteArray(Charsets.UTF_8)) }
                        ?: error("Could not write the file")
                }
                _state.update { it.copy(message = "Exported ${list.size} passwords. The file is plain text: delete it when you're done.") }
            } catch (_: VaultLockedException) {
                lockedMessage()
            } catch (e: Exception) {
                _state.update { it.copy(message = "Export failed: ${e.javaClass.simpleName}") }
            }
        }
    }

    fun importCookies(uri: Uri) {
        viewModelScope.launch {
            _state.update { it.copy(busy = true) }
            try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.use { String(it.readBytes(), Charsets.UTF_8) }
                } ?: error("Could not open the file")
                val parsed = CookieParsers.parse(text)
                if (parsed.isEmpty()) {
                    _state.update { it.copy(busy = false, message = "No cookies found in that file.") }
                    return@launch
                }
                val r = cookies.import(parsed)
                _state.update {
                    it.copy(
                        busy = false,
                        message = "Imported ${r.imported} cookies" +
                            (if (r.expired > 0) ", ${r.expired} expired skipped" else "") +
                            (if (r.rejected > 0) ", ${r.rejected} rejected by WebView" else ""),
                        offerDelete = uri,
                        offerDeleteWhat = "cookie file",
                    )
                }
            } catch (e: CookieParseException) {
                _state.update { it.copy(busy = false, message = e.message) }
            } catch (e: Exception) {
                _state.update { it.copy(busy = false, message = "Import failed: ${e.javaClass.simpleName}") }
            }
        }
    }

    fun deleteSource(delete: Boolean) {
        val uri = _state.value.offerDelete
        _state.update { it.copy(offerDelete = null) }
        if (!delete || uri == null) return
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching { DocumentsContract.deleteDocument(context.contentResolver, uri) }.getOrDefault(false)
            }
            _state.update {
                it.copy(message = if (ok) "File deleted" else "Couldn't delete it from here. Delete it in your Files app.")
            }
        }
    }

    override fun onCleared() {
        vault.lock()
        super.onCleared()
    }
}
