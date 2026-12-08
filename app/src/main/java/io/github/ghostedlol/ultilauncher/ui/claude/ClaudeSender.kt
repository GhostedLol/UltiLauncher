package io.github.ghostedlol.ultilauncher.ui.claude

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import io.github.ghostedlol.ultilauncher.ui.web.WebTab
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Loads a new claude.ai chat, types [send]'s text into the composer and sends it. Falls back
 * to the clipboard when the page is not ready in time, needs a sign-in, or the composer
 * cannot be driven.
 */
class ClaudeSender(private val context: Context, private val scope: CoroutineScope) {
    private var job: Job? = null

    fun send(tab: WebTab, newChatUrl: String, text: String) {
        job?.cancel()
        var pageLoaded = false
        tab.pageFinishedListener = { pageLoaded = true }
        tab.load(newChatUrl)
        job = scope.launch {
            try {
                if (!deliver(tab, text) { pageLoaded }) copyToClipboard(text)
            } finally {
                tab.pageFinishedListener = null
            }
        }
    }

    private suspend fun deliver(tab: WebTab, text: String, pageLoaded: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + TIMEOUT_MS
        while (System.currentTimeMillis() < deadline) {
            delay(POLL_MS)
            if (!pageLoaded()) continue
            when (ClaudeComposer.parseResult(tab.eval(ClaudeComposer.probeScript()))) {
                ClaudeComposer.READY -> {
                    if (ClaudeComposer.parseResult(tab.eval(ClaudeComposer.fillScript(text))) != ClaudeComposer.FILLED) return false
                    delay(SUBMIT_DELAY_MS)
                    val result = ClaudeComposer.parseResult(tab.eval(ClaudeComposer.submitScript()))
                    return result == ClaudeComposer.CLICKED || result == ClaudeComposer.ENTER
                }
                ClaudeComposer.LOGIN -> return false
            }
        }
        return false
    }

    private suspend fun WebTab.eval(script: String): String? = suspendCancellableCoroutine { cont ->
        webView.evaluateJavascript(script) { if (cont.isActive) cont.resume(it) }
    }

    private fun copyToClipboard(text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Claude prompt", text))
        Toast.makeText(context, "Copied — paste it into Claude", Toast.LENGTH_LONG).show()
    }

    private companion object {
        const val TIMEOUT_MS = 8_000L
        const val POLL_MS = 350L
        const val SUBMIT_DELAY_MS = 300L
    }
}
