package io.github.ghostedlol.ultilauncher.browser.cookies

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** One cookie from an export file. [expiresAt] is epoch seconds, null for a session cookie. */
data class CookieRecord(
    val domain: String,
    val name: String,
    val value: String,
    val path: String = "/",
    val secure: Boolean = false,
    val httpOnly: Boolean = false,
    val expiresAt: Long? = null,
    /** "Lax", "Strict", "None" or null (unspecified). */
    val sameSite: String? = null,
    /** True when the cookie must not be sent to subdomains (no Domain attribute). */
    val hostOnly: Boolean = false,
) {
    /** Cookie values are live credentials. */
    override fun toString(): String = "CookieRecord(domain=$domain, name=$name)"

    val host: String get() = domain.trimStart('.')
}

class CookieParseException(message: String) : Exception(message)

object CookieParsers {
    /** Picks the format from the content: JSON if it starts with `[` or `{`, else Netscape. */
    fun parse(text: String): List<CookieRecord> {
        val t = text.removePrefix("\uFEFF").trimStart()
        return if (t.startsWith("[") || t.startsWith("{")) parseJson(t) else parseNetscape(t)
    }

    /** Netscape / curl cookies.txt: `domain \t includeSubdomains \t path \t secure \t expiry \t name \t value`. */
    fun parseNetscape(text: String): List<CookieRecord> {
        val out = ArrayList<CookieRecord>()
        for (raw in text.removePrefix("\uFEFF").lineSequence()) {
            var line = raw.trimEnd('\r', '\n')
            if (line.isBlank()) continue
            var httpOnly = false
            if (line.startsWith("#HttpOnly_")) {
                httpOnly = true
                line = line.removePrefix("#HttpOnly_")
            } else if (line.trimStart().startsWith("#")) {
                continue
            }
            var f = line.split('\t')
            if (f.size < 6) f = line.trim().split(Regex("\\s+"), limit = 7)
            if (f.size < 6) continue
            val domain = f[0].trim()
            if (domain.isEmpty()) continue
            val includeSub = f[1].trim().equals("TRUE", ignoreCase = true)
            val expiry = f[4].trim().toLongOrNull() ?: continue
            val name = f[5]
            if (name.isEmpty()) continue
            out.add(
                CookieRecord(
                    domain = domain,
                    name = name,
                    value = f.getOrElse(6) { "" },
                    path = f[2].ifBlank { "/" },
                    secure = f[3].trim().equals("TRUE", ignoreCase = true),
                    httpOnly = httpOnly,
                    expiresAt = expiry.takeIf { it > 0 },
                    hostOnly = !includeSub && !domain.startsWith("."),
                ),
            )
        }
        return out
    }

    /**
     * JSON from "Export cookies" extensions (Cookie-Editor, EditThisCookie, Get cookies.txt LOCALLY JSON):
     * an array, or an object with a `cookies` array, of
     * `{domain, name, value, path, secure, httpOnly, expirationDate, sameSite, hostOnly, session}`.
     */
    fun parseJson(text: String): List<CookieRecord> {
        val arr = try {
            val t = text.removePrefix("\uFEFF").trim()
            if (t.startsWith("[")) JSONArray(t) else JSONObject(t).optJSONArray("cookies") ?: throw CookieParseException("No cookies array in the JSON file")
        } catch (e: JSONException) {
            throw CookieParseException("Not valid JSON: ${e.message}")
        }
        val out = ArrayList<CookieRecord>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val name = o.optString("name")
            var domain = o.optString("domain")
            if (domain.isEmpty()) domain = o.optString("url").let { u -> runCatching { java.net.URI(u).host }.getOrNull().orEmpty() }
            if (name.isEmpty() || domain.isEmpty()) continue
            val session = o.optBoolean("session", false)
            val exp = when {
                session -> null
                o.has("expirationDate") -> o.optDouble("expirationDate").takeIf { !it.isNaN() && it > 0 }?.toLong()
                o.has("expires") -> o.optDouble("expires").takeIf { !it.isNaN() && it > 0 }?.toLong()
                else -> null
            }
            out.add(
                CookieRecord(
                    domain = domain,
                    name = name,
                    value = o.optString("value"),
                    path = o.optString("path").ifBlank { "/" },
                    secure = o.optBoolean("secure", false),
                    httpOnly = o.optBoolean("httpOnly", false),
                    expiresAt = exp,
                    sameSite = sameSite(o.optString("sameSite")),
                    hostOnly = if (o.has("hostOnly")) o.optBoolean("hostOnly") else !domain.startsWith("."),
                ),
            )
        }
        return out
    }

    private fun sameSite(raw: String): String? = when (raw.lowercase()) {
        "lax" -> "Lax"
        "strict" -> "Strict"
        "none", "no_restriction" -> "None"
        else -> null
    }
}

/** Turns a [CookieRecord] into the URL and Set-Cookie string for `CookieManager.setCookie`. */
object CookieSetString {
    private val EXPIRES = DateTimeFormatter.ofPattern("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).withZone(ZoneOffset.UTC)

    fun isExpired(c: CookieRecord, nowSeconds: Long) = c.expiresAt != null && c.expiresAt <= nowSeconds

    private fun needsSecure(c: CookieRecord) =
        c.secure || c.name.startsWith("__Host-") || c.name.startsWith("__Secure-") || c.sameSite == "None"

    fun url(c: CookieRecord): String = "${if (needsSecure(c)) "https" else "http"}://${c.host}${c.path.let { if (it.startsWith("/")) it else "/$it" }}"

    fun build(c: CookieRecord): String = buildString {
        append(c.name).append('=').append(c.value)
        val hostPrefix = c.name.startsWith("__Host-")
        if (!c.hostOnly && !hostPrefix) append("; Domain=").append(c.host)
        append("; Path=").append(if (hostPrefix) "/" else c.path)
        c.expiresAt?.let { append("; Expires=").append(EXPIRES.format(Instant.ofEpochSecond(it))) }
        if (needsSecure(c)) append("; Secure")
        if (c.httpOnly) append("; HttpOnly")
        c.sameSite?.let { append("; SameSite=").append(it) }
    }
}
