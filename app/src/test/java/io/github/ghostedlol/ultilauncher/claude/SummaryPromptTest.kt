package io.github.ghostedlol.ultilauncher.claude

import io.github.ghostedlol.ultilauncher.claude.summary.SummaryPromptBuilder
import io.github.ghostedlol.ultilauncher.notifications.NotificationItem
import io.github.ghostedlol.ultilauncher.notifications.NotificationPipeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SummaryPromptTest {
    private fun item(
        pkg: String = "a.b",
        title: String = "T",
        text: String = "body",
        time: Long = 0,
        category: String? = null,
        key: String = "$pkg$title$text$time",
    ) = NotificationItem(key, pkg, title, text, time, false, null, true, category)

    @Test fun clipCollapsesWhitespaceAndTruncates() {
        assertEquals("a b c", SummaryPromptBuilder.clip("a \n\t b\u0000 c ", 10))
        val clipped = SummaryPromptBuilder.clip("x".repeat(100), 10)
        assertEquals(10, clipped.length)
        assertTrue(clipped.endsWith("…"))
    }

    @Test fun ageLabels() {
        assertEquals("now", SummaryPromptBuilder.age(1000, 1000))
        assertEquals("5m ago", SummaryPromptBuilder.age(0, 5 * 60_000))
        assertEquals("3h ago", SummaryPromptBuilder.age(0, 3 * 3_600_000L))
        assertEquals("2d ago", SummaryPromptBuilder.age(0, 2 * 86_400_000L))
    }

    @Test fun linesIncludeAppTitleTextAndAge() {
        val p = SummaryPromptBuilder.build(listOf(item("com.x", "Hi", "Lunch?", 0)), 120_000) { "Chat" }
        assertTrue(p.user.contains("[Chat, 2m ago] Hi: Lunch?"))
        assertEquals(1, p.included)
        assertFalse(p.truncated)
    }

    @Test fun longTextIsTruncated() {
        val p = SummaryPromptBuilder.build(listOf(item(text = "y".repeat(1000))), 0) { it }
        assertFalse(p.user.contains("y".repeat(SummaryPromptBuilder.MAX_TEXT + 1)))
    }

    @Test fun itemCountAndTotalSizeAreCapped() {
        val many = (1..100).map { item(title = "t$it", text = "z".repeat(200), time = it.toLong()) }
        val p = SummaryPromptBuilder.build(many, 0) { it }
        assertTrue(p.included <= SummaryPromptBuilder.MAX_ITEMS)
        assertTrue(p.truncated)
        assertTrue(p.user.length < SummaryPromptBuilder.MAX_TOTAL_CHARS + 200)
        assertTrue(p.user.contains("not included"))
    }

    @Test fun pipelineDropsOwnMediaAndDuplicatesAndGroups() {
        val items = listOf(
            item("me", time = 9),
            item("m.p", category = "transport", time = 8),
            item("a", "Hi", "x", 1, key = "k1"),
            item("a", "Hi", "x", 5, key = "k2"),
            item("b", "Yo", "y", 3),
            item("a", "", "", 4),
        )
        val clean = NotificationPipeline.clean(items, "me")
        assertEquals(listOf("a", "b"), clean.map { it.packageName })
        assertEquals(5L, clean.first().postTime)
        assertEquals(mapOf("a" to 1, "b" to 1), NotificationPipeline.unreadByPackage(clean))
        assertEquals("a", NotificationPipeline.group(clean).first().packageName)
    }
}
