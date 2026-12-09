package io.github.ghostedlol.ultilauncher.data.claude

import android.net.Uri
import io.github.ghostedlol.ultilauncher.data.secrets.SecretKeys
import io.github.ghostedlol.ultilauncher.data.secrets.SecretStore
import io.github.ghostedlol.ultilauncher.di.ApplicationScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** The chat on screen. [chat] is null until one is started. */
data class ChatState(
    val chat: Chat? = null,
    val streaming: Boolean = false,
    /** True while the model is thinking and has not started answering. */
    val thinking: Boolean = false,
    val error: String? = null,
    val errorKind: ClaudeErrorKind? = null,
    /** Attachments chosen for the next message. */
    val pending: List<AttachmentRef> = emptyList(),
)

/**
 * Owns the live conversation so a reply keeps streaming when the Claude view is closed,
 * and saves every chat through [ChatStore].
 */
@Singleton
class ClaudeEngine @Inject constructor(
    private val client: ClaudeClient,
    private val store: ChatStore,
    private val secrets: SecretStore,
    private val settings: ClaudeSettings,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(ChatState())
    val state: StateFlow<ChatState> = _state.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)

    /** One-off notices for a toast (rejected attachments and so on). */
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    private val keyLoaded = MutableStateFlow(false)

    /** Null until the secret store has been read. */
    val hasKey: StateFlow<Boolean?> = combine(secrets.keys, keyLoaded) { keys, loaded ->
        if (loaded) SecretKeys.ANTHROPIC_API_KEY in keys else null
    }.stateIn(scope, SharingStarted.Eagerly, null)

    val model: StateFlow<ClaudeModel> = settings.model.stateIn(scope, SharingStarted.Eagerly, ClaudeModel.Default)
    val effort: StateFlow<ClaudeEffort> = settings.effort.stateIn(scope, SharingStarted.Eagerly, ClaudeEffort.Default)

    val chats get() = store.chats
    val projects get() = store.projects

    private var job: Job? = null

    init {
        scope.launch {
            secrets.has(SecretKeys.ANTHROPIC_API_KEY)
            keyLoaded.value = true
            store.load()
        }
    }

    // Chats

    /** Starts an empty chat (not saved until the first message). Optionally inside a project. */
    fun newChat(projectId: String? = null) {
        if (_state.value.streaming) stop()
        _state.value = ChatState(chat = blankChat(projectId))
    }

    /** Makes sure the current chat is an empty one (so a composer can collect attachments) in [projectId]. */
    fun ensureBlank(projectId: String?) {
        val c = _state.value.chat
        if (c == null || c.messages.isNotEmpty()) newChat(projectId)
        else if (c.projectId != projectId) _state.update { it.copy(chat = c.copy(projectId = projectId)) }
    }

    /** New chat that sends [prompt] straight away. */
    fun ask(prompt: String, projectId: String? = null) {
        newChat(projectId)
        if (prompt.isNotBlank()) send(prompt)
    }

    fun open(id: String) {
        scope.launch {
            val chat = store.chat(id) ?: return@launch
            if (_state.value.streaming) stop()
            _state.value = ChatState(chat = chat)
        }
    }

    fun deleteChat(id: String) {
        scope.launch {
            if (_state.value.chat?.id == id) {
                stop()
                _state.value = ChatState()
            }
            store.deleteChat(id)
        }
    }

    fun setModelAndEffort(model: ClaudeModel, effort: ClaudeEffort) {
        scope.launch {
            settings.setModel(model)
            settings.setEffort(effort)
        }
        _state.update { s -> s.copy(chat = s.chat?.copy(model = model, effort = effort)) }
    }

    /** Sends [text] (plus any pending attachments) and streams the answer. */
    fun send(text: String) {
        val current = _state.value
        if (current.streaming) return
        val chat = current.chat ?: blankChat(null)
        val body = text.trim()
        if (body.isEmpty() && current.pending.isEmpty()) return
        val user = ChatMessage(store.newId(), "user", body, current.pending)
        val title = chat.title.ifBlank { (body.ifBlank { current.pending.first().name }).replace('\n', ' ').take(48) }
        val withUser = chat.copy(title = title, updatedAt = now(), messages = chat.messages + user)
        _state.value = ChatState(chat = withUser)
        run(withUser)
    }

    /** Re-sends the last user message after a failure or a stop. */
    fun retry() {
        val s = _state.value
        val chat = s.chat ?: return
        if (s.streaming) return
        val trimmed = chat.messages.dropLastWhile { !it.isUser }
        if (trimmed.isEmpty()) return
        val c = chat.copy(messages = trimmed)
        _state.value = ChatState(chat = c)
        run(c)
    }

    fun stop() {
        job?.cancel()
    }

    // Attachments

    fun attach(uri: Uri) {
        val chatId = _state.value.chat?.id ?: blankChat(null).also { c -> _state.update { it.copy(chat = c) } }.id
        scope.launch {
            store.import(uri, chatId, project = false, allowText = false)
                .onSuccess { ref -> _state.update { it.copy(pending = it.pending + ref) } }
                .onFailure { _messages.tryEmit(it.message ?: "Couldn't attach that file.") }
        }
    }

    fun removePending(ref: AttachmentRef) {
        _state.update { it.copy(pending = it.pending - ref) }
        store.delete(ref)
    }

    // Projects

    fun createProject(name: String, onCreated: (Project) -> Unit = {}) {
        scope.launch {
            val p = Project(store.newId(), name.trim().ifBlank { "Untitled project" }, "", now(), now())
            store.save(p)
            onCreated(p)
        }
    }

    fun saveProject(project: Project) {
        scope.launch { store.save(project.copy(updatedAt = now())) }
    }

    fun deleteProject(id: String) {
        scope.launch { store.deleteProject(id) }
    }

    fun pinFile(project: Project, uri: Uri) {
        scope.launch {
            store.import(uri, project.id, project = true, allowText = true)
                .onSuccess { ref ->
                    val latest = store.project(project.id) ?: project
                    store.save(latest.copy(files = latest.files + ref, updatedAt = now()))
                }
                .onFailure { _messages.tryEmit(it.message ?: "Couldn't pin that file.") }
        }
    }

    fun unpinFile(project: Project, ref: AttachmentRef) {
        scope.launch {
            val latest = store.project(project.id) ?: project
            store.save(latest.copy(files = latest.files.filterNot { it.path == ref.path }, updatedAt = now()))
            store.delete(ref)
        }
    }

    // API key

    suspend fun maskedKey(): String? = secrets.get(SecretKeys.ANTHROPIC_API_KEY)?.let { key ->
        "sk-ant-…" + key.takeLast(4)
    }

    suspend fun saveKey(key: String) = secrets.put(SecretKeys.ANTHROPIC_API_KEY, key.trim())

    suspend fun removeKey() = secrets.remove(SecretKeys.ANTHROPIC_API_KEY)

    suspend fun testKey(key: String): ClaudeException? = client.testKey(key)

    // Internals

    private fun blankChat(projectId: String?) = Chat(
        id = store.newId(),
        title = "",
        projectId = projectId,
        model = model.value,
        effort = effort.value,
        createdAt = now(),
        updatedAt = now(),
        messages = emptyList(),
    )

    private fun now() = System.currentTimeMillis()

    /** [chat] ends with the user message to answer. */
    private fun run(chat: Chat) {
        job = scope.launch {
            val placeholder = ChatMessage(store.newId(), "assistant", "")
            _state.update { it.copy(chat = chat.copy(messages = chat.messages + placeholder), streaming = true, thinking = true, error = null, errorKind = null) }
            store.save(chat) // The question survives even if the app is killed mid-answer.
            val text = StringBuilder()
            var stop: String? = null
            var error: ClaudeException? = null
            var refusal: String? = null
            try {
                val project = chat.projectId?.let { store.project(it) }
                val request = withContext(Dispatchers.IO) { RequestAssembler.assemble(chat, project, store::read) }
                client.stream(request).collect { event ->
                    when (event) {
                        is ClaudeEvent.BlockStart -> if (event.type == "thinking" && text.isEmpty()) _state.update { it.copy(thinking = true) }
                        is ClaudeEvent.TextDelta -> {
                            text.append(event.text)
                            val snapshot = text.toString()
                            _state.update { it.copy(thinking = false, chat = it.chat?.withAssistant(placeholder.id, snapshot, null, null)) }
                        }
                        is ClaudeEvent.MessageDelta -> {
                            event.stopReason?.let { stop = it }
                            event.refusalCategory?.let { refusal = it }
                        }
                        else -> Unit
                    }
                }
            } catch (e: CancellationException) {
                stop = "stopped"
                throw e
            } catch (e: ClaudeException) {
                error = e
                stop = "error"
            } finally {
                val failure = error
                val note = when {
                    failure != null -> failure.userMessage
                    stop == "refusal" -> "Claude declined to answer this" + (refusal?.let { " ($it)" } ?: "") + "."
                    stop == "max_tokens" -> "The reply hit the length limit and was cut off."
                    else -> null
                }
                withContext(NonCancellable) {
                    val finished = _state.value.chat
                        ?.withAssistant(placeholder.id, text.toString(), stop ?: "end_turn", note)
                        ?.let { it.copy(updatedAt = now()) }
                    if (finished != null) {
                        _state.update { it.copy(chat = finished, streaming = false, thinking = false, error = note.takeIf { failure != null }, errorKind = failure?.kind) }
                        store.save(finished.dropEmptyAssistant())
                    } else {
                        _state.update { it.copy(streaming = false, thinking = false) }
                    }
                }
            }
        }
    }

    private fun Chat.withAssistant(id: String, text: String, stop: String?, error: String?): Chat =
        copy(messages = messages.map { if (it.id == id) it.copy(text = text, stop = stop, error = error) else it })

    /** Failed or stopped answers with no text are not worth keeping. */
    private fun Chat.dropEmptyAssistant(): Chat =
        copy(messages = messages.filterNot { !it.isUser && it.text.isBlank() && it.error == null })
}
