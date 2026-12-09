package io.github.ghostedlol.ultilauncher.data

import io.github.ghostedlol.ultilauncher.data.claude.AttachmentKind
import io.github.ghostedlol.ultilauncher.data.claude.AttachmentRef
import io.github.ghostedlol.ultilauncher.data.claude.AttachmentRules
import io.github.ghostedlol.ultilauncher.data.claude.Chat
import io.github.ghostedlol.ultilauncher.data.claude.ChatJson
import io.github.ghostedlol.ultilauncher.data.claude.ChatMessage
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeEffort
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeErrorKind
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeEvent
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeException
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeModel
import io.github.ghostedlol.ultilauncher.data.claude.ClaudeRequest
import io.github.ghostedlol.ultilauncher.data.claude.DateLabel
import io.github.ghostedlol.ultilauncher.data.claude.Markdown
import io.github.ghostedlol.ultilauncher.data.claude.MdBlock
import io.github.ghostedlol.ultilauncher.data.claude.Project
import io.github.ghostedlol.ultilauncher.data.claude.RequestAssembler
import io.github.ghostedlol.ultilauncher.data.claude.SseParser
import io.github.ghostedlol.ultilauncher.data.claude.WireBlock
import io.github.ghostedlol.ultilauncher.data.claude.WireMessage
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.util.Locale

class ClaudeTest {

    private fun parseAll(stream: String): List<ClaudeEvent> {
        val p = SseParser()
        val out = mutableListOf<ClaudeEvent>()
        stream.split("\n").forEach { line -> p.feed(line)?.let(out::add) }
        p.finish()?.let(out::add)
        return out
    }

    private val sample = """
event: message_start
data: {"type":"message_start","message":{"id":"msg_1","type":"message","role":"assistant","model":"claude-opus-5-5","content":[],"usage":{"input_tokens":12,"output_tokens":1}}}

event: content_block_start
data: {"type":"content_block_start","index":0,"content_block":{"type":"thinking","thinking":""}}

event: ping
data: {"type": "ping"}

event: content_block_delta
data: {"type":"content_block_delta","index":0,"delta":{"type":"thinking_delta","thinking":"hmm"}}

event: content_block_stop
data: {"type":"content_block_stop","index":0}

event: content_block_start
data: {"type":"content_block_start","index":1,"content_block":{"type":"text","text":""}}

event: content_block_delta
data: {"type":"content_block_delta","index":1,"delta":{"type":"text_delta","text":"Hello"}}

event: content_block_delta
data: {"type":"content_block_delta","index":1,"delta":{"type":"text_delta","text":" **world**"}}

event: content_block_stop
data: {"type":"content_block_stop","index":1}

event: message_delta
data: {"type":"message_delta","delta":{"stop_reason":"end_turn","stop_sequence":null},"usage":{"output_tokens":15}}

event: message_stop
data: {"type":"message_stop"}

""".trimStart()

    @Test
    fun parsesAFullStream() {
        val events = parseAll(sample)
        assertEquals(ClaudeEvent.MessageStart("msg_1", "claude-opus-5-5"), events[0])
        assertEquals(ClaudeEvent.BlockStart(0, "thinking"), events[1])
        assertEquals(ClaudeEvent.Ping, events[2])
        assertEquals(ClaudeEvent.ThinkingDelta(0), events[3])
        val text = events.filterIsInstance<ClaudeEvent.TextDelta>().joinToString("") { it.text }
        assertEquals("Hello **world**", text)
        val delta = events.filterIsInstance<ClaudeEvent.MessageDelta>().single()
        assertEquals("end_turn", delta.stopReason)
        assertEquals(15, delta.outputTokens)
        assertEquals(ClaudeEvent.MessageStop, events.last())
    }

    @Test
    fun refusalCategoryComesFromStopDetails() {
        val e = SseParser.parse(
            "message_delta",
            """{"type":"message_delta","delta":{"stop_reason":"refusal","stop_details":{"type":"refusal","category":"cyber","explanation":null}},"usage":{"output_tokens":3}}""",
        ) as ClaudeEvent.MessageDelta
        assertEquals("refusal", e.stopReason)
        assertEquals("cyber", e.refusalCategory)
    }

    @Test
    fun ignoresCommentsUnknownEventsAndGarbage() {
        val events = parseAll(": keep-alive\n\nevent: something_new\ndata: {\"type\":\"something_new\"}\n\nevent: ping\ndata: not json\n\n")
        assertTrue(events.isEmpty())
    }

    @Test
    fun lastEventWithoutBlankLineStillCounts() {
        val events = parseAll("event: message_stop\ndata: {\"type\":\"message_stop\"}")
        assertEquals(listOf<ClaudeEvent>(ClaudeEvent.MessageStop), events)
    }

    @Test
    fun errorEventIsParsedAndMapped() {
        val e = parseAll("event: error\ndata: {\"type\":\"error\",\"error\":{\"type\":\"overloaded_error\",\"message\":\"Overloaded\"}}\n\n").single()
        e as ClaudeEvent.StreamError
        assertEquals("overloaded_error", e.type)
        assertEquals(ClaudeErrorKind.Overloaded, ClaudeException.fromStreamError(e.type, e.message).kind)
    }

    @Test
    fun httpErrorsAreMappedHonestly() {
        assertEquals(ClaudeErrorKind.InvalidKey, ClaudeException.fromHttp(401, """{"error":{"type":"authentication_error","message":"invalid x-api-key"}}""").kind)
        assertEquals(ClaudeErrorKind.RateLimited, ClaudeException.fromHttp(429, null).kind)
        assertEquals(ClaudeErrorKind.Overloaded, ClaudeException.fromHttp(529, "").kind)
        assertEquals(ClaudeErrorKind.TooLarge, ClaudeException.fromHttp(413, null).kind)
        assertEquals(ClaudeErrorKind.Server, ClaudeException.fromHttp(500, null).kind)
        val bad = ClaudeException.fromHttp(400, """{"error":{"type":"invalid_request_error","message":"max_tokens too big"}}""")
        assertEquals(ClaudeErrorKind.BadRequest, bad.kind)
        assertTrue(bad.userMessage.contains("max_tokens too big"))
        assertTrue(ClaudeException.fromHttp(429, null).userMessage.contains("429"))
        assertTrue(ClaudeException(ClaudeErrorKind.Offline).userMessage.contains("internet"))
    }

    @Test
    fun requestBodyHasTheRightShape() {
        val req = ClaudeRequest(
            ClaudeModel.Opus55, ClaudeEffort.High, "be brief",
            listOf(
                WireMessage("user", listOf(WireBlock.Document("application/pdf", "QUJD"), WireBlock.Image("image/png", "WFla"), WireBlock.Text("hi"))),
                WireMessage("assistant", listOf(WireBlock.Text("hello"))),
                WireMessage("user", listOf(WireBlock.Text("and?"))),
            ),
        )
        val o = JSONObject(req.toJson())
        assertEquals("claude-opus-5-5", o.getString("model"))
        assertTrue(o.getBoolean("stream"))
        assertEquals(32_000, o.getInt("max_tokens"))
        assertEquals("high", o.getJSONObject("output_config").getString("effort"))
        assertEquals("be brief", o.getString("system"))
        assertFalse(o.has("thinking"))
        assertFalse(o.has("temperature"))
        val first = o.getJSONArray("messages").getJSONObject(0).getJSONArray("content")
        assertEquals("document", first.getJSONObject(0).getString("type"))
        assertEquals("application/pdf", first.getJSONObject(0).getJSONObject("source").getString("media_type"))
        assertEquals("base64", first.getJSONObject(1).getJSONObject("source").getString("type"))
        assertEquals("text", first.getJSONObject(2).getString("type"))
        assertEquals(3, o.getJSONArray("messages").length())
    }

    @Test
    fun modelIdsAreExact() {
        assertEquals(listOf("claude-opus-5-5", "claude-sonnet-5-5", "claude-haiku-5-5"), ClaudeModel.entries.map { it.id })
        assertEquals(ClaudeModel.Opus55, ClaudeModel.fromId("nonsense"))
        assertEquals(ClaudeEffort.XHigh, ClaudeEffort.fromWire("xhigh"))
    }

    // Markdown

    @Test
    fun markdownBlocks() {
        val blocks = Markdown.parse(
            "# Title\n\nSome **bold** and `code` and *it*.\n\n- one\n- two\n\n1. a\n2. b\n\n```kotlin\nval x = 1\n```\n\n> quote\n\n---",
        )
        assertEquals(MdBlock.Heading::class, blocks[0]::class)
        val para = blocks[1] as MdBlock.Paragraph
        assertTrue(para.spans.any { it.bold && it.text == "bold" })
        assertTrue(para.spans.any { it.code && it.text == "code" })
        assertTrue(para.spans.any { it.italic && it.text == "it" })
        assertEquals(2, (blocks[2] as MdBlock.Bullets).items.size)
        assertEquals(2, (blocks[3] as MdBlock.Numbered).items.size)
        val code = blocks[4] as MdBlock.Code
        assertEquals("kotlin", code.language)
        assertEquals("val x = 1", code.text)
        assertTrue(blocks[5] is MdBlock.Quote)
        assertEquals(MdBlock.Rule, blocks[6])
    }

    @Test
    fun markdownSurvivesCutOffStreams() {
        val open = Markdown.parse("Here:\n\n```py\nprint(1)")
        assertEquals("print(1)", (open.last() as MdBlock.Code).text)
        val half = Markdown.inline("a **bold start and `tick")
        assertEquals("a **bold start and `tick", half.joinToString("") { it.text })
        assertTrue(Markdown.inline("2 * 3 * 4").none { it.italic })
    }

    @Test
    fun markdownLinksOnlyForHttp() {
        val spans = Markdown.inline("[site](https://example.com) and [x](javascript:alert(1))")
        assertEquals("https://example.com", spans.first { it.text == "site" }.link)
        assertTrue(spans.none { it.link?.startsWith("javascript") == true })
    }

    // Storage and assembly

    private fun chat(vararg m: ChatMessage) =
        Chat("c1", "Title", null, ClaudeModel.Sonnet55, ClaudeEffort.Low, 1L, 2L, m.toList())

    @Test
    fun chatJsonRoundTrips() {
        val ref = AttachmentRef("a.pdf", "application/pdf", "attachments/c1/x_a.pdf", 10)
        val c = chat(ChatMessage("1", "user", "hi", listOf(ref)), ChatMessage("2", "assistant", "yo", stop = "end_turn"), ChatMessage("3", "assistant", "", stop = "error", error = "boom"))
        val back = ChatJson.decodeChat(ChatJson.encode(c))
        assertEquals(c, back)
        val p = Project("p1", "Proj", "be nice", 1, 2, listOf(ref))
        assertEquals(p, ChatJson.decodeProject(ChatJson.encode(p)))
    }

    @Test
    fun assemblerPinsFilesFirstAndSkipsEmptyTurns() {
        val img = AttachmentRef("pic.png", "image/png", "pic")
        val txt = AttachmentRef("notes.md", "text/markdown", "notes")
        val c = chat(
            ChatMessage("1", "user", "look", listOf(img)),
            ChatMessage("2", "assistant", "", stop = "error", error = "x"),
            ChatMessage("3", "user", "again"),
        )
        val project = Project("p", "P", "Answer in French.", 0, 0, listOf(txt))
        val req = RequestAssembler.assemble(c, project) { ref -> if (ref.path == "pic") byteArrayOf(1, 2, 3) else "hello".toByteArray() }
        assertEquals(listOf("user", "user"), req.messages.map { it.role })
        val first = req.messages[0].blocks
        assertTrue((first[0] as WireBlock.Text).text.contains("<file name=\"notes.md\">"))
        assertTrue(first[1] is WireBlock.Image)
        assertEquals("look", (first[2] as WireBlock.Text).text)
        assertEquals(1, req.messages[1].blocks.size) // pinned files only on the first message
        assertTrue(req.system!!.contains("Answer in French."))
        assertEquals(ClaudeModel.Sonnet55, req.model)
    }

    @Test
    fun assemblerRefusesOversizedRequests() {
        val big = AttachmentRef("big.pdf", "application/pdf", "big")
        val c = chat(ChatMessage("1", "user", "x", listOf(big, big)))
        try {
            RequestAssembler.assemble(c, null) { ByteArray(12 * 1024 * 1024) }
            error("should have thrown")
        } catch (e: ClaudeException) {
            assertEquals(ClaudeErrorKind.TooLarge, e.kind)
        }
    }

    @Test
    fun attachmentRules() {
        assertEquals(AttachmentKind.Image, AttachmentRules.kindOf("a.JPG", null))
        assertEquals(AttachmentKind.Pdf, AttachmentRules.kindOf("a", "application/pdf"))
        assertEquals(AttachmentKind.Text, AttachmentRules.kindOf("main.kt", "application/octet-stream"))
        assertNull(AttachmentRules.kindOf("a.zip", "application/zip"))
        assertNotNull(AttachmentRules.reject("a.zip", "application/zip", 1, allowText = true))
        assertNotNull(AttachmentRules.reject("notes.txt", "text/plain", 1, allowText = false)) // chat attach: images and PDFs only
        assertNull(AttachmentRules.reject("notes.txt", "text/plain", 1, allowText = true))
        assertNotNull(AttachmentRules.reject("p.png", "image/png", 6L * 1024 * 1024, allowText = false))
        assertEquals("image/jpeg", AttachmentRules.imageMime("x.jpg", "image/jpg"))
    }

    @Test
    fun dateLabels() {
        val now = java.time.LocalDateTime.of(2026, 12, 8, 12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        fun at(y: Int, m: Int, d: Int) = java.time.LocalDateTime.of(y, m, d, 9, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        assertEquals("Today", DateLabel.format(at(2026, 12, 8), now, ZoneOffset.UTC, Locale.UK))
        assertEquals("Yesterday", DateLabel.format(at(2026, 12, 7), now, ZoneOffset.UTC, Locale.UK))
        assertEquals("3 Mar", DateLabel.format(at(2026, 3, 3), now, ZoneOffset.UTC, Locale.UK))
        assertEquals("3 Mar 2025", DateLabel.format(at(2025, 3, 3), now, ZoneOffset.UTC, Locale.UK))
    }
}
