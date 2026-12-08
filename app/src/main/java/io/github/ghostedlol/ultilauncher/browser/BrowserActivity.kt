package io.github.ghostedlol.ultilauncher.browser

import android.app.SearchManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import dagger.hilt.android.AndroidEntryPoint
import io.github.ghostedlol.ultilauncher.MainActivity
import javax.inject.Inject

/**
 * The entry Android sees as "a browser": VIEW + BROWSABLE for http/https (so it can be picked in
 * Settings → Default apps → Browsing app), WEB_SEARCH, and a "Browser" launcher entry.
 *
 * It has no screen. Pages are drawn inside the launcher (so the shell's tab bar and the shared
 * WebView pool apply), so this activity only turns the intent into a browser tab and then brings
 * [MainActivity] forward, which shows it. Routing into MainActivity directly would have meant
 * http(s) filters on the home activity and its `clearTaskOnLaunch` task semantics.
 */
@AndroidEntryPoint
class BrowserActivity : ComponentActivity() {

    @Inject lateinit var browser: BrowserController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handle(intent)
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    private fun handle(intent: Intent) {
        when (intent.action) {
            Intent.ACTION_VIEW -> {
                val url = intent.dataString
                if (url != null && Urls.isWeb(url)) browser.open(url) else browser.show()
            }
            Intent.ACTION_WEB_SEARCH -> {
                val query = intent.getStringExtra(SearchManager.QUERY)
                if (query.isNullOrBlank()) browser.show() else browser.search(query)
            }
            else -> browser.show()
        }
    }
}
