package io.github.ghostedlol.ultilauncher.data.authenticator

import java.net.URLDecoder
import java.util.Base64

/** Result of reading one QR code: accounts plus "batch 2 of 3" info for multi-QR exports. */
class OtpImport(
    val accounts: List<OtpAccount>,
    val batchIndex: Int = 0,
    val batchSize: Int = 1,
    /** Entries that couldn't be used (e.g. MD5, or an empty secret). */
    val skipped: Int = 0,
) {
    val hasMoreBatches: Boolean get() = batchSize > 1 && batchIndex < batchSize - 1
}

/** A tiny protobuf wire-format reader: just enough for Google Authenticator's MigrationPayload. */
internal class ProtoReader(private val data: ByteArray, private var pos: Int = 0, private val end: Int = data.size) {

    fun hasMore() = pos < end

    fun readVarint(): Long {
        var result = 0L
        var shift = 0
        while (true) {
            if (pos >= end || shift > 63) throw IllegalArgumentException("Bad varint")
            val b = data[pos++].toInt()
            result = result or ((b and 0x7f).toLong() shl shift)
            if (b and 0x80 == 0) return result
            shift += 7
        }
    }

    /** Field number and wire type of the next field. */
    fun readTag(): Pair<Int, Int> {
        val tag = readVarint()
        return (tag ushr 3).toInt() to (tag and 7).toInt()
    }

    fun readBytes(): ByteArray {
        val len = readVarint()
        if (len < 0 || len > end - pos) throw IllegalArgumentException("Bad length")
        val out = data.copyOfRange(pos, pos + len.toInt())
        pos += len.toInt()
        return out
    }

    fun skip(wireType: Int) {
        when (wireType) {
            0 -> readVarint()
            1 -> advance(8)
            2 -> readBytes()
            5 -> advance(4)
            else -> throw IllegalArgumentException("Unsupported wire type $wireType")
        }
    }

    private fun advance(n: Int) {
        if (n > end - pos) throw IllegalArgumentException("Truncated")
        pos += n
    }
}

object OtpImporter {

    /** Reads an `otpauth-migration://` or `otpauth://` URI. Null when [text] is neither (or is corrupt). */
    fun parse(text: String): OtpImport? {
        val t = text.trim()
        return runCatching {
            when {
                t.startsWith("otpauth-migration://", ignoreCase = true) -> parseMigration(t)
                t.startsWith("otpauth://", ignoreCase = true) -> parseOtpauth(t)?.let { OtpImport(listOf(it)) }
                else -> null
            }
        }.getOrNull()
    }

    /** Google Authenticator export: `otpauth-migration://offline?data=<base64 MigrationPayload>`. */
    fun parseMigration(uri: String): OtpImport? {
        val data = queryParams(uri)["data"] ?: return null
        val bytes = decodeBase64(data) ?: return null
        return parseMigrationPayload(bytes)
    }

    fun parseMigrationPayload(payload: ByteArray): OtpImport {
        val reader = ProtoReader(payload)
        val accounts = mutableListOf<OtpAccount>()
        var skipped = 0
        var batchSize = 1
        var batchIndex = 0
        while (reader.hasMore()) {
            val (field, wire) = reader.readTag()
            when {
                field == 1 && wire == 2 -> parseOtpParameters(reader.readBytes())?.let { accounts += it } ?: run { skipped++ }
                field == 3 && wire == 0 -> batchSize = reader.readVarint().toInt()
                field == 4 && wire == 0 -> batchIndex = reader.readVarint().toInt()
                else -> reader.skip(wire)
            }
        }
        return OtpImport(accounts, batchIndex, batchSize.coerceAtLeast(1), skipped)
    }

    private fun parseOtpParameters(bytes: ByteArray): OtpAccount? {
        val r = ProtoReader(bytes)
        var secret = ByteArray(0)
        var name = ""
        var issuer = ""
        var algorithm = 1
        var digits = 1
        var type = 2
        var counter = 0L
        while (r.hasMore()) {
            val (field, wire) = r.readTag()
            when {
                field == 1 && wire == 2 -> secret = r.readBytes()
                field == 2 && wire == 2 -> name = String(r.readBytes(), Charsets.UTF_8)
                field == 3 && wire == 2 -> issuer = String(r.readBytes(), Charsets.UTF_8)
                field == 4 && wire == 0 -> algorithm = r.readVarint().toInt()
                field == 5 && wire == 0 -> digits = r.readVarint().toInt()
                field == 6 && wire == 0 -> type = r.readVarint().toInt()
                field == 7 && wire == 0 -> counter = r.readVarint()
                else -> r.skip(wire)
            }
        }
        if (secret.isEmpty()) return null
        val algo = when (algorithm) {
            0, 1 -> OtpAlgorithm.SHA1
            2 -> OtpAlgorithm.SHA256
            3 -> OtpAlgorithm.SHA512
            else -> return null // MD5 isn't supported.
        }
        val (finalIssuer, finalName) = splitLabel(issuer, name)
        return OtpAccount(
            issuer = finalIssuer,
            name = finalName,
            secret = secret,
            algorithm = algo,
            digits = if (digits == 2) 8 else 6,
            type = if (type == 1) OtpType.Hotp else OtpType.Totp,
            counter = counter,
        )
    }

    /** Plain `otpauth://totp/Issuer:name?secret=BASE32&issuer=Issuer&algorithm=SHA1&digits=6&period=30`. */
    fun parseOtpauth(uri: String): OtpAccount? {
        val rest = uri.substringAfter("://")
        val type = when (rest.substringBefore('/').lowercase()) {
            "totp" -> OtpType.Totp
            "hotp" -> OtpType.Hotp
            else -> return null
        }
        val label = urlDecode(rest.substringAfter('/', "").substringBefore('?'))
        val params = queryParams(uri)
        val secret = params["secret"]?.let(Otp::base32Decode) ?: return null
        val algorithm = when (params["algorithm"]?.uppercase()) {
            null, "", "SHA1" -> OtpAlgorithm.SHA1
            "SHA256" -> OtpAlgorithm.SHA256
            "SHA512" -> OtpAlgorithm.SHA512
            else -> return null
        }
        val (issuer, name) = splitLabel(params["issuer"].orEmpty(), label)
        return OtpAccount(
            issuer = issuer,
            name = name,
            secret = secret,
            algorithm = algorithm,
            digits = if (params["digits"] == "8") 8 else 6,
            type = type,
            counter = params["counter"]?.toLongOrNull() ?: 0,
            period = params["period"]?.toIntOrNull()?.takeIf { it > 0 } ?: 30,
        )
    }

    /** "Issuer:name" labels are split; an explicit issuer wins. */
    internal fun splitLabel(issuer: String, label: String): Pair<String, String> {
        val colon = label.indexOf(':')
        return if (colon >= 0) {
            val prefix = label.substring(0, colon).trim()
            val name = label.substring(colon + 1).trim()
            (issuer.ifBlank { prefix }) to name
        } else {
            issuer.trim() to label.trim()
        }
    }

    internal fun queryParams(uri: String): Map<String, String> {
        val query = uri.substringAfter('?', "").substringBefore('#')
        if (query.isEmpty()) return emptyMap()
        return query.split('&').filter { it.isNotEmpty() }.associate { pair ->
            urlDecode(pair.substringBefore('=')) to urlDecode(pair.substringAfter('=', ""))
        }
    }

    /** Percent-decodes but keeps '+' (base64 data and labels use it literally). */
    private fun urlDecode(s: String): String = URLDecoder.decode(s.replace("+", "%2B"), "UTF-8")

    private fun decodeBase64(data: String): ByteArray? {
        val clean = data.trim().replace(' ', '+')
        val urlSafe = '-' in clean || '_' in clean
        return runCatching { (if (urlSafe) Base64.getUrlDecoder() else Base64.getMimeDecoder()).decode(clean) }.getOrNull()
    }
}
