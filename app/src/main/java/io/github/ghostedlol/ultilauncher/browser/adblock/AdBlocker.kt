package io.github.ghostedlol.ultilauncher.browser.adblock

import android.content.Context
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.browser.BrowserSettings
import io.github.ghostedlol.ultilauncher.browser.Urls
import io.github.ghostedlol.ultilauncher.di.ApplicationScope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

/** Where the filter lists stand, for the settings screen. */
sealed interface AdBlockStatus {
    data object Off : AdBlockStatus
    data object Loading : AdBlockStatus
    data class Ready(val networkRules: Int, val cosmeticRules: Int, val updated: Long) : AdBlockStatus
    data class Failed(val message: String) : AdBlockStatus
}

/** Builds the script that hides elements. Selectors are validated by the browser, not by us. */
object CosmeticScript {
    /**
     * Uses a constructed stylesheet (not subject to a page's style CSP) when available. Chunks of
     * selectors are inserted at once; if the browser rejects a chunk because one selector is invalid,
     * they are retried one by one so a single bad rule can't disable the rest.
     */
    fun build(selectors: List<String>): String {
        val json = JSONArray(selectors).toString()
        return """
            (function(){
              if(!document.documentElement||window.__ultiCosmetic)return;
              window.__ultiCosmetic=true;
              var s=$json,sh;
              try{sh=new CSSStyleSheet();document.adoptedStyleSheets=[].concat(Array.prototype.slice.call(document.adoptedStyleSheets||[]),[sh]);}
              catch(e){var el=document.createElement('style');(document.head||document.documentElement).appendChild(el);sh=el.sheet;}
              function add(sel){try{sh.insertRule(sel+'{display:none!important}',sh.cssRules.length);return true;}catch(e){return false;}}
              for(var i=0;i<s.length;i+=25){var c=s.slice(i,i+25);if(!add(c.join(',')))c.forEach(add);}
            })();
        """.trimIndent()
    }
}

/**
 * The launcher's ad blocker. Network rules are matched in `shouldInterceptRequest`; element hiding is
 * injected as CSS after the page commits. Lists (EasyList and EasyPrivacy) are downloaded when the
 * blocker is first needed and re-downloaded when older than [MAX_AGE_MS]; there is no background
 * job, the check runs when the browser is used (no WorkManager dependency, no wake-ups).
 */
@Singleton
class AdBlocker @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: BrowserSettings,
    @ApplicationScope private val scope: CoroutineScope,
) {
    @Volatile private var engine: FilterEngine? = null
    private val lock = Mutex()
    private val _status = MutableStateFlow<AdBlockStatus>(AdBlockStatus.Off)
    val status: StateFlow<AdBlockStatus> = _status.asStateFlow()

    private val dir get() = File(context.filesDir, "adblock")

    @Volatile private var started = false

    /** Safe to call often: loads and refreshes lists once per process, reacts to the toggle. */
    fun start() {
        if (started) return
        started = true
        scope.launch {
            settings.prefs.map { it.adBlock }.distinctUntilChanged().collect { on ->
                if (on) refresh(force = false) else {
                    engine = null
                    _status.value = AdBlockStatus.Off
                }
            }
        }
    }

    fun updateNow() {
        scope.launch { if (settings.prefs.value.adBlock) refresh(force = true) }
    }

    private suspend fun refresh(force: Boolean) = lock.withLock {
        withContext(Dispatchers.IO) {
            _status.value = AdBlockStatus.Loading
            dir.mkdirs()
            val files = LISTS.map { File(dir, it.file) }
            var updated = settings.prefs.value.listsUpdated
            val stale = force || files.any { !it.exists() } || System.currentTimeMillis() - updated > MAX_AGE_MS
            var error: String? = null
            if (stale) {
                var ok = 0
                LISTS.forEach { list ->
                    runCatching { download(list.url, File(dir, list.file)) }
                        .onSuccess { ok++ }
                        .onFailure { error = it.message ?: it.javaClass.simpleName }
                }
                if (ok > 0) {
                    updated = System.currentTimeMillis()
                    settings.setListsUpdated(updated)
                }
            }
            val present = files.filter { it.exists() && it.length() > 0 }
            if (present.isEmpty()) {
                _status.value = AdBlockStatus.Failed(error ?: "No filter lists yet")
                return@withContext
            }
            val parsed = present.map { file -> file.bufferedReader().useLines { FilterParser.parse(it) } }
            if (!settings.prefs.value.adBlock) {
                _status.value = AdBlockStatus.Off
                return@withContext
            }
            val built = FilterEngine.fromParsed(parsed)
            engine = built
            _status.value = AdBlockStatus.Ready(built.networkRuleCount, built.cosmeticRuleCount, updated)
        }
    }

    private fun download(url: String, target: File) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.setRequestProperty("User-Agent", "UltiLauncher-Browser")
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode} from ${URL(url).host}" }
            val tmp = File(target.parentFile, target.name + ".tmp")
            tmp.outputStream().use { out ->
                connection.inputStream.use { input ->
                    val buffer = ByteArray(16 * 1024)
                    var total = 0L
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        check(total <= MAX_LIST_BYTES) { "List too large" }
                        out.write(buffer, 0, n)
                    }
                }
            }
            check(tmp.length() > 1000) { "List is empty" }
            check(tmp.renameTo(target) || (target.delete() && tmp.renameTo(target))) { "Could not save list" }
        } finally {
            connection.disconnect()
        }
    }

    /**
     * Returns an empty response for blocked subresources, null to let the request through.
     * Top-level navigations are never blocked. Runs on a WebView thread.
     */
    fun intercept(pageUrl: String?, request: WebResourceRequest, onBlocked: () -> Unit = {}): WebResourceResponse? {
        val e = engine ?: return null
        if (request.isForMainFrame) return null
        val url = request.url.toString()
        if (!Urls.isWeb(url)) return null
        val type = ResourceType.guess(url, request.requestHeaders?.get("Accept"), mainFrame = false)
        val blocked = runCatching { e.shouldBlock(FilterRequest.of(url, pageUrl, type)) }.getOrDefault(false)
        if (!blocked) return null
        onBlocked()
        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
    }

    /** Script that hides ad elements on [pageUrl], or null when blocking is off or nothing applies. */
    fun cosmeticScript(pageUrl: String): String? {
        val e = engine ?: return null
        val host = Urls.host(pageUrl) ?: return null
        val selectors = e.cosmetic.selectorsFor(host)
        return if (selectors.isEmpty()) null else CosmeticScript.build(selectors)
    }

    private class ListSource(val file: String, val url: String)

    private companion object {
        val LISTS = listOf(
            ListSource("easylist.txt", "https://easylist.to/easylist/easylist.txt"),
            ListSource("easyprivacy.txt", "https://easylist.to/easylist/easyprivacy.txt"),
        )
        const val MAX_AGE_MS = 4L * 24 * 60 * 60 * 1000
        const val MAX_LIST_BYTES = 30L * 1024 * 1024
    }
}
