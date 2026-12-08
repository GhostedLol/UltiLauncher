package io.github.ghostedlol.ultilauncher.ui.home.tiles

import io.github.ghostedlol.ultilauncher.data.calendar.CalendarEvent
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

/** "14:00", "Tomorrow 9:30", "Fri 18:00" or "All day". */
fun eventTime(event: CalendarEvent, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
    // All-day events are stored in UTC midnight.
    val start = Instant.ofEpochMilli(event.begin).atZone(if (event.allDay) ZoneId.of("UTC") else zone)
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val day = start.toLocalDate()
    val dayLabel = when (day) {
        today -> ""
        today.plusDays(1) -> "Tomorrow"
        else -> day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    }
    val time = if (event.allDay) "All day" else start.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
    return listOf(dayLabel, time).filter { it.isNotEmpty() }.joinToString(" ")
}

/** "now", "5m", "3h", "2d". */
fun ago(time: Long, now: Long = System.currentTimeMillis()): String {
    val minutes = abs(now - time) / 60_000
    return when {
        minutes < 1 -> "now"
        minutes < 60 -> "${minutes}m"
        minutes < 24 * 60 -> "${minutes / 60}h"
        else -> "${minutes / (24 * 60)}d"
    }
}

fun isToday(millis: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
    Instant.ofEpochMilli(millis).atZone(zone).toLocalDate() == LocalDate.now(zone)

/** "1.2 GB", "512 MB". */
fun bytes(value: Long): String {
    val gb = value / 1_000_000_000.0
    return if (gb >= 1) String.format(Locale.getDefault(), "%.1f GB", gb) else "${value / 1_000_000} MB"
}

fun price(value: Double): String = String.format(Locale.getDefault(), if (value >= 1000) "%,.0f" else "%,.2f", value)

fun percent(value: Double): String = String.format(Locale.getDefault(), "%+.2f%%", value)
