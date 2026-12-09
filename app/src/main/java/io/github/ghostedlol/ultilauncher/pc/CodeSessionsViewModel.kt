package io.github.ghostedlol.ultilauncher.pc

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The Code sessions screen: a list, and a live output view for one session (long-polling the PC). */
@HiltViewModel
class CodeSessionsViewModel @Inject constructor(
    private val repository: CodeRepository,
    private val pc: PcRepository,
) : ViewModel() {

    val link: StateFlow<PcLinkState> = pc.state
    val capabilities: StateFlow<Set<String>> = pc.capabilities
    val tile: StateFlow<CodeTileState> = repository.tile

    private val _selected = MutableStateFlow<CodeSession?>(null)
    val selected: StateFlow<CodeSession?> = _selected.asStateFlow()

    private val _output = MutableStateFlow<List<OutputLine>>(emptyList())
    val output: StateFlow<List<OutputLine>> = _output.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    private var listJob: Job? = null
    private var outputJob: Job? = null

    /** Poll the session list while the screen is visible. */
    fun startListPolling() {
        pc.setPolling(true)
        listJob?.cancel()
        listJob = viewModelScope.launch {
            while (isActive) {
                repository.sessions()
                delay(LIST_POLL_MS)
            }
        }
    }

    fun stopPolling() {
        pc.setPolling(false)
        listJob?.cancel()
        outputJob?.cancel()
    }

    fun open(session: CodeSession) {
        _selected.value = session
        _output.value = emptyList()
        outputJob?.cancel()
        outputJob = viewModelScope.launch {
            var after = 0
            var failures = 0
            while (isActive) {
                val result = repository.events(session.id, after, WAIT_SECONDS)
                val page = result.getOrNull()
                if (page == null) {
                    if (++failures >= MAX_FAILURES) {
                        _messages.tryEmit(result.exceptionOrNull()?.message ?: "Lost the connection to the PC")
                        return@launch
                    }
                    delay(2_000)
                    continue
                }
                failures = 0
                after = page.next
                if (page.events.isNotEmpty()) {
                    _output.value = (_output.value + page.events.flatMap { CodeOutput.parse(it.text) }).takeLast(MAX_OUTPUT_LINES)
                }
                _selected.value = _selected.value?.copy(status = page.status, exitCode = page.exitCode)
                if (page.finished) {
                    repository.sessions()
                    return@launch
                }
            }
        }
    }

    fun close() {
        outputJob?.cancel()
        _selected.value = null
        _output.value = emptyList()
    }

    fun stop(session: CodeSession) {
        viewModelScope.launch {
            repository.stop(session.id).onFailure { _messages.tryEmit(it.message ?: "Couldn't stop the session") }
        }
    }

    fun start(task: String, folder: String, model: CodeModel) {
        viewModelScope.launch {
            repository.start(task, folder, model.model)
                .onSuccess { open(it) }
                .onFailure { _messages.tryEmit(it.message ?: "Couldn't start the session") }
        }
    }

    override fun onCleared() {
        pc.setPolling(false)
    }

    private companion object {
        const val LIST_POLL_MS = 4_000L
        const val WAIT_SECONDS = 20
        const val MAX_FAILURES = 3
        const val MAX_OUTPUT_LINES = 1500
    }
}
