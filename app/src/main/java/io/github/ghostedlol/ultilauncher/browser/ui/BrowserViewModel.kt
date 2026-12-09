package io.github.ghostedlol.ultilauncher.browser.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.ghostedlol.ultilauncher.browser.BrowserController
import io.github.ghostedlol.ultilauncher.browser.BrowserPrefs
import io.github.ghostedlol.ultilauncher.browser.BrowserWebDelegate
import io.github.ghostedlol.ultilauncher.browser.SearchEngine
import io.github.ghostedlol.ultilauncher.browser.adblock.AdBlockStatus
import io.github.ghostedlol.ultilauncher.browser.adblock.AdBlocker
import io.github.ghostedlol.ultilauncher.data.search.WebSuggestions
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class BrowserViewModel @Inject constructor(
    val controller: BrowserController,
    val delegate: BrowserWebDelegate,
    private val adBlocker: AdBlocker,
    private val suggestions: WebSuggestions,
) : ViewModel() {

    val prefs: StateFlow<BrowserPrefs> = controller.settings.prefs
    val adBlockStatus: StateFlow<AdBlockStatus> = adBlocker.status

    suspend fun suggest(query: String): List<String> = suggestions.fetch(query)

    fun setAdBlock(on: Boolean) = viewModelScope.launch {
        controller.settings.setAdBlock(on)
        if (on) adBlocker.start()
    }

    fun setBlockPopups(on: Boolean) = viewModelScope.launch { controller.settings.setBlockPopups(on) }
    fun setDesktopByDefault(on: Boolean) = viewModelScope.launch { controller.settings.setDesktopByDefault(on) }
    fun setEngine(engine: SearchEngine) = viewModelScope.launch { controller.settings.setEngine(engine) }
    fun setCustomSearch(template: String) = viewModelScope.launch { controller.settings.setCustomSearch(template) }
    fun updateLists() = adBlocker.updateNow()
}
