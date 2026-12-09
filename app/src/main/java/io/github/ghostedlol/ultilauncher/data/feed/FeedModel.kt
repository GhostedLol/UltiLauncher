package io.github.ghostedlol.ultilauncher.data.feed

import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import org.w3c.dom.Node
import java.io.ByteArrayInputStream
import java.net.URI
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import javax.xml.parsers.DocumentBuilderFactory

enum class FeedKind { YouTube, Reddit, Rss }

/**
 * Something the Feed page follows. [value] is a YouTube channel id (UC…) or @handle, a
 * subreddit name, or a feed URL. [label] is what the user sees; updated from the feed's title.
 */
data class FeedSource(val kind: FeedKind, val value: String, val label: String) {
    val id: String get() = "${kind.name}:$value"

    /** The Atom/RSS address, or null for a YouTube @handle that still needs its channel id. */
    fun feedUrl(): String? = when (kind) {
        FeedKind.YouTube -> if (value.startsWith("UC")) "https://www.youtube.com/feeds/videos.xml?channel_id=$value" else null
        FeedKind.Reddit -> "https://www.reddit.com/r/$value/.rss"
        FeedKind.Rss -> value
    }

    companion object {
        private val CHANNEL_ID = Regex("UC[A-Za-z0-9_-]{22}")
        private val HANDLE = Regex("@[A-Za-z0-9._-]{3,30}")
        private val SUBREDDIT = Regex("[A-Za-z0-9_]{2,21}")

        /**
         * Reads what the user typed: "@handle", a YouTube channel link or id, "r/name" or a
         * reddit link, or any http(s) feed URL. Null when it is none of these.
         */
        fun parse(input: String): FeedSource? {
            val text = input.trim().removeSuffix("/")
            if (text.isEmpty() || text.length > 500 || text.any { it.isWhitespace() }) return null
            CHANNEL_ID.matchEntire(text)?.let { return FeedSource(FeedKind.YouTube, text, "YouTube channel") }
            HANDLE.matchEntire(text)?.let { return FeedSource(FeedKind.YouTube, text, text) }
            Regex("(?i)/?r/(${SUBREDDIT.pattern})").matchEntire(text)?.let { return reddit(it.groupValues[1]) }
            val uri = runCatching { URI(if (text.contains("://")) text else "https://$text") }.getOrNull() ?: return null
            val host = uri.host?.lowercase()?.removePrefix("www.")?.removePrefix("m.") ?: return null
            val path = uri.path.orEmpty()
            if (host == "youtube.com") {
                Regex("/channel/(${CHANNEL_ID.pattern})").find(path)?.let { return FeedSource(FeedKind.YouTube, it.groupValues[1], "YouTube channel") }
                Regex("/(${HANDLE.pattern})").find(path)?.let { return FeedSource(FeedKind.YouTube, it.groupValues[1], it.groupValues[1]) }
                Regex("channel_id=(${CHANNEL_ID.pattern})").find(uri.rawQuery.orEmpty())?.let { return FeedSource(FeedKind.YouTube, it.groupValues[1], "YouTube channel") }
                return null
            }
            if (host == "reddit.com" || host == "old.reddit.com") {
                Regex("^/r/(${SUBREDDIT.pattern})").find(path)?.let { return reddit(it.groupValues[1]) }
                return null
            }
            val scheme = uri.scheme?.lowercase()
            if (!text.contains("://") || (scheme != "http" && scheme != "https")) return null
            return FeedSource(FeedKind.Rss, text, host)
        }

        private fun reddit(name: String) = FeedSource(FeedKind.Reddit, name, "r/$name")

        fun encode(sources: List<FeedSource>): String = JSONArray().apply {
            sources.forEach { put(JSONObject().put("kind", it.kind.name).put("value", it.value).put("label", it.label)) }
        }.toString()

        fun decode(json: String?): List<FeedSource> = runCatching {
            val arr = JSONArray(json ?: return emptyList())
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val kind = FeedKind.entries.firstOrNull { it.name == o.optString("kind") } ?: return@mapNotNull null
                val value = o.optString("value").takeIf { it.isNotBlank() } ?: return@mapNotNull null
                FeedSource(kind, value, o.optString("label", value))
            }
        }.getOrDefault(emptyList())

        /** The channel id inside a YouTube channel page's HTML. */
        fun channelIdIn(html: String): String? =
            Regex("\"(?:channelId|externalId)\":\"(${CHANNEL_ID.pattern})\"").find(html)?.groupValues?.get(1)
                ?: Regex("youtube\\.com/channel/(${CHANNEL_ID.pattern})").find(html)?.groupValues?.get(1)
    }
}

/** One post or video. [publishedMillis] is 0 when the feed gave no usable date. */
data class FeedItem(
    val sourceId: String,
    val sourceLabel: String,
    val kind: FeedKind,
    val title: String,
    val url: String,
    val publishedMillis: Long,
    val thumbnail: String? = null,
    val author: String? = null,
)

data class ParsedFeed(val title: String?, val items: List<FeedItem>)

/** Atom and RSS 2.0 reader (YouTube and Reddit are Atom). Pure JVM so it is unit tested. */
object FeedParser {
    fun parse(xml: ByteArray, source: FeedSource, limit: Int = 25): ParsedFeed? = runCatching {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            // No external entities or DTDs: feeds are untrusted.
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
            isExpandEntityReferences = false
        }
        val doc = factory.newDocumentBuilder().parse(ByteArrayInputStream(xml))
        val root = doc.documentElement
        when (root.localName ?: root.nodeName) {
            "feed" -> atom(root, source, limit)
            "rss", "RDF" -> rss(root, source, limit)
            else -> null
        }
    }.getOrNull()

    private fun atom(root: Element, source: FeedSource, limit: Int): ParsedFeed {
        val title = child(root, "title")?.textContent?.trim()
        val items = children(root, "entry").take(limit).mapNotNull { e ->
            val link = children(e, "link").firstOrNull { it.getAttribute("rel").let { r -> r.isEmpty() || r == "alternate" } }?.getAttribute("href")
                ?: return@mapNotNull null
            val thumb = descendants(e, "thumbnail").firstOrNull()?.getAttribute("url")?.takeIf { it.isNotEmpty() }
                ?: imageIn(child(e, "content")?.textContent)
            FeedItem(
                sourceId = source.id,
                sourceLabel = source.label,
                kind = source.kind,
                title = clean(child(e, "title")?.textContent),
                url = link,
                publishedMillis = date(child(e, "published")?.textContent ?: child(e, "updated")?.textContent),
                thumbnail = thumb,
                author = child(e, "author")?.let { child(it, "name")?.textContent?.trim() },
            )
        }
        return ParsedFeed(title, items)
    }

    private fun rss(root: Element, source: FeedSource, limit: Int): ParsedFeed {
        val channel = child(root, "channel") ?: root
        val title = child(channel, "title")?.textContent?.trim()
        val items = descendants(root, "item").take(limit).mapNotNull { e ->
            val link = child(e, "link")?.textContent?.trim()?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val thumb = descendants(e, "thumbnail").firstOrNull()?.getAttribute("url")?.takeIf { it.isNotEmpty() }
                ?: descendants(e, "content").firstOrNull { it.getAttribute("medium") == "image" || it.getAttribute("type").startsWith("image") }
                    ?.getAttribute("url")?.takeIf { it.isNotEmpty() }
                ?: child(e, "enclosure")?.takeIf { it.getAttribute("type").startsWith("image") }?.getAttribute("url")
                ?: imageIn(child(e, "description")?.textContent)
            FeedItem(
                sourceId = source.id,
                sourceLabel = source.label,
                kind = source.kind,
                title = clean(child(e, "title")?.textContent),
                url = link,
                publishedMillis = date(child(e, "pubDate")?.textContent ?: child(e, "date")?.textContent),
                thumbnail = thumb,
            )
        }
        return ParsedFeed(title, items)
    }

    private fun clean(text: String?) = text.orEmpty().replace(Regex("\\s+"), " ").trim().ifEmpty { "Untitled" }

    private fun imageIn(html: String?): String? =
        html?.let { Regex("<img[^>]+src=\"(https://[^\"]+)\"").find(it)?.groupValues?.get(1)?.replace("&amp;", "&") }

    fun date(text: String?): Long {
        val t = text?.trim().orEmpty()
        if (t.isEmpty()) return 0L
        return runCatching { OffsetDateTime.parse(t).toInstant().toEpochMilli() }
            .recoverCatching { ZonedDateTime.parse(t, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() }
            .getOrDefault(0L)
    }

    private fun Element.name() = localName ?: nodeName.substringAfter(':')

    private fun children(parent: Element, name: String): List<Element> {
        val out = mutableListOf<Element>()
        val nodes = parent.childNodes
        for (i in 0 until nodes.length) {
            val n = nodes.item(i)
            if (n.nodeType == Node.ELEMENT_NODE && (n as Element).name() == name) out += n
        }
        return out
    }

    private fun child(parent: Element, name: String): Element? = children(parent, name).firstOrNull()

    private fun descendants(parent: Element, name: String): List<Element> {
        val list = parent.getElementsByTagNameNS("*", name)
        val out = (0 until list.length).map { list.item(it) as Element }
        if (out.isNotEmpty()) return out
        val plain = parent.getElementsByTagName(name)
        return (0 until plain.length).map { plain.item(it) as Element }
    }
}
