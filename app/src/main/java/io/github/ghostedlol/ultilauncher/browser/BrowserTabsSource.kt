package io.github.ghostedlol.ultilauncher.browser

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import io.github.ghostedlol.ultilauncher.shell.ShellTab
import io.github.ghostedlol.ultilauncher.shell.ShellTabSource
import io.github.ghostedlol.ultilauncher.ui.components.LineIcons
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The browser's tabs for the shell's bottom tab bar. Tab ids are `browser:<id>`; [activate] and
 * [close] accept the prefixed or the bare id. Content is drawn by
 * [io.github.ghostedlol.ultilauncher.browser.ui.BrowserTabScreen].
 */
@Singleton
class BrowserTabsSource @Inject constructor(private val controller: BrowserController) : ShellTabSource {

    override val id: String = BrowserController.SOURCE_ID

    override val tabs: Flow<List<ShellTab>> = combine(controller.tabs, controller.thumbnails) { tabs, thumbs ->
        tabs.map { tab ->
            ShellTab(
                id = "$id:${tab.id}",
                sourceId = id,
                title = if (tab.incognito) "Private tab" else Urls.title(tab.title, tab.url),
                icon = LineIcons.GLOBE,
                lastUsed = tab.lastUsed,
                // Private pages never leave a picture behind.
                thumbnail = if (tab.incognito) null else thumbs[tab.id],
                url = if (tab.incognito) null else tab.url.takeIf { it.startsWith("http") },
            )
        }
    }

    override fun activate(tabId: String) = controller.select(tabId.removePrefix("$id:"))

    override fun close(tabId: String) = controller.close(tabId.removePrefix("$id:"))
}

@Module
@InstallIn(SingletonComponent::class)
abstract class BrowserModule {
    @Binds
    @IntoSet
    abstract fun bindBrowserTabs(source: BrowserTabsSource): ShellTabSource
}
