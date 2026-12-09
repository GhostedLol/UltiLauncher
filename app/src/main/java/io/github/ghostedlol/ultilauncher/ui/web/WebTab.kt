package io.github.ghostedlol.ultilauncher.ui.web

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import io.github.ghostedlol.ultilauncher.browser.Urls
import java.util.concurrent.atomic.AtomicInteger

/** How a tab differs from a plain embedded page (mini Claude, web tiles). */
data class WebTabOptions(
    /** A browser tab: popups allowed through [WebTabDelegate], suspendable by the pool, thumbnails kept. */
    val browser: Boolean = false,
    val incognito: Boolean = false,
    val desktop: Boolean = false,
)

/**
 * Hooks for the browser feature. Plain embedded tabs have no delegate. Everything is called on the
 * main thread except [intercept], which WebView calls on a background thread.
 */
interface WebTabDelegate {
    fun onWebViewCreated(tab: WebTab, view: WebView) {}
    fun intercept(tab: WebTab, request: WebResourceRequest): WebResourceResponse? = null
    fun onPageStarted(tab: WebTab, url: String) {}
    fun onPageVisible(tab: WebTab, view: WebView, url: String) {}
    fun onPageFinished(tab: WebTab, view: WebView, url: String) {}

    /** URL or title changed (navigation, SPA route change, title arrived). */
    fun onStateChanged(tab: WebTab) {}

    /** A page asked to open a new window; [userGesture] is false for scripted pop-ups. */
    fun onOpenWindow(tab: WebTab, url: String, userGesture: Boolean) {}
    fun onDownload(tab: WebTab, url: String, userAgent: String?, contentDisposition: String?, mimeType: String?) {}
    fun onThumbnail(tab: WebTab, thumbnail: Bitmap) {}
    fun onDestroyed(tab: WebTab) {}
}

/**
 * One browser tab. The Compose state outlives the WebView: the pool can suspend a background
 * tab (thumbnail and saved state kept, WebView destroyed) and [webView] rebuilds it on next use.
 * The WebView itself outlives the composables that show it, so the page, scroll position and
 * login survive expanding and collapsing a tile.
 */
class WebTab(
    private val context: Context,
    val id: String,
    initialUrl: String,
    private val onFileChooser: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams) -> Boolean,
    val options: WebTabOptions = WebTabOptions(),
    private val delegate: WebTabDelegate? = null,
    private var savedState: Bundle? = null,
) {

    var url by mutableStateOf(initialUrl)
        private set
    var title by mutableStateOf("")
        private set
    var progress by mutableIntStateOf(0)
        private set
    var canGoBack by mutableStateOf(false)
        private set
    var canGoForward by mutableStateOf(false)
        private set
    var desktop by mutableStateOf(options.desktop)
        private set

    /** Last captured look of the page; shown while suspended. */
    var thumbnail by mutableStateOf<Bitmap?>(null)
        private set
    var isSuspended by mutableStateOf(false)
        private set

    /** Requests the ad blocker stopped on the current page. */
    var blockedCount by mutableIntStateOf(0)
        private set

    /** Called on every page finish (used by the mini Claude composer injection). */
    var pageFinishedListener: ((String) -> Unit)? = null

    /** A pop-up the page tried to open and policy blocked; the UI offers to allow it. */
    var blockedPopup by mutableStateOf<String?>(null)

    var findActive by mutableStateOf(false)
        private set
    var findIndex by mutableIntStateOf(0)
        private set
    var findCount by mutableIntStateOf(0)
        private set

    /** Last time the tab was shown; the pool suspends the least recently used first. */
    @Volatile var lastUsed: Long = System.currentTimeMillis()

    /** URL of the page being loaded; readable from WebView's request thread. */
    @Volatile var pageUrl: String? = initialUrl.takeIf { it.isNotBlank() }
        private set

    /** Set by the pool; called after a WebView is created so the pool can enforce its cap. */
    internal var onLive: ((WebTab) -> Unit)? = null

    private var live: WebView? = null
    private val blocked = AtomicInteger(0)
    private val main = Handler(Looper.getMainLooper())

    val isLive: Boolean get() = live != null

    /** The WebView, created (or restored after a suspend) on first access. */
    val webView: WebView
        get() = live ?: createWebView().also {
            live = it
            isSuspended = false
            onLive?.invoke(this)
        }

    fun peekWebView(): WebView? = live

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWebView(): WebView {
        val view = WebView(context)
        // Incognito profiles must be chosen before anything is loaded.
        delegate?.onWebViewCreated(this, view)
        view.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = true
            setSupportMultipleWindows(options.browser)
            if (options.browser) {
                javaScriptCanOpenWindowsAutomatically = true
                setSupportZoom(true)
                builtInZoomControls = true
                displayZoomControls = false
            }
        }
        applyDesktop(view)
        CookieManager.getInstance().setAcceptThirdPartyCookies(view, true)
        view.webViewClient = client()
        view.webChromeClient = chromeClient()
        if (delegate != null) {
            view.setDownloadListener { target, userAgent, disposition, mime, _ ->
                delegate.onDownload(this, target, userAgent, disposition, mime)
            }
        }
        view.setFindListener { active, total, done ->
            findIndex = if (total == 0) 0 else active + 1
            findCount = total
            if (done && total == 0) findIndex = 0
        }
        val state = savedState
        savedState = null
        val restored = state != null && view.restoreState(state) != null
        if (!restored && url.isNotBlank()) view.loadUrl(url)
        return view
    }

    private fun client() = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val uri = request.url
            if (uri.scheme == "http" || uri.scheme == "https") {
                if (request.isForMainFrame) pageUrl = uri.toString()
                return false
            }
            if (uri.scheme == "about" || uri.scheme == "blob" || uri.scheme == "data") return false
            // intent:, market:, mailto:, tel: … belong to other apps.
            runCatching {
                val intent = if (uri.scheme == "intent") Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME) else Intent(Intent.ACTION_VIEW, uri)
                intent.addCategory(Intent.CATEGORY_BROWSABLE).setComponent(null).setSelector(null)
                context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            return true
        }

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
            delegate?.intercept(this@WebTab, request)

        override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
            pageUrl = url
            blocked.set(0)
            blockedCount = 0
            update(view)
            delegate?.onPageStarted(this@WebTab, url)
        }

        override fun onPageCommitVisible(view: WebView, url: String) {
            delegate?.onPageVisible(this@WebTab, view, url)
        }

        override fun onPageFinished(view: WebView, url: String) {
            update(view)
            delegate?.onPageFinished(this@WebTab, view, url)
            pageFinishedListener?.invoke(url)
        }

        override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = update(view)
    }

    private fun chromeClient() = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView, newProgress: Int) {
            this@WebTab.progress = newProgress
        }

        override fun onReceivedTitle(view: WebView, title: String?) {
            this@WebTab.title = title.orEmpty()
            delegate?.onStateChanged(this@WebTab)
        }

        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: FileChooserParams,
        ): Boolean = onFileChooser(filePathCallback, fileChooserParams)

        override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message): Boolean {
            if (delegate == null || !options.browser) return false
            // The new window is a throwaway WebView that only tells us where it wants to go.
            val probe = WebView(context)
            var handled = false
            fun handle(target: String?) {
                if (handled || target.isNullOrBlank() || target == "about:blank") return
                handled = true
                main.post {
                    probe.stopLoading()
                    probe.destroy()
                    delegate.onOpenWindow(this@WebTab, target, isUserGesture)
                }
            }
            probe.webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(v: WebView, request: WebResourceRequest): Boolean {
                    handle(request.url.toString())
                    return true
                }

                override fun onPageStarted(v: WebView, url: String, favicon: Bitmap?) = handle(url)
            }
            (resultMsg.obj as WebView.WebViewTransport).webView = probe
            resultMsg.sendToTarget()
            // A window that never navigates is cleaned up after a while.
            main.postDelayed({ if (!handled) { handled = true; probe.destroy() } }, 5_000)
            return true
        }
    }

    private fun update(view: WebView) {
        url = view.url ?: url
        title = view.title.orEmpty()
        canGoBack = view.canGoBack()
        canGoForward = view.canGoForward()
        delegate?.onStateChanged(this)
    }

    /** Called from the request thread each time the blocker stops a request. */
    fun noteBlocked() {
        val n = blocked.incrementAndGet()
        if (n % 3 == 1 || n < 10) main.post { blockedCount = blocked.get() }
    }

    fun load(target: String) {
        val normalized = normalizeUrl(target)
        url = normalized
        pageUrl = normalized
        val view = live
        if (view != null) {
            view.loadUrl(normalized)
        } else {
            // Not alive (new or suspended): building the WebView loads the URL.
            savedState = null
            webView
        }
    }

    fun back() { peekWebView()?.takeIf { it.canGoBack() }?.goBack() }
    fun forward() { peekWebView()?.takeIf { it.canGoForward() }?.goForward() }
    fun reload() { webView.reload() }
    fun stop() { peekWebView()?.stopLoading() }

    /** Switches between the phone and desktop versions of sites and reloads the page. */
    fun useDesktopSite(on: Boolean) {
        desktop = on
        peekWebView()?.let {
            applyDesktop(it)
            it.reload()
        }
    }

    private fun applyDesktop(view: WebView) {
        if (!options.browser) return
        val s = view.settings
        if (desktop) {
            s.userAgentString = desktopUserAgent(WebSettings.getDefaultUserAgent(context))
        } else {
            s.userAgentString = null
        }
        // Mobile pages honour their viewport tag like Chrome; desktop pages fit the screen width.
        s.useWideViewPort = true
        s.loadWithOverviewMode = true
    }

    fun find(query: String) {
        findActive = true
        if (query.isEmpty()) {
            peekWebView()?.clearMatches()
            findCount = 0
            findIndex = 0
        } else {
            peekWebView()?.findAllAsync(query)
        }
    }

    fun findNext(forward: Boolean) { peekWebView()?.findNext(forward) }

    fun clearFind() {
        findActive = false
        findCount = 0
        findIndex = 0
        peekWebView()?.clearMatches()
    }

    /** Remembers how the page looks so a suspended or background tab can show it. Best effort. */
    fun captureThumbnail() {
        val view = live ?: return
        if (!options.browser || options.incognito || view.width <= 0 || view.height <= 0) return
        runCatching {
            val scale = THUMB_WIDTH.toFloat() / view.width
            val bitmap = Bitmap.createBitmap(THUMB_WIDTH, (view.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.RGB_565)
            val canvas = Canvas(bitmap)
            canvas.scale(scale, scale)
            view.draw(canvas)
            thumbnail = bitmap
            delegate?.onThumbnail(this, bitmap)
        }
    }

    /** Frees the WebView, keeping its history and thumbnail. False if it is on screen or can't be suspended. */
    fun suspend(): Boolean {
        val view = live ?: return false
        if (!options.browser || view.parent != null) return false
        val state = Bundle()
        view.saveState(state)
        savedState = state
        if (url.isBlank()) url = view.url.orEmpty()
        live = null
        view.destroy()
        isSuspended = true
        canGoBack = false
        canGoForward = false
        return true
    }

    fun destroy() {
        val view = live
        live = null
        if (view != null) {
            (view.parent as? ViewGroup)?.removeView(view)
            view.destroy()
        }
        delegate?.onDestroyed(this)
    }

    companion object {
        private const val THUMB_WIDTH = 320

        /** Adds https:// to bare hosts and turns anything that isn't a URL into a Google search. */
        fun normalizeUrl(input: String): String = Urls.normalize(input)

        /** Chrome's desktop user agent derived from the WebView's own, so the Chrome version stays current. */
        fun desktopUserAgent(default: String): String =
            default.replace(Regex("\\(Linux; Android[^)]*\\)"), "(X11; Linux x86_64)")
                .replace(" Mobile Safari", " Safari")
                .replace(" Version/4.0", "")
    }
}

/**
 * Live tabs by id, created on first use with the activity's context. At most [maxLive] WebViews
 * exist at once: when more are alive, the least recently used browser tabs that are not on screen
 * are suspended (see [WebTab.suspend]). Mini Claude and web tiles are never suspended.
 */
class WebTabs(
    private val context: Context,
    private val maxLive: Int = 6,
    private val onFileChooser: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams) -> Boolean,
) {
    private val tabs = LinkedHashMap<String, WebTab>()
    private val main = Handler(Looper.getMainLooper())

    fun get(
        id: String,
        initialUrl: String,
        options: WebTabOptions = WebTabOptions(),
        delegate: WebTabDelegate? = null,
        savedState: Bundle? = null,
    ): WebTab = tabs.getOrPut(id) {
        WebTab(context, id, initialUrl, onFileChooser, options, delegate, savedState).also { tab ->
            tab.onLive = { enforceCapLater(it) }
        }
    }

    fun peek(id: String): WebTab? = tabs[id]

    /** Destroys plain (tile / Claude) tabs not in [ids]. Browser tabs are managed with [retainBrowserOnly]. */
    fun retainOnly(ids: Set<String>) {
        tabs.filter { (id, tab) -> id !in ids && !tab.options.browser }.keys.toList().forEach { tabs.remove(it)?.destroy() }
    }

    /** Destroys browser tabs that were closed. */
    fun retainBrowserOnly(ids: Set<String>) {
        tabs.filter { (id, tab) -> id !in ids && tab.options.browser }.keys.toList().forEach { tabs.remove(it)?.destroy() }
    }

    fun remove(id: String) {
        tabs.remove(id)?.destroy()
    }

    fun liveCount(): Int = tabs.values.count { it.isLive }

    private fun enforceCapLater(keep: WebTab) {
        main.post { enforceCap(keep) }
    }

    /** Suspends least-recently-used background browser tabs until at most [maxLive] WebViews remain. */
    fun enforceCap(keep: WebTab? = null) {
        var live = tabs.values.filter { it.isLive }
        while (live.size > maxLive) {
            val victim = live
                .filter { it !== keep && it.options.browser && it.peekWebView()?.parent == null }
                .minByOrNull { it.lastUsed } ?: return
            if (!victim.suspend()) return
            live = live - victim
        }
    }

    /**
     * Pauses (or resumes) every live WebView and the process-wide JS/layout timers. Called from the
     * activity's pause/resume so pages stop burning CPU and network while the launcher is not in front.
     */
    fun setPaused(paused: Boolean) {
        val views = tabs.values.mapNotNull { it.peekWebView() }
        if (paused) {
            views.forEach { it.onPause() }
            views.firstOrNull()?.pauseTimers()
        } else {
            views.firstOrNull()?.resumeTimers()
            views.filter { it.parent != null }.forEach { it.onResume() }
        }
    }

    fun destroyAll() {
        tabs.values.forEach { it.destroy() }
        tabs.clear()
    }
}

/** Provided by HomeScreen; null in previews and screenshot tests, where tiles show a placeholder. */
val LocalWebTabs = staticCompositionLocalOf<WebTabs?> { null }

/**
 * Shows [tab]'s WebView. The WebView moves into this container (taking it from wherever
 * it was) and is only removed on release if it is still here. A suspended tab is rebuilt here.
 */
@Composable
fun WebTabView(tab: WebTab, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            FrameLayout(ctx).apply {
                val view = tab.webView
                tab.lastUsed = System.currentTimeMillis()
                (view.parent as? ViewGroup)?.removeView(view)
                addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                view.onResume()
            }
        },
        modifier = modifier,
        onRelease = { container ->
            tab.lastUsed = System.currentTimeMillis()
            val view = tab.peekWebView()
            if (view != null && view.parent === container) {
                tab.captureThumbnail()
                container.removeView(view)
                view.onPause() // off screen: stop its media and per-view work
            }
        },
    )
}
