package io.github.ghostedlol.ultilauncher.data.claude

/** A run of text with one style. */
data class Span(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val code: Boolean = false,
    val link: String? = null,
)

sealed interface MdBlock {
    data class Heading(val level: Int, val spans: List<Span>) : MdBlock
    data class Paragraph(val spans: List<Span>) : MdBlock
    data class Code(val language: String, val text: String) : MdBlock
    data class Bullets(val items: List<List<Span>>) : MdBlock
    data class Numbered(val start: Int, val items: List<List<Span>>) : MdBlock
    data class Quote(val spans: List<Span>) : MdBlock
    data object Rule : MdBlock
}

/**
 * Small markdown reader for chat replies: headings, paragraphs, fenced code, bullet and
 * numbered lists, quotes, rules; inline bold, italic, code and links. Tolerates text that is
 * cut off mid-way (streaming): an unclosed code fence is shown as code, unclosed markers stay literal.
 * Tables and nested lists are not interpreted; they show as plain text.
 */
object Markdown {

    fun parse(source: String): List<MdBlock> {
        val out = mutableListOf<MdBlock>()
        val lines = source.replace("\r\n", "\n").split('\n')
        var i = 0
        val para = mutableListOf<String>()
        fun flushPara() {
            if (para.isNotEmpty()) {
                out += MdBlock.Paragraph(inline(para.joinToString("\n")))
                para.clear()
            }
        }
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            when {
                trimmed.startsWith("```") || trimmed.startsWith("~~~") -> {
                    flushPara()
                    val fence = trimmed.take(3)
                    val lang = trimmed.drop(3).trim()
                    val code = mutableListOf<String>()
                    i++
                    while (i < lines.size && !lines[i].trim().startsWith(fence)) {
                        code += lines[i]
                        i++
                    }
                    out += MdBlock.Code(lang, code.joinToString("\n"))
                }
                trimmed.isEmpty() -> flushPara()
                HEADING.matches(trimmed) -> {
                    flushPara()
                    val m = HEADING.matchEntire(trimmed)!!
                    out += MdBlock.Heading(m.groupValues[1].length, inline(m.groupValues[2]))
                }
                RULE.matches(trimmed) -> {
                    flushPara()
                    out += MdBlock.Rule
                }
                BULLET.matches(trimmed) -> {
                    flushPara()
                    val items = mutableListOf<List<Span>>()
                    while (i < lines.size && BULLET.matches(lines[i].trim())) {
                        items += inline(BULLET.matchEntire(lines[i].trim())!!.groupValues[1])
                        i++
                    }
                    i--
                    out += MdBlock.Bullets(items)
                }
                NUMBERED.matches(trimmed) -> {
                    flushPara()
                    val start = NUMBERED.matchEntire(trimmed)!!.groupValues[1].toIntOrNull() ?: 1
                    val items = mutableListOf<List<Span>>()
                    while (i < lines.size && NUMBERED.matches(lines[i].trim())) {
                        items += inline(NUMBERED.matchEntire(lines[i].trim())!!.groupValues[2])
                        i++
                    }
                    i--
                    out += MdBlock.Numbered(start, items)
                }
                trimmed.startsWith(">") -> {
                    flushPara()
                    val quote = mutableListOf<String>()
                    while (i < lines.size && lines[i].trim().startsWith(">")) {
                        quote += lines[i].trim().removePrefix(">").trim()
                        i++
                    }
                    i--
                    out += MdBlock.Quote(inline(quote.joinToString("\n")))
                }
                else -> para += line.trimEnd()
            }
            i++
        }
        flushPara()
        return out
    }

    fun inline(text: String): List<Span> {
        val spans = mutableListOf<Span>()
        scan(text, bold = false, italic = false, spans)
        return merge(spans)
    }

    private fun scan(s: String, bold: Boolean, italic: Boolean, out: MutableList<Span>) {
        val plain = StringBuilder()
        fun flush() {
            if (plain.isNotEmpty()) {
                out += Span(plain.toString(), bold, italic)
                plain.setLength(0)
            }
        }
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '`' -> {
                    val end = s.indexOf('`', i + 1)
                    if (end > i) {
                        flush()
                        out += Span(s.substring(i + 1, end), bold, italic, code = true)
                        i = end + 1
                    } else {
                        plain.append(c)
                        i++
                    }
                }
                s.startsWith("**", i) || s.startsWith("__", i) -> {
                    val marker = s.substring(i, i + 2)
                    val end = s.indexOf(marker, i + 2)
                    if (end > i + 2) {
                        flush()
                        scan(s.substring(i + 2, end), true, italic, out)
                        i = end + 2
                    } else {
                        plain.append(marker)
                        i += 2
                    }
                }
                (c == '*' || c == '_') && i + 1 < s.length && !s[i + 1].isWhitespace() && (c == '*' || i == 0 || !s[i - 1].isLetterOrDigit()) -> {
                    val end = findItalicEnd(s, i + 1, c)
                    if (end > i + 1) {
                        flush()
                        scan(s.substring(i + 1, end), bold, true, out)
                        i = end + 1
                    } else {
                        plain.append(c)
                        i++
                    }
                }
                c == '[' -> {
                    val close = s.indexOf("](", i + 1)
                    val end = if (close > 0) s.indexOf(')', close + 2) else -1
                    if (close > 0 && end > close) {
                        flush()
                        val label = s.substring(i + 1, close)
                        val url = s.substring(close + 2, end).trim()
                        if (url.startsWith("http://") || url.startsWith("https://")) {
                            out += Span(label, bold, italic, link = url)
                        } else {
                            out += Span(label, bold, italic)
                        }
                        i = end + 1
                    } else {
                        plain.append(c)
                        i++
                    }
                }
                else -> {
                    plain.append(c)
                    i++
                }
            }
        }
        flush()
    }

    private fun findItalicEnd(s: String, from: Int, marker: Char): Int {
        var j = from
        while (j < s.length) {
            if (s[j] == marker && !s[j - 1].isWhitespace() && (j + 1 >= s.length || s[j + 1] != marker)) {
                if (marker == '*' || j + 1 >= s.length || !s[j + 1].isLetterOrDigit()) return j
            }
            j++
        }
        return -1
    }

    private fun merge(spans: List<Span>): List<Span> {
        val out = mutableListOf<Span>()
        for (s in spans) {
            val last = out.lastOrNull()
            if (last != null && last.bold == s.bold && last.italic == s.italic && last.code == s.code && last.link == s.link) {
                out[out.lastIndex] = last.copy(text = last.text + s.text)
            } else {
                out += s
            }
        }
        return out
    }

    private val HEADING = Regex("^(#{1,6})\\s+(.*)$")
    private val RULE = Regex("^([-*_])(\\s*\\1){2,}$")
    private val BULLET = Regex("^[-*+]\\s+(.*)$")
    private val NUMBERED = Regex("^(\\d{1,3})[.)]\\s+(.*)$")
}
