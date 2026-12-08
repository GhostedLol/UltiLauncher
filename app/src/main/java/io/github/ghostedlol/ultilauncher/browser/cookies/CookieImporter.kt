package io.github.ghostedlol.ultilauncher.browser.cookies

import android.webkit.CookieManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** Writes imported cookies into the WebView cookie jar shared by every launcher web view. */
@Singleton
class CookieImporter @Inject constructor() {

    data class Result(val imported: Int, val expired: Int, val rejected: Int)

    /** Must be called from any thread; hops to main because CookieManager callbacks need a Looper. */
    suspend fun import(cookies: List<CookieRecord>, nowSeconds: Long = System.currentTimeMillis() / 1000): Result =
        withContext(Dispatchers.Main) {
            val manager = CookieManager.getInstance()
            manager.setAcceptCookie(true)
            var imported = 0
            var expired = 0
            var rejected = 0
            for (c in cookies) {
                if (CookieSetString.isExpired(c, nowSeconds)) {
                    expired++
                    continue
                }
                val ok = suspendCancellableCoroutine<Boolean> { cont ->
                    manager.setCookie(CookieSetString.url(c), CookieSetString.build(c)) { cont.resume(it) }
                }
                if (ok) imported++ else rejected++
            }
            manager.flush()
            Result(imported, expired, rejected)
        }
}
