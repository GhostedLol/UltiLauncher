package io.github.ghostedlol.ultilauncher.shell

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * Draws the page of an in-launcher tab (a tab whose content lives inside the launcher rather
 * than in another app): the browser's tabs in phase 3.3, and so on.
 *
 * ### Plugging a source in (for example the browser)
 *
 * 1. Provide the tabs: `@Binds @IntoSet abstract fun tabs(s: BrowserTabSource): ShellTabSource`.
 *    Tab ids are `"<sourceId>:<local id>"` and [ShellTab.sourceId] is your source id.
 * 2. Provide the page renderer, keyed by the same source id:
 *    ```
 *    @Binds @IntoMap @StringKey("browser")
 *    abstract fun renderer(r: BrowserTabRenderer): InLauncherTabRenderer
 *    ```
 *    (Both bindings go in a `@Module @InstallIn(SingletonComponent::class)`. The shell declares
 *    the empty `Set` and `Map` with `@Multibinds`, so zero sources also compiles.)
 * 3. When the user taps one of your tabs the shell calls [ShellTabSource.activate] and then
 *    switches to `ShellSurface.InLauncher(tabId)`; the home screen draws `Render(tabId, ...)`
 *    full-screen above the bar (system Back returns to Home). Draw your own top controls,
 *    but leave the bottom: the shell's tab bar sits below the surface, so no inset handling
 *    is needed.
 * 4. To open a tab from your own code (a link from search, say) add it to your
 *    [ShellTabSource.tabs] and call `ShellController.open(tabId)`.
 *
 * The `"claude"` source is the one exception: its surface is the expanded Claude tile (to keep
 * the tile's expand transformation), so it needs no renderer.
 */
interface InLauncherTabRenderer {
    @Composable
    fun Render(tabId: String, modifier: Modifier)
}
