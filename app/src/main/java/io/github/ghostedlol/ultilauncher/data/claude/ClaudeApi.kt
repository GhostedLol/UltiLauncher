package io.github.ghostedlol.ultilauncher.data.claude

import org.json.JSONArray
import org.json.JSONObject

/** Models offered in the picker. Ids are the exact API strings (no date suffix). */
enum class ClaudeModel(val id: String, val label: String, val blurb: String) {
    Opus55("claude-opus-5-5", "Opus 5.5", "Most capable. Best for hard problems"),
    Sonnet55("claude-sonnet-5-5", "Sonnet 5.5", "Fast and capable for everyday work"),
    Haiku55("claude-haiku-5-5", "Haiku 5.5", "Quickest and cheapest");

    companion object {
        val Default = Opus55
        fun fromId(id: String?) = entries.firstOrNull { it.id == id } ?: Default
    }
}

/** `output_config.effort`. Opus 5.5 defaults to medium on the server, so we always send one. */
enum class ClaudeEffort(val wire: String, val label: String, val blurb: String) {
    Low("low", "Low", "Quick answers, least thinking"),
    Medium("medium", "Medium", "Balanced"),
    High("high", "High", "Thinks harder. A good default"),
    XHigh("xhigh", "Extra high", "Hard coding and analysis"),
    Max("max", "Max", "Slowest and most thorough");

    companion object {
        val Default = High
        fun fromWire(wire: String?) = entries.firstOrNull { it.wire == wire } ?: Default
    }
}

/** One content block sent to the API, with attachments already base64-encoded. */
sealed interface WireBlock {
    data class Text(val text: String) : WireBlock
    data class Image(val mediaType: String, val base64: String) : WireBlock
    data class Document(val mediaType: String, val base64: String) : WireBlock
}

data class WireMessage(val role: String, val blocks: List<WireBlock>)

data class ClaudeRequest(
    val model: ClaudeModel,
    val effort: ClaudeEffort,
    val system: String?,
    val messages: List<WireMessage>,
    val maxTokens: Int = DEFAULT_MAX_TOKENS,
) {
    fun toJson(): String {
        val body = JSONObject()
            .put("model", model.id)
            .put("max_tokens", maxTokens)
            .put("stream", true)
            .put("output_config", JSONObject().put("effort", effort.wire))
        if (!system.isNullOrBlank()) body.put("system", system)
        val arr = JSONArray()
        for (m in messages) {
            val content = JSONArray()
            for (b in m.blocks) {
                content.put(
                    when (b) {
                        is WireBlock.Text -> JSONObject().put("type", "text").put("text", b.text)
                        is WireBlock.Image -> JSONObject().put("type", "image").put("source", base64Source(b.mediaType, b.base64))
                        is WireBlock.Document -> JSONObject().put("type", "document").put("source", base64Source(b.mediaType, b.base64))
                    },
                )
            }
            arr.put(JSONObject().put("role", m.role).put("content", content))
        }
        body.put("messages", arr)
        return body.toString()
    }

    private fun base64Source(mediaType: String, data: String) =
        JSONObject().put("type", "base64").put("media_type", mediaType).put("data", data)

    companion object {
        const val DEFAULT_MAX_TOKENS = 32_000
    }
}

/** What the API tells us while streaming. Thinking text is not kept (it is "omitted" by default anyway). */
sealed interface ClaudeEvent {
    data class MessageStart(val id: String, val model: String) : ClaudeEvent
    data class BlockStart(val index: Int, val type: String) : ClaudeEvent
    data class TextDelta(val index: Int, val text: String) : ClaudeEvent
    data class ThinkingDelta(val index: Int) : ClaudeEvent
    data class BlockStop(val index: Int) : ClaudeEvent
    data class MessageDelta(val stopReason: String?, val refusalCategory: String? = null, val outputTokens: Int? = null) : ClaudeEvent
    data object MessageStop : ClaudeEvent
    data object Ping : ClaudeEvent
    data class StreamError(val type: String, val message: String) : ClaudeEvent
}

/**
 * Server-sent events parser. Feed it lines (without the line terminator) as they arrive;
 * a blank line ends an event. Pure and synchronous so it can be tested with sample streams.
 */
class SseParser {
    private var eventName: String? = null
    private val data = StringBuilder()

    /** Returns the event completed by this line, if any. */
    fun feed(line: String): ClaudeEvent? {
        if (line.isEmpty()) return flush()
        if (line.startsWith(":")) return null // SSE comment
        val colon = line.indexOf(':')
        val field = if (colon < 0) line else line.substring(0, colon)
        var value = if (colon < 0) "" else line.substring(colon + 1)
        if (value.startsWith(" ")) value = value.substring(1)
        when (field) {
            "event" -> eventName = value
            "data" -> {
                if (data.isNotEmpty()) data.append('\n')
                data.append(value)
            }
        }
        return null
    }

    /** Call at end of stream: a final event without a trailing blank line still counts. */
    fun finish(): ClaudeEvent? = flush()

    private fun flush(): ClaudeEvent? {
        val name = eventName
        val payload = data.toString()
        eventName = null
        data.setLength(0)
        if (name == null && payload.isEmpty()) return null
        return parse(name, payload)
    }

    companion object {
        /** Maps one event to a [ClaudeEvent]; unknown events are ignored (the API may add new ones). */
        fun parse(name: String?, payload: String): ClaudeEvent? {
            val json = runCatching { JSONObject(payload) }.getOrNull() ?: return null
            return when (name ?: json.optString("type")) {
                "ping" -> ClaudeEvent.Ping
                "message_start" -> json.optJSONObject("message")?.let {
                    ClaudeEvent.MessageStart(it.optString("id"), it.optString("model"))
                }
                "content_block_start" -> ClaudeEvent.BlockStart(
                    json.optInt("index"),
                    json.optJSONObject("content_block")?.optString("type").orEmpty(),
                )
                "content_block_delta" -> {
                    val delta = json.optJSONObject("delta")
                    val index = json.optInt("index")
                    when (delta?.optString("type")) {
                        "text_delta" -> ClaudeEvent.TextDelta(index, delta.optString("text"))
                        "thinking_delta", "signature_delta" -> ClaudeEvent.ThinkingDelta(index)
                        else -> null
                    }
                }
                "content_block_stop" -> ClaudeEvent.BlockStop(json.optInt("index"))
                "message_delta" -> {
                    val delta = json.optJSONObject("delta")
                    val stop = delta?.optString("stop_reason")?.takeIf { it.isNotEmpty() && it != "null" }
                    val category = delta?.optJSONObject("stop_details")?.optString("category")?.takeIf { it.isNotEmpty() && it != "null" }
                    val out = json.optJSONObject("usage")?.let { if (it.has("output_tokens")) it.optInt("output_tokens") else null }
                    ClaudeEvent.MessageDelta(stop, category, out)
                }
                "message_stop" -> ClaudeEvent.MessageStop
                "error" -> json.optJSONObject("error").let {
                    ClaudeEvent.StreamError(it?.optString("type").orEmpty(), it?.optString("message").orEmpty())
                }
                else -> null
            }
        }
    }
}

enum class ClaudeErrorKind { InvalidKey, RateLimited, Overloaded, Offline, BadRequest, TooLarge, Server, Unknown }

/** An API or network failure with a message that says what is wrong in plain words. */
class ClaudeException(val kind: ClaudeErrorKind, val detail: String? = null, val status: Int = 0) : Exception(detail) {
    val userMessage: String
        get() = when (kind) {
            ClaudeErrorKind.InvalidKey -> "Anthropic rejected your API key. Check it in Claude settings."
            ClaudeErrorKind.RateLimited -> "Rate limited by Anthropic (429). Wait a moment and retry."
            ClaudeErrorKind.Overloaded -> "Anthropic is overloaded right now (529). Try again shortly."
            ClaudeErrorKind.Offline -> "Can't reach Anthropic. Check your internet connection."
            ClaudeErrorKind.TooLarge -> "That request is too large. Remove an attachment or start a new chat."
            ClaudeErrorKind.BadRequest -> detail?.let { "Anthropic refused the request: $it" } ?: "Anthropic refused the request."
            ClaudeErrorKind.Server -> "Anthropic had a server error ($status). Try again."
            ClaudeErrorKind.Unknown -> detail ?: "Something went wrong talking to Anthropic."
        }

    companion object {
        /** Maps an HTTP error status and its JSON body (`{"error":{"message":..}}`) to an exception. */
        fun fromHttp(status: Int, body: String?): ClaudeException {
            val message = runCatching { JSONObject(body.orEmpty()).optJSONObject("error")?.optString("message") }.getOrNull()
                ?.takeIf { it.isNotBlank() }
            val kind = when (status) {
                401, 403 -> ClaudeErrorKind.InvalidKey
                429 -> ClaudeErrorKind.RateLimited
                529 -> ClaudeErrorKind.Overloaded
                413 -> ClaudeErrorKind.TooLarge
                400, 404, 422 -> ClaudeErrorKind.BadRequest
                in 500..599 -> ClaudeErrorKind.Server
                else -> ClaudeErrorKind.Unknown
            }
            return ClaudeException(kind, message, status)
        }

        /** Mid-stream `error` events carry the type instead of an HTTP status. */
        fun fromStreamError(type: String, message: String): ClaudeException {
            val kind = when (type) {
                "authentication_error", "permission_error" -> ClaudeErrorKind.InvalidKey
                "rate_limit_error" -> ClaudeErrorKind.RateLimited
                "overloaded_error" -> ClaudeErrorKind.Overloaded
                "request_too_large" -> ClaudeErrorKind.TooLarge
                "invalid_request_error" -> ClaudeErrorKind.BadRequest
                "api_error" -> ClaudeErrorKind.Server
                else -> ClaudeErrorKind.Unknown
            }
            return ClaudeException(kind, message.ifBlank { null })
        }
    }
}
