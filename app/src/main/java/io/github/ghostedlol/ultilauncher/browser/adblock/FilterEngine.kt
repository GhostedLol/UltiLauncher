package io.github.ghostedlol.ultilauncher.browser.adblock

/**
 * Index over network filters. A request is only tested against filters that share its host
 * (for `||host^` rules) or one of its URL tokens (for everything else), so a request costs a
 * handful of hash lookups instead of a scan over ~100k rules. Rules with no usable token go
 * in a short generic list that is always scanned.
 */
class FilterIndex {
    private val byHost = HashMap<String, MutableList<NetworkFilter>>()
    private val byToken = HashMap<String, MutableList<NetworkFilter>>()
    private val generic = ArrayList<NetworkFilter>()

    var size = 0
        private set

    fun add(filter: NetworkFilter) {
        size++
        val host = filter.anchorHost
        if (host != null) {
            byHost.getOrPut(host) { ArrayList(1) }.add(filter)
            return
        }
        val token = bestToken(filter)
        if (token != null) byToken.getOrPut(token) { ArrayList(1) }.add(filter) else generic.add(filter)
    }

    fun find(req: FilterRequest): NetworkFilter? {
        // Walk the host's suffixes: a.b.example.com, b.example.com, example.com, com.
        var host = req.host
        while (host.isNotEmpty()) {
            byHost[host]?.let { list -> list.firstOrNull { it.matches(req) }?.let { return it } }
            val dot = host.indexOf('.')
            if (dot < 0) break
            host = host.substring(dot + 1)
        }
        val url = req.url
        var i = 0
        while (i < url.length) {
            if (isTokenChar(url[i])) {
                var j = i + 1
                while (j < url.length && isTokenChar(url[j])) j++
                if (j - i >= MIN_TOKEN) {
                    byToken[url.substring(i, j)]?.let { list -> list.firstOrNull { it.matches(req) }?.let { return it } }
                }
                i = j
            } else {
                i++
            }
        }
        return generic.firstOrNull { it.matches(req) }
    }

    private fun isTokenChar(c: Char) = c in 'a'..'z' || c in '0'..'9'

    /**
     * Longest run of letters/digits in the pattern that must appear as a whole token in a matching URL:
     * not touching a `*`, and not at an unanchored edge (where the URL could continue the word).
     */
    private fun bestToken(f: NetworkFilter): String? {
        val p = f.pattern
        var best: String? = null
        var i = 0
        while (i < p.length) {
            if (!isTokenChar(p[i])) {
                i++
                continue
            }
            var j = i + 1
            while (j < p.length && isTokenChar(p[j])) j++
            val before = if (i == 0) (f.startAnchor || f.hostAnchor) else p[i - 1] != '*'
            val after = if (j == p.length) f.endAnchor else p[j] != '*'
            if (before && after && j - i >= MIN_TOKEN && (best == null || j - i > best.length)) best = p.substring(i, j)
            i = j
        }
        return best
    }

    private companion object {
        const val MIN_TOKEN = 3
    }
}

/** Network rules and cosmetic rules from one or more lists, ready to match. */
class FilterEngine private constructor(
    private val blocking: FilterIndex,
    private val exceptions: FilterIndex,
    val cosmetic: CosmeticIndex,
    val networkRuleCount: Int,
    val cosmeticRuleCount: Int,
    val skippedRuleCount: Int,
) {
    /** True when [req] matches a blocking rule and no `@@` exception. */
    fun shouldBlock(req: FilterRequest): Boolean = blocking.find(req) != null && exceptions.find(req) == null

    /** The rule that would block [req] (for diagnostics and tests), or null. */
    fun blockingRule(req: FilterRequest): NetworkFilter? = blocking.find(req)?.takeIf { exceptions.find(req) == null }

    companion object {
        val EMPTY = fromParsed(listOf(ParsedList(emptyList(), emptyList(), 0)))

        fun fromText(vararg lists: String): FilterEngine = fromParsed(lists.map { FilterParser.parse(it) })

        fun fromParsed(lists: List<ParsedList>): FilterEngine {
            val blocking = FilterIndex()
            val exceptions = FilterIndex()
            val cosmetic = CosmeticIndex()
            var skipped = 0
            for (list in lists) {
                list.network.forEach { if (it.exception) exceptions.add(it) else blocking.add(it) }
                list.cosmetic.forEach(cosmetic::add)
                skipped += list.skipped
            }
            return FilterEngine(blocking, exceptions, cosmetic, blocking.size + exceptions.size, cosmetic.size, skipped)
        }
    }
}

/** Element-hiding rules: generic ones apply everywhere, the rest are keyed by domain. */
class CosmeticIndex {
    private val generic = LinkedHashSet<String>()
    private val genericWithExclusions = ArrayList<CosmeticFilter>()
    private val byDomain = HashMap<String, MutableList<CosmeticFilter>>()
    private val exceptionsByDomain = HashMap<String, MutableSet<String>>()
    private val globalExceptions = HashSet<String>()

    var size = 0
        private set

    fun add(f: CosmeticFilter) {
        size++
        when {
            f.exception && f.includeDomains.isEmpty() -> globalExceptions += f.selector
            f.exception -> f.includeDomains.forEach { exceptionsByDomain.getOrPut(it) { HashSet() } += f.selector }
            f.includeDomains.isNotEmpty() -> f.includeDomains.forEach { byDomain.getOrPut(it) { ArrayList(1) } += f }
            f.excludeDomains.isNotEmpty() -> genericWithExclusions += f
            else -> generic += f.selector
        }
    }

    /** Selectors to hide on a page served from [host]. */
    fun selectorsFor(host: String): List<String> {
        val out = LinkedHashSet<String>()
        out += generic
        genericWithExclusions.filterTo(ArrayList()) { f -> f.excludeDomains.none { Hosts.domainMatches(host, it) } }
            .forEach { out += it.selector }
        val excepted = HashSet(globalExceptions)
        var h = host
        while (h.isNotEmpty()) {
            byDomain[h]?.forEach { f -> if (f.excludeDomains.none { Hosts.domainMatches(host, it) }) out += f.selector }
            exceptionsByDomain[h]?.let { excepted += it }
            val dot = h.indexOf('.')
            if (dot < 0) break
            h = h.substring(dot + 1)
        }
        if (excepted.isNotEmpty()) out.removeAll(excepted)
        return out.toList()
    }
}
