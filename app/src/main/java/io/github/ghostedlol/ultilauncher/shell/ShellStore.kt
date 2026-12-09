package io.github.ghostedlol.ultilauncher.shell

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.ghostedlol.ultilauncher.shell.apps.OpenApp
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

/** Shell state in the shared settings DataStore: tab order, open apps and the bar switches. */
@Singleton
class ShellStore @Inject constructor(private val dataStore: DataStore<Preferences>) {

    val order: Flow<List<String>> = dataStore.data.map { ShellCodec.decodeOrder(it[ORDER]) }

    suspend fun setOrder(ids: List<String>) {
        dataStore.edit { it[ORDER] = ShellCodec.encodeOrder(ids) }
    }

    suspend fun openApps(): List<OpenApp> = ShellCodec.decodeApps(dataStore.data.first()[OPEN_APPS])

    suspend fun setOpenApps(apps: List<OpenApp>) {
        dataStore.edit { it[OPEN_APPS] = ShellCodec.encodeApps(apps) }
    }

    /** False after "Safe mode": the launcher stops hiding the system bar and draws no tab bar. */
    val barEnabled: Flow<Boolean> = dataStore.data.map { it[BAR_ENABLED] ?: true }

    suspend fun setBarEnabled(enabled: Boolean) {
        dataStore.edit { it[BAR_ENABLED] = enabled }
    }

    /** Hide Android's own shade, recents and navigation bar (needs Shizuku). Off until the user turns it on. */
    val hideSystemUi: Flow<Boolean> = dataStore.data.map { it[HIDE_SYSTEM_UI] ?: false }

    suspend fun setHideSystemUi(hide: Boolean) {
        dataStore.edit { it[HIDE_SYSTEM_UI] = hide }
    }

    /** True once the usage-access explanation has been shown (answered or dismissed). */
    val usagePrompted: Flow<Boolean> = dataStore.data.map { it[USAGE_PROMPTED] ?: false }

    suspend fun setUsagePrompted() {
        dataStore.edit { it[USAGE_PROMPTED] = true }
    }

    /** Package name to when it was last in front, for the drawer's Recent card. */
    suspend fun recentApps(): Map<String, Long> = decodeRecent(dataStore.data.first()[RECENT_APPS])

    suspend fun setRecentApps(recent: Map<String, Long>) {
        dataStore.edit { it[RECENT_APPS] = org.json.JSONObject(recent.mapValues { (_, v) -> v }).toString() }
    }

    private fun decodeRecent(json: String?): Map<String, Long> = runCatching {
        val obj = org.json.JSONObject(json ?: return emptyMap())
        obj.keys().asSequence().associateWith { obj.optLong(it) }
    }.getOrDefault(emptyMap())

    private companion object {
        val RECENT_APPS = stringPreferencesKey("shell_recent_apps")
        val ORDER = stringPreferencesKey("shell_tab_order")
        val OPEN_APPS = stringPreferencesKey("shell_open_apps")
        val BAR_ENABLED = booleanPreferencesKey("shell_bar_enabled")
        val HIDE_SYSTEM_UI = booleanPreferencesKey("shell_hide_system_ui")
        val USAGE_PROMPTED = booleanPreferencesKey("shell_usage_prompted")
    }
}
