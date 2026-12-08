package io.github.ghostedlol.ultilauncher.data.claude

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Default model and effort for new chats. */
@Singleton
class ClaudeSettings @Inject constructor(private val dataStore: DataStore<Preferences>) {
    val model: Flow<ClaudeModel> = dataStore.data.map { ClaudeModel.fromId(it[MODEL]) }.distinctUntilChanged()
    val effort: Flow<ClaudeEffort> = dataStore.data.map { ClaudeEffort.fromWire(it[EFFORT]) }.distinctUntilChanged()

    suspend fun setModel(model: ClaudeModel) {
        dataStore.edit { it[MODEL] = model.id }
    }

    suspend fun setEffort(effort: ClaudeEffort) {
        dataStore.edit { it[EFFORT] = effort.wire }
    }

    private companion object {
        val MODEL = stringPreferencesKey("claude_model")
        val EFFORT = stringPreferencesKey("claude_effort")
    }
}

/**
 * Chats and projects as JSON files in app-private storage (`files/claude/`), attachments next to them.
 * Not backed up (allowBackup is off) and never sent anywhere except inside API requests.
 */
@Singleton
class ChatStore @Inject constructor(@ApplicationContext private val context: Context) {

    private val root = File(context.filesDir, "claude")
    private val chatsDir = File(root, "chats")
    private val projectsDir = File(root, "projects")
    private val mutex = Mutex()
    private var loaded = false

    private val _chats = MutableStateFlow<List<ChatSummary>?>(null)
    private val _projects = MutableStateFlow<List<Project>?>(null)

    /** Newest first; null until the files have been read. */
    val chats: StateFlow<List<ChatSummary>?> = _chats.asStateFlow()
    val projects: StateFlow<List<Project>?> = _projects.asStateFlow()

    suspend fun load() {
        mutex.withLock {
            if (loaded) return
            withContext(Dispatchers.IO) {
                _chats.value = chatsDir.listFiles { f -> f.extension == "json" }.orEmpty()
                    .mapNotNull { runCatching { ChatJson.decodeChat(it.readText()) }.getOrNull() }
                    .map { it.summary() }
                    .sortedByDescending { it.updatedAt }
                _projects.value = projectsDir.listFiles { f -> f.extension == "json" }.orEmpty()
                    .mapNotNull { runCatching { ChatJson.decodeProject(it.readText()) }.getOrNull() }
                    .sortedByDescending { it.updatedAt }
            }
            loaded = true
        }
    }

    suspend fun chat(id: String): Chat? = withContext(Dispatchers.IO) {
        runCatching { ChatJson.decodeChat(File(chatsDir, "$id.json").readText()) }.getOrNull()
    }

    suspend fun save(chat: Chat) = mutex.withLock {
        withContext(Dispatchers.IO) { write(File(chatsDir, "${chat.id}.json"), ChatJson.encode(chat)) }
        _chats.value = (_chats.value.orEmpty().filterNot { it.id == chat.id } + chat.summary()).sortedByDescending { it.updatedAt }
    }

    suspend fun deleteChat(id: String) = mutex.withLock {
        withContext(Dispatchers.IO) {
            File(chatsDir, "$id.json").delete()
            File(root, "attachments/$id").deleteRecursively()
        }
        _chats.value = _chats.value.orEmpty().filterNot { it.id == id }
    }

    suspend fun project(id: String): Project? = _projects.value?.firstOrNull { it.id == id }

    suspend fun save(project: Project) = mutex.withLock {
        withContext(Dispatchers.IO) { write(File(projectsDir, "${project.id}.json"), ChatJson.encode(project)) }
        _projects.value = (_projects.value.orEmpty().filterNot { it.id == project.id } + project).sortedByDescending { it.updatedAt }
    }

    /** Deletes the project and its pinned files. Its chats stay, as ordinary chats. */
    suspend fun deleteProject(id: String) {
        val chatsOf = _chats.value.orEmpty().filter { it.projectId == id }
        for (summary in chatsOf) chat(summary.id)?.let { save(it.copy(projectId = null)) }
        mutex.withLock {
            withContext(Dispatchers.IO) {
                File(projectsDir, "$id.json").delete()
                File(root, "files/$id").deleteRecursively()
            }
            _projects.value = _projects.value.orEmpty().filterNot { it.id == id }
        }
    }

    fun newId(): String = UUID.randomUUID().toString()

    /**
     * Copies a picked file into app-private storage under [folder] (a chat or project id).
     * Returns the stored file, or an error sentence for the user.
     */
    suspend fun import(uri: Uri, folder: String, project: Boolean, allowText: Boolean): Result<AttachmentRef> =
        withContext(Dispatchers.IO) {
            val (name, size) = describe(uri)
            val mime = context.contentResolver.getType(uri)
            AttachmentRules.reject(name, mime, size, allowText)?.let { return@withContext Result.failure(IllegalArgumentException(it)) }
            val kind = AttachmentRules.kindOf(name, mime)!!
            val relative = (if (project) "files/" else "attachments/") + folder + "/" + UUID.randomUUID().toString().take(8) + "_" + safe(name)
            val target = File(root, relative)
            target.parentFile?.mkdirs()
            val copied = runCatching {
                context.contentResolver.openInputStream(uri)!!.use { input -> target.outputStream().use { input.copyTo(it) } }
                target.length()
            }.getOrElse {
                target.delete()
                return@withContext Result.failure(IllegalStateException("Couldn't read $name."))
            }
            val storedMime = when (kind) {
                AttachmentKind.Image -> AttachmentRules.imageMime(name, mime)
                AttachmentKind.Pdf -> "application/pdf"
                AttachmentKind.Text -> mime ?: "text/plain"
            }
            Result.success(AttachmentRef(name, storedMime, relative, copied))
        }

    fun read(ref: AttachmentRef): ByteArray? = runCatching { File(root, ref.path).readBytes() }.getOrNull()

    fun file(ref: AttachmentRef): File = File(root, ref.path)

    fun delete(ref: AttachmentRef) {
        File(root, ref.path).delete()
    }

    private fun describe(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        var size = -1L
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    c.getString(0)?.let { name = it }
                    if (!c.isNull(1)) size = c.getLong(1)
                }
            }
        }
        return name to size
    }

    private fun safe(name: String) = name.replace(Regex("[^A-Za-z0-9._-]"), "_").takeLast(60)

    private fun write(file: File, text: String) {
        file.parentFile?.mkdirs()
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(text)
        tmp.renameTo(file)
    }

    private fun Chat.summary() = ChatSummary(id, title, projectId, updatedAt)
}
