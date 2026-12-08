package io.github.ghostedlol.ultilauncher.ui.shade

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.ghostedlol.ultilauncher.data.quick.QuickKind
import io.github.ghostedlol.ultilauncher.data.quick.QuickState
import io.github.ghostedlol.ultilauncher.data.quick.QuickToggleState
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceDefaults
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceId
import io.github.ghostedlol.ultilauncher.ui.home.HeaderState
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.theme.UltiLauncherTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Shade screenshots at the mockup size. Written only with -Proborazzi.test.record=true. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class ShadeScreenshotTest {

    @get:Rule val compose = createComposeRule()

    private val header = HeaderState(day = "8", weekday = "Tuesday", month = "December", time = "18:09", partOfDay = "evening")

    private val quick = QuickState(
        toggles = mapOf(
            QuickKind.Internet to QuickToggleState(true, "Wi-Fi"),
            QuickKind.Bluetooth to QuickToggleState(true, "On"),
            QuickKind.Flashlight to QuickToggleState(false, "Off"),
            QuickKind.Dnd to QuickToggleState(false, "Tap to allow"),
            QuickKind.Rotate to QuickToggleState(true, "On"),
            QuickKind.Battery to QuickToggleState(false, "Off"),
        ),
        brightness = 0.62f,
    )

    private val data = TileData(quick = quick)
    private val items = SurfaceDefaults.items(SurfaceId.SHADE)

    @Test
    fun shade() {
        compose.setContent {
            UltiLauncherTheme { ShadeContent(header, items, data, TileActions(), ShadeCallbacks()) }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/shade.png")
    }

    @Test
    fun shadeEditing() {
        compose.setContent {
            UltiLauncherTheme { ShadeContent(header, items, data, TileActions(), ShadeCallbacks(), editing = true) }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/shade-editing.png")
    }
}
