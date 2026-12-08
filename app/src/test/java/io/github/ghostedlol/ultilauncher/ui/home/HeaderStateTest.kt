package io.github.ghostedlol.ultilauncher.ui.home

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class HeaderStateTest {

    private val evening = ZonedDateTime.of(2026, 12, 8, 18, 9, 0, 0, ZoneId.of("Europe/London"))

    @Test
    fun `24-hour header matches the mockup`() {
        val state = HeaderState.from(evening, is24Hour = true, locale = Locale.UK)
        assertEquals(HeaderState(day = "8", weekday = "Tuesday", month = "December", time = "18:09"), state)
    }

    @Test
    fun `12-hour clock drops the leading zero and the period`() {
        val state = HeaderState.from(evening, is24Hour = false, locale = Locale.US)
        assertEquals("6:09", state.time)
    }

    @Test
    fun `single-digit morning hour keeps two digits in 24-hour mode`() {
        val state = HeaderState.from(evening.withHour(7).withMinute(5), is24Hour = true, locale = Locale.UK)
        assertEquals("07:05", state.time)
    }

    @Test
    fun `month uses the stand-alone form`() {
        val state = HeaderState.from(evening, is24Hour = true, locale = Locale.forLanguageTag("ru"))
        assertEquals("декабрь", state.month)
    }
}
