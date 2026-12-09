package io.github.ghostedlol.ultilauncher.shell

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet
import dagger.multibindings.Multibinds
import io.github.ghostedlol.ultilauncher.shell.apps.AppManager
import io.github.ghostedlol.ultilauncher.shell.claude.ClaudeTabSource

/**
 * Declares the shell's multibindings so they exist even with no contributors, and binds the
 * sources this phase owns (open apps and mini Claude).
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class ShellModule {

    @Multibinds
    abstract fun tabSources(): Set<ShellTabSource>

    /** Page renderers for in-launcher sources, keyed by [ShellTabSource.id]. See [InLauncherTabRenderer]. */
    @Multibinds
    abstract fun tabRenderers(): Map<String, InLauncherTabRenderer>

    @Binds @IntoSet
    abstract fun appManager(source: AppManager): ShellTabSource

    @Binds @IntoSet
    abstract fun pinnedTabs(source: PinnedTabsSource): ShellTabSource

    @Binds @IntoSet
    abstract fun claudeTab(source: ClaudeTabSource): ShellTabSource
}
