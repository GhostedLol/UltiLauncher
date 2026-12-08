package io.github.ghostedlol.ultilauncher.browser.adblock

/** `##selector` element-hiding rule, optionally limited to (or excluding) some domains. */
class CosmeticFilter(
    val selector: String,
    val includeDomains: List<String>,
    val excludeDomains: List<String>,
    /** `#@#` rule: stops [selector] being hidden on its domains. */
    val exception: Boolean,
)

class ParsedList(val network: List<NetworkFilter>, val cosmetic: List<CosmeticFilter>, val skipped: Int)

/**
 * Parser for the EasyList / Adblock Plus filter syntax.
 *
 * Supported network rules: `||host^` and `|` / trailing `|` anchors, plain substrings, `*` and `^`,
 * `@@` exceptions, and the options `third-party` / `~third-party`, `domain=a.com|~b.com`, resource
 * types (`script`, `image`, `stylesheet`, `xmlhttprequest`, `subdocument`, `document`, `font`,
 * `media`, `object`, `other`, each also negated with `~`), plus `important` / `match-case` /
 * `popup`-free rules (the first two are accepted and ignored).
 *
 * Skipped on purpose (counted in [ParsedList.skipped]): regex rules (`/.../`), rules with options this
 * engine can't honour (`csp`, `redirect`, `removeparam`, `rewrite`, `badfilter`, `popup`, `ping`,
 * `websocket`, `webrtc`, `generichide`, `elemhide`, ...), scriptlet / procedural cosmetic rules
 * (`#?#`, `#$#`, `##+js(`, `:has-text(`, `:xpath(`, `:-abp-*`, ...) and comments / headers.
 */
object FilterParser {

    private val unsupportedOptions = setOf(
        "csp", "redirect", "redirect-rule", "removeparam", "queryprune", "rewrite", "badfilter", "popup", "popunder",
        "ping", "websocket", "webrtc", "generichide", "genericblock", "elemhide", "specifichide", "inline-script",
        "inline-font", "header", "replace", "denyallow", "to", "from", "method", "app", "all",
    )
    private val ignoredOptions = setOf("important", "match-case", "first-party-only", "1p-only")
    private val unsupportedCosmetic = listOf(
        ":has-text(", ":-abp-", ":xpath(", ":matches-css", ":contains(", ":min-text-length(", ":upward(",
        ":remove(", ":style(", ":others(", ":watch-attr(", ":nth-ancestor(", ":matches-path(", ":matches-attr(",
        ":matches-media(", ":not(:has-text", "+js(",
    )

    fun parse(lines: Sequence<String>): ParsedList {
        val network = ArrayList<NetworkFilter>()
        val cosmetic = ArrayList<CosmeticFilter>()
        var skipped = 0
        for (raw in lines) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("!") || line.startsWith("[")) continue
            val cosmeticSplit = cosmeticSplit(line)
            if (cosmeticSplit != null) {
                val rule = parseCosmetic(line, cosmeticSplit)
                if (rule != null) cosmetic += rule else skipped++
            } else {
                val rule = parseNetwork(line)
                if (rule != null) network += rule else skipped++
            }
        }
        return ParsedList(network, cosmetic, skipped)
    }

    fun parse(text: String): ParsedList = parse(text.lineSequence())

    /** Position and kind of the cosmetic separator in [line], or null for a network rule. */
    private fun cosmeticSplit(line: String): Pair<Int, String>? {
        for (marker in listOf("##", "#@#", "#?#", "#$#", "#@?#", "#@$#", "#%#")) {
            val at = line.indexOf(marker)
            if (at < 0) continue
            // A network rule can contain "##" inside its URL part only after a '/' or '$', which cosmetic
            // rules never have in their domain list.
            val prefix = line.substring(0, at)
            if (prefix.any { it == '/' || it == '$' || it == '*' || it == '|' || it == '^' || it == ' ' }) continue
            return at to marker
        }
        return null
    }

    private fun parseCosmetic(line: String, split: Pair<Int, String>): CosmeticFilter? {
        val (at, marker) = split
        if (marker != "##" && marker != "#@#") return null
        val selector = line.substring(at + marker.length).trim()
        if (selector.isEmpty() || selector.startsWith("^") || unsupportedCosmetic.any { selector.contains(it) }) return null
        val include = ArrayList<String>()
        val exclude = ArrayList<String>()
        line.substring(0, at).split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }.forEach {
            if (it.startsWith("~")) exclude += it.substring(1) else include += it
        }
        return CosmeticFilter(selector, include, exclude, exception = marker == "#@#")
    }

    fun parseNetwork(rawLine: String): NetworkFilter? {
        var line = rawLine
        var exception = false
        if (line.startsWith("@@")) {
            exception = true
            line = line.substring(2)
        }
        var options = ""
        val dollar = line.lastIndexOf('$')
        // "$" inside a pattern (rare) is only an options marker if what follows looks like options.
        if (dollar >= 0 && looksLikeOptions(line.substring(dollar + 1))) {
            options = line.substring(dollar + 1)
            line = line.substring(0, dollar)
        }
        if (line.length >= 2 && line.startsWith("/") && line.endsWith("/")) return null // regex rule

        var mask = 0
        var negMask = 0
        var thirdParty: Boolean? = null
        val include = ArrayList<String>()
        val exclude = ArrayList<String>()
        if (options.isNotEmpty()) {
            for (opt in options.split(',')) {
                val name = opt.trim().lowercase()
                if (name.isEmpty()) continue
                when {
                    name == "third-party" || name == "3p" -> thirdParty = true
                    name == "~third-party" || name == "~3p" || name == "first-party" || name == "1p" -> thirdParty = false
                    name.startsWith("domain=") -> name.removePrefix("domain=").split('|').filter { it.isNotEmpty() }.forEach {
                        if (it.startsWith("~")) exclude += it.substring(1) else include += it
                    }
                    name in ignoredOptions -> Unit
                    name.substringBefore('=') in unsupportedOptions -> return null
                    name.startsWith("~") -> ResourceType.fromOption(name.substring(1))?.let { negMask = negMask or it.bit } ?: return null
                    else -> {
                        val type = ResourceType.fromOption(typeAlias(name)) ?: return null
                        mask = mask or type.bit
                    }
                }
            }
        }
        val typeMask = when {
            mask != 0 -> mask and negMask.inv()
            negMask != 0 -> ResourceType.DEFAULT_MASK and negMask.inv()
            else -> ResourceType.DEFAULT_MASK
        }
        if (typeMask == 0) return null

        var pattern = line
        var hostAnchor = false
        var startAnchor = false
        var endAnchor = false
        if (pattern.startsWith("||")) {
            hostAnchor = true
            pattern = pattern.substring(2)
        } else if (pattern.startsWith("|")) {
            startAnchor = true
            pattern = pattern.substring(1)
        }
        if (pattern.endsWith("|")) {
            endAnchor = true
            pattern = pattern.dropLast(1)
        }
        pattern = pattern.lowercase()
        // Collapse "**" and skip rules that would match every URL.
        while (pattern.contains("**")) pattern = pattern.replace("**", "*")
        if (pattern.isEmpty() || pattern == "*") {
            // A bare rule with only options (e.g. "$script,domain=x.com") is valid in ABP but rare; support when scoped.
            if (include.isEmpty() && thirdParty == null) return null
            pattern = "*"
        }
        return NetworkFilter(pattern, hostAnchor, startAnchor, endAnchor, exception, typeMask, thirdParty, include, exclude)
    }

    private fun typeAlias(name: String) = when (name) {
        "xhr" -> "xmlhttprequest"
        "frame" -> "subdocument"
        "doc" -> "document"
        "css" -> "stylesheet"
        "ghide" -> "generichide"
        else -> name
    }

    private fun looksLikeOptions(text: String): Boolean {
        if (text.isEmpty()) return false
        return text.split(',').all { part ->
            val p = part.trim().removePrefix("~")
            // Values after '=' (csp, domain, redirect, ...) may hold any character.
            val name = p.substringBefore('=')
            name.isNotEmpty() && name.all { it.isLetterOrDigit() || it == '-' || it == '_' }
        }
    }
}
