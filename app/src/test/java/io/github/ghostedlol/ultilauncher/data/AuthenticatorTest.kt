package io.github.ghostedlol.ultilauncher.data

import io.github.ghostedlol.ultilauncher.data.authenticator.Otp
import io.github.ghostedlol.ultilauncher.data.authenticator.OtpAlgorithm
import io.github.ghostedlol.ultilauncher.data.authenticator.OtpImporter
import io.github.ghostedlol.ultilauncher.data.authenticator.OtpType
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.net.URLEncoder
import java.util.Base64

class AuthenticatorTest {

    private val sha1 = "12345678901234567890".toByteArray()
    private val sha256 = "12345678901234567890123456789012".toByteArray()
    private val sha512 = "1234567890123456789012345678901234567890123456789012345678901234".toByteArray()

    @Test
    fun rfc4226HotpVectors() {
        val expected = listOf("755224", "287082", "359152", "969429", "338314", "254676", "287922", "162583", "399871", "520489")
        expected.forEachIndexed { counter, code -> assertEquals(code, Otp.hotp(sha1, counter.toLong())) }
    }

    @Test
    fun rfc6238TotpVectors() {
        data class V(val t: Long, val s1: String, val s256: String, val s512: String)
        listOf(
            V(59, "94287082", "46119246", "90693936"),
            V(1111111109, "07081804", "68084774", "25091201"),
            V(1111111111, "14050471", "67062674", "99943326"),
            V(1234567890, "89005924", "91819424", "93441116"),
            V(2000000000, "69279037", "90698825", "38618901"),
            V(20000000000, "65353130", "77737706", "47863826"),
        ).forEach { v ->
            assertEquals(v.s1, Otp.totp(sha1, v.t * 1000, 30, OtpAlgorithm.SHA1, 8))
            assertEquals(v.s256, Otp.totp(sha256, v.t * 1000, 30, OtpAlgorithm.SHA256, 8))
            assertEquals(v.s512, Otp.totp(sha512, v.t * 1000, 30, OtpAlgorithm.SHA512, 8))
        }
    }

    @Test
    fun secondsLeftAndGrouping() {
        assertEquals(30, Otp.secondsLeft(0))
        assertEquals(1, Otp.secondsLeft(29_999))
        assertEquals(30, Otp.secondsLeft(30_000))
        assertEquals("123 456", Otp.grouped("123456"))
        assertEquals("1234 5678", Otp.grouped("12345678"))
    }

    @Test
    fun base32() {
        assertArrayEquals("foobar".toByteArray(), Otp.base32Decode("MZXW6YTBOI======"))
        assertArrayEquals("foobar".toByteArray(), Otp.base32Decode("mzxw 6ytb-oi"))
        assertNull(Otp.base32Decode("not base32!"))
        assertNull(Otp.base32Decode(""))
    }

    // Minimal protobuf encoder for building test payloads.
    private fun varint(v: Long, out: ByteArrayOutputStream) {
        var x = v
        while (x >= 0x80) {
            out.write(((x and 0x7f) or 0x80).toInt())
            x = x ushr 7
        }
        out.write(x.toInt())
    }

    private fun bytesField(field: Int, data: ByteArray, out: ByteArrayOutputStream) {
        varint((field shl 3 or 2).toLong(), out)
        varint(data.size.toLong(), out)
        out.write(data)
    }

    private fun intField(field: Int, v: Long, out: ByteArrayOutputStream) {
        varint((field shl 3).toLong(), out)
        varint(v, out)
    }

    private fun params(secret: ByteArray, name: String, issuer: String, algo: Int, digits: Int, type: Int, counter: Long = 0): ByteArray {
        val o = ByteArrayOutputStream()
        bytesField(1, secret, o)
        bytesField(2, name.toByteArray(), o)
        bytesField(3, issuer.toByteArray(), o)
        intField(4, algo.toLong(), o)
        intField(5, digits.toLong(), o)
        intField(6, type.toLong(), o)
        if (counter != 0L) intField(7, counter, o)
        return o.toByteArray()
    }

    @Test
    fun migrationPayload() {
        val o = ByteArrayOutputStream()
        bytesField(1, params(sha1, "ada@example.com", "Example", 1, 1, 2), o)
        bytesField(1, params(sha256, "Acme:bob", "", 2, 2, 1, counter = 7), o)
        bytesField(1, params(sha1, "old", "Md5Co", 4, 1, 2), o) // MD5: unsupported
        intField(2, 1, o)
        intField(3, 3, o)
        intField(4, 1, o)
        intField(5, 12345, o)
        val b64 = Base64.getEncoder().encodeToString(o.toByteArray())
        val uri = "otpauth-migration://offline?data=" + URLEncoder.encode(b64, "UTF-8")

        val import = OtpImporter.parse(uri)
        assertNotNull(import)
        import!!
        assertEquals(2, import.accounts.size)
        assertEquals(1, import.skipped)
        assertEquals(1, import.batchIndex)
        assertEquals(3, import.batchSize)
        assertTrue(import.hasMoreBatches)
        val a = import.accounts[0]
        assertEquals("Example", a.issuer)
        assertEquals("ada@example.com", a.name)
        assertEquals(OtpType.Totp, a.type)
        assertEquals(6, a.digits)
        assertArrayEquals(sha1, a.secret)
        val b = import.accounts[1]
        assertEquals("Acme", b.issuer)
        assertEquals("bob", b.name)
        assertEquals(OtpType.Hotp, b.type)
        assertEquals(8, b.digits)
        assertEquals(OtpAlgorithm.SHA256, b.algorithm)
        assertEquals(7L, b.counter)
    }

    @Test
    fun migrationDataWithLiteralPlusSigns() {
        // A '+' in the base64 must not turn into a space.
        val payload = ByteArrayOutputStream().also {
            bytesField(1, params(byteArrayOf(-5, -5, -5, -5), "n", "i", 1, 1, 2), it)
        }.toByteArray()
        val b64 = Base64.getEncoder().encodeToString(payload)
        val import = OtpImporter.parse("otpauth-migration://offline?data=$b64")
        assertEquals(1, import!!.accounts.size)
    }

    @Test
    fun plainOtpauthUri() {
        val import = OtpImporter.parse("otpauth://totp/Example:ada%40example.com?secret=MZXW6YTBOI&issuer=Example&digits=8&period=60&algorithm=SHA256")!!
        val a = import.accounts.single()
        assertEquals("Example", a.issuer)
        assertEquals("ada@example.com", a.name)
        assertEquals(8, a.digits)
        assertEquals(60, a.period)
        assertEquals(OtpAlgorithm.SHA256, a.algorithm)
        assertArrayEquals("foobar".toByteArray(), a.secret)
    }

    @Test
    fun rejectsGarbage() {
        assertNull(OtpImporter.parse("https://example.com"))
        assertNull(OtpImporter.parse("otpauth://totp/x?secret=!!!"))
        assertFalse(OtpImporter.parse("otpauth-migration://offline?data=AAAA")?.accounts?.isNotEmpty() ?: false)
    }
}
