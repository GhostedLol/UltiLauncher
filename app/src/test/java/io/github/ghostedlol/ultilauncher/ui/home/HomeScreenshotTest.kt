package io.github.ghostedlol.ultilauncher.ui.home

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.ghostedlol.ultilauncher.data.apps.AppCategory
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.apps.groupByCategory
import io.github.ghostedlol.ultilauncher.data.search.SearchResults
import io.github.ghostedlol.ultilauncher.ui.apps.AppActions
import io.github.ghostedlol.ultilauncher.ui.apps.AppDrawer
import io.github.ghostedlol.ultilauncher.ui.search.SearchCallbacks
import io.github.ghostedlol.ultilauncher.ui.search.SearchScreen
import io.github.ghostedlol.ultilauncher.ui.theme.UltiLauncherTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders screens at the mockups' 412×915dp size on the JVM, with test-only sample apps.
 * Images are written only with -Proborazzi.test.record=true (app/src/test/screenshots).
 * Fonts fall back to system fonts here; on the phone Inter/Source Serif 4 load from Google Fonts.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class HomeScreenshotTest {

    @get:Rule val compose = createComposeRule()

    private val header = HeaderState(day = "8", weekday = "Tuesday", month = "December", time = "18:09", partOfDay = "evening")

    private val sampleApps = listOf(
        "Calendar" to AppCategory.Productivity, "Docs" to AppCategory.Productivity, "Gmail" to AppCategory.Productivity,
        "Messages" to AppCategory.Social, "YouTube" to AppCategory.Video, "Spotify" to AppCategory.Audio,
        "Photos" to AppCategory.Images, "Camera" to AppCategory.Other, "Phone" to AppCategory.Other,
    ).map { (label, category) -> AppEntry("test.$label", "test.$label.Main", label, 0, category) }

    @Test
    fun home() {
        compose.setContent {
            UltiLauncherTheme { HomeContent(header, sampleApps.take(3), HomeCallbacks()) }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/home.png")
    }

    @Test
    fun drawer() {
        compose.setContent {
            UltiLauncherTheme { AppDrawer(groupByCategory(sampleApps), emptySet(), AppActions()) }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/drawer.png")
    }

    @Test
    fun searchNotInstalled() {
        compose.setContent {
            UltiLauncherTheme {
                SearchScreen(
                    query = "duolingo",
                    results = SearchResults.build("duolingo", sampleApps, listOf("duolingo english test", "duolingo math")),
                    playStore = null,
                    callbacks = SearchCallbacks(),
                    autoFocus = false,
                )
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/search.png")
    }
}
