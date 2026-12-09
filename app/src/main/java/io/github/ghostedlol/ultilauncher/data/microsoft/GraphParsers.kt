package io.github.ghostedlol.ultilauncher.data.microsoft

import org.json.JSONObject
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.temporal.ChronoField

/** Pure Microsoft Graph JSON parsing and request building (unit tested). */
object GraphParsers {

    const val BASE = "https://graph.microsoft.com/v1.0"

    const val UNREAD_PATH = "/me/mailFolders/inbox?\$select=unreadItemCount"

    const val ME_PATH = "/me?\$select=displayName,mail,userPrincipalName"

    /** Calendar view for the next 7 days, first 10 events by start. */
    fun calendarPath(now: Instant): String {
        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC)
        val from = fmt.format(now)
        val to = fmt.format(now.plusSeconds(7 * 24 * 3600L))
        return "/me/calendarView?startDateTime=$from&endDateTime=$to" +
            "&\$orderby=start/dateTime&\$top=10" +
            "&\$select=subject,start,end,isOnlineMeeting,onlineMeeting,onlineMeetingUrl"
    }

    fun unreadCount(json: String): Int? =
        runCatching { JSONObject(json).getInt("unreadItemCount") }.getOrNull()?.takeIf { it >= 0 }

    /** `displayName` of /me, falling back to the mail address. */
    fun accountName(json: String): String? = runCatching {
        val o = JSONObject(json)
        o.optString("displayName").ifBlank { o.optString("mail").ifBlank { o.optString("userPrincipalName") } }
    }.getOrNull()?.takeIf { it.isNotBlank() }

    /**
     * The first event that is an online meeting with a join link and hasn't ended yet.
     * Graph returns local date-times in the zone we asked for with the Prefer header
     * ([deviceZone]); an explicit IANA `timeZone` on the event wins when present.
     */
    fun nextMeeting(json: String, now: Instant, deviceZone: ZoneId): Meeting? = runCatching {
        val events = JSONObject(json).getJSONArray("value")
        for (i in 0 until events.length()) {
            val e = events.getJSONObject(i)
            if (!e.optBoolean("isOnlineMeeting", false)) continue
            val join = e.optJSONObject("onlineMeeting")?.optString("joinUrl").orEmpty()
                .ifBlank { e.optString("onlineMeetingUrl", "") }
                .takeIf { it.isNotBlank() && it != "null" } ?: continue
            val start = instant(e.getJSONObject("start"), deviceZone) ?: continue
            val end = instant(e.getJSONObject("end"), deviceZone) ?: continue
            if (end <= now) continue
            val subject = e.optString("subject").ifBlank { "Meeting" }
            return@runCatching Meeting(subject, start, end, join)
        }
        null
    }.getOrNull()

    private val dateTime: DateTimeFormatter = DateTimeFormatterBuilder()
        .append(DateTimeFormatter.ISO_LOCAL_DATE)
        .appendLiteral('T')
        .appendValue(ChronoField.HOUR_OF_DAY, 2).appendLiteral(':')
        .appendValue(ChronoField.MINUTE_OF_HOUR, 2).appendLiteral(':')
        .appendValue(ChronoField.SECOND_OF_MINUTE, 2)
        .optionalStart().appendFraction(ChronoField.NANO_OF_SECOND, 0, 9, true).optionalEnd()
        .toFormatter()

    private fun instant(obj: JSONObject, deviceZone: ZoneId): Instant? {
        val text = obj.optString("dateTime").takeIf { it.isNotBlank() } ?: return null
        val zoneName = obj.optString("timeZone")
        val zone = try {
            when {
                zoneName.equals("UTC", true) -> ZoneOffset.UTC
                zoneName.contains('/') -> ZoneId.of(zoneName)
                else -> deviceZone // Windows zone names like "W. Europe Standard Time"
            }
        } catch (_: DateTimeException) {
            deviceZone
        }
        return try {
            LocalDateTime.parse(text, dateTime).atZone(zone).toInstant()
        } catch (_: DateTimeException) {
            null
        }
    }
}
