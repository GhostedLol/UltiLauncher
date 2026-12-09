package io.github.ghostedlol.ultilauncher.pc

import android.content.Context
import android.net.ConnectivityManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.apps.AppRepository
import io.github.ghostedlol.ultilauncher.data.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Media controls, Open on PC, mirror, Moonlight and notification mirroring in the PC link view. */
@HiltViewModel
class PcExtrasViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: PcRepository,
    private val settings: SettingsRepository,
    apps: AppRepository,
) : ViewModel() {
    val capabilities: StateFlow<Set<String>> = repository.capabilities

    val mirrorNotifications: StateFlow<Boolean> =
        settings.mirrorNotifications.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val excludedApps: StateFlow<Set<String>> =
        settings.mirrorExcludedApps.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    /** One entry per package, by label, for the exclusion list. */
    val installedApps: StateFlow<List<AppEntry>> = apps.apps
        .map { list -> list.orEmpty().distinctBy { it.packageName }.sortedBy { it.label.lowercase() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages: SharedFlow<String> = _messages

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

    fun media(action: MediaAction) = run({ it.media(action) })

    fun setVolume(level: Int) = run({ it.setVolume(level) })

    fun openUrl(raw: String) {
        val url = PcUrl.extract(raw)
        if (url == null) {
            say("Only http and https links can be opened on the PC")
            return
        }
        run({ it.openUrl(url) }, { say("Opened in the PC's browser") })
    }

    fun startMirror(port: Int?) {
        val ip = phoneAddress()
        if (ip == null) {
            say("Connect the phone to Wi-Fi first")
            return
        }
        say("Starting scrcpy on the PC...")
        run({ it.mirrorStart(ip, port) }, { say("Mirroring on the PC") })
    }

    fun stopMirror() = run({ it.mirrorStop() }, { say("Stopped mirroring") })

    fun setMirrorNotifications(on: Boolean) {
        viewModelScope.launch { settings.setMirrorNotifications(on) }
    }

    fun setExcluded(packageName: String, excluded: Boolean) {
        viewModelScope.launch { settings.setMirrorExcluded(packageName, excluded) }
    }

    private fun phoneAddress(): String? {
        val cm = context.getSystemService(ConnectivityManager::class.java)
        val props = cm.getLinkProperties(cm.activeNetwork) ?: return null
        return PhoneAddress.pick(props.linkAddresses.map { it.address })
    }
}
