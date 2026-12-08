package io.github.ghostedlol.ultilauncher.data

import io.github.ghostedlol.ultilauncher.data.calendar.CalendarEvent
import io.github.ghostedlol.ultilauncher.data.stocks.StocksRepository
import io.github.ghostedlol.ultilauncher.data.weather.WeatherRepository
import io.github.ghostedlol.ultilauncher.ui.home.tiles.ago
import io.github.ghostedlol.ultilauncher.ui.home.tiles.eventTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ParsersTest {

    @Test
    fun `parses a Yahoo chart response`() {
        val json = """
            {"chart":{"result":[{"meta":{"symbol":"AAPL","shortName":"Apple Inc.","currency":"USD",
            "regularMarketPrice":201.5,"chartPreviousClose":200.0},
            "indicators":{"quote":[{"close":[200.1,null,201.0,201.5]}]}}],"error":null}}
        """.trimIndent()
        val quote = StocksRepository.parse(json)!!
        assertEquals("Apple Inc.", quote.name)
        assertEquals(listOf(200.1, 201.0, 201.5), quote.points)
        assertEquals(0.75, quote.changePercent, 0.0001)
    }

    @Test
    fun `Yahoo error gives no quote`() {
        assertNull(StocksRepository.parse("""{"chart":{"result":null,"error":{"code":"Not Found"}}}"""))
    }

    @Test
    fun `symbols are cleaned`() {
        assertEquals(listOf("AAPL", "^GSPC", "BTC-USD"), StocksRepository.parseSymbols(" aapl, ^gspc ,,BTC-USD aapl"))
    }

    @Test
    fun `parses an Open-Meteo response`() {
        val json = """{"current":{"temperature_2m":17.4,"weather_code":2},"daily":{"temperature_2m_max":[21.0],"temperature_2m_min":[11.2]}}"""
        val weather = WeatherRepository.parse(json, "°C")!!
        assertEquals(17.4, weather.temperature, 0.0)
        assertEquals("Partly cloudy", weather.description)
        assertEquals(21.0, weather.high!!, 0.0)
    }

    @Test
    fun `event times are relative to today`() {
        val zone = ZoneId.of("Australia/Sydney")
        val now = ZonedDateTime.of(2026, 12, 8, 9, 0, 0, 0, zone)
        fun at(day: Int, hour: Int) = ZonedDateTime.of(2026, 12, day, hour, 0, 0, 0, zone).toInstant().toEpochMilli()
        val today = CalendarEvent(1, "Standup", at(8, 14), at(8, 15), allDay = false)
        val tomorrow = CalendarEvent(2, "Dentist", at(9, 10), at(9, 11), allDay = false)
        val shortTime = java.time.format.DateTimeFormatter.ofLocalizedTime(java.time.format.FormatStyle.SHORT)
        assertEquals(ZonedDateTime.of(2026, 12, 8, 14, 0, 0, 0, zone).format(shortTime), eventTime(today, now.toInstant().toEpochMilli(), zone))
        assertEquals(true, eventTime(tomorrow, now.toInstant().toEpochMilli(), zone).startsWith("Tomorrow"))
    }

    @Test
    fun `ages are short`() {
        assertEquals("now", ago(1_000, now = 20_000))
        assertEquals("5m", ago(0, now = 5 * 60_000))
        assertEquals("2h", ago(0, now = 2 * 3_600_000))
    }
}
