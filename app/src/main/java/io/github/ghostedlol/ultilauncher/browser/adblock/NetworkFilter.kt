package io.github.ghostedlol.ultilauncher.browser.adblock

import io.github.ghostedlol.ultilauncher.browser.Urls

/** Resource kinds a filter can be limited to with `$script`, `$image` and so on. */
enum class ResourceType(val option: String) {
    Document("document"),
    Subdocument("subdocument"),
    Script("script"),
    Stylesheet("stylesheet"),
    Image("image"),
    Font("font"),
    Media("media"),
    XmlHttpRequest("xmlhttprequest"),
    Object("object"),
    Other("other"),
    ;

    val bit: Int get() = 1 shl ordinal

    companion object {
        /** Filters without type options apply to everything except the top-level document. */
        val DEFAULT_MASK: Int = entries.filter { it != Document }.fold(0) { acc, t -> acc or t.bit }

        fun fromOption(option: String): ResourceType? = entries.firstOrNull { it.option == option }

        /**
         * WebView does not tell [shouldInterceptRequest] what a request is for, so this guesses from
         * the file extension and the Accept header. Unknown subresources count as [Other].
         */
        fun guess(url: String, accept: String?, mainFrame: Boolean): ResourceType {
            if (mainFrame) return Document
            val path = url.substringBefore('#').substringBefore('?').lowercase()
            val ext = path.substringAfterLast('/', "").substringAfterLast('.', "")
            return when (ext) {
                "js", "mjs" -> Script
                "css" -> Stylesheet
                "png", "jpg", "jpeg", "gif", "webp", "svg", "ico", "bmp", "avif" -> Image
                "woff", "woff2", "ttf", "otf", "eot" -> Font
                "mp4", "webm", "mp3", "ogg", "m3u8", "m4a", "mpd", "ts" -> Media
                "html", "htm" -> Subdocument
                else -> when {
                    accept == null -> Other
                    accept.startsWith("text/css") -> Stylesheet
                    accept.startsWith("image/") -> Image
                    accept.startsWith("text/html") -> Subdocument
                    else -> Other
                }
            }
        }
    }
}

/** A request to test against the filters; build it with [of]. */
class FilterRequest private constructor(
    /** Lower-cased full URL. */
    val url: String,
    val host: String,
    val hostStart: Int,
    val hostEnd: Int,
    val pageHost: String?,
    val type: ResourceType,
    val thirdParty: Boolean,
) {
    companion object {
        fun of(url: String, pageUrl: String?, type: ResourceType): FilterRequest {
            val lower = url.lowercase()
            val host = Urls.host(lower).orEmpty()
            val hostStart = lower.indexOf("://").let { if (it < 0) 0 else it + 3 }
            val hostEnd = (hostStart + host.length).coerceAtMost(lower.length)
            val pageHost = pageUrl?.let { Urls.host(it.lowercase()) }
            val third = pageHost != null && Hosts.registrable(pageHost) != Hosts.registrable(host)
            return FilterRequest(lower, host, hostStart, hostEnd, pageHost, type, third)
        }
    }
}

/** Host helpers for filter matching. */
object Hosts {
    // Second-level public suffixes common enough to matter; a full public-suffix list is not bundled.
    private val twoLevel = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk", "com.au", "net.au", "org.au", "co.nz", "co.jp", "ne.jp", "or.jp",
        "com.br", "com.mx", "com.ar", "co.in", "co.kr", "com.cn", "com.tw", "com.hk", "com.sg", "co.za", "com.tr",
        "com.ua", "co.il", "com.pl", "com.es",
    )
    private val ipv4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    /** Approximate registrable domain (eTLD+1) used for the third-party test. */
    fun registrable(host: String): String {
        if (ipv4.matches(host) || host.startsWith("[")) return host
        val labels = host.split('.')
        if (labels.size <= 2) return host
        val lastTwo = labels.takeLast(2).joinToString(".")
        return if (lastTwo in twoLevel) labels.takeLast(3).joinToString(".") else lastTwo
    }

    fun domainMatches(host: String, domain: String): Boolean = host == domain || host.endsWith(".$domain")
}

/**
 * One network rule in EasyList syntax, already split into pattern and options.
 * Matching is case-insensitive (the `$match-case` option is ignored).
 */
class NetworkFilter(
    /** Lower-cased pattern without the leading `||` / `|` or trailing `|`. `*` and `^` stay in. */
    val pattern: String,
    val hostAnchor: Boolean,
    val startAnchor: Boolean,
    val endAnchor: Boolean,
    val exception: Boolean,
    val typeMask: Int,
    /** true: third-party requests only; false: first-party only; null: either. */
    val thirdParty: Boolean?,
    val includeDomains: List<String>,
    val excludeDomains: List<String>,
) {
    /** Text up to the first wildcard, used to jump straight to candidate positions. */
    private val leadingLiteral: String = pattern.takeWhile { it != '*' && it != '^' }

    fun matches(req: FilterRequest): Boolean {
        if (typeMask and req.type.bit == 0) return false
        if (thirdParty != null && thirdParty != req.thirdParty) return false
        if (includeDomains.isNotEmpty() || excludeDomains.isNotEmpty()) {
            val page = req.pageHost ?: return false
            if (excludeDomains.any { Hosts.domainMatches(page, it) }) return false
            if (includeDomains.isNotEmpty() && includeDomains.none { Hosts.domainMatches(page, it) }) return false
        }
        return patternMatches(req)
    }

    private fun patternMatches(req: FilterRequest): Boolean {
        val url = req.url
        if (hostAnchor) {
            // The pattern must start at the beginning of the host or right after a dot inside it.
            var i = req.hostStart
            while (i <= req.hostEnd) {
                if (matchAt(url, i)) return true
                val dot = url.indexOf('.', i)
                if (dot < 0 || dot >= req.hostEnd) break
                i = dot + 1
            }
            return false
        }
        if (startAnchor) return matchAt(url, 0)
        if (leadingLiteral.isEmpty()) {
            for (i in 0..url.length) if (matchAt(url, i)) return true
            return false
        }
        var from = 0
        while (true) {
            val at = url.indexOf(leadingLiteral, from)
            if (at < 0) return false
            if (matchAt(url, at)) return true
            from = at + 1
        }
    }

    /** Glob match of [pattern] starting exactly at [start]; `*` is any run, `^` a separator or the end. */
    private fun matchAt(url: String, start: Int): Boolean {
        val p = pattern
        var pi = 0
        var si = start
        var starPi = -1
        var starSi = 0
        while (true) {
            if (pi == p.length) {
                if (!endAnchor || si == url.length) return true
            } else {
                val pc = p[pi]
                if (pc == '*') {
                    starPi = pi
                    starSi = si
                    pi++
                    continue
                }
                if (pc == '^') {
                    if (si == url.length) {
                        pi++
                        continue
                    }
                    if (isSeparator(url[si])) {
                        pi++
                        si++
                        continue
                    }
                } else if (si < url.length && url[si] == pc) {
                    pi++
                    si++
                    continue
                }
            }
            if (starPi >= 0 && starSi < url.length) {
                starSi++
                si = starSi
                pi = starPi + 1
            } else {
                return false
            }
        }
    }

    /** Host named by a `||host^`-style pattern (for the host index), or null when it can't be keyed. */
    val anchorHost: String? by lazy(LazyThreadSafetyMode.PUBLICATION) {
        if (!hostAnchor) return@lazy null
        val host = pattern.takeWhile { it.isLetterOrDigit() || it == '.' || it == '-' }
        if (host.isEmpty() || host.startsWith('.') || host.startsWith('-')) return@lazy null
        val next = pattern.getOrNull(host.length)
        if (next == null || next == '^' || next == '/' || next == ':' || next == '?') host else null
    }

    companion object {
        fun isSeparator(c: Char): Boolean =
            !(c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '_' || c == '-' || c == '.' || c == '%')
    }
}
