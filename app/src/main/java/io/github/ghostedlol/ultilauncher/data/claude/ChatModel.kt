package io.github.ghostedlol.ultilauncher.data.claude

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

/** A file kept in app-private storage; [path] is relative to the Claude data directory. */
data class AttachmentRef(val name: String, val mime: String, val path: String, val size: Long = 0) {
    val kind: AttachmentKind get() = AttachmentRules.kindOf(name, mime) ?: AttachmentKind.Text
}

enum class AttachmentKind { Image, Pdf, Text }

/** What can be attached. The API takes images and PDFs; local projects also pin plain text. */
object AttachmentRules {
    const val MAX_IMAGE_BYTES = 5L * 1024 * 1024
    const val MAX_PDF_BYTES = 20L * 1024 * 1024
    const val MAX_TEXT_BYTES = 400L * 1024

    /** Sum of all attachments in one request (base64 grows them by a third; the API limit is 32 MB). */
    const val MAX_REQUEST_BYTES = 22L * 1024 * 1024

    private val imageTypes = setOf("image/jpeg", "image/png", "image/gif", "image/webp")
    private val textExtensions = setOf(
        "txt", "md", "markdown", "csv", "tsv", "json", "xml", "yaml", "yml", "toml", "ini", "log", "html", "css",
        "js", "ts", "kt", "kts", "java", "py", "rb", "go", "rs", "c", "h", "cpp", "cs", "sh", "sql", "gradle",
    )

    fun extension(name: String) = name.substringAfterLast('.', "").lowercase()

    /** Null when the file is of a kind we can't send. */
    fun kindOf(name: String, mime: String?): AttachmentKind? {
        val m = mime?.lowercase().orEmpty()
        return when {
            m in imageTypes -> AttachmentKind.Image
            m == "application/pdf" -> AttachmentKind.Pdf
            m.startsWith("text/") || m == "application/json" || m == "application/xml" -> AttachmentKind.Text
            else -> when (extension(name)) {
                "jpg", "jpeg", "png", "gif", "webp" -> AttachmentKind.Image
                "pdf" -> AttachmentKind.Pdf
                in textExtensions -> AttachmentKind.Text
                else -> null
            }
        }
    }

    /** The media type to send for an image (providers sometimes report image/jpg or nothing). */
    fun imageMime(name: String, mime: String?): String = when {
        mime in imageTypes -> mime!!
        else -> when (extension(name)) {
            "png" -> "image/png"
            "gif" -> "image/gif"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
    }

    /** Null when acceptable, else a sentence for the user. */
    fun reject(name: String, mime: String?, size: Long, allowText: Boolean): String? {
        val kind = kindOf(name, mime)
        return when {
            kind == null || (kind == AttachmentKind.Text && !allowText) ->
                if (allowText) "$name: only images, PDFs and text files can be sent." else "$name: only images and PDFs can be attached."
            kind == AttachmentKind.Image && size > MAX_IMAGE_BYTES -> "$name is over the 5 MB image limit."
            kind == AttachmentKind.Pdf && size > MAX_PDF_BYTES -> "$name is over the 20 MB PDF limit."
            kind == AttachmentKind.Text && size > MAX_TEXT_BYTES -> "$name is over the 400 KB text limit."
            else -> null
        }
    }
}

data class ChatMessage(
    val id: String,
    val role: String,
    val text: String,
    val attachments: List<AttachmentRef> = emptyList(),
    /** end_turn, max_tokens, refusal, stopped (by the user) or error; null while streaming or for user messages. */
    val stop: String? = null,
    val error: String? = null,
) {
    val isUser get() = role == "user"
}

data class Chat(
    val id: String,
    val title: String,
    val projectId: String?,
    val model: ClaudeModel,
    val effort: ClaudeEffort,
    val createdAt: Long,
    val updatedAt: Long,
    val messages: List<ChatMessage>,
)

data class ChatSummary(val id: String, val title: String, val projectId: String?, val updatedAt: Long)

/** A local project: a named set of chats sharing instructions and pinned files. Not synced with claude.ai. */
data class Project(
    val id: String,
    val name: String,
    val instructions: String,
    val createdAt: Long,
    val updatedAt: Long,
    val files: List<AttachmentRef> = emptyList(),
)

object ChatJson {
    fun encode(chat: Chat): String = JSONObject()
        .put("id", chat.id)
        .put("title", chat.title)
        .put("projectId", chat.projectId ?: JSONObject.NULL)
        .put("model", chat.model.id)
        .put("effort", chat.effort.wire)
        .put("createdAt", chat.createdAt)
        .put("updatedAt", chat.updatedAt)
        .put(
            "messages",
            JSONArray().apply {
                chat.messages.forEach { m ->
                    put(
                        JSONObject()
                            .put("id", m.id)
                            .put("role", m.role)
                            .put("text", m.text)
                            .put("attachments", encodeRefs(m.attachments))
                            .put("stop", m.stop ?: JSONObject.NULL)
                            .put("error", m.error ?: JSONObject.NULL),
                    )
                }
            },
        )
        .toString()

    fun decodeChat(json: String): Chat {
        val o = JSONObject(json)
        val msgs = o.optJSONArray("messages") ?: JSONArray()
        return Chat(
            id = o.getString("id"),
            title = o.optString("title"),
            projectId = o.optStringOrNull("projectId"),
            model = ClaudeModel.fromId(o.optString("model")),
            effort = ClaudeEffort.fromWire(o.optString("effort")),
            createdAt = o.optLong("createdAt"),
            updatedAt = o.optLong("updatedAt"),
            messages = (0 until msgs.length()).map { i ->
                val m = msgs.getJSONObject(i)
                ChatMessage(
                    id = m.getString("id"),
                    role = m.getString("role"),
                    text = m.optString("text"),
                    attachments = decodeRefs(m.optJSONArray("attachments")),
                    stop = m.optStringOrNull("stop"),
                    error = m.optStringOrNull("error"),
                )
            },
        )
    }

    fun encode(project: Project): String = JSONObject()
        .put("id", project.id)
        .put("name", project.name)
        .put("instructions", project.instructions)
        .put("createdAt", project.createdAt)
        .put("updatedAt", project.updatedAt)
        .put("files", encodeRefs(project.files))
        .toString()

    fun decodeProject(json: String): Project {
        val o = JSONObject(json)
        return Project(
            id = o.getString("id"),
            name = o.optString("name"),
            instructions = o.optString("instructions"),
            createdAt = o.optLong("createdAt"),
            updatedAt = o.optLong("updatedAt"),
            files = decodeRefs(o.optJSONArray("files")),
        )
    }

    private fun encodeRefs(refs: List<AttachmentRef>) = JSONArray().apply {
        refs.forEach { put(JSONObject().put("name", it.name).put("mime", it.mime).put("path", it.path).put("size", it.size)) }
    }

    private fun decodeRefs(arr: JSONArray?): List<AttachmentRef> =
        if (arr == null) emptyList() else (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            AttachmentRef(o.optString("name"), o.optString("mime"), o.optString("path"), o.optLong("size"))
        }

    private fun JSONObject.optStringOrNull(key: String): String? = if (isNull(key)) null else optString(key).ifEmpty { null }
}

/** Turns a stored chat into the request the API wants. Pure, so it can be unit tested. */
object RequestAssembler {
    const val DEFAULT_SYSTEM =
        "You are Claude, chatting through the UltiLauncher Android launcher on a phone. " +
            "Replies render with basic markdown only (bold, italic, inline code, code blocks, lists, headings); tables are not rendered, " +
            "so avoid them. Keep answers as short as the question allows."

    fun system(project: Project?): String =
        project?.instructions?.trim()?.takeIf { it.isNotEmpty() }?.let { "$DEFAULT_SYSTEM\n\n$it" } ?: DEFAULT_SYSTEM

    /**
     * @param readBytes loads a stored attachment (null when the file is gone)
     * Pinned project files go at the start of the first user message, as the API recommends for documents.
     */
    fun assemble(
        chat: Chat,
        project: Project?,
        readBytes: (AttachmentRef) -> ByteArray?,
    ): ClaudeRequest {
        var budget = AttachmentRules.MAX_REQUEST_BYTES
        fun blocks(refs: List<AttachmentRef>): List<WireBlock> = refs.mapNotNull { ref ->
            val bytes = readBytes(ref) ?: return@mapNotNull null
            budget -= bytes.size
            if (budget < 0) throw ClaudeException(ClaudeErrorKind.TooLarge)
            when (ref.kind) {
                AttachmentKind.Image -> WireBlock.Image(AttachmentRules.imageMime(ref.name, ref.mime), Base64.getEncoder().encodeToString(bytes))
                AttachmentKind.Pdf -> WireBlock.Document("application/pdf", Base64.getEncoder().encodeToString(bytes))
                AttachmentKind.Text -> WireBlock.Text("<file name=\"${ref.name}\">\n${String(bytes, Charsets.UTF_8)}\n</file>")
            }
        }

        val pinned = project?.files?.let(::blocks).orEmpty()
        val wire = mutableListOf<WireMessage>()
        for (m in chat.messages) {
            val content = mutableListOf<WireBlock>()
            if (m.isUser) {
                if (wire.isEmpty()) content += pinned
                content += blocks(m.attachments)
            }
            if (m.text.isNotBlank()) content += WireBlock.Text(m.text)
            if (content.isEmpty()) continue
            if (wire.isEmpty() && !m.isUser) continue // A conversation must open with the user.
            wire += WireMessage(m.role, content)
        }
        return ClaudeRequest(chat.model, chat.effort, system(project), wire)
    }
}
