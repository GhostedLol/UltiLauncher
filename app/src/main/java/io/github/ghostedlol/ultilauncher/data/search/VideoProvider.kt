package io.github.ghostedlol.ultilauncher.data.search

import io.github.ghostedlol.ultilauncher.system.Packages

/**
 * Video apps search hands queries to. None of them except YouTube has a public search API.
 * [packageNames] is in order of preference: YouTube ReVanced first, stock YouTube as fallback.
 */
enum class VideoProvider(val label: String, val packageNames: List<String>) {
    YouTube("YouTube", listOf(Packages.YOUTUBE_REVANCED, Packages.YOUTUBE)),
    Netflix("Netflix", listOf(Packages.NETFLIX)),
    PrimeVideo("Prime Video", listOf(Packages.PRIME_VIDEO)),
    Crunchyroll("Crunchyroll", listOf(Packages.CRUNCHYROLL)),
    ;

    /** The preferred package. */
    val packageName: String get() = packageNames.first()

    /** The first of [packageNames] in [installed], or null. */
    fun installedPackage(installed: Set<String>): String? = packageNames.firstOrNull { it in installed }

    /** Web search URL; the apps open these links when they claim them. [encodedQuery] is URL-encoded. */
    fun searchUrl(encodedQuery: String): String = when (this) {
        YouTube -> "https://www.youtube.com/results?search_query=$encodedQuery"
        Netflix -> "https://www.netflix.com/search?q=$encodedQuery"
        PrimeVideo -> "https://www.primevideo.com/search?phrase=$encodedQuery"
        Crunchyroll -> "https://www.crunchyroll.com/search?q=$encodedQuery"
    }
}
