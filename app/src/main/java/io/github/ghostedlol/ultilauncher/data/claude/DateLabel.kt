package io.github.ghostedlol.ultilauncher.data.claude

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** "Today", "Yesterday", "12 Mar" or "12 Mar 2025" for the Recents and Projects lists. */
object DateLabel {
    fun format(millis: Long, nowMillis: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String {
        val day = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
        return when {
            day == today -> "Today"
            day == today.minusDays(1) -> "Yesterday"
            day.year == today.year -> day.format(DateTimeFormatter.ofPattern("d MMM", locale))
            else -> day.format(DateTimeFormatter.ofPattern("d MMM yyyy", locale))
        }
    }
}
