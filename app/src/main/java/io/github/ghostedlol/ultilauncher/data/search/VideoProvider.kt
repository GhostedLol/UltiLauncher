package io.github.ghostedlol.ultilauncher.data.search

import io.github.ghostedlol.ultilauncher.system.Packages

/** Video apps search hands queries to. None of them except YouTube has a public search API. */
enum class VideoProvider(val label: String, val packageName: String) {
    YouTube("YouTube", Packages.YOUTUBE),
    Netflix("Netflix", Packages.NETFLIX),
    PrimeVideo("Prime Video", Packages.PRIME_VIDEO),
    Crunchyroll("Crunchyroll", Packages.CRUNCHYROLL),
    ;

    /** Web search URL; the apps open these links when they claim them. [encodedQuery] is URL-encoded. */
    fun searchUrl(encodedQuery: String): String = when (this) {
        YouTube -> "https://www.youtube.com/results?search_query=$encodedQuery"
        Netflix -> "https://www.netflix.com/search?q=$encodedQuery"
        PrimeVideo -> "https://www.primevideo.com/search?phrase=$encodedQuery"
        Crunchyroll -> "https://www.crunchyroll.com/search?q=$encodedQuery"
    }
}
