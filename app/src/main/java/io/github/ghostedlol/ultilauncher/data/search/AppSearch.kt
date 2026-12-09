package io.github.ghostedlol.ultilauncher.data.search

import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import java.text.Normalizer
import java.util.Locale

/** Ranks installed apps against a typed query. Pure, so it's unit-tested. */
object AppSearch {

    private val marks = Regex("\\p{Mn}+")
    private val separators = Regex("[\\s\\-_.:&+]+")

    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFD).replace(marks, "").lowercase(Locale.ROOT).trim()

    /** Best matches first: exact, prefix, word prefix, initials, then substring. */
    fun rank(apps: List<AppEntry>, query: String, limit: Int = 8): List<AppEntry> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        return apps.mapNotNull { app ->
            val name = normalize(app.label)
            val words = name.split(separators).filter { it.isNotEmpty() }
            val score = when {
                name == q -> 0
                name.startsWith(q) -> 1
                words.any { it.startsWith(q) } -> 2
                q.length > 1 && words.joinToString("") { it.take(1) }.startsWith(q) -> 3
                name.contains(q) -> 4
                else -> null
            }
            score?.let { app to it }
        }
            .sortedWith(compareBy({ it.second }, { it.first.label.length }, { it.first.label }))
            .map { it.first }
            .distinctBy { it.key }
            .take(limit)
    }
}

/** Everything the search screen shows for one query. */
data class SearchResults(
    val query: String,
    val apps: List<AppEntry>,
    /** True when no installed app matched, so the Play Store result shows. */
    val showPlayStore: Boolean,
    val video: List<VideoProvider>,
    val web: List<String>,
    /** Answer when the query is a sum ("12*4", "15% of 80"); null otherwise. */
    val answer: String? = null,
    /** System settings pages that match ("wifi", "battery"). */
    val settings: List<SystemShortcut> = emptyList(),
) {
    val isEmpty: Boolean get() = query.isBlank()

    companion object {
        val Empty = SearchResults("", emptyList(), false, emptyList(), emptyList())

        private val packageName = Regex("^[a-zA-Z][\\w]*(\\.[\\w]+)+$")

        fun looksLikePackage(query: String) = packageName.matches(query.trim())

        fun build(query: String, installed: List<AppEntry>, suggestions: List<String>): SearchResults {
            val trimmed = query.trim()
            if (trimmed.isEmpty()) return Empty
            val apps = AppSearch.rank(installed, trimmed)
            val installedPackages = installed.mapTo(HashSet()) { it.packageName }
            val video = VideoProvider.entries.filter { it.installedPackage(installedPackages) != null }
                .ifEmpty { listOf(VideoProvider.YouTube) }
            val web = (listOf(trimmed) + suggestions)
                .distinctBy { it.lowercase(Locale.ROOT) }
                .take(5)
            val answer = Calculator.evaluate(trimmed)
            val settings = if (answer != null) emptyList() else SystemShortcut.match(trimmed)
            return SearchResults(trimmed, apps, apps.isEmpty() && answer == null && settings.isEmpty(), video, web, answer, settings)
        }
    }
}
