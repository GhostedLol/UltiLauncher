package io.github.ghostedlol.ultilauncher.ui.home

import io.github.ghostedlol.ultilauncher.data.calendar.CalendarEvent
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One line under the date, like Pixel's At a Glance. */
sealed interface Glance {
    val text: String

    data class Event(val event: CalendarEvent, override val text: String) : Glance
    data class Playing(override val text: String) : Glance
}

object GlanceRules {
    /** How far ahead an event shows. */
    const val LOOKAHEAD_MS = 3 * 60 * 60_000L

    /**
     * The event happening now or starting within three hours wins; otherwise what's playing.
     * All-day events are skipped (they'd sit there all day). Null means show nothing.
     */
    fun pick(
        events: List<CalendarEvent>,
        playing: Pair<String, String>?,
        now: Long,
        is24Hour: Boolean,
        zone: ZoneId = ZoneId.systemDefault(),
        locale: Locale = Locale.getDefault(),
    ): Glance? {
        val event = events
            .filter { !it.allDay && it.end > now && it.begin - now <= LOOKAHEAD_MS }
            .minByOrNull { it.begin }
        if (event != null) {
            val minutes = ((event.begin - now) / 60_000L).toInt()
            val whenText = when {
                event.begin <= now -> "Now"
                minutes < 1 -> "Starting"
                minutes < 60 -> "In $minutes min"
                else -> DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", locale)
                    .format(Instant.ofEpochMilli(event.begin).atZone(zone))
            }
            return Glance.Event(event, "$whenText · ${event.title.ifBlank { "Event" }}")
        }
        if (playing != null) {
            val (title, artist) = playing
            return Glance.Playing(if (artist.isBlank()) title else "$title · $artist")
        }
        return null
    }
}
