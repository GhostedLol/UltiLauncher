package io.github.ghostedlol.ultilauncher.pc

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class Phase7Test {
    @Test
    fun parsesCapabilities() {
        val caps = PcCapabilities.parse("""{"version":"1","protocol":1,"capabilities":["status","claude-code","media"]}""")
        assertEquals(setOf("status", "claude-code", "media"), caps)
        assertTrue(PcCapabilities.parse("nonsense").isEmpty())
    }

    @Test
    fun parsesSessionsAndFolders() {
        val sessions = CodeParse.sessions(
            """{"sessions":[{"id":"a1","task":"Fix the build\nplease","folder":"C:\\repos\\app","model":null,
            "status":"running","started":1.7e9,"exit_code":null}]}""",
        )
        assertEquals(1, sessions.size)
        val s = sessions.first()
        assertTrue(s.running)
        assertNull(s.exitCode)
        assertNull(s.model)
        assertEquals("Fix the build", s.title)
        assertEquals("app", s.folderName)
        val folders = CodeParse.folders("""{"folders":[{"path":"/home/me/repo","name":"repo"}]}""")
        assertEquals(listOf(CodeFolder("/home/me/repo", "repo")), folders)
        assertTrue(CodeParse.folders("garbage").isEmpty())
    }

    @Test
    fun parsesEventsPage() {
        val page = CodeParse.events(
            """{"events":[{"n":3,"stream":"out","text":"hi"}],"next":3,"status":"failed","exit_code":2}""",
        )
        assertNotNull(page)
        page!!
        assertEquals(3, page.next)
        assertTrue(page.finished)
        assertEquals(2, page.exitCode)
        assertEquals("hi", page.events.single().text)
        assertNull(CodeParse.events("{}"))
    }

    @Test
    fun parsesStreamJsonAssistantText() {
        val line = """{"type":"assistant","message":{"content":[{"type":"text","text":"Looking at the repo."},
            {"type":"tool_use","name":"Bash","input":{"command":"ls -la\nmore"}}]}}""".replace("\n            ", "")
        val out = CodeOutput.parse(line)
        assertEquals(OutputKind.Assistant, out[0].kind)
        assertEquals("Looking at the repo.", out[0].text)
        assertEquals(OutputLine(OutputKind.Tool, "Bash: ls -la"), out[1])
    }

    @Test
    fun parsesToolResultsAndResult() {
        val result = CodeOutput.parse("""{"type":"user","message":{"content":[{"type":"tool_result","content":"file.txt","is_error":false}]}}""")
        assertEquals(listOf(OutputLine(OutputKind.ToolResult, "file.txt")), result)
        val err = CodeOutput.parse("""{"type":"user","message":{"content":[{"type":"tool_result","content":[{"type":"text","text":"denied"}],"is_error":true}]}}""")
        assertEquals(OutputKind.Error, err.single().kind)
        assertEquals("denied", err.single().text)
        assertEquals(
            listOf(OutputLine(OutputKind.Result, "All done")),
            CodeOutput.parse("""{"type":"result","subtype":"success","is_error":false,"result":"All done"}"""),
        )
        assertEquals(
            OutputKind.Error,
            CodeOutput.parse("""{"type":"result","subtype":"error_max_turns","is_error":true}""").single().kind,
        )
    }

    @Test
    fun longToolResultsAreTruncatedAndSystemInitShown() {
        val long = "x".repeat(1000)
        val out = CodeOutput.parse("""{"type":"user","message":{"content":[{"type":"tool_result","content":"$long"}]}}""")
        assertTrue(out.single().text.length < 500)
        assertEquals(
            OutputLine(OutputKind.System, "Session started (opus)"),
            CodeOutput.parse("""{"type":"system","subtype":"init","model":"opus"}""").single(),
        )
        assertTrue(CodeOutput.parse("""{"type":"system","subtype":"hook"}""").isEmpty())
    }

    @Test
    fun plainTextAndBrokenJsonAreKept() {
        assertEquals(listOf(OutputLine(OutputKind.Text, "Compiling...")), CodeOutput.parse("Compiling..."))
        assertEquals(OutputKind.Text, CodeOutput.parse("{not json").single().kind)
        assertTrue(CodeOutput.parse("   ").isEmpty())
    }

    @Test
    fun urlValidation() {
        assertEquals("https://example.com/a?b=1", PcUrl.extract("  https://example.com/a?b=1 "))
        assertEquals("http://host:8080", PcUrl.extract("http://host:8080"))
        assertNull(PcUrl.extract("file:///etc/passwd"))
        assertNull(PcUrl.extract("javascript:alert(1)"))
        assertNull(PcUrl.extract("calc.exe"))
        assertNull(PcUrl.extract("https://"))
        assertNull(PcUrl.extract("see https://example.com"))
        assertNull(PcUrl.extract(null))
        assertEquals("https://example.com/x", PcUrl.firstIn("Look at this https://example.com/x."))
        assertNull(PcUrl.firstIn("no links here"))
    }

    @Test
    fun picksPhoneLanAddress() {
        val addrs = listOf(
            InetAddress.getByName("fe80::1"),
            InetAddress.getByName("127.0.0.1"),
            InetAddress.getByName("192.168.1.23"),
        )
        assertEquals("192.168.1.23", PhoneAddress.pick(addrs))
        assertNull(PhoneAddress.pick(listOf(InetAddress.getByName("8.8.8.8"))))
    }

    private fun candidate(
        pkg: String = "com.chat",
        title: String = "Alex",
        text: String = "hello",
        ongoing: Boolean = false,
        summary: Boolean = false,
        fgs: Boolean = false,
        silent: Boolean = false,
    ) = MirrorCandidate(pkg, title, text, ongoing, summary, fgs, silent)

    @Test
    fun mirrorFilter() {
        val own = "io.github.ghostedlol.ultilauncher"
        assertTrue(NotificationMirrorFilter.shouldMirror(true, own, emptySet(), candidate()))
        // Never when the setting is off.
        assertFalse(NotificationMirrorFilter.shouldMirror(false, own, emptySet(), candidate()))
        assertFalse(NotificationMirrorFilter.shouldMirror(true, own, emptySet(), candidate(pkg = own)))
        assertFalse(NotificationMirrorFilter.shouldMirror(true, own, setOf("com.chat"), candidate()))
        assertFalse(NotificationMirrorFilter.shouldMirror(true, own, emptySet(), candidate(ongoing = true)))
        assertFalse(NotificationMirrorFilter.shouldMirror(true, own, emptySet(), candidate(summary = true)))
        assertFalse(NotificationMirrorFilter.shouldMirror(true, own, emptySet(), candidate(fgs = true)))
        assertFalse(NotificationMirrorFilter.shouldMirror(true, own, emptySet(), candidate(silent = true)))
        assertFalse(NotificationMirrorFilter.shouldMirror(true, own, emptySet(), candidate(title = " ", text = "")))
    }

    @Test
    fun dedupeKeyChangesWithContent() {
        val a = NotificationMirrorFilter.dedupeKey("k", "t", "one")
        assertEquals(a, NotificationMirrorFilter.dedupeKey("k", "t", "one"))
        assertNotEquals(a, NotificationMirrorFilter.dedupeKey("k", "t", "two"))
        assertTrue(NotificationMirrorFilter.dedupeKey("k".repeat(500), "t", "x").length < 300)
    }

    @Test
    fun codeModelCycles() {
        assertEquals("opus", CodeModel.Opus.model)
        assertEquals(CodeModel.Opus, CodeModel.Default.next())
        assertNull(CodeModel.Default.model)
    }
}
