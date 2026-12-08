package io.github.ghostedlol.ultilauncher.pc

import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.security.MessageDigest

/** Everything needed to talk to the paired PC. Stored as JSON under SecretKeys.PC_PAIRING. */
data class PcPairing(
    val host: String,
    val port: Int,
    val token: String,
    val fingerprint: String,
    val name: String,
    val mac: String,
) {
    fun toJson(): String = JSONObject()
        .put("host", host).put("port", port).put("token", token)
        .put("fingerprint", fingerprint).put("name", name).put("mac", mac)
        .toString()

    companion object {
        fun fromJson(json: String): PcPairing? = runCatching {
            val o = JSONObject(json)
            PcPairing(
                host = o.getString("host"),
                port = o.getInt("port"),
                token = o.getString("token"),
                fingerprint = Fingerprints.normalize(o.getString("fingerprint")),
                name = o.optString("name", "PC"),
                mac = o.optString("mac", ""),
            )
        }.getOrNull()
    }
}

/** What the QR code on the PC holds: `ultilauncher-pair://?h=..&p=8765&k=..&fp=..&n=..&m=..`. */
data class PairUri(
    val host: String,
    val port: Int,
    val key: String,
    val fingerprint: String,
    val name: String,
    val mac: String,
) {
    companion object {
        const val SCHEME = "ultilauncher-pair://"

        /** Null when [raw] isn't a well-formed pairing code. Parsed by hand so it runs in plain JVM tests. */
        fun parse(raw: String): PairUri? {
            val text = raw.trim()
            if (!text.startsWith(SCHEME)) return null
            val query = text.substringAfter('?', "")
            if (query.isEmpty()) return null
            val params = query.split('&').mapNotNull { part ->
                val i = part.indexOf('=')
                if (i <= 0) {
                    null
                } else {
                    part.substring(0, i) to runCatching { URLDecoder.decode(part.substring(i + 1), "UTF-8") }.getOrDefault("")
                }
            }.toMap()
            val host = params["h"]?.takeIf { it.isNotBlank() && it.none { c -> c.isWhitespace() || c == '/' } } ?: return null
            val port = params["p"]?.toIntOrNull()?.takeIf { it in 1..65535 } ?: return null
            val key = params["k"]?.takeIf { it.isNotBlank() } ?: return null
            val fp = params["fp"]?.let(Fingerprints::normalize)?.takeIf { Fingerprints.isValid(it) } ?: return null
            return PairUri(host, port, key, fp, params["n"].orEmpty().ifBlank { "PC" }, params["m"].orEmpty())
        }
    }
}

object Fingerprints {
    /** Lower-case hex without separators, so "AB:CD" and "abcd" compare equal. */
    fun normalize(fp: String): String = fp.filter { it != ':' && !it.isWhitespace() }.lowercase()

    fun isValid(normalized: String): Boolean =
        normalized.length == 64 && normalized.all { it in '0'..'9' || it in 'a'..'f' }

    fun sha256Hex(der: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(der).joinToString("") { "%02x".format(it) }

    /** Constant-time comparison of the certificate's SHA-256 against the pinned value. */
    fun matches(der: ByteArray, pinned: String): Boolean =
        MessageDigest.isEqual(sha256Hex(der).toByteArray(), normalize(pinned).toByteArray())
}

data class PcDrive(val mount: String, val totalBytes: Long, val freeBytes: Long)

data class PcGpu(val name: String, val temperatureC: Double?, val utilizationPercent: Double?)

data class PcStatus(
    val hostname: String,
    val os: String,
    val cpuPercent: Double,
    val ramPercent: Double,
    val ramTotalBytes: Long,
    val ramUsedBytes: Long,
    val drives: List<PcDrive>,
    val gpu: PcGpu?,
    val uptimeSeconds: Long,
) {
    /** The drive with the least free space, as the summary. */
    val tightestDrive: PcDrive?
        get() = drives.filter { it.totalBytes > 0 }.minByOrNull { it.freeBytes.toDouble() / it.totalBytes }

    companion object {
        fun parse(json: String): PcStatus? = runCatching {
            val o = JSONObject(json)
            val ram = o.getJSONObject("ram")
            val drives = o.optJSONArray("drives") ?: JSONArray()
            val gpu = o.optJSONObject("gpu")
            PcStatus(
                hostname = o.optString("hostname"),
                os = o.optString("os"),
                cpuPercent = o.optDouble("cpu_percent", 0.0),
                ramPercent = ram.optDouble("percent", 0.0),
                ramTotalBytes = ram.optLong("total_bytes"),
                ramUsedBytes = ram.optLong("used_bytes"),
                drives = (0 until drives.length()).map {
                    val d = drives.getJSONObject(it)
                    PcDrive(d.optString("mount"), d.optLong("total_bytes"), d.optLong("free_bytes"))
                },
                gpu = gpu?.let {
                    PcGpu(
                        it.optString("name"),
                        if (it.isNull("temperature_c")) null else it.optDouble("temperature_c"),
                        if (it.isNull("utilization_percent")) null else it.optDouble("utilization_percent"),
                    )
                },
                uptimeSeconds = o.optLong("uptime_seconds"),
            )
        }.getOrNull()
    }
}

data class PcFile(val id: String, val name: String, val size: Long) {
    companion object {
        fun parseList(json: String): List<PcFile> = runCatching {
            val arr = JSONObject(json).getJSONArray("files")
            (0 until arr.length()).map {
                val f = arr.getJSONObject(it)
                PcFile(f.getString("id"), f.getString("name"), f.optLong("size"))
            }
        }.getOrDefault(emptyList())
    }
}

enum class PowerAction(val path: String, val label: String, val prompt: String) {
    Lock("lock", "Lock", "Lock the PC?"),
    Sleep("sleep", "Sleep", "Put the PC to sleep? It stops answering until you wake it."),
    Restart("restart", "Restart", "Restart the PC in 5 seconds? Unsaved work will be lost."),
    Shutdown("shutdown", "Shut down", "Shut the PC down in 5 seconds? Unsaved work will be lost."),
}

/** What the home tile and full view show. */
sealed interface PcLinkState {
    data object NotPaired : PcLinkState

    /** Paired, first check in flight. */
    data class Checking(val name: String) : PcLinkState

    data class Online(val name: String, val pingMs: Long, val status: PcStatus?) : PcLinkState

    data class Offline(val name: String, val reason: String) : PcLinkState
}

fun formatBytes(bytes: Long): String {
    val gb = bytes / 1_073_741_824.0
    return when {
        gb >= 100 -> "%.0f GB".format(gb)
        gb >= 1 -> "%.1f GB".format(gb)
        else -> "%.0f MB".format(bytes / 1_048_576.0)
    }
}
