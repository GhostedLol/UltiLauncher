package io.github.ghostedlol.ultilauncher.ui.home

import io.github.ghostedlol.ultilauncher.data.calendar.CalendarEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneOffset
import java.util.Locale

class GlanceTest {
    private val now = 1_700_000_000_000L
    private val min = 60_000L
    private fun ev(start: Long, end: Long = start + 30 * min, allDay: Boolean = false, title: String = "Sync") =
        CalendarEvent(1, title, start, end, allDay)

    private fun pick(events: List<CalendarEvent>, playing: Pair<String, String>? = null) =
        GlanceRules.pick(events, playing, now, is24Hour = true, zone = ZoneOffset.UTC, locale = Locale.UK)

    @Test fun eventSoonShowsMinutes() {
        assertEquals("In 25 min · Sync", pick(listOf(ev(now + 25 * min)))?.text)
    }

    @Test fun eventInProgressShowsNow() {
        assertEquals("Now · Sync", pick(listOf(ev(now - 5 * min)))?.text)
    }

    @Test fun laterEventShowsClockTime() {
        // 1_700_000_000_000 is 22:13:20 UTC; +2h = 00:13.
        assertEquals("00:13 · Sync", pick(listOf(ev(now + 120 * min)))?.text)
    }

    @Test fun farOrAllDayOrPastEventsAreSkipped() {
        assertNull(pick(listOf(ev(now + 4 * 60 * min), ev(now, allDay = true), ev(now - 60 * min, now - 1))))
    }

    @Test fun playingIsTheFallback() {
        val g = pick(listOf(ev(now + 5 * 60 * min)), "Song" to "Artist")
        assertTrue(g is Glance.Playing)
        assertEquals("Song · Artist", g?.text)
    }
}
