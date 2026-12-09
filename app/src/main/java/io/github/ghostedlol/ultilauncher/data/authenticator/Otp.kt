package io.github.ghostedlol.ultilauncher.data.authenticator

import java.nio.ByteBuffer
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

enum class OtpAlgorithm(val macName: String) {
    SHA1("HmacSHA1"),
    SHA256("HmacSHA256"),
    SHA512("HmacSHA512"),
}

enum class OtpType { Totp, Hotp }

/** One authenticator entry. [secret] is the raw key; it must never be logged. */
class OtpAccount(
    val issuer: String,
    val name: String,
    val secret: ByteArray,
    val algorithm: OtpAlgorithm = OtpAlgorithm.SHA1,
    val digits: Int = 6,
    val type: OtpType = OtpType.Totp,
    val counter: Long = 0,
    val period: Int = 30,
) {
    /** Same account regardless of counter/period, for de-duplicating re-imports. */
    val identity: String get() = "$issuer\u0000$name\u0000${secret.joinToString("") { "%02x".format(it) }}"

    fun withCounter(value: Long) = OtpAccount(issuer, name, secret, algorithm, digits, type, value, period)

    /** "Issuer" or the account name when there's no issuer. */
    val title: String get() = issuer.ifBlank { name }

    val subtitle: String get() = if (issuer.isBlank()) "" else name

    // Deliberately no toString(): the default would print the array identity, never the secret.
}

object Otp {

    /** RFC 4226 HOTP. */
    fun hotp(secret: ByteArray, counter: Long, algorithm: OtpAlgorithm = OtpAlgorithm.SHA1, digits: Int = 6): String {
        val mac = Mac.getInstance(algorithm.macName)
        mac.init(SecretKeySpec(if (secret.isEmpty()) byteArrayOf(0) else secret, algorithm.macName))
        val hash = mac.doFinal(ByteBuffer.allocate(8).putLong(counter).array())
        val offset = hash.last().toInt() and 0x0f
        val binary = ((hash[offset].toInt() and 0x7f) shl 24) or
            ((hash[offset + 1].toInt() and 0xff) shl 16) or
            ((hash[offset + 2].toInt() and 0xff) shl 8) or
            (hash[offset + 3].toInt() and 0xff)
        var modulus = 1L
        repeat(digits) { modulus *= 10 }
        return (binary % modulus).toString().padStart(digits, '0')
    }

    /** RFC 6238 TOTP at [timeMillis]. */
    fun totp(
        secret: ByteArray,
        timeMillis: Long,
        period: Int = 30,
        algorithm: OtpAlgorithm = OtpAlgorithm.SHA1,
        digits: Int = 6,
    ): String = hotp(secret, Math.floorDiv(timeMillis / 1000, period.toLong()), algorithm, digits)

    /** Seconds until the current TOTP window ends (1..period). */
    fun secondsLeft(timeMillis: Long, period: Int = 30): Int = period - ((timeMillis / 1000) % period).toInt()

    fun code(account: OtpAccount, timeMillis: Long): String = when (account.type) {
        OtpType.Totp -> totp(account.secret, timeMillis, account.period, account.algorithm, account.digits)
        OtpType.Hotp -> hotp(account.secret, account.counter, account.algorithm, account.digits)
    }

    /** "123 456" (or "1234 5678" for 8 digits). */
    fun grouped(code: String): String = if (code.length % 2 == 0 && code.length > 6) {
        code.chunked(code.length / 2).joinToString(" ")
    } else {
        code.chunked(3).joinToString(" ")
    }

    private const val BASE32 = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567"

    /** RFC 4648 base32, case-insensitive, spaces/dashes/padding ignored. Null on invalid characters. */
    fun base32Decode(text: String): ByteArray? {
        val clean = text.uppercase().filterNot { it == ' ' || it == '-' || it == '=' }
        if (clean.isEmpty()) return null
        val out = java.io.ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (c in clean) {
            val v = BASE32.indexOf(c)
            if (v < 0) return null
            buffer = (buffer shl 5) or v
            bits += 5
            if (bits >= 8) {
                bits -= 8
                out.write((buffer shr bits) and 0xff)
                buffer = buffer and ((1 shl bits) - 1)
            }
        }
        return out.toByteArray().takeIf { it.isNotEmpty() }
    }
}
