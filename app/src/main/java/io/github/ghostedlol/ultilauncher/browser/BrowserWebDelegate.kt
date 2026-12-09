package io.github.ghostedlol.ultilauncher.browser

import android.app.DownloadManager
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.URLUtil
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.widget.Toast
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.browser.adblock.AdBlocker
import io.github.ghostedlol.ultilauncher.ui.web.WebTab
import io.github.ghostedlol.ultilauncher.ui.web.WebTabDelegate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Incognito tabs use a separate WebView profile (own cookies, storage and cache) where the
 * system WebView supports it (`MULTI_PROFILE`, WebView 110+). Without it there is no isolation:
 * incognito then only means "not saved to history or the tab list, and no cache". Cookies are
 * shared with normal tabs on such devices, and the UI says so.
 */
object IncognitoProfile {
    private const val NAME = "ulti_incognito"

    fun isolated(): Boolean = runCatching { WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE) }.getOrDefault(false)

    /** Must run before the WebView loads anything. */
    fun apply(view: WebView) {
        if (!isolated()) return
        runCatching { WebViewCompat.setProfile(view, NAME) }
    }

    /** Drops the profile's cookies and storage once no incognito WebView is left. */
    fun deleteWhenUnused() {
        if (!isolated()) return
        runCatching { ProfileStore.getInstance().deleteProfile(NAME) }
    }
}

/** Browser behaviour for pool tabs: ad blocking, history, pop-up policy, downloads, incognito. */
@Singleton
class BrowserWebDelegate @Inject constructor(
    @ApplicationContext private val context: Context,
    private val controller: BrowserController,
    private val adBlocker: AdBlocker,
) : WebTabDelegate {

    private val prefs get() = controller.settings.prefs.value

    override fun onWebViewCreated(tab: WebTab, view: WebView) {
        adBlocker.start()
        if (tab.options.incognito) {
            IncognitoProfile.apply(view)
            view.settings.cacheMode = WebSettings.LOAD_NO_CACHE
        }
    }

    override fun intercept(tab: WebTab, request: WebResourceRequest): WebResourceResponse? {
        if (!prefs.adBlock) return null
        return adBlocker.intercept(tab.pageUrl, request, onBlocked = tab::noteBlocked)
    }

    override fun onPageVisible(tab: WebTab, view: WebView, url: String) = hideAds(view, url)

    override fun onPageFinished(tab: WebTab, view: WebView, url: String) {
        hideAds(view, url)
        if (!tab.options.incognito) controller.recordVisit(url, tab.title)
    }

    private fun hideAds(view: WebView, url: String) {
        if (!prefs.adBlock || !Urls.isWeb(url)) return
        adBlocker.cosmeticScript(url)?.let { view.evaluateJavascript(it, null) }
    }

    override fun onStateChanged(tab: WebTab) {
        controller.updateTab(tab.id, tab.url, tab.title)
    }

    override fun onOpenWindow(tab: WebTab, url: String, userGesture: Boolean) {
        if (prefs.blockPopups && !userGesture) {
            tab.blockedPopup = url
        } else {
            controller.open(url, incognito = tab.options.incognito)
        }
    }

    override fun onThumbnail(tab: WebTab, thumbnail: Bitmap) = controller.setThumbnail(tab.id, thumbnail)

    override fun onDestroyed(tab: WebTab) {
        if (tab.options.incognito && controller.incognitoCount() == 0) IncognitoProfile.deleteWhenUnused()
    }

    override fun onDownload(tab: WebTab, url: String, userAgent: String?, contentDisposition: String?, mimeType: String?) {
        Downloads.enqueue(context, url, userAgent, contentDisposition, mimeType)
    }
}

/**
 * Downloads go through the system DownloadManager, which shows its own progress notification
 * (that does not need the POST_NOTIFICATIONS permission) and saves to the Downloads folder.
 */
object Downloads {
    /** Only http(s) can be downloaded; blob: and data: URLs belong to the page that made them. */
    fun enqueue(context: Context, url: String, userAgent: String?, contentDisposition: String?, mimeType: String?): Boolean {
        if (!Urls.isWeb(url)) {
            Toast.makeText(context, "This download can't be saved from here", Toast.LENGTH_SHORT).show()
            return false
        }
        val name = URLUtil.guessFileName(url, contentDisposition, mimeType)
        return runCatching {
            val request = DownloadManager.Request(Uri.parse(url))
                .setTitle(name)
                .setMimeType(mimeType?.takeIf { it.isNotBlank() })
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
            userAgent?.let { request.addRequestHeader("User-Agent", it) }
            CookieManager.getInstance().getCookie(url)?.let { request.addRequestHeader("Cookie", it) }
            (context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(request)
            Toast.makeText(context, "Downloading $name", Toast.LENGTH_SHORT).show()
            true
        }.getOrElse {
            Toast.makeText(context, "Couldn't start the download", Toast.LENGTH_SHORT).show()
            false
        }
    }
}
