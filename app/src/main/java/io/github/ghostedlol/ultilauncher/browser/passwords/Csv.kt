package io.github.ghostedlol.ultilauncher.browser.passwords

/** Minimal RFC 4180 reader/writer: quotes, doubled quotes, embedded commas and newlines, BOM. */
object Csv {
    fun parse(input: String): List<List<String>> {
        val text = input.removePrefix("\uFEFF")
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val field = StringBuilder()
        var inQuotes = false
        var pending = false // something (a char, quote or comma) has been seen on this row
        var i = 0

        fun endRow() {
            if (pending) {
                row.add(field.toString())
                rows.add(row)
            }
            field.setLength(0)
            row = ArrayList()
            pending = false
        }

        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        field.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    field.append(c)
                }
            } else {
                when (c) {
                    '"' -> {
                        inQuotes = true
                        pending = true
                    }
                    ',' -> {
                        row.add(field.toString())
                        field.setLength(0)
                        pending = true
                    }
                    '\r' -> {
                        if (i + 1 < text.length && text[i + 1] == '\n') i++
                        endRow()
                    }
                    '\n' -> endRow()
                    else -> {
                        field.append(c)
                        pending = true
                    }
                }
            }
            i++
        }
        endRow()
        return rows
    }

    fun write(rows: List<List<String>>): String = buildString {
        rows.forEach { row ->
            row.forEachIndexed { i, f ->
                if (i > 0) append(',')
                append(quote(f))
            }
            append("\r\n")
        }
    }

    private fun quote(f: String): String {
        val needs = f.any { it == ',' || it == '"' || it == '\n' || it == '\r' } || f.startsWith(' ') || f.endsWith(' ')
        return if (needs) "\"" + f.replace("\"", "\"\"") + "\"" else f
    }
}
