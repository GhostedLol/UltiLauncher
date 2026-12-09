package io.github.ghostedlol.ultilauncher.data.settings

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Layout and settings to a JSON file and back: theme, tiles on every surface, favourites, hidden
 * apps, categories, gestures, browser and Claude model choices. Secrets never go in it (API keys,
 * passwords, authenticator codes and sign-ins live in separate encrypted files), nor does
 * short-lived state such as which apps are open.
 */
object BackupCodec {
    const val FORMAT = "ultilauncher-backup"
    const val VERSION = 1

    /** Keys that are device state or need fresh consent, not preferences. */
    val excluded = setOf(
        "shell_open_apps",
        "shell_usage_prompted",
        "browser_lists_updated",
        "claude_notification_summary_consent",
        "onboarded",
    )

    /** One stored value with its type, so a restore writes the same kind of key back. */
    data class Entry(val key: String, val type: String, val value: Any)

    fun encode(entries: List<Entry>, appVersion: String): String {
        val values = JSONObject()
        entries.filter { it.key !in excluded }.sortedBy { it.key }.forEach { e ->
            val v: Any = if (e.value is Set<*>) JSONArray((e.value as Set<*>).map { it.toString() }.sorted()) else e.value
            values.put(e.key, JSONObject().put("type", e.type).put("value", v))
        }
        return JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("app", appVersion)
            .put("values", values)
            .toString(2)
    }

    /** Entries in [json]; throws [IllegalArgumentException] when it isn't a launcher backup. */
    fun decode(json: String): List<Entry> {
        val root = runCatching { JSONObject(json) }.getOrNull()
        require(root != null && root.optString("format") == FORMAT) { "This isn't an UltiLauncher backup file" }
        require(root.optInt("version") <= VERSION) { "This backup is from a newer UltiLauncher. Update first." }
        val values = root.optJSONObject("values") ?: return emptyList()
        return values.keys().asSequence().mapNotNull { key ->
            if (key in excluded) return@mapNotNull null
            val obj = values.optJSONObject(key) ?: return@mapNotNull null
            val type = obj.optString("type")
            val value: Any = when (type) {
                "string" -> obj.optString("value")
                "boolean" -> obj.optBoolean("value")
                "int" -> obj.optInt("value")
                "long" -> obj.optLong("value")
                "float" -> obj.optDouble("value").toFloat()
                "double" -> obj.optDouble("value")
                "set" -> obj.optJSONArray("value")?.let { arr -> (0 until arr.length()).map { arr.getString(it) }.toSet() } ?: emptySet<String>()
                else -> return@mapNotNull null
            }
            Entry(key, type, value)
        }.toList()
    }

    fun typeOf(value: Any): String? = when (value) {
        is String -> "string"
        is Boolean -> "boolean"
        is Int -> "int"
        is Long -> "long"
        is Float -> "float"
        is Double -> "double"
        is Set<*> -> "set"
        else -> null
    }
}

@Singleton
class BackupRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val dataStore: DataStore<Preferences>,
) {
    /** Writes the backup to [uri] (from the system "create document" picker). */
    suspend fun export(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val prefs = dataStore.data.first().asMap()
            val entries = prefs.mapNotNull { (k, v) -> BackupCodec.typeOf(v)?.let { BackupCodec.Entry(k.name, it, v) } }
            val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
            val json = BackupCodec.encode(entries, version)
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray()) }
                ?: error("Couldn't write the file")
            entries.count { it.key !in BackupCodec.excluded }
        }
    }

    /** Replaces settings with the ones in [uri]. Excluded keys on this phone are kept. */
    suspend fun import(uri: Uri): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().decodeToString() }
                ?: error("Couldn't read the file")
            val entries = BackupCodec.decode(text)
            require(entries.isNotEmpty()) { "The backup is empty" }
            dataStore.edit { prefs ->
                prefs.asMap().keys.filter { it.name !in BackupCodec.excluded }.forEach { prefs.remove(it) }
                entries.forEach { prefs.put(it) }
            }
            entries.size
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun MutablePreferences.put(e: BackupCodec.Entry) {
        when (e.type) {
            "string" -> this[stringPreferencesKey(e.key)] = e.value as String
            "boolean" -> this[booleanPreferencesKey(e.key)] = e.value as Boolean
            "int" -> this[intPreferencesKey(e.key)] = e.value as Int
            "long" -> this[longPreferencesKey(e.key)] = e.value as Long
            "float" -> this[floatPreferencesKey(e.key)] = e.value as Float
            "double" -> this[doublePreferencesKey(e.key)] = e.value as Double
            "set" -> this[stringSetPreferencesKey(e.key)] = e.value as Set<String>
        }
    }
}
