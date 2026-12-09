package io.github.ghostedlol.ultilauncher.pc

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PcTest {
    private val fp = "ab".repeat(32)

    @Test
    fun parsesPairUri() {
        val uri = PairUri.parse("ultilauncher-pair://?h=192.168.1.5&p=8765&k=KEY_1-x&fp=${fp.uppercase()}&n=My+PC&m=aa%3Abb%3Acc%3Add%3Aee%3Aff")
        assertNotNull(uri)
        uri!!
        assertEquals("192.168.1.5", uri.host)
        assertEquals(8765, uri.port)
        assertEquals("KEY_1-x", uri.key)
        assertEquals(fp, uri.fingerprint)
        assertEquals("My PC", uri.name)
        assertEquals("aa:bb:cc:dd:ee:ff", uri.mac)
    }

    @Test
    fun rejectsBadPairUris() {
        assertNull(PairUri.parse("https://example.com/?h=1.2.3.4&p=1&k=a&fp=$fp"))
        assertNull(PairUri.parse("ultilauncher-pair://"))
        assertNull(PairUri.parse("ultilauncher-pair://?h=1.2.3.4&p=99999&k=a&fp=$fp"))
        assertNull(PairUri.parse("ultilauncher-pair://?h=1.2.3.4&p=8765&fp=$fp"))
        assertNull(PairUri.parse("ultilauncher-pair://?h=1.2.3.4&p=8765&k=a&fp=zz"))
        assertNull(PairUri.parse("ultilauncher-pair://?h=a/b&p=8765&k=a&fp=$fp"))
    }

    @Test
    fun fingerprintComparison() {
        val der = byteArrayOf(1, 2, 3, 4)
        val hex = Fingerprints.sha256Hex(der)
        assertEquals(64, hex.length)
        assertTrue(Fingerprints.matches(der, hex))
        assertTrue(Fingerprints.matches(der, hex.uppercase().chunked(2).joinToString(":")))
        assertFalse(Fingerprints.matches(byteArrayOf(1, 2, 3, 5), hex))
        assertFalse(Fingerprints.matches(der, ""))
        assertEquals("abcd", Fingerprints.normalize("AB:CD"))
    }

    @Test
    fun pairingRoundTripsThroughJson() {
        val p = PcPairing("10.0.0.2", 8765, "tok", fp, "Desktop", "aa:bb:cc:dd:ee:ff")
        assertEquals(p, PcPairing.fromJson(p.toJson()))
        assertNull(PcPairing.fromJson("not json"))
    }

    @Test
    fun parsesStatus() {
        val json = """
            {"hostname":"DESK","os":"Windows 11","cpu_percent":12.5,
             "ram":{"total_bytes":34359738368,"used_bytes":17179869184,"percent":50.0},
             "drives":[{"mount":"C:\\","total_bytes":1000,"free_bytes":100,"percent_used":90},
                       {"mount":"D:\\","total_bytes":1000,"free_bytes":900,"percent_used":10}],
             "gpu":{"name":"RTX","temperature_c":61.0,"utilization_percent":null,"memory_used_mb":1,"memory_total_mb":2},
             "uptime_seconds":3600}
        """.trimIndent()
        val s = PcStatus.parse(json)!!
        assertEquals("DESK", s.hostname)
        assertEquals(12.5, s.cpuPercent, 0.001)
        assertEquals(50.0, s.ramPercent, 0.001)
        assertEquals(2, s.drives.size)
        assertEquals("C:\\", s.tightestDrive!!.mount)
        assertEquals(61.0, s.gpu!!.temperatureC!!, 0.001)
        assertNull(s.gpu!!.utilizationPercent)
    }

    @Test
    fun statusWithoutGpuAndGarbage() {
        val s = PcStatus.parse("""{"ram":{"percent":1},"drives":[],"gpu":null}""")!!
        assertNull(s.gpu)
        assertNull(s.tightestDrive)
        assertNull(PcStatus.parse("nope"))
    }

    @Test
    fun parsesFileList() {
        val files = PcFile.parseList("""{"files":[{"id":"a1","name":"x.pdf","size":10}]}""")
        assertEquals(listOf(PcFile("a1", "x.pdf", 10)), files)
        assertTrue(PcFile.parseList("bad").isEmpty())
    }

    @Test
    fun magicPacketLayout() {
        val mac = WakeOnLan.parseMac("AA-bb-cc-dd-ee-0f")!!
        assertArrayEquals(byteArrayOf(0xAA.toByte(), 0xBB.toByte(), 0xCC.toByte(), 0xDD.toByte(), 0xEE.toByte(), 0x0F), mac)
        val packet = WakeOnLan.magicPacket(mac)
        assertEquals(102, packet.size)
        assertTrue(packet.take(6).all { it == 0xFF.toByte() })
        repeat(16) { i -> assertArrayEquals(mac, packet.copyOfRange(6 + i * 6, 12 + i * 6)) }
    }

    @Test
    fun macParsingRejectsGarbage() {
        assertNull(WakeOnLan.parseMac(""))
        assertNull(WakeOnLan.parseMac("aa:bb:cc"))
        assertNull(WakeOnLan.parseMac("zz:bb:cc:dd:ee:ff"))
        assertNotNull(WakeOnLan.parseMac("aabbccddeeff"))
    }

    @Test
    fun subnetBroadcast() {
        val bc = WakeOnLan.subnetBroadcast(byteArrayOf(192.toByte(), 168.toByte(), 1, 37), 24)!!
        assertArrayEquals(byteArrayOf(192.toByte(), 168.toByte(), 1, 255.toByte()), bc)
        val bc20 = WakeOnLan.subnetBroadcast(byteArrayOf(10, 1, 17, 5), 20)!!
        assertArrayEquals(byteArrayOf(10, 1, 31, 255.toByte()), bc20)
        assertNull(WakeOnLan.subnetBroadcast(byteArrayOf(1, 2, 3), 24))
    }

    @Test
    fun formatsBytes() {
        assertEquals("512 MB", formatBytes(512L * 1024 * 1024))
        assertEquals("1.5 GB", formatBytes((1.5 * 1073741824).toLong()))
        assertEquals("250 GB", formatBytes(250L * 1073741824))
    }
}
