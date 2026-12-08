package io.github.ghostedlol.ultilauncher.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.ghostedlol.ultilauncher.data.apps.AppCategory
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.tiles.TileDefaults
import io.github.ghostedlol.ultilauncher.shell.ui.ShellTabBar
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import io.github.ghostedlol.ultilauncher.ui.home.HeaderState
import io.github.ghostedlol.ultilauncher.ui.home.HomeCallbacks
import io.github.ghostedlol.ultilauncher.ui.home.HomeContent
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.theme.UltiLauncherTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The shell tab bar under the home page, and on its own with many tabs. Same setup as HomeScreenshotTest. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ShellScreenshotTest {

    @get:Rule val compose = createComposeRule()

    private val header = HeaderState(day = "8", weekday = "Tuesday", month = "December", time = "18:09", partOfDay = "evening")

    private val apps = listOf("Calendar", "Docs", "Gmail", "Messages", "YouTube")
        .map { AppEntry("test.$it", "test.$it.Main", it, 0, AppCategory.Google) }

    private val tabs = listOf(
        ShellTab("claude:main", "claude", "Claude", icon = LineIcons.CHAT),
        ShellTab("browser:1", "browser", "Wikipedia", icon = LineIcons.GLOBE),
        ShellTab("apps:test.Maps#0", "apps", "Maps", packageName = "test.Maps"),
        ShellTab("apps:test.Spotify#0", "apps", "Spotify", packageName = "test.Spotify", badge = 2),
    )

    @Test
    fun barUnderHome() {
        compose.setContent {
            UltiLauncherTheme {
                Column(Modifier.fillMaxSize()) {
                    Box(Modifier.weight(1f)) {
                        HomeContent(header, apps.take(3), TileDefaults.layout, TileData(apps = apps), HomeCallbacks())
                    }
                    ShellTabBar(tabs, activeTabId = null, homeActive = true, {}, {}, {}, {})
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/shell-bar-home.png")
    }

    @Test
    fun barWithActiveTabAndPrompt() {
        val many = tabs + listOf("Mail", "Photos", "Notes", "Clock").map {
            ShellTab("apps:test.$it#0", "apps", it, packageName = "test.$it")
        }
        compose.setContent {
            UltiLauncherTheme {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.align(androidx.compose.ui.Alignment.BottomCenter)) {
                        ShellTabBar(many, activeTabId = "browser:1", homeActive = false, {}, {}, {}, {}, usagePrompt = true)
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/shell-bar-tabs.png")
    }
}
