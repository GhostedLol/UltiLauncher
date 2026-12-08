package io.github.ghostedlol.ultilauncher.ui.web

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * One live browser tab. The WebView outlives the composables that show it, so the page,
 * scroll position and login survive expanding and collapsing a tile.
 */
class WebTab(context: Context, initialUrl: String, private val onFileChooser: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams) -> Boolean) {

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

    /** Called after every page finishes loading (used by mini Claude's send). */
    var pageFinishedListener: ((String) -> Unit)? = null

    @SuppressLint("SetJavaScriptEnabled")
    val webView: WebView = WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.mediaPlaybackRequiresUserGesture = true
        settings.setSupportMultipleWindows(false)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val uri = request.url
                if (uri.scheme == "http" || uri.scheme == "https") return false
                // intent:, market:, mailto:, tel: … belong to other apps.
                runCatching {
                    val intent = if (uri.scheme == "intent") Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME) else Intent(Intent.ACTION_VIEW, uri)
                    intent.addCategory(Intent.CATEGORY_BROWSABLE).setComponent(null).setSelector(null)
                    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                return true
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) = update(view)
            override fun onPageFinished(view: WebView, url: String) {
                update(view)
                pageFinishedListener?.invoke(url)
            }
            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = update(view)
        }
        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                this@WebTab.progress = newProgress
            }

            override fun onReceivedTitle(view: WebView, title: String?) {
                this@WebTab.title = title.orEmpty()
            }

            override fun onShowFileChooser(
                webView: WebView,
                filePathCallback: ValueCallback<Array<Uri>>,
                fileChooserParams: FileChooserParams,
            ): Boolean = onFileChooser(filePathCallback, fileChooserParams)
        }
        loadUrl(initialUrl)
    }

    private fun update(view: WebView) {
        url = view.url ?: url
        title = view.title.orEmpty()
        canGoBack = view.canGoBack()
        canGoForward = view.canGoForward()
    }

    fun load(target: String) {
        val normalized = normalizeUrl(target)
        url = normalized
        webView.loadUrl(normalized)
    }

    fun back() { if (webView.canGoBack()) webView.goBack() }
    fun forward() { if (webView.canGoForward()) webView.goForward() }
    fun reload() = webView.reload()

    fun destroy() {
        (webView.parent as? ViewGroup)?.removeView(webView)
        webView.destroy()
    }

    companion object {
        /** Adds https:// to bare hosts and turns anything that isn't a URL into a Google search. */
        fun normalizeUrl(input: String): String {
            val text = input.trim()
            return when {
                text.startsWith("http://") || text.startsWith("https://") -> text
                !text.contains(' ') && text.contains('.') -> "https://$text"
                else -> "https://www.google.com/search?q=${Uri.encode(text)}"
            }
        }
    }
}

/** Live tabs by id, created on first use with the activity's context. */
class WebTabs(
    private val context: Context,
    private val onFileChooser: (ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams) -> Boolean,
) {
    private val tabs = mutableMapOf<String, WebTab>()

    fun get(id: String, initialUrl: String): WebTab = tabs.getOrPut(id) { WebTab(context, initialUrl, onFileChooser) }

    fun peek(id: String): WebTab? = tabs[id]

    fun retainOnly(ids: Set<String>) {
        (tabs.keys - ids).forEach { tabs.remove(it)?.destroy() }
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
 * it was) and is only removed on release if it is still here.
 */
@Composable
fun WebTabView(tab: WebTab, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            FrameLayout(ctx).apply {
                (tab.webView.parent as? ViewGroup)?.removeView(tab.webView)
                addView(tab.webView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
            }
        },
        modifier = modifier,
        onRelease = { container -> if (tab.webView.parent === container) container.removeView(tab.webView) },
    )
}
