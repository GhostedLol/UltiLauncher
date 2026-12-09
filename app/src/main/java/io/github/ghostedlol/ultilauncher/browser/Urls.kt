package io.github.ghostedlol.ultilauncher.browser

import java.net.URLEncoder

/** Search engines offered in Browser settings. [template] uses `%s` for the encoded query. */
enum class SearchEngine(val label: String, val template: String) {
    Google("Google", "https://www.google.com/search?q=%s"),
    DuckDuckGo("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    Bing("Bing", "https://www.bing.com/search?q=%s"),
    Brave("Brave Search", "https://search.brave.com/search?q=%s"),
    Ecosia("Ecosia", "https://www.ecosia.org/search?q=%s"),
    ;

    companion object {
        fun fromName(name: String?) = entries.firstOrNull { it.name == name } ?: Google
    }
}

/** URL helpers that need no Android classes, so they are unit-tested on the JVM. */
object Urls {

    const val BLANK = ""

    private val hostPort = Regex("^[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*(:\\d{1,5})?([/?#].*)?$")
    private val ipv4 = Regex("^\\d{1,3}(\\.\\d{1,3}){3}$")

    fun encode(text: String): String = URLEncoder.encode(text, "UTF-8")

    /** Search URL for [query]; [template] is a custom `%s` template when valid, else the [engine]'s. */
    fun searchUrl(query: String, engine: SearchEngine = SearchEngine.Google, template: String? = null): String {
        val pattern = template?.takeIf { it.contains("%s") && it.startsWith("http", ignoreCase = true) } ?: engine.template
        return pattern.replace("%s", encode(query.trim()))
    }

    /**
     * What the omnibox does with typed text: full URLs stay, bare hosts get a scheme
     * (http for localhost and IP addresses, https otherwise), anything else is searched.
     * Other schemes (javascript:, intent:, file:) are never loaded from the address bar.
     */
    fun normalize(input: String, engine: SearchEngine = SearchEngine.Google, template: String? = null): String {
        val text = input.trim()
        if (text.isEmpty()) return BLANK
        val lower = text.lowercase()
        if (lower.startsWith("http://") || lower.startsWith("https://")) return text
        if (text.any { it.isWhitespace() }) return searchUrl(text, engine, template)
        if (lower == "about:blank") return text
        if (hostPort.matches(text)) {
            val host = text.substringBefore('/').substringBefore('?').substringBefore('#').substringBefore(':')
            val tld = host.substringAfterLast('.')
            return when {
                host == "localhost" || ipv4.matches(host) -> "http://$text"
                host.contains('.') && tld.length >= 2 && tld.any { it.isLetter() } -> "https://$text"
                else -> searchUrl(text, engine, template)
            }
        }
        return searchUrl(text, engine, template)
    }

    /** Host of an http(s) URL, lower-cased, without userinfo and port; null when there is none. */
    fun host(url: String): String? {
        val start = url.indexOf("://").takeIf { it >= 0 }?.plus(3) ?: return null
        val end = url.indexOfAny(charArrayOf('/', '?', '#'), start).let { if (it < 0) url.length else it }
        val authority = url.substring(start, end).substringAfterLast('@')
        if (authority.startsWith("[")) return authority.substringBefore(']').plus("]").lowercase()
        return authority.substringBefore(':').lowercase().ifEmpty { null }
    }

    /** Short label for lists and tabs: host without "www.", or the text itself when it is not a URL. */
    fun display(url: String): String = host(url)?.removePrefix("www.") ?: url.ifEmpty { "New tab" }

    fun isWeb(url: String): Boolean = url.startsWith("http://", ignoreCase = true) || url.startsWith("https://", ignoreCase = true)

    /** Title to show for a page: its title, else its host. */
    fun title(title: String, url: String): String = title.ifBlank { display(url) }
}
