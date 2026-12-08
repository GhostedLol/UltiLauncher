package io.github.ghostedlol.ultilauncher.data.claude

import io.github.ghostedlol.ultilauncher.data.secrets.SecretKeys
import io.github.ghostedlol.ultilauncher.data.secrets.SecretStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/** Messages API over HttpURLConnection. The key is read from [SecretStore] per call and never logged. */
@Singleton
class ClaudeClient @Inject constructor(private val secrets: SecretStore) {

    /**
     * Streams a reply. Cancelling the collector closes the connection. Failures arrive as
     * [ClaudeException] in the flow (never the key, never the request body).
     */
    fun stream(request: ClaudeRequest): Flow<ClaudeEvent> = callbackFlow {
        val key = secrets.get(SecretKeys.ANTHROPIC_API_KEY)
        if (key.isNullOrBlank()) {
            close(ClaudeException(ClaudeErrorKind.InvalidKey, "No API key set"))
            return@callbackFlow
        }
        val body = request.toJson().toByteArray()
        var conn: HttpURLConnection? = null
        val reader = launch(Dispatchers.IO) {
            try {
                val c = open("$BASE/v1/messages", key, "POST").also { conn = it }
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json")
                c.setRequestProperty("Accept", "text/event-stream")
                c.setFixedLengthStreamingMode(body.size)
                c.outputStream.use { it.write(body) }
                val status = c.responseCode
                if (status !in 200..299) {
                    val err = runCatching { c.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull()
                    throw ClaudeException.fromHttp(status, err)
                }
                val parser = SseParser()
                c.inputStream.bufferedReader().use { r ->
                    while (isActive) {
                        val line = r.readLine() ?: break
                        val event = parser.feed(line) ?: continue
                        if (event is ClaudeEvent.StreamError) {
                            throw ClaudeException.fromStreamError(event.type, event.message)
                        }
                        send(event)
                    }
                }
                parser.finish()?.let { send(it) }
                close()
            } catch (e: ClaudeException) {
                close(e)
            } catch (e: IOException) {
                // A cancelled collector disconnects the socket, which lands here; close() is then a no-op.
                close(ClaudeException(ClaudeErrorKind.Offline))
            } catch (e: Exception) {
                close(ClaudeException(ClaudeErrorKind.Unknown, e.javaClass.simpleName))
            }
        }
        awaitClose {
            reader.cancel()
            conn?.disconnect()
        }
    }.flowOn(Dispatchers.IO)

    /** Free check that the key works: lists one model. Returns null when fine, else the problem. */
    suspend fun testKey(key: String): ClaudeException? = withContext(Dispatchers.IO) {
        var conn: HttpURLConnection? = null
        try {
            val c = open("$BASE/v1/models?limit=1", key.trim(), "GET").also { conn = it }
            val status = c.responseCode
            if (status in 200..299) {
                null
            } else {
                ClaudeException.fromHttp(status, runCatching { c.errorStream?.bufferedReader()?.use { it.readText() } }.getOrNull())
            }
        } catch (e: IOException) {
            ClaudeException(ClaudeErrorKind.Offline)
        } finally {
            conn?.disconnect()
        }
    }

    private fun open(url: String, key: String, method: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 15_000
            readTimeout = 120_000 // The API sends pings while thinking, so silence this long means a dead link.
            setRequestProperty("x-api-key", key)
            setRequestProperty("anthropic-version", API_VERSION)
        }

    private companion object {
        const val BASE = "https://api.anthropic.com"
        const val API_VERSION = "2023-06-01"
    }
}
