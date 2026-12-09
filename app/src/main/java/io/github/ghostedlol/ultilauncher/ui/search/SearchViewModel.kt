package io.github.ghostedlol.ultilauncher.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.ghostedlol.ultilauncher.browser.BrowserController
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.apps.AppRepository
import io.github.ghostedlol.ultilauncher.data.search.SearchResults
import io.github.ghostedlol.ultilauncher.data.search.VideoProvider
import io.github.ghostedlol.ultilauncher.data.search.WebSuggestions
import io.github.ghostedlol.ultilauncher.system.Opener
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel @Inject constructor(
    private val appRepository: AppRepository,
    webSuggestions: WebSuggestions,
    private val opener: Opener,
    private val browser: BrowserController,
    settings: io.github.ghostedlol.ultilauncher.data.settings.SettingsRepository,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** Suggestions tagged with the query they were fetched for. */
    private val suggestions = _query
        .debounce(200)
        .mapLatest { q ->
            val trimmed = q.trim()
            trimmed to if (trimmed.isEmpty()) emptyList() else webSuggestions.fetch(trimmed)
        }
        .onStart { emit("" to emptyList()) }

    /** Installed apps minus the ones the user hid. */
    private val visibleApps = combine(appRepository.apps, settings.hiddenApps) { apps, hidden ->
        apps.orEmpty().filterNot { it.key in hidden }
    }

    val results: StateFlow<SearchResults> = combine(_query, visibleApps, suggestions) { q, apps, (forQuery, list) ->
        // Keep earlier suggestions only while they still fit what's typed.
        val fresh = if (forQuery.isNotEmpty() && q.trim().startsWith(forQuery, ignoreCase = true)) list else emptyList()
        SearchResults.build(q, apps, fresh)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchResults.Empty)

    fun setQuery(value: String) {
        _query.value = value
    }

    fun clear() = setQuery("")

    fun launch(entry: AppEntry) = appRepository.launch(entry)

    fun openPlayStore(query: String) {
        val q = query.trim()
        if (SearchResults.looksLikePackage(q)) opener.openPlayStore(q) else opener.searchPlayStore(q)
    }

    /** Opens a system settings page from search. */
    fun openSetting(shortcut: io.github.ghostedlol.ultilauncher.data.search.SystemShortcut) {
        opener.start(android.content.Intent(shortcut.action)) || opener.start(android.content.Intent(android.provider.Settings.ACTION_SETTINGS))
    }

    fun askClaude(query: String) = opener.askClaude(query.trim())

    fun searchVideo(provider: VideoProvider, query: String) = opener.searchVideo(provider, query.trim())

    /** Web results open in the launcher's own browser, not Chrome. */
    fun searchWeb(text: String) = browser.search(text.trim()).let { }

    /** Keyboard "Go": open the top app, otherwise search the web. */
    fun submit() {
        val current = results.value
        if (current.isEmpty) return
        current.apps.firstOrNull()?.let(::launch)
            ?: current.settings.firstOrNull()?.let(::openSetting)
            ?: searchWeb(current.query)
    }
}
