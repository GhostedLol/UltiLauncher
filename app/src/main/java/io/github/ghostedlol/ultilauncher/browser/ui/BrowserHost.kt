package io.github.ghostedlol.ultilauncher.browser.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.ghostedlol.ultilauncher.ui.web.LocalWebTabs

/**
 * Standalone presentation of the browser until the shell (phase 3.2) renders
 * `ShellSurface.InLauncher("browser:…")` itself: draws the active tab on top of the home pages
 * while [io.github.ghostedlol.ultilauncher.browser.BrowserController.visible] is true, keeps the
 * shared WebView pool in step with the tab list, and hosts the browser settings sheet.
 * Needs `LocalWebTabs` to be provided above it.
 */
@Composable
fun BrowserHost(viewModel: BrowserViewModel = hiltViewModel()) {
    val controller = viewModel.controller
    val visible by controller.visible.collectAsStateWithLifecycle()
    val activeId by controller.activeId.collectAsStateWithLifecycle()
    val tabs by controller.tabs.collectAsStateWithLifecycle()
    val settingsOpen by controller.settingsOpen.collectAsStateWithLifecycle()
    val pool = LocalWebTabs.current

    // Closed tabs release their WebView (and saved state).
    LaunchedEffect(tabs, pool) { pool?.retainBrowserOnly(tabs.mapTo(HashSet()) { it.id }) }

    val shown = activeId
    if (visible && shown != null) {
        BrowserTabScreen(tabId = shown, onHome = controller::hide)
    }
    if (settingsOpen) BrowserSettingsSheet(onDismiss = controller::closeSettings, viewModel = viewModel)
}
