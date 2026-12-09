package io.github.ghostedlol.ultilauncher.system

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.net.toUri
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.data.search.VideoProvider
import io.github.ghostedlol.ultilauncher.shell.apps.AppManager
import javax.inject.Inject
import javax.inject.Singleton

/** Starts other apps and links. Every call fails quietly to the next-best target. */
@Singleton
class Opener @Inject constructor(
    @ApplicationContext private val context: Context,
    private val appManager: AppManager,
) {

    private val pm get() = context.packageManager

    /** Opens the app, or its Play Store page when it isn't installed. */
    fun openApp(packageName: String) {
        val launch = pm.getLaunchIntentForPackage(packageName)
        if (launch == null || !start(launch)) openPlayStore(packageName) else appManager.recordLaunch(packageName)
    }

    fun openPlayStore(packageName: String) {
        start(Intent(Intent.ACTION_VIEW, "market://details?id=$packageName".toUri())) ||
            openUrl("https://play.google.com/store/apps/details?id=$packageName")
    }

    fun searchPlayStore(query: String) {
        start(Intent(Intent.ACTION_VIEW, "market://search?q=${Uri.encode(query)}&c=apps".toUri())) ||
            openUrl("https://play.google.com/store/search?q=${Uri.encode(query)}&c=apps")
    }

    fun openUrl(url: String): Boolean = start(Intent(Intent.ACTION_VIEW, url.toUri()))

    fun searchWeb(query: String) = openUrl("https://www.google.com/search?q=${Uri.encode(query)}")

    /** Until in-app chat (phase 5): share the text to the Claude app, else claude.ai. */
    fun askClaude(query: String) {
        val share = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, query)
            .setPackage(Packages.CLAUDE)
        if (share.resolveActivity(pm) == null || !start(share)) {
            openUrl("https://claude.ai/new?q=${Uri.encode(query)}")
        }
    }

    /** Hands the query to the provider's app; falls back to its website. */
    fun searchVideo(provider: VideoProvider, query: String) {
        val q = Uri.encode(query)
        when (provider) {
            VideoProvider.YouTube -> {
                // ReVanced first, then stock YouTube: in-app search, then the results link in that app, then the web.
                val url = provider.searchUrl(q)
                provider.packageNames.any { pkg ->
                    start(Intent(Intent.ACTION_SEARCH).setPackage(pkg).putExtra(SearchManager.QUERY, query)) ||
                        start(Intent(Intent.ACTION_VIEW, url.toUri()).setPackage(pkg))
                } || openUrl(url)
            }
            else -> {
                val url = provider.searchUrl(q)
                start(Intent(Intent.ACTION_VIEW, url.toUri()).setPackage(provider.packageName)) || openUrl(url)
            }
        }
    }

    fun start(intent: Intent): Boolean = try {
        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: ActivityNotFoundException) {
        false
    } catch (_: SecurityException) {
        false
    }
}
