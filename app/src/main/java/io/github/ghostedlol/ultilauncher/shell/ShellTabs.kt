package io.github.ghostedlol.ultilauncher.shell

import android.graphics.Bitmap
import kotlinx.coroutines.flow.Flow

/**
 * Contract between the shell's bottom tab bar (phase 3.2) and everything that can appear
 * as a tab in it: open apps (app manager), browser tabs (phase 3.3) and mini Claude.
 *
 * Each feature provides one [ShellTabSource] through a Hilt `@IntoSet` binding; the tab bar
 * merges every source's [ShellTabSource.tabs] and orders them by [ShellTab.order]
 * (user reorder) then [ShellTab.lastUsed].
 */
data class ShellTab(
    /** Unique across sources: "<sourceId>:<local id>". */
    val id: String,
    val sourceId: String,
    val title: String,
    /** Package name for app icons, or null to use [icon]. */
    val packageName: String? = null,
    /** Line-icon name from `ui/components/LineIcon.kt` when there is no app icon. */
    val icon: String? = null,
    val lastUsed: Long = 0L,
    /** Last-known look of the tab, shown while it's suspended or being switched to. */
    val thumbnail: Bitmap? = null,
    /** Unread/notification count badge (0 = none). */
    val badge: Int = 0,
    /** Position chosen by long-press reorder; null = not reordered yet. */
    val order: Int? = null,
    /** The page's address for web tabs (null for apps and private tabs); used to send a tab elsewhere. */
    val url: String? = null,
)

interface ShellTabSource {
    /** Stable id, e.g. "apps", "browser", "claude". */
    val id: String

    val tabs: Flow<List<ShellTab>>

    /** Bring the tab to the front (relaunch / bring task forward / show the in-launcher view). */
    fun activate(tabId: String)

    /** Close the tab (X or swipe-up). */
    fun close(tabId: String)
}

/** What the shell is showing in front: the home pages or an in-launcher tab (browser, mini Claude). */
sealed interface ShellSurface {
    data object Home : ShellSurface

    /** An in-launcher tab whose content the owning source draws. */
    data class InLauncher(val tabId: String) : ShellSurface
}
