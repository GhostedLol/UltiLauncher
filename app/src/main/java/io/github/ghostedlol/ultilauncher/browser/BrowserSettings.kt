package io.github.ghostedlol.ultilauncher.browser

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.ghostedlol.ultilauncher.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import javax.inject.Singleton

data class BrowserPrefs(
    val adBlock: Boolean = true,
    val blockPopups: Boolean = true,
    val desktopByDefault: Boolean = false,
    val engine: SearchEngine = SearchEngine.Google,
    /** Custom search URL with `%s` for the query; used instead of [engine] when it is valid. */
    val customSearch: String = "",
    /** When the ad filter lists were last downloaded (epoch ms), 0 = never. */
    val listsUpdated: Long = 0L,
) {
    val searchTemplate: String? get() = customSearch.takeIf { it.isNotBlank() }
}

/** Browser options, kept in the launcher's DataStore under `browser_*` keys. */
@Singleton
class BrowserSettings @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @ApplicationScope scope: CoroutineScope,
) {
    /** Always has a value, so request-time code can read [StateFlow.value] without suspending. */
    val prefs: StateFlow<BrowserPrefs> = dataStore.data
        .map {
            BrowserPrefs(
                adBlock = it[AD_BLOCK] ?: true,
                blockPopups = it[BLOCK_POPUPS] ?: true,
                desktopByDefault = it[DESKTOP] ?: false,
                engine = SearchEngine.fromName(it[ENGINE]),
                customSearch = it[CUSTOM_SEARCH].orEmpty(),
                listsUpdated = it[LISTS_UPDATED] ?: 0L,
            )
        }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.Eagerly, BrowserPrefs())

    suspend fun setAdBlock(on: Boolean) = dataStore.edit { it[AD_BLOCK] = on }.let { }
    suspend fun setBlockPopups(on: Boolean) = dataStore.edit { it[BLOCK_POPUPS] = on }.let { }
    suspend fun setDesktopByDefault(on: Boolean) = dataStore.edit { it[DESKTOP] = on }.let { }
    suspend fun setEngine(engine: SearchEngine) = dataStore.edit { it[ENGINE] = engine.name }.let { }
    suspend fun setCustomSearch(template: String) = dataStore.edit { it[CUSTOM_SEARCH] = template.trim() }.let { }
    suspend fun setListsUpdated(time: Long) = dataStore.edit { it[LISTS_UPDATED] = time }.let { }

    private companion object {
        val AD_BLOCK = booleanPreferencesKey("browser_adblock")
        val BLOCK_POPUPS = booleanPreferencesKey("browser_block_popups")
        val DESKTOP = booleanPreferencesKey("browser_desktop_default")
        val ENGINE = stringPreferencesKey("browser_engine")
        val CUSTOM_SEARCH = stringPreferencesKey("browser_custom_search")
        val LISTS_UPDATED = longPreferencesKey("browser_lists_updated")
    }
}
