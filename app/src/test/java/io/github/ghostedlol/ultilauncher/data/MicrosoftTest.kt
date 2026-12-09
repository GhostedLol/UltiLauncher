package io.github.ghostedlol.ultilauncher.data

import io.github.ghostedlol.ultilauncher.data.microsoft.GraphParsers
import io.github.ghostedlol.ultilauncher.data.microsoft.MicrosoftConfig
import io.github.ghostedlol.ultilauncher.ui.home.tiles.meetingTime
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class MicrosoftTest {

    private val london = ZoneId.of("Europe/London")
    private val now = Instant.parse("2026-12-08T09:00:00Z")

    @Test
    fun unreadCount() {
        assertEquals(7, GraphParsers.unreadCount("""{"@odata.context":"x","unreadItemCount":7,"id":"a"}"""))
        assertNull(GraphParsers.unreadCount("""{"error":{"code":"InvalidAuthenticationToken"}}"""))
        assertNull(GraphParsers.unreadCount("not json"))
    }

    @Test
    fun accountNameFallsBack() {
        assertEquals("Ada", GraphParsers.accountName("""{"displayName":"Ada","mail":"a@b.c"}"""))
        assertEquals("a@b.c", GraphParsers.accountName("""{"displayName":"","mail":"a@b.c"}"""))
        assertNull(GraphParsers.accountName("{}"))
    }

    @Test
    fun picksFirstOnlineMeetingWithJoinUrl() {
        val json = """
        {"value":[
          {"subject":"Lunch","isOnlineMeeting":false,
           "start":{"dateTime":"2026-12-08T12:00:00.0000000","timeZone":"Europe/London"},
           "end":{"dateTime":"2026-12-08T13:00:00.0000000","timeZone":"Europe/London"}},
          {"subject":"Standup","isOnlineMeeting":true,
           "onlineMeeting":{"joinUrl":"https://teams.microsoft.com/l/meetup-join/abc"},
           "start":{"dateTime":"2026-12-08T14:30:00.0000000","timeZone":"Europe/London"},
           "end":{"dateTime":"2026-12-08T15:00:00.0000000","timeZone":"Europe/London"}},
          {"subject":"Later","isOnlineMeeting":true,"onlineMeetingUrl":"https://example.com/later",
           "start":{"dateTime":"2026-12-09T09:00:00.0000000","timeZone":"Europe/London"},
           "end":{"dateTime":"2026-12-09T10:00:00.0000000","timeZone":"Europe/London"}}
        ]}"""
        val m = GraphParsers.nextMeeting(json, now, london)
        assertNotNull(m)
        assertEquals("Standup", m!!.subject)
        assertEquals("https://teams.microsoft.com/l/meetup-join/abc", m.joinUrl)
        assertEquals(Instant.parse("2026-12-08T14:30:00Z"), m.start)
    }

    @Test
    fun fallsBackToOnlineMeetingUrlAndSkipsEnded() {
        val json = """
        {"value":[
          {"subject":"Done","isOnlineMeeting":true,"onlineMeeting":{"joinUrl":"https://t/done"},
           "start":{"dateTime":"2026-12-08T07:00:00.0000000","timeZone":"UTC"},
           "end":{"dateTime":"2026-12-08T08:00:00.0000000","timeZone":"UTC"}},
          {"subject":"Sync","isOnlineMeeting":true,"onlineMeeting":null,"onlineMeetingUrl":"https://t/sync",
           "start":{"dateTime":"2026-12-08T10:00:00.0000000","timeZone":"W. Europe Standard Time"},
           "end":{"dateTime":"2026-12-08T10:30:00.0000000","timeZone":"W. Europe Standard Time"}}
        ]}"""
        val m = GraphParsers.nextMeeting(json, now, london)!!
        assertEquals("Sync", m.subject)
        assertEquals("https://t/sync", m.joinUrl)
        // Windows zone names fall back to the device zone (London, UTC+0 in December).
        assertEquals(Instant.parse("2026-12-08T10:00:00Z"), m.start)
    }

    @Test
    fun noMeetingWhenNoneOnlineOrBadJson() {
        assertNull(GraphParsers.nextMeeting("""{"value":[]}""", now, london))
        assertNull(GraphParsers.nextMeeting("garbage", now, london))
        val noLink = """{"value":[{"subject":"x","isOnlineMeeting":true,
            "start":{"dateTime":"2026-12-08T10:00:00","timeZone":"UTC"},
            "end":{"dateTime":"2026-12-08T11:00:00","timeZone":"UTC"}}]}"""
        assertNull(GraphParsers.nextMeeting(noLink, now, london))
    }

    @Test
    fun calendarPathHasWindowAndSelect() {
        val path = GraphParsers.calendarPath(now)
        assertTrue(path.contains("startDateTime=2026-12-08T09:00:00Z"))
        assertTrue(path.contains("endDateTime=2026-12-15T09:00:00Z"))
        assertTrue(path.contains("\$orderby=start/dateTime"))
        assertTrue(path.contains("\$top=10"))
        assertTrue(path.contains("onlineMeetingUrl"))
    }

    @Test
    fun signatureHashIsBase64OfSha1() {
        // SHA-1("abc") = a9993e364706816aba3e25717850c26c9cd0d89d
        assertEquals("qZk+NkcGgWq6PiVxeFDCbJzQ2J0=", MicrosoftConfig.signatureHash("abc".toByteArray()))
    }

    @Test
    fun redirectUriUrlEncodesHash() {
        assertEquals(
            "msauth://io.github.ghostedlol.ultilauncher.debug/qZk%2BNkc%2FGg%3D",
            MicrosoftConfig.redirectUri("io.github.ghostedlol.ultilauncher.debug", "qZk+Nkc/Gg="),
        )
    }

    @Test
    fun msalConfigJson() {
        val o = JSONObject(MicrosoftConfig.json("client-123", "msauth://p/h"))
        assertEquals("client-123", o.getString("client_id"))
        assertEquals("msauth://p/h", o.getString("redirect_uri"))
        assertEquals("SINGLE", o.getString("account_mode"))
        assertEquals(
            "AzureADandPersonalMicrosoftAccount",
            o.getJSONArray("authorities").getJSONObject(0).getJSONObject("audience").getString("type"),
        )
        assertEquals(listOf("User.Read", "Mail.Read", "Calendars.Read"), MicrosoftConfig.SCOPES)
    }

    @Test
    fun meetingTimeLabels() {
        val zone = ZoneId.of("UTC")
        val today = Instant.parse("2026-12-08T14:30:00Z")
        assertEquals("14:30", meetingTime(today, now, zone, true, Locale.UK))
        assertEquals("Tomorrow 09:00", meetingTime(Instant.parse("2026-12-09T09:00:00Z"), now, zone, true, Locale.UK))
        assertEquals("Fri 09:00", meetingTime(Instant.parse("2026-12-11T09:00:00Z"), now, zone, true, Locale.UK))
    }
}
