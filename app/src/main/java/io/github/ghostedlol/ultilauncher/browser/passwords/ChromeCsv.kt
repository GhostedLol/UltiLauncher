package io.github.ghostedlol.ultilauncher.browser.passwords

/** Chrome's `name,url,username,password,note` export (also reads similar Edge/Firefox-style headers). */
object ChromeCsv {
    val HEADER = listOf("name", "url", "username", "password", "note")

    data class Parsed(val entries: List<VaultEntry>, val skippedRows: Int)

    fun parse(text: String, now: Long = System.currentTimeMillis()): Parsed {
        val rows = Csv.parse(text)
        if (rows.isEmpty()) return Parsed(emptyList(), 0)
        val header = rows.first().map { it.trim().lowercase() }
        fun col(vararg names: String) = names.firstNotNullOfOrNull { n -> header.indexOf(n).takeIf { it >= 0 } }
        val url = col("url", "origin", "login_uri", "website", "web site")
        val pass = col("password", "login_password")
        if (url == null || pass == null) return Parsed(emptyList(), rows.size - 1)
        val user = col("username", "login_username", "user", "login")
        val name = col("name", "title")
        val note = col("note", "notes", "extra")

        var skipped = 0
        val out = ArrayList<VaultEntry>()
        for (r in rows.drop(1)) {
            fun cell(i: Int?) = if (i == null || i >= r.size) "" else r[i]
            val u = normaliseUrl(cell(url).trim())
            val p = cell(pass)
            if (u.isEmpty() || p.isEmpty()) {
                skipped++
                continue
            }
            out.add(
                VaultEntry(
                    name = cell(name).trim(), url = u, username = cell(user), password = p,
                    note = cell(note), createdAt = now, updatedAt = now,
                ),
            )
        }
        return Parsed(out, skipped)
    }

    /** Chrome exports Android app logins as `android://<hash>@com.example.app/`. */
    fun normaliseUrl(raw: String): String {
        if (raw.startsWith("android://")) {
            val pkg = raw.removePrefix("android://").substringAfter('@').trimEnd('/')
            return if (pkg.isNotEmpty()) "androidapp://$pkg" else ""
        }
        return raw
    }

    fun export(entries: List<VaultEntry>): String =
        Csv.write(listOf(HEADER) + entries.map { listOf(it.name.ifBlank { it.title }, it.url, it.username, it.password, it.note) })
}

/** Merging imported/saved entries into the vault, keyed by origin + username. */
object VaultMerge {
    data class Result(val entries: List<VaultEntry>, val added: Int, val updated: Int, val duplicates: Int)

    private fun key(e: VaultEntry) = e.origin to e.username

    fun merge(existing: List<VaultEntry>, incoming: List<VaultEntry>, now: Long = System.currentTimeMillis()): Result {
        val byKey = LinkedHashMap<Pair<String, String>, VaultEntry>()
        existing.forEach { byKey[key(it)] = it }
        var added = 0
        var updated = 0
        var duplicates = 0
        for (e in incoming) {
            val k = key(e)
            val old = byKey[k]
            when {
                old == null -> {
                    byKey[k] = e
                    added++
                }
                old.password == e.password && (e.note.isEmpty() || old.note == e.note) -> duplicates++
                else -> {
                    byKey[k] = old.copy(
                        password = e.password,
                        note = e.note.ifEmpty { old.note },
                        name = old.name.ifBlank { e.name },
                        updatedAt = now,
                    )
                    updated++
                }
            }
        }
        return Result(byKey.values.toList(), added, updated, duplicates)
    }
}
