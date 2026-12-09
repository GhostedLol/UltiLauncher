package io.github.ghostedlol.ultilauncher.pc

import android.net.Uri
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Backs the PC link full view. Self-contained: needs nothing from the home screen. */
@HiltViewModel
class PcLinkViewModel @Inject constructor(
    private val repository: PcRepository,
    private val transfers: PcTransfers,
) : ViewModel() {

    val link: StateFlow<PcLinkState> = repository.state
    val pairing: StateFlow<PcPairing?> = repository.pairing

    private val _progress = MutableStateFlow<TransferProgress?>(null)

    /** Non-null while a file is moving. */
    val progress: StateFlow<TransferProgress?> = _progress.asStateFlow()

    private val _queued = MutableStateFlow<List<PcFile>?>(null)

    /** Files the PC has queued for this phone; null until first loaded. */
    val queued: StateFlow<List<PcFile>?> = _queued.asStateFlow()

    private val _pcClipboard = MutableStateFlow<String?>(null)
    val pcClipboard: StateFlow<String?> = _pcClipboard.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages

    private fun say(text: String) {
        _messages.tryEmit(text)
    }

    private fun Throwable.text() = message ?: "Something went wrong"

    fun setPolling(on: Boolean) = repository.setPolling(on)

    fun refresh() {
        viewModelScope.launch {
            repository.refresh()
            refreshQueue()
        }
    }

    fun refreshQueue() {
        if (repository.pairing.value == null) return
        viewModelScope.launch { transfers.queued().onSuccess { list -> _queued.value = list } }
    }

    fun pairFromQr(raw: String?) {
        val uri = raw?.let(PairUri::parse)
        if (uri == null) {
            say("That isn't an UltiLauncher pairing code")
            return
        }
        viewModelScope.launch {
            repository.pair(uri, Build.MODEL.ifBlank { "Android phone" })
                .onSuccess { say("Paired with ${it.name}") }
                .onFailure { say(it.text()) }
            refreshQueue()
        }
    }

    fun scanFailed(message: String) = say(message)

    fun unpair() {
        viewModelScope.launch {
            repository.unpair()
            _queued.value = null
            _pcClipboard.value = null
        }
    }

    fun sendClipboard(text: String?) {
        if (text.isNullOrEmpty()) {
            say("Your clipboard is empty")
            return
        }
        viewModelScope.launch {
            transfers.sendText(text).onSuccess { say("Clipboard sent to the PC") }.onFailure { say(it.text()) }
        }
    }

    /** Fetches the PC's clipboard; [onText] gets it so the UI can put it on the phone's clipboard. */
    fun fetchClipboard(onText: (String) -> Unit) {
        viewModelScope.launch {
            transfers.pcClipboard()
                .onSuccess { text ->
                    _pcClipboard.value = text
                    if (text.isEmpty()) say("The PC clipboard is empty") else onText(text)
                }
                .onFailure { say(it.text()) }
        }
    }

    fun upload(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            transfers.upload(uris) { p -> _progress.value = p }
                .onSuccess { say(if (it == 1) "Sent 1 file to the PC" else "Sent $it files to the PC") }
                .onFailure { say(it.text()) }
            _progress.value = null
        }
    }

    fun receive(file: PcFile) {
        viewModelScope.launch {
            transfers.receive(file) { p -> _progress.value = p }
                .onSuccess {
                    say("Saved ${file.name} to Downloads/UltiLauncher")
                    _queued.update { list -> list?.filterNot { it.id == file.id } }
                }
                .onFailure { say(it.text()) }
            _progress.value = null
        }
    }

    fun power(action: PowerAction) {
        val client = repository.client() ?: return
        viewModelScope.launch {
            runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { client.power(action) } }
                .onSuccess { say("${action.label} sent") }
                .onFailure { say(it.text()) }
            repository.refresh()
        }
    }

    fun wake() {
        viewModelScope.launch { say(repository.wake()) }
    }
}
