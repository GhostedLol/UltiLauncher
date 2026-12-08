package io.github.ghostedlol.ultilauncher.ui.claude

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClaudeComposerTest {
    @Test
    fun escapesQuotesBackslashesAndNewlines() {
        assertEquals("\"a\\\"b\\\\c\\nd\\re\\tf\"", ClaudeComposer.jsString("a\"b\\c\nd\re\tf"))
    }

    @Test
    fun escapesHtmlAndLineSeparators() {
        assertEquals("\"\\u003c/script\\u003e\\u0026\\u2028\\u0000\"", ClaudeComposer.jsString("</script>&\u2028\u0000"))
    }

    @Test
    fun keepsUnicodeText() {
        assertEquals("\"héllo 日本 😀\"", ClaudeComposer.jsString("héllo 日本 😀"))
    }

    @Test
    fun injectionAttemptStaysInsideTheLiteral() {
        val script = ClaudeComposer.fillScript("\"); alert(1); (\"")
        assertTrue(script.endsWith("(\"\\\"); alert(1); (\\\"\")"))
    }

    @Test
    fun parsesEvaluateJavascriptResults() {
        assertEquals("ready", ClaudeComposer.parseResult("\"ready\""))
        assertEquals("", ClaudeComposer.parseResult(null))
        assertEquals("null", ClaudeComposer.parseResult("null"))
    }
}
