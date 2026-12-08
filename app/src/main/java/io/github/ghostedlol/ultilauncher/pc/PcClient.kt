package io.github.ghostedlol.ultilauncher.pc

import org.json.JSONObject
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.UUID
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager

class PcException(message: String, val code: Int = 0, cause: Throwable? = null) : IOException(message, cause) {
    /** The PC no longer knows this phone (revoked or re-installed). */
    val unauthorized: Boolean get() = code == 401
}

/**
 * Trusts exactly one certificate: the one whose SHA-256 was in the pairing QR code.
 * The PC's certificate is self-signed, so there is no chain to validate; the pin is the trust.
 */
@Suppress("CustomX509TrustManager") // Pins one fingerprint; never trusts anything else.
class PinnedTrustManager(private val pinnedFingerprint: String) : X509TrustManager {
    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        throw CertificateException("Client certificates are not used")
    }

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        val leaf = chain?.firstOrNull() ?: throw CertificateException("No certificate presented")
        if (!Fingerprints.matches(leaf.encoded, pinnedFingerprint)) {
            throw CertificateException("PC certificate does not match the one that was paired")
        }
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
}

/** Blocking HTTPS client for the companion. Call from Dispatchers.IO. No third-party HTTP library. */
class PcClient(
    private val host: String,
    private val port: Int,
    fingerprint: String,
    private val token: String?,
) {
    constructor(p: PcPairing) : this(p.host, p.port, p.fingerprint, p.token)

    private val socketFactory: SSLSocketFactory = SSLContext.getInstance("TLS").apply {
        init(null, arrayOf(PinnedTrustManager(fingerprint)), null)
    }.socketFactory

    // The cert is self-signed for the PC's name, not its IP: accept only the host we paired with.
    private val hostnameVerifier = HostnameVerifier { hostname, _ -> hostname == host }

    private fun open(path: String, method: String, readTimeoutMs: Int = 10_000): HttpsURLConnection {
        val conn = URL("https", host, port, path).openConnection() as HttpsURLConnection
        conn.sslSocketFactory = socketFactory
        conn.hostnameVerifier = hostnameVerifier
        conn.requestMethod = method
        conn.connectTimeout = 4_000
        conn.readTimeout = readTimeoutMs
        token?.let { conn.setRequestProperty("Authorization", "Bearer $it") }
        return conn
    }

    private fun HttpURLConnection.checked(): HttpURLConnection {
        val code = responseCode
        if (code !in 200..299) {
            val detail = runCatching { JSONObject(errorStream?.bufferedReader()?.readText().orEmpty()).optString("detail") }.getOrDefault("")
            throw PcException(detail.ifBlank { "PC answered $code" }, code)
        }
        return this
    }

    private fun <T> call(path: String, method: String = "GET", body: String? = null, read: (HttpURLConnection) -> T): T {
        val conn = open(path, method)
        try {
            if (body != null) {
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.outputStream.use { it.write(body.toByteArray()) }
            }
            return read(conn.checked())
        } catch (e: PcException) {
            throw e
        } catch (e: IOException) {
            throw PcException(e.message ?: "Can't reach the PC", cause = e)
        } finally {
            conn.disconnect()
        }
    }

    private fun text(c: HttpURLConnection) = c.inputStream.bufferedReader().readText()

    /** Round-trip time of a tiny request, in ms. */
    fun ping(): Long {
        val start = System.nanoTime()
        call("/api/health") { text(it) }
        return (System.nanoTime() - start) / 1_000_000
    }

    fun status(): PcStatus = call("/api/status") { PcStatus.parse(text(it)) } ?: throw PcException("Unreadable status from PC")

    fun getClipboard(): String = call("/api/clipboard") { JSONObject(text(it)).optString("text") }

    fun setClipboard(value: String) {
        call("/api/clipboard", "POST", JSONObject().put("text", value).toString()) { text(it) }
    }

    fun listFiles(): List<PcFile> = call("/api/files") { PcFile.parseList(text(it)) }

    fun forgetFile(id: String) {
        call("/api/files/${java.net.URLEncoder.encode(id, "UTF-8")}", "DELETE") { text(it) }
    }

    fun power(action: PowerAction) {
        call("/api/power/${action.path}", "POST", JSONObject().put("confirm", true).toString()) { text(it) }
    }

    /** Streams [input] to the PC as a multipart upload. [size] < 0 means unknown. */
    fun upload(name: String, size: Long, input: InputStream, onProgress: (Long) -> Unit) {
        val boundary = "----UltiLauncher" + UUID.randomUUID().toString().replace("-", "")
        val safeName = name.replace(Regex("[\"\\\\\r\n]"), "_")
        val head = "--$boundary\r\nContent-Disposition: form-data; name=\"file\"; filename=\"$safeName\"\r\n" +
            "Content-Type: application/octet-stream\r\n\r\n"
        val tail = "\r\n--$boundary--\r\n"
        val headBytes = head.toByteArray()
        val tailBytes = tail.toByteArray()
        val conn = open("/api/files", "POST", readTimeoutMs = 120_000)
        try {
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "multipart/form-data; boundary=$boundary")
            if (size >= 0) conn.setFixedLengthStreamingMode(headBytes.size + size + tailBytes.size) else conn.setChunkedStreamingMode(0)
            conn.outputStream.use { out ->
                out.write(headBytes)
                copy(input, out, onProgress)
                out.write(tailBytes)
            }
            conn.checked().inputStream.use { it.readBytes() }
        } catch (e: PcException) {
            throw e
        } catch (e: IOException) {
            throw PcException(e.message ?: "Upload failed", cause = e)
        } finally {
            conn.disconnect()
        }
    }

    fun download(id: String, out: OutputStream, onProgress: (Long) -> Unit) {
        val conn = open("/api/files/${java.net.URLEncoder.encode(id, "UTF-8")}", "GET", readTimeoutMs = 120_000)
        try {
            conn.checked().inputStream.use { copy(it, out, onProgress) }
        } catch (e: PcException) {
            throw e
        } catch (e: IOException) {
            throw PcException(e.message ?: "Download failed", cause = e)
        } finally {
            conn.disconnect()
        }
    }

    private fun copy(input: InputStream, out: OutputStream, onProgress: (Long) -> Unit) {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            total += n
            onProgress(total)
        }
    }

    companion object {
        /** Exchanges the one-time QR key for a token. Returns the token and the PC's reported name. */
        fun pair(uri: PairUri, deviceName: String): Pair<String, String> {
            val client = PcClient(uri.host, uri.port, uri.fingerprint, token = null)
            return client.call(
                "/api/pair",
                "POST",
                JSONObject().put("key", uri.key).put("device_name", deviceName).toString(),
            ) {
                val o = JSONObject(client.text(it))
                o.getString("token") to o.optString("name", uri.name)
            }
        }
    }
}
