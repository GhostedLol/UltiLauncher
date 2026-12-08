package io.github.ghostedlol.ultilauncher.data.favourites

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.net.toUri
import android.provider.MediaStore
import android.provider.Telephony
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** The five home-screen favourites, stored as [AppEntry.key]s. */
@Singleton
class FavouritesRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dataStore: DataStore<Preferences>,
) {
    /** Null until favourites have been set once (then defaults are chosen). */
    val keys: Flow<List<String>?> = dataStore.data.map { prefs -> prefs[KEY]?.let(::decode) }

    suspend fun set(keys: List<String>) {
        dataStore.edit { it[KEY] = encode(keys.distinct().take(MAX)) }
    }

    suspend fun add(key: String): Boolean {
        var added = false
        dataStore.edit { prefs ->
            val current = prefs[KEY]?.let(::decode).orEmpty()
            if (key !in current && current.size < MAX) {
                prefs[KEY] = encode(current + key)
                added = true
            }
        }
        return added
    }

    suspend fun remove(key: String) {
        dataStore.edit { prefs ->
            prefs[KEY] = encode(prefs[KEY]?.let(::decode).orEmpty() - key)
        }
    }

    /** Packages of the default phone, messages, browser and camera apps, plus Google Photos. */
    fun defaultPackages(): List<String> {
        val pm = context.packageManager
        fun resolve(intent: Intent) =
            pm.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
                ?.takeIf { it != "android" }
        return listOfNotNull(
            resolve(Intent(Intent.ACTION_DIAL)),
            Telephony.Sms.getDefaultSmsPackage(context),
            resolve(Intent(Intent.ACTION_VIEW, "https://www.google.com".toUri())),
            resolve(Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)),
            "com.google.android.apps.photos",
        ).distinct()
    }

    companion object {
        const val MAX = 5
        private val KEY = stringPreferencesKey("favourites")

        fun encode(keys: List<String>) = keys.joinToString("\n")
        fun decode(value: String) = value.split("\n").filter { it.isNotBlank() }
    }
}
