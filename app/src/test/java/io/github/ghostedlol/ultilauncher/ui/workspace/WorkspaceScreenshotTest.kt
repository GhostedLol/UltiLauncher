package io.github.ghostedlol.ultilauncher.ui.workspace

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceEngine
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceItem
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceSpec
import io.github.ghostedlol.ultilauncher.data.surface.WorkspaceEngine
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileSize
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileActions
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.theme.UltiLauncherTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Workspace screenshots at the mockup size. Written only with -Proborazzi.test.record=true. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xxhdpi")
class WorkspaceScreenshotTest {

    @get:Rule val compose = createComposeRule()

    private val spec = SurfaceSpec.Workspace

    private val items: List<SurfaceItem> = listOf(
        TileConfig("ws-notes", TileType.Notes, TileSize.Wide),
        TileConfig("ws-weather", TileType.Weather, TileSize.Small),
        TileConfig("ws-music", TileType.NowPlaying, TileSize.Small),
        TileConfig("ws-device", TileType.Device, TileSize.Small),
    ).fold(emptyList()) { acc, tile -> SurfaceEngine.add(acc, tile, spec) }

    @Test
    fun workspace() {
        compose.setContent {
            UltiLauncherTheme { WorkspacePage(items, TileData(), TileActions(), WorkspaceCallbacks()) }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/workspace.png")
    }

    @Test
    fun workspaceWithMinimisedTiles() {
        val minimised = WorkspaceEngine.minimise(WorkspaceEngine.minimise(items, "ws-device"), "ws-music")
        compose.setContent {
            UltiLauncherTheme { WorkspacePage(minimised, TileData(), TileActions(), WorkspaceCallbacks()) }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/workspace-minimised.png")
    }

    @Test
    fun workspaceEmpty() {
        compose.setContent {
            UltiLauncherTheme { WorkspacePage(emptyList(), TileData(), TileActions(), WorkspaceCallbacks()) }
        }
        compose.onRoot().captureRoboImage("src/test/screenshots/workspace-empty.png")
    }
}
