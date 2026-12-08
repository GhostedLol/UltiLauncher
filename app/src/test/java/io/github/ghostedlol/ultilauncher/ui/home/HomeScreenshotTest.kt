package io.github.ghostedlol.ultilauncher.ui.home

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.ghostedlol.ultilauncher.ui.theme.UltiLauncherTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the home screen at the mockups' 412×915dp size on the JVM.
 * Images are written only with -Proborazzi.test.record=true (app/build/outputs/roborazzi).
 * Fonts fall back to system fonts here; on the phone Inter/Source Serif 4 load from Google Fonts.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class HomeScreenshotTest {

    @get:Rule val compose = createComposeRule()

    @Test
    fun homeEmpty() {
        compose.setContent {
            UltiLauncherTheme {
                HomeContent(HeaderState(day = "8", weekday = "Tuesday", month = "December", time = "18:09"))
            }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/home_phase1.png")
    }
}
