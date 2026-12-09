package io.github.ghostedlol.ultilauncher.pc

import org.json.JSONArray
import org.json.JSONObject

/** Capability names the companion lists in /api/version. */
object Capability {
    const val CLAUDE_CODE = "claude-code"
    const val NOTIFICATIONS = "notifications"
    const val MEDIA = "media"
    const val OPEN_URL = "open-url"
    const val SCRCPY = "scrcpy"
    const val NOTES = "notes"
    const val APPS = "apps"
    const val BROWSE = "browse"
    const val INPUT = "input"
    const val SCREENSHOT = "screenshot"
}

object PcCapabilities {
    fun parse(json: String): Set<String> = runCatching {
        val arr = JSONObject(json).getJSONArray("capabilities")
        (0 until arr.length()).map { arr.getString(it) }.toSet()
    }.getOrDefault(emptySet())
}

enum class MediaAction(val path: String, val label: String) {
    Previous("previous", "Previous"),
    PlayPause("playpause", "Play or pause"),
    Next("next", "Next"),
    VolumeDown("volume_down", "Volume down"),
    VolumeUp("volume_up", "Volume up"),
    Mute("mute", "Mute"),
}

data class CodeFolder(val path: String, val name: String)

data class CodeSession(
    val id: String,
    val task: String,
    val folder: String,
    val model: String?,
    val status: String,
    val startedEpochSeconds: Double,
    val exitCode: Int?,
    /** "remote" for `claude remote-control` sessions, else "task". */
    val kind: String = "task",
    /** The remote-control session link, once Claude Code has printed it. */
    val url: String? = null,
) {
    val running: Boolean get() = status == "running"

    /** Short folder name for lists. */
    val folderName: String get() = folder.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifEmpty { folder }

    /** Short label for a session list: the task's first line. */
    val title: String get() = task.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty().ifEmpty { "Session" }
}

data class CodeEvent(val n: Int, val stream: String, val text: String)

data class CodeEventsPage(val events: List<CodeEvent>, val next: Int, val status: String, val exitCode: Int?) {
    val finished: Boolean get() = status != "running"
}

/** What the home Claude tile's Code tab shows. */
data class CodeTileState(
    /** null until the PC has been asked. */
    val supported: Boolean? = null,
    val folders: List<CodeFolder> = emptyList(),
    val sessions: List<CodeSession> = emptyList(),
) {
    val running: List<CodeSession> get() = sessions.filter { it.running }
}

object CodeParse {
    fun folders(json: String): List<CodeFolder> = runCatching {
        val arr = JSONObject(json).getJSONArray("folders")
        (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            CodeFolder(o.getString("path"), o.optString("name").ifBlank { o.getString("path") })
        }
    }.getOrDefault(emptyList())

    fun sessions(json: String): List<CodeSession> = runCatching {
        val arr = JSONObject(json).getJSONArray("sessions")
        (0 until arr.length()).mapNotNull { session(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    fun session(json: String): CodeSession? = runCatching { session(JSONObject(json)) }.getOrNull()

    private fun session(o: JSONObject): CodeSession? = runCatching {
        CodeSession(
            id = o.getString("id"),
            task = o.optString("task"),
            folder = o.optString("folder"),
            model = if (o.isNull("model")) null else o.optString("model").ifBlank { null },
            status = o.optString("status", "running"),
            startedEpochSeconds = o.optDouble("started", 0.0),
            exitCode = if (o.isNull("exit_code")) null else o.optInt("exit_code"),
            kind = o.optString("kind", "task").ifBlank { "task" },
            url = if (o.isNull("url")) null else o.optString("url").takeIf { it.startsWith("https://") },
        )
    }.getOrNull()

    fun events(json: String): CodeEventsPage? = runCatching {
        val o = JSONObject(json)
        val arr = o.optJSONArray("events") ?: JSONArray()
        CodeEventsPage(
            events = (0 until arr.length()).map {
                val e = arr.getJSONObject(it)
                CodeEvent(e.getInt("n"), e.optString("stream", "out"), e.optString("text"))
            },
            next = o.getInt("next"),
            status = o.optString("status", "running"),
            exitCode = if (o.isNull("exit_code")) null else o.optInt("exit_code"),
        )
    }.getOrNull()
}

enum class OutputKind { Text, Assistant, Tool, ToolResult, Result, Error, System }

data class OutputLine(val kind: OutputKind, val text: String)

/** Turns one raw line of `claude -p --output-format stream-json` (or plain text) into display lines. */
object CodeOutput {
    private const val MAX_TOOL_RESULT = 400

    fun parse(raw: String): List<OutputLine> {
        val line = raw.trim()
        if (line.isEmpty()) return emptyList()
        if (!line.startsWith("{")) return listOf(OutputLine(OutputKind.Text, raw))
        val o = runCatching { JSONObject(line) }.getOrNull() ?: return listOf(OutputLine(OutputKind.Text, raw))
        return when (o.optString("type")) {
            "system" -> parseSystem(o)
            "assistant" -> parseContent(o, assistant = true)
            "user" -> parseContent(o, assistant = false)
            "result" -> parseResult(o)
            else -> emptyList()
        }
    }

    private fun parseSystem(o: JSONObject): List<OutputLine> =
        if (o.optString("subtype") == "init") {
            val model = o.optString("model")
            listOf(OutputLine(OutputKind.System, if (model.isBlank()) "Session started" else "Session started ($model)"))
        } else {
            emptyList()
        }

    private fun parseContent(o: JSONObject, assistant: Boolean): List<OutputLine> {
        val content = o.optJSONObject("message")?.opt("content") ?: return emptyList()
        if (content is String) {
            return if (assistant && content.isNotBlank()) listOf(OutputLine(OutputKind.Assistant, content.trim())) else emptyList()
        }
        val arr = content as? JSONArray ?: return emptyList()
        val out = mutableListOf<OutputLine>()
        for (i in 0 until arr.length()) {
            val block = arr.optJSONObject(i) ?: continue
            when (block.optString("type")) {
                "text" -> if (assistant) block.optString("text").trim().takeIf { it.isNotEmpty() }?.let { out += OutputLine(OutputKind.Assistant, it) }
                "tool_use" -> out += OutputLine(OutputKind.Tool, toolSummary(block.optString("name"), block.optJSONObject("input")))
                "tool_result" -> {
                    val text = toolResultText(block.opt("content")).trim()
                    if (text.isNotEmpty()) {
                        val shown = if (text.length > MAX_TOOL_RESULT) text.take(MAX_TOOL_RESULT) + "..." else text
                        out += OutputLine(if (block.optBoolean("is_error")) OutputKind.Error else OutputKind.ToolResult, shown)
                    }
                }
            }
        }
        return out
    }

    private fun toolSummary(name: String, input: JSONObject?): String {
        val detail = listOf("command", "file_path", "path", "pattern", "url", "description")
            .firstNotNullOfOrNull { key -> input?.optString(key)?.takeIf { it.isNotBlank() } }
            ?.lineSequence()?.first()?.take(160)
        return if (detail == null) name.ifBlank { "tool" } else "${name.ifBlank { "tool" }}: $detail"
    }

    private fun toolResultText(content: Any?): String = when (content) {
        is String -> content
        is JSONArray -> (0 until content.length()).joinToString("\n") { content.optJSONObject(it)?.optString("text").orEmpty() }
        else -> ""
    }

    private fun parseResult(o: JSONObject): List<OutputLine> {
        val isError = o.optBoolean("is_error") || o.optString("subtype").let { it.isNotEmpty() && it != "success" }
        val text = o.optString("result").trim()
        return when {
            isError -> listOf(OutputLine(OutputKind.Error, text.ifEmpty { "Claude Code stopped with an error (${o.optString("subtype")})" }))
            text.isNotEmpty() -> listOf(OutputLine(OutputKind.Result, text))
            else -> emptyList()
        }
    }
}
