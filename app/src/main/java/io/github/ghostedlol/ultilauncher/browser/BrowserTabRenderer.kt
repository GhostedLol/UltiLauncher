package io.github.ghostedlol.ultilauncher.browser

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoMap
import dagger.multibindings.StringKey
import io.github.ghostedlol.ultilauncher.browser.ui.BrowserTabScreen
import io.github.ghostedlol.ultilauncher.shell.InLauncherTabRenderer
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BrowserTabRenderer @Inject constructor(private val controller: BrowserController) : InLauncherTabRenderer {
    @Composable
    override fun Render(tabId: String, modifier: Modifier) {
        // Hide the browser's own tab switcher: the shell's bar does that job.
        BrowserTabScreen(tabId = tabId, onHome = controller::hide, modifier = modifier, showTabSwitcher = false)
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BrowserRendererModule {
    @Binds
    @IntoMap
    @StringKey("browser")
    abstract fun renderer(r: BrowserTabRenderer): InLauncherTabRenderer
}
