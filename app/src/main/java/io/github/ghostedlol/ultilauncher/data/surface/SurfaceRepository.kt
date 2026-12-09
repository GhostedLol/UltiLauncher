package io.github.ghostedlol.ultilauncher.data.surface

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Stores every surface's layout in DataStore (one key per [SurfaceId]). */
@Singleton
class SurfaceRepository @Inject constructor(private val dataStore: DataStore<Preferences>) {

    private fun key(id: SurfaceId) = stringPreferencesKey(id.storageKey)

    private fun read(prefs: Preferences, id: SurfaceId): List<SurfaceItem> =
        prefs[key(id)]?.let { SurfaceCodec.decode(it, SurfaceSpec.forId(id)) } ?: SurfaceDefaults.items(id)

    /** The layout of [id], or its defaults until the user changes it. */
    fun layout(id: SurfaceId): Flow<List<SurfaceItem>> = dataStore.data.map { read(it, id) }.distinctUntilChanged()

    suspend fun update(id: SurfaceId, transform: (List<SurfaceItem>) -> List<SurfaceItem>) {
        dataStore.edit { prefs ->
            val spec = SurfaceSpec.forId(id)
            prefs[key(id)] = SurfaceCodec.encode(SurfaceEngine.normalise(transform(read(prefs, id)), spec))
        }
    }

    suspend fun reset(id: SurfaceId) {
        dataStore.edit { it.remove(key(id)) }
    }

    /** Moves a tile between surfaces in one write, keeping its id and settings. False if it isn't on [from]. */
    suspend fun moveToSurface(from: SurfaceId, to: SurfaceId, tileId: String): Boolean {
        if (from == to) return false
        var moved = false
        dataStore.edit { prefs ->
            val result = SurfaceEngine.moveBetween(
                read(prefs, from), SurfaceSpec.forId(from), read(prefs, to), SurfaceSpec.forId(to), tileId,
            ) ?: return@edit
            prefs[key(from)] = SurfaceCodec.encode(result.first)
            prefs[key(to)] = SurfaceCodec.encode(result.second)
            moved = true
        }
        return moved
    }
}
