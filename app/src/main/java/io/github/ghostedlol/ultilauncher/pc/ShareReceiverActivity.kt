package io.github.ghostedlol.ultilauncher.pc

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.core.content.IntentCompat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.clickable
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import dagger.hilt.android.AndroidEntryPoint
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherColors
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherFonts
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherShapes
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherThemeChoice
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.UltiLauncherTheme
import io.github.ghostedlol.ultilauncher.ui.theme.ui
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Android share target: "Share > UltiLauncher PC" sends files to the paired PC's
 * Downloads\UltiLauncher folder, and shared text to its clipboard. Translucent: a small
 * card over whatever app you shared from.
 *
 * The transfer runs while this card is open; leaving it cancels the current upload.
 */
@AndroidEntryPoint
class ShareReceiverActivity : ComponentActivity() {

    @Inject lateinit var fonts: LauncherFonts

    @Inject lateinit var repository: PcRepository

    @Inject lateinit var transfers: PcTransfers

    private var message by mutableStateOf("Preparing...")
    private var fraction by mutableStateOf<Float?>(null)
    private var done by mutableStateOf(false)

    /** A shared link waiting for the user to choose: open it on the PC, or copy it to the PC clipboard. */
    private var urlChoice by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            UltiLauncherTheme(theme = LauncherThemeChoice.Default, sans = fonts.sans, serif = fonts.serif) {
                Box(
                    Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.4f)).clickable(enabled = done) { finish() },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        Modifier
                            .padding(24.dp)
                            .widthIn(max = 360.dp)
                            .fillMaxWidth()
                            .clip(LauncherShapes.Tile)
                            .background(LauncherColors.Tile)
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Send to PC", style = LauncherTheme.type.ui(16.sp, weight = FontWeight.SemiBold))
                        Text(message, style = LauncherTheme.type.ui(13.sp, LauncherColors.TextMuted), maxLines = 3, overflow = TextOverflow.Ellipsis)
                        urlChoice?.let { url ->
                            Text(
                                "Open on PC",
                                style = LauncherTheme.type.ui(14.sp, LauncherColors.Accent, FontWeight.SemiBold),
                                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { chooseUrl(url, open = true) }.padding(vertical = 10.dp),
                            )
                            Text(
                                "Copy to PC clipboard",
                                style = LauncherTheme.type.ui(14.sp, LauncherColors.IconLight),
                                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { chooseUrl(url, open = false) }.padding(vertical = 10.dp),
                            )
                        }
                        fraction?.let {
                            LinearProgressIndicator(
                                progress = { it },
                                modifier = Modifier.fillMaxWidth().height(3.dp),
                                color = LauncherColors.Accent,
                                trackColor = LauncherColors.Divider,
                            )
                        }
                    }
                }
            }
        }
        lifecycleScope.launch { handle(intent) }
    }

    private suspend fun handle(intent: Intent) {
        if (repository.awaitPairing() == null) {
            message = "No PC paired yet. Open UltiLauncher, PC link, Pair PC."
            return finishLater(3500)
        }
        val uris = streams(intent)
        val text = intent.getStringExtra(Intent.EXTRA_TEXT)
        when {
            uris.isNotEmpty() -> {
                transfers.upload(uris) { p ->
                    message = if (p.count > 1) "${p.name} (${p.index + 1} of ${p.count})" else p.name
                    fraction = if (p.total > 0) (p.sent.toFloat() / p.total).coerceIn(0f, 1f) else null
                }.onSuccess { message = if (it == 1) "Sent 1 file" else "Sent $it files" }
                    .onFailure { message = it.message ?: "Couldn't send" }
            }
            !text.isNullOrEmpty() && PcUrl.extract(text) != null -> {
                val url = PcUrl.extract(text)!!
                message = url
                if (Capability.OPEN_URL in repository.loadCapabilities()) {
                    urlChoice = url
                    return // finishes after the user picks
                }
                sendClipboard(url)
            }
            !text.isNullOrEmpty() -> {
                message = "Sending text to the PC clipboard..."
                transfers.sendText(text)
                    .onSuccess { message = "Copied to the PC clipboard" }
                    .onFailure { message = it.message ?: "Couldn't send" }
            }
            else -> message = "Nothing to send"
        }
        fraction = null
        finishLater(1800)
    }

    private fun chooseUrl(url: String, open: Boolean) {
        urlChoice = null
        lifecycleScope.launch {
            if (open) {
                message = "Opening on the PC..."
                val client = repository.client()
                val result = withContext(Dispatchers.IO) { runCatching { client?.openUrl(url) ?: error("No PC paired") } }
                message = result.fold({ "Opened in the PC's browser" }, { it.message ?: "Couldn't open it on the PC" })
            } else {
                sendClipboard(url)
            }
            finishLater(1800)
        }
    }

    private suspend fun sendClipboard(text: String) {
        message = "Sending text to the PC clipboard..."
        transfers.sendText(text)
            .onSuccess { message = "Copied to the PC clipboard" }
            .onFailure { message = it.message ?: "Couldn't send" }
    }

    private suspend fun finishLater(ms: Long) {
        done = true
        delay(ms)
        finish()
    }

    private fun streams(intent: Intent): List<Uri> = when (intent.action) {
        Intent.ACTION_SEND -> listOfNotNull(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java).orEmpty()
        else -> emptyList()
    }
}
