package io.github.ghostedlol.ultilauncher.data

import io.github.ghostedlol.ultilauncher.data.apps.AppCategory
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.apps.groupByCategory
import io.github.ghostedlol.ultilauncher.data.favourites.FavouritesRepository
import io.github.ghostedlol.ultilauncher.data.search.AppSearch
import io.github.ghostedlol.ultilauncher.data.search.SearchResults
import io.github.ghostedlol.ultilauncher.data.search.VideoProvider
import io.github.ghostedlol.ultilauncher.data.search.WebSuggestions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private fun app(label: String, pkg: String = "com.example.${label.lowercase().replace(" ", "")}", category: AppCategory = AppCategory.Other) =
    AppEntry(pkg, "$pkg.Main", label, 0, category)

class AppSearchTest {
    private val apps = listOf(
        app("Google Maps"), app("Gmail"), app("Maps Tracker"), app("Google Photos"), app("Café Finder"), app("Spotify"),
    )

    @Test
    fun `prefix beats word prefix beats substring`() {
        val ranked = AppSearch.rank(apps, "ma").map { it.label }
        assertEquals(listOf("Maps Tracker", "Google Maps", "Gmail"), ranked)
    }

    @Test
    fun `initials match`() {
        assertEquals("Google Photos", AppSearch.rank(apps, "gp").first().label)
    }

    @Test
    fun `accents and case are ignored`() {
        assertEquals("Café Finder", AppSearch.rank(apps, "CAFE").first().label)
    }

    @Test
    fun `blank query matches nothing`() {
        assertTrue(AppSearch.rank(apps, "  ").isEmpty())
    }
}

class SearchResultsTest {
    private val installed = listOf(app("Spotify"), app("YouTube", pkg = "com.google.android.youtube"), app("Netflix", pkg = VideoProvider.Netflix.packageName))

    @Test
    fun `installed match hides the Play Store result`() {
        val results = SearchResults.build("spot", installed, emptyList())
        assertEquals(listOf("Spotify"), results.apps.map { it.label })
        assertFalse(results.showPlayStore)
    }

    @Test
    fun `no match shows the Play Store result`() {
        assertTrue(SearchResults.build("duolingo", installed, emptyList()).showPlayStore)
    }

    @Test
    fun `video lists only installed providers`() {
        assertEquals(listOf(VideoProvider.YouTube, VideoProvider.Netflix), SearchResults.build("x", installed, emptyList()).video)
    }

    @Test
    fun `ReVanced counts as YouTube and is preferred`() {
        val revanced = listOf(app("YouTube ReVanced", pkg = "app.revanced.android.youtube"))
        assertEquals(listOf(VideoProvider.YouTube), SearchResults.build("x", revanced, emptyList()).video)
        val both = setOf("app.revanced.android.youtube", "com.google.android.youtube")
        assertEquals("app.revanced.android.youtube", VideoProvider.YouTube.installedPackage(both))
        assertEquals("com.google.android.youtube", VideoProvider.YouTube.installedPackage(setOf("com.google.android.youtube")))
    }

    @Test
    fun `video falls back to YouTube web when none are installed`() {
        assertEquals(listOf(VideoProvider.YouTube), SearchResults.build("x", emptyList(), emptyList()).video)
    }

    @Test
    fun `web starts with the query and drops duplicate suggestions`() {
        val web = SearchResults.build("cats", emptyList(), listOf("Cats", "cats video", "cats facts")).web
        assertEquals(listOf("cats", "cats video", "cats facts"), web)
    }

    @Test
    fun `blank query is empty`() {
        assertTrue(SearchResults.build("   ", installed, listOf("a")).isEmpty)
    }

    @Test
    fun `package names are recognised`() {
        assertTrue(SearchResults.looksLikePackage("com.duolingo"))
        assertFalse(SearchResults.looksLikePackage("duolingo"))
        assertFalse(SearchResults.looksLikePackage("hello world.com x"))
    }
}

class WebSuggestionsTest {
    @Test
    fun `parses the autocomplete response`() {
        assertEquals(listOf("cats", "cat videos"), WebSuggestions.parse("""["cat",["cats","cat videos",""]]"""))
    }

    @Test
    fun `missing list gives nothing`() {
        assertEquals(emptyList<String>(), WebSuggestions.parse("""["cat"]"""))
    }
}

class FavouritesCodecTest {
    @Test
    fun `round trips keys`() {
        val keys = listOf("a/b#0", "c/d#10")
        assertEquals(keys, FavouritesRepository.decode(FavouritesRepository.encode(keys)))
    }

    @Test
    fun `empty string is an empty list`() {
        assertEquals(emptyList<String>(), FavouritesRepository.decode(""))
    }
}

class GroupingTest {
    @Test
    fun `groups follow category order with Other last`() {
        val groups = groupByCategory(
            listOf(app("Z", category = AppCategory.Other), app("Chess", category = AppCategory.Games), app("Docs", category = AppCategory.Productivity)),
        )
        assertEquals(listOf(AppCategory.Productivity, AppCategory.Games, AppCategory.Other), groups.map { it.first })
    }
}
