package io.github.ghostedlol.ultilauncher.data.search

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Google's public autocomplete endpoint (no key, no account). Empty list on any failure. */
@Singleton
class WebSuggestions @Inject constructor() {

    suspend fun fetch(query: String): List<String> = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL(
                "https://suggestqueries.google.com/complete/search?client=firefox&ie=utf-8&oe=utf-8" +
                    "&hl=${Locale.getDefault().toLanguageTag()}&q=${Uri.encode(query)}",
            )
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = TIMEOUT_MS
                connection.readTimeout = TIMEOUT_MS
                parse(connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
            } finally {
                connection.disconnect()
            }
        }.getOrDefault(emptyList())
    }

    companion object {
        private const val TIMEOUT_MS = 3_000

        /** Response shape: ["query", ["suggestion 1", "suggestion 2", ...]]. */
        fun parse(json: String): List<String> {
            val list = JSONArray(json).optJSONArray(1) ?: return emptyList()
            return (0 until list.length()).mapNotNull { list.optString(it).takeIf(String::isNotBlank) }
        }
    }
}
