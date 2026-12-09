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

    private fun <T> call(
        path: String,
        method: String = "GET",
        body: String? = null,
        readTimeoutMs: Int = 10_000,
        read: (HttpURLConnection) -> T,
    ): T {
        val conn = open(path, method, readTimeoutMs)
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

    // --- Phase 7 -------------------------------------------------------------------------

    fun capabilities(): Set<String> = call("/api/version") { PcCapabilities.parse(text(it)) }

    fun codeFolders(): List<CodeFolder> = call("/api/code/folders") { CodeParse.folders(text(it)) }

    fun codeSessions(): List<CodeSession> = call("/api/code/sessions") { CodeParse.sessions(text(it)) }

    fun startCode(task: String, folder: String, model: String?, permissionMode: String): CodeSession {
        val body = JSONObject().put("task", task).put("folder", folder).put("permission_mode", permissionMode)
        if (model != null) body.put("model", model)
        return call("/api/code/sessions", "POST", body.toString()) { CodeParse.session(text(it)) }
            ?: throw PcException("Unreadable session from PC")
    }

    /** Starts `claude remote-control` in [folder]; poll [codeSession] for its link. */
    fun startRemoteControl(folder: String): CodeSession =
        call("/api/code/remote", "POST", JSONObject().put("folder", folder).toString()) { CodeParse.session(text(it)) }
            ?: throw PcException("Unreadable session from PC")

    fun codeSession(id: String): CodeSession =
        call("/api/code/sessions/${java.net.URLEncoder.encode(id, "UTF-8")}") { CodeParse.session(text(it)) }
            ?: throw PcException("Unreadable session from PC")

    /** Long-polls for output after line [after]; the PC answers early when something arrives. */
    fun codeEvents(id: String, after: Int, waitSeconds: Int): CodeEventsPage {
        val path = "/api/code/sessions/${java.net.URLEncoder.encode(id, "UTF-8")}/events?after=$after&wait=$waitSeconds"
        return call(path, readTimeoutMs = (waitSeconds + 10) * 1000) { CodeParse.events(text(it)) }
            ?: throw PcException("Unreadable output from PC")
    }

    fun stopCode(id: String) {
        call("/api/code/sessions/${java.net.URLEncoder.encode(id, "UTF-8")}/stop", "POST", "{}") { text(it) }
    }

    fun mirrorNotification(app: String, title: String, body: String, key: String) {
        val json = JSONObject().put("app", app).put("title", title).put("text", body).put("key", key)
        call("/api/notifications", "POST", json.toString()) { text(it) }
    }

    fun media(action: MediaAction) {
        call("/api/media/${action.path}", "POST", "{}") { text(it) }
    }

    fun setVolume(level: Int) {
        call("/api/media/volume", "POST", JSONObject().put("level", level.coerceIn(0, 100)).toString()) { text(it) }
    }

    fun openUrl(url: String) {
        call("/api/open", "POST", JSONObject().put("url", url).toString()) { text(it) }
    }

    fun mirrorStart(phoneIp: String, port: Int?) {
        val json = JSONObject().put("phone_ip", phoneIp)
        if (port != null) json.put("port", port)
        call("/api/mirror/start", "POST", json.toString(), readTimeoutMs = 45_000) { text(it) }
    }

    fun mirrorStop() {
        call("/api/mirror/stop", "POST", "{}") { text(it) }
    }

    // --- Remote: notes, apps, files, input, screenshot ---------------------------------------

    fun sendNote(text: String, title: String, openOnPc: Boolean) {
        val json = JSONObject().put("text", text).put("title", title).put("open", openOnPc)
        call("/api/notes", "POST", json.toString()) { text(it) }
    }

    fun pcApps(): List<PcApp> = call("/api/apps", readTimeoutMs = 20_000) { RemoteParse.apps(text(it)) }

    fun launchPcApp(id: String) {
        call("/api/apps/launch", "POST", JSONObject().put("id", id).toString()) { text(it) }
    }

    /** A folder's contents; null [path] lists the roots (home and drives). */
    fun browse(path: String?): PcFolder {
        val query = if (path.isNullOrEmpty()) "" else "?path=" + java.net.URLEncoder.encode(path, "UTF-8")
        return call("/api/browse$query") { RemoteParse.folder(text(it)) } ?: throw PcException("Unreadable folder from PC")
    }

    fun downloadPath(path: String, out: OutputStream, onProgress: (Long) -> Unit) {
        val conn = open("/api/browse/file?path=" + java.net.URLEncoder.encode(path, "UTF-8"), "GET", readTimeoutMs = 120_000)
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

    fun mouseMove(dx: Int, dy: Int) {
        call("/api/input/move", "POST", JSONObject().put("dx", dx).put("dy", dy).toString(), readTimeoutMs = 3_000) { text(it) }
    }

    fun mouseClick(button: MouseButton, double: Boolean = false) {
        call("/api/input/click", "POST", JSONObject().put("button", button.wire).put("double", double).toString()) { text(it) }
    }

    /** Positive scrolls up; 120 is one wheel notch. */
    fun scroll(amount: Int) {
        call("/api/input/scroll", "POST", JSONObject().put("amount", amount.coerceIn(-2400, 2400)).toString(), readTimeoutMs = 3_000) { text(it) }
    }

    fun pressKey(key: RemoteKey) {
        call("/api/input/key", "POST", JSONObject().put("key", key.wire).toString()) { text(it) }
    }

    fun typeText(value: String) {
        call("/api/input/text", "POST", JSONObject().put("text", value.take(2_000)).toString(), readTimeoutMs = 20_000) { text(it) }
    }

    /** The PC's screen(s) as a JPEG at most [width] pixels wide. */
    fun screenshot(width: Int): ByteArray =
        call("/api/screenshot?width=${width.coerceIn(320, 3840)}", readTimeoutMs = 20_000) { it.inputStream.use { s -> s.readBytes() } }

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
