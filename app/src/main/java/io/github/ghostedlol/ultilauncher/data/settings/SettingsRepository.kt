package io.github.ghostedlol.ultilauncher.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.ghostedlol.ultilauncher.data.apps.AppCategory
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceEngine
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceId
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceRepository
import io.github.ghostedlol.ultilauncher.data.surface.SurfaceSpec
import io.github.ghostedlol.ultilauncher.data.surface.tiles
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherThemeChoice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/** Launcher options: theme, home tiles and app-category overrides. */
@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    private val surfaces: SurfaceRepository,
) {

    val theme: Flow<LauncherThemeChoice> = dataStore.data
        .map { LauncherThemeChoice.fromName(it[THEME]) }
        .distinctUntilChanged()

    /** Home tiles in order, each sized to its footprint. Stored by the surface engine ([SurfaceRepository]). */
    val tiles: Flow<List<TileConfig>> = surfaces.layout(SurfaceId.HOME).map { it.tiles() }.distinctUntilChanged()

    /** Whether the favourites row is shown on home (default on). */
    val showFavourites: Flow<Boolean> = dataStore.data
        .map { it[SHOW_FAVOURITES] ?: true }
        .distinctUntilChanged()

    /** App key → category chosen by the user. */
    val categoryOverrides: Flow<Map<String, AppCategory>> = dataStore.data
        .map { prefs -> prefs[CATEGORY_OVERRIDES]?.let(::decodeOverrides).orEmpty() }
        .distinctUntilChanged()

    suspend fun setTheme(theme: LauncherThemeChoice) {
        dataStore.edit { it[THEME] = theme.name }
    }

    suspend fun setShowFavourites(show: Boolean) {
        dataStore.edit { it[SHOW_FAVOURITES] = show }
    }

    /** Edits the home tile list (order, sizes, settings); positions are re-flowed from it. */
    suspend fun updateTiles(transform: (List<TileConfig>) -> List<TileConfig>) {
        surfaces.update(SurfaceId.HOME) { items ->
            SurfaceEngine.fromTiles(transform(items.tiles()), SurfaceSpec.Home)
        }
    }

    suspend fun resetTiles() {
        surfaces.reset(SurfaceId.HOME)
    }

    suspend fun setCategory(appKey: String, category: AppCategory?) {
        dataStore.edit { prefs ->
            val map = prefs[CATEGORY_OVERRIDES]?.let(::decodeOverrides).orEmpty().toMutableMap()
            if (category == null) map.remove(appKey) else map[appKey] = category
            prefs[CATEGORY_OVERRIDES] = JSONObject(map.mapValues { it.value.name }).toString()
        }
    }

    private fun decodeOverrides(json: String): Map<String, AppCategory> = runCatching {
        val obj = JSONObject(json)
        obj.keys().asSequence().mapNotNull { key -> AppCategory.fromName(obj.optString(key))?.let { key to it } }.toMap()
    }.getOrDefault(emptyMap())

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val SHOW_FAVOURITES = booleanPreferencesKey("show_favourites")
        val CATEGORY_OVERRIDES = stringPreferencesKey("category_overrides")
    }
}
