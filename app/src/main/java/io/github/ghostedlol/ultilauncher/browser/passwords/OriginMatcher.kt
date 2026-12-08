package io.github.ghostedlol.ultilauncher.browser.passwords

import java.net.URI

/**
 * Decides which saved logins may be offered on a page. Same host first, then the same registrable
 * domain (www.example.com <-> login.example.com). Never across sites, never onto a plain-http page
 * when the login was saved for https, and exact-only for IPs, localhost and Android app origins.
 */
object OriginMatcher {
    enum class Level { None, Domain, Exact }

    private const val APP_SCHEME = "androidapp://"

    // No public-suffix list on device: common multi-label suffixes plus popular shared hosts.
    private val SUFFIXES = setOf(
        "co.uk", "org.uk", "ac.uk", "gov.uk", "me.uk", "com.au", "net.au", "org.au", "edu.au", "co.nz", "org.nz",
        "co.jp", "ne.jp", "or.jp", "ac.jp", "com.br", "com.ar", "com.mx", "com.co", "com.cn", "net.cn", "org.cn",
        "com.hk", "com.tw", "com.sg", "com.my", "com.tr", "com.ua", "com.pl", "co.kr", "or.kr", "co.in", "net.in",
        "org.in", "co.za", "co.il", "co.id", "com.vn", "com.ph", "com.pk", "com.sa", "com.eg", "com.ng", "com.ru",
        // Shared hosting: every subdomain belongs to someone else.
        "github.io", "gitlab.io", "blogspot.com", "herokuapp.com", "appspot.com", "pages.dev", "workers.dev",
        "vercel.app", "netlify.app", "web.app", "firebaseapp.com", "azurewebsites.net", "cloudfront.net",
        "amazonaws.com", "s3.amazonaws.com", "wordpress.com", "weebly.com", "wixsite.com", "myshopify.com",
        "onrender.com", "fly.dev", "repl.co", "glitch.me", "surge.sh", "ngrok.io", "ngrok-free.app", "duckdns.org",
    )

    fun isAppOrigin(url: String) = url.startsWith(APP_SCHEME)

    /** Lower-case host without port, or null. */
    fun host(url: String): String? {
        if (isAppOrigin(url)) return null
        val h = parse(url)?.host?.lowercase()?.trimEnd('.') ?: return null
        return h.removePrefix("[").removeSuffix("]")
    }

    /** `scheme://host[:port]` lower-case, or `androidapp://pkg`. */
    fun origin(url: String): String? {
        if (isAppOrigin(url)) return url.lowercase()
        val u = parse(url) ?: return null
        val host = u.host?.lowercase() ?: return null
        val scheme = (u.scheme ?: "https").lowercase()
        val port = if (u.port == -1 || (scheme == "https" && u.port == 443) || (scheme == "http" && u.port == 80)) "" else ":${u.port}"
        return "$scheme://$host$port"
    }

    private fun parse(url: String): URI? {
        val t = url.trim()
        if (t.isEmpty()) return null
        val withScheme = if ("://" in t) t else "https://$t"
        return runCatching { URI(withScheme) }.getOrNull()?.takeIf { it.host != null }
    }

    fun registrableDomain(host: String): String? {
        if (isIp(host) || !host.contains('.')) return null
        val labels = host.split('.')
        if (labels.any { it.isEmpty() }) return null
        for (take in minOf(labels.size, 4) downTo 2) {
            val suffix = labels.takeLast(take).joinToString(".")
            if (suffix in SUFFIXES) {
                return if (labels.size > take) labels.takeLast(take + 1).joinToString(".") else null
            }
        }
        return labels.takeLast(2).joinToString(".")
    }

    private fun isIp(host: String) = host.contains(':') || host.all { it.isDigit() || it == '.' }

    fun match(entryUrl: String, pageUrl: String): Level {
        if (isAppOrigin(entryUrl) || isAppOrigin(pageUrl)) {
            return if (origin(entryUrl) == origin(pageUrl)) Level.Exact else Level.None
        }
        val eu = parse(entryUrl) ?: return Level.None
        val pu = parse(pageUrl) ?: return Level.None
        val eHost = host(entryUrl) ?: return Level.None
        val pHost = host(pageUrl) ?: return Level.None
        val eScheme = (eu.scheme ?: "https").lowercase()
        val pScheme = (pu.scheme ?: "https").lowercase()
        if (pScheme != "https" && pScheme != "http") return Level.None
        if (pScheme == "http" && eScheme == "https") return Level.None // no downgrade
        if (eHost == pHost) return Level.Exact
        if (eHost == "localhost" || isIp(eHost) || isIp(pHost)) return Level.None
        val eReg = registrableDomain(eHost) ?: return Level.None
        val pReg = registrableDomain(pHost) ?: return Level.None
        return if (eReg == pReg) Level.Domain else Level.None
    }

    fun matches(entryUrl: String, pageUrl: String) = match(entryUrl, pageUrl) != Level.None

    /** Entries for [pageUrl], exact-host matches first. */
    fun rank(entries: List<VaultEntry>, pageUrl: String): List<VaultEntry> =
        entries.map { it to match(it.url, pageUrl) }
            .filter { it.second != Level.None }
            .sortedWith(compareByDescending<Pair<VaultEntry, Level>> { it.second }.thenBy { it.first.username.lowercase() })
            .map { it.first }
}
