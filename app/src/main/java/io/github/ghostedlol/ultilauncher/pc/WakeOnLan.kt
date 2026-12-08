package io.github.ghostedlol.ultilauncher.pc

import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/** Wake-on-LAN magic packets. Same LAN only: UDP broadcast does not cross routers. */
object WakeOnLan {
    const val PORT = 9

    /** "aa:bb:cc:dd:ee:ff" (or "-" separated, or bare hex) to 6 bytes; null if malformed. */
    fun parseMac(mac: String): ByteArray? {
        val hex = mac.filter { it != ':' && it != '-' && !it.isWhitespace() }
        if (hex.length != 12 || hex.any { Character.digit(it, 16) < 0 }) return null
        return ByteArray(6) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    /** 6 x 0xFF followed by the MAC 16 times (102 bytes). */
    fun magicPacket(mac: ByteArray): ByteArray {
        require(mac.size == 6) { "MAC must be 6 bytes" }
        return ByteArray(6) { 0xFF.toByte() } + ByteArray(16 * 6) { mac[it % 6] }
    }

    /** Directed broadcast for an IPv4 [ip] with a /[prefixLength] netmask, e.g. 192.168.1.255. */
    fun subnetBroadcast(ip: ByteArray, prefixLength: Int): ByteArray? {
        if (ip.size != 4 || prefixLength !in 0..32) return null
        val addr = ip.fold(0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xFF) }
        val mask = if (prefixLength == 0) 0L else (0xFFFFFFFFL shl (32 - prefixLength)) and 0xFFFFFFFFL
        val bc = (addr and mask) or (mask.inv() and 0xFFFFFFFFL)
        return ByteArray(4) { ((bc shr (24 - 8 * it)) and 0xFF).toByte() }
    }

    /** Sends the packet to every address in [broadcasts]. Returns how many sends succeeded. */
    fun send(mac: ByteArray, broadcasts: List<InetAddress>): Int {
        val data = magicPacket(mac)
        var ok = 0
        DatagramSocket().use { socket ->
            socket.broadcast = true
            for (address in broadcasts) {
                if (runCatching { socket.send(DatagramPacket(data, data.size, address, PORT)) }.isSuccess) ok++
            }
        }
        return ok
    }
}
