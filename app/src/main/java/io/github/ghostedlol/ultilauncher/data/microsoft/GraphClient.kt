package io.github.ghostedlol.ultilauncher.data.microsoft

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Tiny Microsoft Graph client over HttpURLConnection. Tokens are never logged. */
@Singleton
class GraphClient @Inject constructor() {

    /** Number of unread inbox messages, or null when the request failed. */
    suspend fun unreadCount(token: String): Int? =
        get(GraphParsers.UNREAD_PATH, token)?.let(GraphParsers::unreadCount)

    /**
     * Result is [Result.success] with the next online meeting (null when there is none in the
     * next 7 days), or a failure when Graph couldn't be reached.
     */
    suspend fun nextMeeting(token: String): Result<Meeting?> {
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val body = get(GraphParsers.calendarPath(now), token, mapOf("Prefer" to "outlook.timezone=\"${zone.id}\""))
            ?: return Result.failure(java.io.IOException("calendar request failed"))
        return Result.success(GraphParsers.nextMeeting(body, now, zone))
    }

    private suspend fun get(path: String, token: String, headers: Map<String, String> = emptyMap()): String? =
        withContext(Dispatchers.IO) {
            var conn: HttpURLConnection? = null
            try {
                conn = (URL(GraphParsers.BASE + path).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000
                    readTimeout = 15_000
                    setRequestProperty("Authorization", "Bearer $token")
                    setRequestProperty("Accept", "application/json")
                    headers.forEach { (k, v) -> setRequestProperty(k, v) }
                }
                if (conn.responseCode == HttpURLConnection.HTTP_OK) {
                    conn.inputStream.bufferedReader().use { it.readText() }
                } else {
                    null
                }
            } catch (_: java.io.IOException) {
                null
            } finally {
                conn?.disconnect()
            }
        }
}
