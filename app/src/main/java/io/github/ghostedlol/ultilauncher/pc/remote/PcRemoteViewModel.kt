package io.github.ghostedlol.ultilauncher.pc.remote

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.pc.MouseButton
import io.github.ghostedlol.ultilauncher.pc.PcApp
import io.github.ghostedlol.ultilauncher.pc.PcClient
import io.github.ghostedlol.ultilauncher.pc.PcEntry
import io.github.ghostedlol.ultilauncher.pc.PcFolder
import io.github.ghostedlol.ultilauncher.pc.PcLinkState
import io.github.ghostedlol.ultilauncher.pc.PcRepository
import io.github.ghostedlol.ultilauncher.pc.PcTransfers
import io.github.ghostedlol.ultilauncher.pc.PcUrl
import io.github.ghostedlol.ultilauncher.pc.RemoteKey
import io.github.ghostedlol.ultilauncher.pc.TransferProgress
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import kotlin.math.abs
import kotlin.math.roundToInt

/** Backs the PC remote page: touchpad, keyboard, files, apps, screenshots, notes and links. */
@HiltViewModel
class PcRemoteViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: PcRepository,
    private val transfers: PcTransfers,
) : ViewModel() {

    val link: StateFlow<PcLinkState> = repository.state
    val capabilities: StateFlow<Set<String>> = repository.capabilities

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages

    private val _apps = MutableStateFlow<List<PcApp>?>(null)
    val apps: StateFlow<List<PcApp>?> = _apps.asStateFlow()

    private val _folder = MutableStateFlow<PcFolder?>(null)
    val folder: StateFlow<PcFolder?> = _folder.asStateFlow()

    private val _loading = MutableStateFlow(false)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private val _screenshot = MutableStateFlow<Bitmap?>(null)
    val screenshot: StateFlow<Bitmap?> = _screenshot.asStateFlow()
    private var screenshotJpeg: ByteArray? = null

    private val _progress = MutableStateFlow<TransferProgress?>(null)
    val progress: StateFlow<TransferProgress?> = _progress.asStateFlow()

    private fun say(text: String) {
        _messages.tryEmit(text)
    }

    private fun <T> run(block: (PcClient) -> T, done: (T) -> Unit = {}) {
        val client = repository.client()
        if (client == null) {
            say("Pair a PC first")
            return
        }
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { block(client) } }
                .onSuccess(done)
                .onFailure { say(it.message ?: "Something went wrong") }
        }
    }

    /** Checks the PC now and loads what it can do. Call when the page opens. */
    fun start() {
        repository.setPolling(true)
        viewModelScope.launch {
            repository.refresh()
            repository.loadCapabilities()
        }
    }

    fun stop() {
        repository.setPolling(false)
        stopPump()
        stopLiveScreen()
    }

    fun wake() {
        viewModelScope.launch { say(repository.wake()) }
    }

    // --- Notes, links, clipboard, files ---------------------------------------------------------

    fun sendNote(title: String, text: String, openOnPc: Boolean) {
        if (text.isBlank()) {
            say("Write something first")
            return
        }
        run({ it.sendNote(text.trim(), title.trim(), openOnPc) }, { say("Note saved on the PC") })
    }

    fun sendLink(raw: String) {
        val url = PcUrl.extract(raw)
        if (url == null) {
            say("Only http and https links can be opened on the PC")
            return
        }
        run({ it.openUrl(url) }, { say("Opened on the PC") })
    }

    fun clipboardToPc(text: String?) {
        if (text.isNullOrEmpty()) {
            say("Your clipboard is empty")
            return
        }
        run({ it.setClipboard(text) }, { say("Clipboard sent to the PC") })
    }

    fun clipboardFromPc(onText: (String) -> Unit) {
        run({ it.getClipboard() }, { text -> if (text.isEmpty()) say("The PC clipboard is empty") else onText(text) })
    }

    fun upload(uris: List<Uri>) {
        if (uris.isEmpty()) return
        viewModelScope.launch {
            transfers.upload(uris) { _progress.value = it }
                .onSuccess { say(if (it == 1) "Sent 1 file to the PC" else "Sent $it files to the PC") }
                .onFailure { say(it.message ?: "Upload failed") }
            _progress.value = null
        }
    }

    fun download(entry: PcEntry) {
        viewModelScope.launch {
            transfers.receivePath(entry) { _progress.value = it }
                .onSuccess { say("Saved ${entry.name} to Downloads/UltiLauncher") }
                .onFailure { say(it.message ?: "Download failed") }
            _progress.value = null
        }
    }

    fun browse(path: String?) {
        val client = repository.client() ?: return say("Pair a PC first")
        _loading.value = true
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { client.browse(path) } }
                .onSuccess { _folder.value = it }
                .onFailure { say(it.message ?: "Couldn't open that folder") }
            _loading.value = false
        }
    }

    // --- PC apps ---------------------------------------------------------------------------------

    fun loadApps(force: Boolean = false) {
        if (_apps.value != null && !force) return
        val client = repository.client() ?: return say("Pair a PC first")
        _loading.value = true
        viewModelScope.launch {
            withContext(Dispatchers.IO) { runCatching { client.pcApps() } }
                .onSuccess { _apps.value = it }
                .onFailure { say(it.message ?: "Couldn't list the PC's apps") }
            _loading.value = false
        }
    }

    fun launch(app: PcApp) = run({ it.launchPcApp(app.id) }, { say("Opening ${app.name} on the PC") })

    // --- Touchpad and keyboard -------------------------------------------------------------------

    private val lock = Any()
    private var pendingX = 0f
    private var pendingY = 0f
    private var pendingScroll = 0f
    private var pump: Job? = null

    /** Finger movement in px; sent in small batches so the PC isn't flooded. */
    fun move(dx: Float, dy: Float) {
        synchronized(lock) {
            pendingX += dx * POINTER_SPEED
            pendingY += dy * POINTER_SPEED
        }
        ensurePump()
    }

    /** Two-finger drag in px: finger down scrolls up, as on a laptop touchpad. */
    fun scrollBy(dy: Float) {
        synchronized(lock) { pendingScroll += dy }
        ensurePump()
    }

    private fun ensurePump() {
        if (pump?.isActive == true) return
        val client = repository.client() ?: return
        pump = viewModelScope.launch(Dispatchers.IO) {
            var idle = 0
            while (isActive && idle < 150) {
                val (dx, dy, wheel) = synchronized(lock) {
                    val x = pendingX.roundToInt()
                    val y = pendingY.roundToInt()
                    pendingX -= x
                    pendingY -= y
                    val notches = (pendingScroll / SCROLL_PX_PER_NOTCH).toInt()
                    pendingScroll -= notches * SCROLL_PX_PER_NOTCH
                    Triple(x, y, notches * 120)
                }
                if (dx == 0 && dy == 0 && wheel == 0) {
                    idle++
                    delay(PUMP_MS)
                    continue
                }
                idle = 0
                runCatching {
                    if (dx != 0 || dy != 0) client.mouseMove(dx, dy)
                    if (wheel != 0) client.scroll(wheel)
                }.onFailure {
                    say(it.message ?: "The PC didn't answer")
                    synchronized(lock) { pendingX = 0f; pendingY = 0f; pendingScroll = 0f }
                    delay(1_000)
                }
                delay(PUMP_MS)
            }
        }
    }

    private fun stopPump() {
        pump?.cancel()
        pump = null
    }

    fun click(button: MouseButton, double: Boolean = false) = run({ it.mouseClick(button, double) })

    fun key(key: RemoteKey) = run({ it.pressKey(key) })

    fun type(text: String) {
        if (text.isEmpty()) return
        run({ it.typeText(text) })
    }

    // --- Screenshots -----------------------------------------------------------------------------

    private var live: Job? = null

    fun takeScreenshot() {
        val client = repository.client() ?: return say("Pair a PC first")
        _loading.value = true
        viewModelScope.launch {
            grab(client)
            _loading.value = false
        }
    }

    private suspend fun grab(client: PcClient): Boolean = withContext(Dispatchers.IO) {
        val width = context.resources.displayMetrics.let { maxOf(it.widthPixels, it.heightPixels) }.coerceIn(960, 2560)
        runCatching { client.screenshot(width) }
            .mapCatching { bytes -> bytes to (BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: error("Unreadable picture")) }
            .onSuccess { (bytes, bitmap) ->
                screenshotJpeg = bytes
                _screenshot.value = bitmap
            }
            .onFailure { say(it.message ?: "No screenshot") }
            .isSuccess
    }

    /** Refreshes the screenshot every few seconds while on; stops on the first failure. */
    fun setLiveScreen(on: Boolean) {
        if (!on) return stopLiveScreen()
        val client = repository.client() ?: return say("Pair a PC first")
        if (live?.isActive == true) return
        live = viewModelScope.launch {
            while (isActive && grab(client)) delay(LIVE_SCREEN_MS)
        }
    }

    val liveScreen: Boolean get() = live?.isActive == true

    private fun stopLiveScreen() {
        live?.cancel()
        live = null
    }

    fun saveScreenshot() {
        val bytes = screenshotJpeg ?: return say("Take a screenshot first")
        viewModelScope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val resolver = context.contentResolver
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, "PC screenshot ${System.currentTimeMillis()}.jpg")
                        put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/UltiLauncher")
                    }
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("Can't save to Pictures")
                    resolver.openOutputStream(uri)?.use { it.write(bytes) } ?: error("Can't save to Pictures")
                }.isSuccess
            }
            say(if (saved) "Saved to Pictures/UltiLauncher" else "Couldn't save the screenshot")
        }
    }

    override fun onCleared() {
        stop()
    }

    companion object {
        const val POINTER_SPEED = 1.4f
        const val SCROLL_PX_PER_NOTCH = 36f
        const val PUMP_MS = 8L
        const val LIVE_SCREEN_MS = 2_500L

        /** True when a drag of ([dx], [dy]) px is still a tap. */
        fun isTap(dx: Float, dy: Float, slop: Float) = abs(dx) < slop && abs(dy) < slop
    }
}
