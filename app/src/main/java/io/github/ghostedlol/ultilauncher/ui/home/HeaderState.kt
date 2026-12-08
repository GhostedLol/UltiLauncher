package io.github.ghostedlol.ultilauncher.ui.home

import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Text for the home header ("8", "Tuesday", "December", "18:09") and the Claude greeting. */
data class HeaderState(
    val day: String,
    val weekday: String,
    val month: String,
    val time: String,
    /** "morning", "afternoon" or "evening", for "How can I help you this evening?". */
    val partOfDay: String = "evening",
) {
    companion object {
        fun from(now: ZonedDateTime, is24Hour: Boolean, locale: Locale): HeaderState {
            val timePattern = if (is24Hour) "HH:mm" else "h:mm"
            return HeaderState(
                day = now.dayOfMonth.toString(),
                weekday = now.dayOfWeek.getDisplayName(TextStyle.FULL, locale),
                // "LLLL" is the stand-alone month name (nominative in languages that inflect it).
                month = DateTimeFormatter.ofPattern("LLLL", locale).format(now),
                time = DateTimeFormatter.ofPattern(timePattern, locale).format(now),
                partOfDay = partOfDay(now.hour),
            )
        }

        fun partOfDay(hour: Int): String = when (hour) {
            in 5..11 -> "morning"
            in 12..16 -> "afternoon"
            else -> "evening"
        }
    }
}
