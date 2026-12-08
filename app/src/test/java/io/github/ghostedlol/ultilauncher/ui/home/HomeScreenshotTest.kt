package io.github.ghostedlol.ultilauncher.ui.home

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.ghostedlol.ultilauncher.data.apps.AppCategory
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.apps.groupByCategory
import io.github.ghostedlol.ultilauncher.data.search.SearchResults
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.options.OptionsCallbacks
import io.github.ghostedlol.ultilauncher.ui.options.OptionsScreen
import io.github.ghostedlol.ultilauncher.ui.options.OptionsState
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherThemeChoice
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
        "Calendar" to AppCategory.Google, "Docs" to AppCategory.Google, "Gmail" to AppCategory.Communication,
        "Messages" to AppCategory.Communication, "YouTube" to AppCategory.Video, "Spotify" to AppCategory.Music,
        "Photos" to AppCategory.Photos, "Bambu Handy" to AppCategory.Design, "Onshape" to AppCategory.Design,
        "Bank" to AppCategory.Money, "Camera" to AppCategory.Photos, "Phone" to AppCategory.Tools,
    ).map { (label, category) -> AppEntry("test.$label", "test.$label.Main", label, 0, category) }

    /** First-run state: no permissions granted yet, so tiles show their honest prompts. */
    private val data = TileData(partOfDay = "evening", apps = sampleApps)

    @Test
    fun home() {
        compose.setContent {
            UltiLauncherTheme { HomeContent(header, sampleApps.take(3), TileDefaults.layout, data, HomeCallbacks()) }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/home.png")
    }

    @Test
    fun homeEditing() {
        compose.setContent {
            UltiLauncherTheme(theme = LauncherThemeChoice.Midnight) {
                HomeContent(header, sampleApps.take(3), TileDefaults.layout, data, HomeCallbacks(), editing = true)
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/home-editing.png")
    }

    @Test
    fun moreTiles() {
        val tiles = listOf(TileType.Stocks, TileType.Weather, TileType.Notes, TileType.Device, TileType.AppFolder, TileType.Web)
            .map { TileConfig.new(it).copy(id = it.name) }
        compose.setContent {
            UltiLauncherTheme {
                HomeContent(header, sampleApps.take(3), tiles, data, HomeCallbacks())
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/home-more-tiles.png")
    }

    @Test
    fun options() {
        compose.setContent {
            UltiLauncherTheme { OptionsScreen(OptionsState(version = "0.3.0"), OptionsCallbacks()) }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/options.png")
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
