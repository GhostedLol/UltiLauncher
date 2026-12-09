package io.github.ghostedlol.ultilauncher.pc

import io.github.ghostedlol.ultilauncher.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Claude Code sessions on the paired PC. Refreshes whenever the PC status poll reports it online. */
@Singleton
class CodeRepository @Inject constructor(
    private val pc: PcRepository,
    @ApplicationScope scope: CoroutineScope,
) {
    private val _tile = MutableStateFlow(CodeTileState())
    val tile: StateFlow<CodeTileState> = _tile.asStateFlow()

    init {
        scope.launch {
            pc.state.collectLatest { state ->
                when (state) {
                    is PcLinkState.Online -> refresh()
                    PcLinkState.NotPaired -> _tile.value = CodeTileState()
                    else -> Unit
                }
            }
        }
    }

    private fun client(): PcClient = pc.client() ?: throw PcException("No PC paired")

    suspend fun refresh() {
        val caps = pc.capabilities.value
        if (Capability.CLAUDE_CODE !in caps) {
            _tile.value = CodeTileState(supported = if (caps.isEmpty()) null else false)
            return
        }
        val c = pc.client() ?: return
        withContext(Dispatchers.IO) {
            runCatching { c.codeFolders() to c.codeSessions() }
                .onSuccess { (folders, sessions) -> _tile.value = CodeTileState(true, folders, sessions) }
        }
    }

    suspend fun folders(): Result<List<CodeFolder>> = io { client().codeFolders() }

    suspend fun sessions(): Result<List<CodeSession>> = io { client().codeSessions() }
        .onSuccess { list -> _tile.value = _tile.value.copy(supported = true, sessions = list) }

    suspend fun start(task: String, folder: String, model: String?, permissionMode: String = PERMISSION_AUTO): Result<CodeSession> =
        io { client().startCode(task, folder, model, permissionMode) }.onSuccess { refresh() }

    /**
     * Starts Claude Code remote control on the PC in [folder] and waits (up to [timeoutMs]) for the
     * session link it prints. Fails if the session ends or prints no link in time.
     */
    suspend fun startRemoteControl(folder: String, timeoutMs: Long = 30_000): Result<String> = io {
        val c = client()
        var session = c.startRemoteControl(folder)
        val deadline = System.currentTimeMillis() + timeoutMs
        while (session.url == null && session.running && System.currentTimeMillis() < deadline) {
            Thread.sleep(800)
            session = c.codeSession(session.id)
        }
        session.url ?: throw PcException(
            if (session.running) "Remote control started on the PC, but no link yet. Check the Claude app." else "Claude Code stopped on the PC (is it logged in?)",
        )
    }.also { refresh() }

    suspend fun events(id: String, after: Int, waitSeconds: Int): Result<CodeEventsPage> = io { client().codeEvents(id, after, waitSeconds) }

    suspend fun stop(id: String): Result<Unit> = io { client().stopCode(id) }.onSuccess { refresh() }

    private suspend fun <T> io(block: () -> T): Result<T> = withContext(Dispatchers.IO) { runCatching(block) }

    companion object {
        /** "Auto" in the composer chip: Claude Code may edit files in the folder without asking. */
        const val PERMISSION_AUTO = "acceptEdits"
    }
}

/** Models the composer chip can pick. [model] goes to `claude --model`; null leaves the PC's default. */
enum class CodeModel(val chip: String, val model: String?) {
    Opus("Opus 5.5 High · Auto", "opus"),
    Sonnet("Sonnet 5.5 · Auto", "sonnet"),
    Default("PC default · Auto", null),
    ;

    fun next(): CodeModel = entries[(ordinal + 1) % entries.size]
}
