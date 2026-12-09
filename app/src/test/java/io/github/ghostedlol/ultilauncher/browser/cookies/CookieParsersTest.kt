package io.github.ghostedlol.ultilauncher.browser.cookies

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CookieParsersTest {
    @Test fun netscape() {
        val txt = "# Netscape HTTP Cookie File\n\n" +
            ".example.com\tTRUE\t/\tTRUE\t1893456000\tsid\tabc123\n" +
            "#HttpOnly_www.example.com\tFALSE\t/app\tFALSE\t0\ttoken\txyz\n" +
            "bad line\n"
        val c = CookieParsers.parse(txt)
        assertEquals(2, c.size)
        assertEquals(CookieRecord(".example.com", "sid", "abc123", "/", secure = true, expiresAt = 1893456000, hostOnly = false), c[0])
        assertTrue(c[1].httpOnly)
        assertTrue(c[1].hostOnly)
        assertNull(c[1].expiresAt)
        assertEquals("/app", c[1].path)
    }

    @Test fun netscapeEmptyValue() {
        val c = CookieParsers.parseNetscape("a.com\tFALSE\t/\tFALSE\t10\tname\t\n")
        assertEquals("", c.single().value)
    }

    @Test fun jsonArray() {
        val json = """[
          {"domain":".example.com","name":"a","value":"1","path":"/","secure":true,"httpOnly":true,"expirationDate":1893456000.5,"sameSite":"no_restriction","hostOnly":false},
          {"domain":"x.org","name":"b","value":"2","session":true,"sameSite":"lax","hostOnly":true},
          {"name":"nodomain","value":"3"}
        ]"""
        val c = CookieParsers.parse(json)
        assertEquals(2, c.size)
        assertEquals(1893456000L, c[0].expiresAt)
        assertEquals("None", c[0].sameSite)
        assertTrue(c[0].httpOnly)
        assertNull(c[1].expiresAt)
        assertEquals("Lax", c[1].sameSite)
        assertTrue(c[1].hostOnly)
    }

    @Test fun jsonObjectWithCookiesKey() {
        assertEquals(1, CookieParsers.parse("""{"cookies":[{"domain":"a.com","name":"n","value":"v"}]}""").size)
    }

    @Test(expected = CookieParseException::class) fun badJson() {
        CookieParsers.parse("[{oops")
    }

    @Test fun setCookieString() {
        val c = CookieRecord(".example.com", "sid", "v", "/", secure = true, httpOnly = true, expiresAt = 1893456000, sameSite = "Lax")
        assertEquals(
            "sid=v; Domain=example.com; Path=/; Expires=Tue, 01 Jan 2030 00:00:00 GMT; Secure; HttpOnly; SameSite=Lax",
            CookieSetString.build(c),
        )
        assertEquals("https://example.com/", CookieSetString.url(c))
    }

    @Test fun hostOnlyAndPrefixes() {
        val host = CookieRecord("a.com", "k", "v", "/p", hostOnly = true)
        assertFalse("Domain" in CookieSetString.build(host))
        assertEquals("http://a.com/p", CookieSetString.url(host))
        val h = CookieRecord(".a.com", "__Host-s", "v", "/x")
        val s = CookieSetString.build(h)
        assertEquals("__Host-s=v; Path=/; Secure", s)
        assertEquals("https://a.com/x", CookieSetString.url(h))
    }

    @Test fun expiry() {
        val c = CookieRecord("a.com", "k", "v", expiresAt = 100)
        assertTrue(CookieSetString.isExpired(c, 200))
        assertFalse(CookieSetString.isExpired(c.copy(expiresAt = null), 200))
    }

    @Test fun toStringHidesValue() {
        assertFalse("topsecret" in CookieRecord("a.com", "k", "topsecret").toString())
    }
}
