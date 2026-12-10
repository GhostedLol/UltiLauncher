package io.github.ghostedlol.ultilauncher.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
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

    /** Haptic feedback on gestures and primary actions (default on). */
    val haptics: Flow<Boolean> = dataStore.data
        .map { it[HAPTICS] ?: true }
        .distinctUntilChanged()

    suspend fun setHaptics(on: Boolean) {
        dataStore.edit { it[HAPTICS] = on }
    }

    /** Wallpaper, icon shape and notification dots (see [Look]). */
    val look: Flow<Look> = dataStore.data
        .map { prefs ->
            Look(
                wallpaper = prefs[WALLPAPER] ?: false,
                wallpaperDim = (prefs[WALLPAPER_DIM] ?: Look.DEFAULT_DIM).coerceIn(0f, 0.85f),
                iconShape = IconShape.fromName(prefs[ICON_SHAPE]),
                notificationDots = prefs[NOTIFICATION_DOTS] ?: true,
            )
        }
        .distinctUntilChanged()

    suspend fun setWallpaper(on: Boolean) {
        dataStore.edit { it[WALLPAPER] = on }
    }

    suspend fun setWallpaperDim(dim: Float) {
        dataStore.edit { it[WALLPAPER_DIM] = dim.coerceIn(0f, 0.85f) }
    }

    suspend fun setIconShape(shape: IconShape) {
        dataStore.edit { it[ICON_SHAPE] = shape.name }
    }

    suspend fun setNotificationDots(on: Boolean) {
        dataStore.edit { it[NOTIFICATION_DOTS] = on }
    }

    /** App keys hidden from the drawer and search. */
    val hiddenApps: Flow<Set<String>> = dataStore.data
        .map { it[HIDDEN_APPS] ?: emptySet() }
        .distinctUntilChanged()

    suspend fun setHidden(appKey: String, hidden: Boolean) {
        dataStore.edit { prefs ->
            val current = prefs[HIDDEN_APPS] ?: emptySet()
            prefs[HIDDEN_APPS] = if (hidden) current + appKey else current - appKey
        }
    }

    /** What a double tap on an empty part of home does. */
    val doubleTap: Flow<DoubleTapAction> = dataStore.data
        .map { DoubleTapAction.fromName(it[DOUBLE_TAP]) }
        .distinctUntilChanged()

    /** What a leftward swipe from the right edge does. */
    val edgeSwipe: Flow<DoubleTapAction> = dataStore.data
        .map { prefs -> prefs[EDGE_SWIPE]?.let(DoubleTapAction::fromName) ?: DoubleTapAction.Off }
        .distinctUntilChanged()

    suspend fun setEdgeSwipe(action: DoubleTapAction) {
        dataStore.edit { it[EDGE_SWIPE] = action.name }
    }

    suspend fun setDoubleTap(action: DoubleTapAction) {
        dataStore.edit { it[DOUBLE_TAP] = action.name }
    }

    /** False until the first-run welcome has been finished or skipped. Null while loading. */
    val onboarded: Flow<Boolean> = dataStore.data
        .map { it[ONBOARDED] ?: false }
        .distinctUntilChanged()

    suspend fun setOnboarded() {
        dataStore.edit { it[ONBOARDED] = true }
    }

    /** Null while loading; false until the permissions tour was finished or skipped. */
    val tourDone: Flow<Boolean> = dataStore.data
        .map { it[TOUR_DONE] ?: false }
        .distinctUntilChanged()

    suspend fun setTourDone(done: Boolean) {
        dataStore.edit { it[TOUR_DONE] = done }
    }

    /** App key → category chosen by the user. */
    val categoryOverrides: Flow<Map<String, AppCategory>> = dataStore.data
        .map { prefs -> prefs[CATEGORY_OVERRIDES]?.let(::decodeOverrides).orEmpty() }
        .distinctUntilChanged()

    /** Phase 7: forward phone notifications to the paired PC as toasts (off by default). */
    val mirrorNotifications: Flow<Boolean> = dataStore.data
        .map { it[MIRROR_NOTIFICATIONS] ?: false }
        .distinctUntilChanged()

    /** Package names whose notifications are never mirrored. */
    val mirrorExcludedApps: Flow<Set<String>> = dataStore.data
        .map { it[MIRROR_EXCLUDED] ?: emptySet() }
        .distinctUntilChanged()

    suspend fun setMirrorNotifications(on: Boolean) {
        dataStore.edit { it[MIRROR_NOTIFICATIONS] = on }
    }

    suspend fun setMirrorExcluded(packageName: String, excluded: Boolean) {
        dataStore.edit { prefs ->
            val current = prefs[MIRROR_EXCLUDED] ?: emptySet()
            prefs[MIRROR_EXCLUDED] = if (excluded) current + packageName else current - packageName
        }
    }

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
        obj.keys().asSequence().mapNotNull { key -> AppCategory.fromName(obj.optString(key))?.takeIf { it != AppCategory.Recent }?.let { key to it } }.toMap()
    }.getOrDefault(emptyMap())

    private companion object {
        val THEME = stringPreferencesKey("theme")
        val MIRROR_NOTIFICATIONS = booleanPreferencesKey("mirror_notifications")
        val MIRROR_EXCLUDED = stringSetPreferencesKey("mirror_excluded_apps")
        val SHOW_FAVOURITES = booleanPreferencesKey("show_favourites")
        val HAPTICS = booleanPreferencesKey("haptics")
        val TOUR_DONE = booleanPreferencesKey("permissions_tour_done")
        val CATEGORY_OVERRIDES = stringPreferencesKey("category_overrides")
        val WALLPAPER = booleanPreferencesKey("wallpaper")
        val WALLPAPER_DIM = floatPreferencesKey("wallpaper_dim")
        val ICON_SHAPE = stringPreferencesKey("icon_shape")
        val NOTIFICATION_DOTS = booleanPreferencesKey("notification_dots")
        val HIDDEN_APPS = stringSetPreferencesKey("hidden_apps")
        val DOUBLE_TAP = stringPreferencesKey("double_tap")
        val EDGE_SWIPE = stringPreferencesKey("edge_swipe")
        val ONBOARDED = booleanPreferencesKey("onboarded")
    }
}
