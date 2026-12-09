package io.github.ghostedlol.ultilauncher.pc

import java.net.Inet4Address
import java.net.InetAddress
import java.net.URI

/** Pure helpers for "Open on PC". */
object PcUrl {
    /** [text] trimmed, when it is exactly one http(s) URL with a host and no whitespace. */
    fun extract(text: String?): String? {
        val t = text?.trim().orEmpty()
        if (t.isEmpty() || t.length > 4096 || t.any { it.isWhitespace() || it.isISOControl() }) return null
        val uri = runCatching { URI(t) }.getOrNull() ?: return null
        val scheme = uri.scheme?.lowercase()
        return if ((scheme == "http" || scheme == "https") && !uri.host.isNullOrEmpty()) t else null
    }

    /** First URL inside a longer shared text (e.g. "Look at this https://x.org/a"), if any. */
    fun firstIn(text: String?): String? =
        text?.split(Regex("\\s+"))?.firstNotNullOfOrNull { extract(it.trimEnd('.', ',', ')', ';')) }
}

/** Pure choice of a LAN address of the phone for scrcpy. */
object PhoneAddress {
    fun pick(addresses: List<InetAddress>): String? =
        addresses.filterIsInstance<Inet4Address>()
            .firstOrNull { !it.isLoopbackAddress && (it.isSiteLocalAddress || it.isLinkLocalAddress) }
            ?.hostAddress
}

/** Which notifications may be mirrored to the PC. Kept free of Android types so it is unit tested. */
data class MirrorCandidate(
    val packageName: String,
    val title: String,
    val text: String,
    val ongoing: Boolean,
    val groupSummary: Boolean,
    val foregroundService: Boolean,
    /** Importance below "default" (the notification is silent or minimised). */
    val silent: Boolean,
)

object NotificationMirrorFilter {
    fun shouldMirror(enabled: Boolean, ownPackage: String, excluded: Set<String>, c: MirrorCandidate): Boolean = when {
        !enabled -> false
        c.packageName == ownPackage -> false
        c.packageName in excluded -> false
        c.ongoing || c.groupSummary || c.foregroundService || c.silent -> false
        c.title.isBlank() && c.text.isBlank() -> false
        else -> true
    }

    /** Same key and same content is one toast on the PC; a new message in the same chat is another. */
    fun dedupeKey(key: String, title: String, text: String): String = "${key.take(200)}|${(title + "\u0000" + text).hashCode()}"
}
