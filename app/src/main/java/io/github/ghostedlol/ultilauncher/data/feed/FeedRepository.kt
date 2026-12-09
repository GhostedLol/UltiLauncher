package io.github.ghostedlol.ultilauncher.data.feed

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.ghostedlol.ultilauncher.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/** What the Feed page shows. [items] is newest first; [failed] names sources that didn't load. */
data class FeedState(
    val items: List<FeedItem> = emptyList(),
    val loading: Boolean = false,
    val failed: List<String> = emptyList(),
    val updatedMillis: Long = 0L,
)

/**
 * YouTube channels, subreddits and RSS feeds the user follows. No accounts: YouTube's public
 * channel feeds, Reddit's .rss and plain RSS/Atom. Refreshed on demand (when the Feed page
 * shows and the last load is older than [STALE_MS]), never in the background.
 */
@Singleton
class FeedRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>,
    @ApplicationScope private val scope: CoroutineScope,
) {
    val sources: StateFlow<List<FeedSource>?> = dataStore.data
        .map { FeedSource.decode(it[SOURCES]) }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private val _state = MutableStateFlow(FeedState())
    val state: StateFlow<FeedState> = _state.asStateFlow()
    private val refreshing = Mutex()

    /** Adds what the user typed. Returns an explanation when it isn't something the feed can follow. */
    suspend fun add(input: String): String? {
        val parsed = FeedSource.parse(input) ?: return "Use @channel, a YouTube channel link, r/subreddit or a feed link"
        val source = if (parsed.kind == FeedKind.YouTube && !parsed.value.startsWith("UC")) {
            resolveHandle(parsed.value)?.let { parsed.copy(value = it) } ?: return "Couldn't find ${parsed.value} on YouTube"
        } else parsed
        val current = sources.first { it != null }.orEmpty()
        if (current.any { it.id == source.id }) return "Already in your feed"
        save(current + source)
        scope.launch { refresh(force = true) }
        return null
    }

    suspend fun remove(source: FeedSource) {
        save(sources.first { it != null }.orEmpty().filterNot { it.id == source.id })
        _state.value = _state.value.copy(items = _state.value.items.filterNot { it.sourceId == source.id })
    }

    private suspend fun save(list: List<FeedSource>) {
        dataStore.edit { it[SOURCES] = FeedSource.encode(list) }
    }

    /** Loads every source. Skipped when the last load is recent, unless [force]. */
    suspend fun refresh(force: Boolean = false) {
        if (!force && System.currentTimeMillis() - _state.value.updatedMillis < STALE_MS) return
        if (!refreshing.tryLock()) return
        try {
            val list = sources.first { it != null }.orEmpty()
            if (list.isEmpty()) {
                _state.value = FeedState(updatedMillis = System.currentTimeMillis())
                return
            }
            _state.value = _state.value.copy(loading = true)
            val results = coroutineScope { list.map { s -> async(Dispatchers.IO) { s to load(s) } }.awaitAll() }
            val renamed = results.mapNotNull { (s, feed) ->
                val title = feed?.title?.takeIf { it.isNotBlank() && s.kind != FeedKind.Reddit }
                if (title != null && title != s.label) s.copy(label = title) else null
            }
            if (renamed.isNotEmpty()) {
                val byId = renamed.associateBy { it.id }
                save(list.map { byId[it.id] ?: it })
            }
            val labels = (list.associateBy { it.id } + renamed.associateBy { it.id })
            _state.value = FeedState(
                items = results.flatMap { (s, feed) -> feed?.items.orEmpty().map { it.copy(sourceLabel = labels[s.id]?.label ?: s.label) } }
                    .sortedByDescending { it.publishedMillis }
                    .take(MAX_ITEMS),
                loading = false,
                failed = results.filter { it.second == null }.map { it.first.label },
                updatedMillis = System.currentTimeMillis(),
            )
        } finally {
            refreshing.unlock()
        }
    }

    private suspend fun load(source: FeedSource): ParsedFeed? = withContext(Dispatchers.IO) {
        val url = source.feedUrl() ?: return@withContext null
        runCatching { fetch(url) }.getOrNull()?.let { FeedParser.parse(it, source, PER_SOURCE) }
    }

    private suspend fun resolveHandle(handle: String): String? = withContext(Dispatchers.IO) {
        runCatching { FeedSource.channelIdIn(String(fetch("https://www.youtube.com/$handle"))) }.getOrNull()
    }

    private fun fetch(address: String): ByteArray {
        val connection = URL(address).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 6_000
            connection.readTimeout = 8_000
            connection.instanceFollowRedirects = true
            // Reddit refuses requests without a descriptive agent; nothing about the user is sent.
            connection.setRequestProperty("User-Agent", "android:ultilauncher:1.0 (feed reader)")
            connection.setRequestProperty("Accept-Language", "en")
            if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
            return connection.inputStream.use { input ->
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (out.size() < MAX_BYTES) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                }
                out.toByteArray()
            }
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        val SOURCES = stringPreferencesKey("feed_sources")
        const val STALE_MS = 15 * 60_000L
        const val MAX_ITEMS = 120
        const val PER_SOURCE = 15
        const val MAX_BYTES = 3 * 1024 * 1024
    }
}
