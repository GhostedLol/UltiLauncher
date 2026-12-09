package io.github.ghostedlol.ultilauncher.pc

import android.content.Context
import android.net.ConnectivityManager
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.data.secrets.SecretKeys
import io.github.ghostedlol.ultilauncher.data.secrets.SecretStore
import io.github.ghostedlol.ultilauncher.di.ApplicationScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.InetAddress
import javax.inject.Inject
import javax.inject.Singleton

/** The one paired PC: pairing storage, live status (polled only while asked to) and Wake-on-LAN. */
@Singleton
class PcRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val secrets: SecretStore,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val _pairing = MutableStateFlow<PcPairing?>(null)
    val pairing: StateFlow<PcPairing?> = _pairing.asStateFlow()

    private val _state = MutableStateFlow<PcLinkState>(PcLinkState.NotPaired)
    val state: StateFlow<PcLinkState> = _state.asStateFlow()

    private val _capabilities = MutableStateFlow<Set<String>>(emptySet())

    /** What the companion said it can do (empty until the PC has answered). */
    val capabilities: StateFlow<Set<String>> = _capabilities.asStateFlow()

    private val polling = MutableStateFlow(false)

    @Volatile private var client: PcClient? = null
    private val loaded = CompletableDeferred<Unit>()

    /** The stored pairing, waiting for the first load from the SecretStore. */
    suspend fun awaitPairing(): PcPairing? {
        loaded.await()
        return _pairing.value
    }

    init {
        scope.launch {
            val stored = secrets.get(SecretKeys.PC_PAIRING)?.let(PcPairing::fromJson)
            setPairing(stored)
            loaded.complete(Unit)
            startPollLoop()
        }
    }

    private fun setPairing(p: PcPairing?) {
        client = p?.let(::PcClient)
        _pairing.value = p
        _capabilities.value = emptySet()
        _state.value = if (p == null) PcLinkState.NotPaired else PcLinkState.Checking(p.name)
    }

    /** Poll status while true (call with the home screen's resumed state). */
    fun setPolling(on: Boolean) {
        polling.value = on
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun startPollLoop() {
        scope.launch {
            combine(polling, _pairing) { on, p -> on && p != null }.collectLatest { active ->
                while (active) {
                    refresh()
                    // Back off while the PC is unreachable (asleep or off): no point asking every 10 s.
                    delay(if (_state.value is PcLinkState.Offline) OFFLINE_POLL_MS else POLL_MS)
                }
            }
        }
    }

    /** One status + ping round trip, now. */
    suspend fun refresh() {
        val p = _pairing.value ?: return
        val c = client ?: return
        withContext(Dispatchers.IO) {
            try {
                val status = c.status()
                val ping = c.ping()
                runCatching { c.capabilities() }.onSuccess { if (_pairing.value == p) _capabilities.value = it }
                if (_pairing.value == p) _state.value = PcLinkState.Online(p.name, ping, status)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                val unauthorized = (e as? PcException)?.unauthorized == true
                if (_pairing.value == p) {
                    _state.value = PcLinkState.Offline(
                        p.name,
                        if (unauthorized) "The PC no longer trusts this phone. Unpair and pair again." else "Can't reach the PC",
                    )
                }
            }
        }
    }

    /** Capabilities now (asks the PC when none are known yet). Empty when unpaired or unreachable. */
    suspend fun loadCapabilities(): Set<String> {
        if (_capabilities.value.isNotEmpty()) return _capabilities.value
        val c = client ?: return emptySet()
        return withContext(Dispatchers.IO) { runCatching { c.capabilities() }.getOrDefault(emptySet()) }
            .also { if (it.isNotEmpty()) _capabilities.value = it }
    }

    /** The authenticated client for the paired PC, or null when unpaired. */
    fun client(): PcClient? = client

    suspend fun pair(uri: PairUri, deviceName: String): Result<PcPairing> = withContext(Dispatchers.IO) {
        runCatching {
            val (token, pcName) = PcClient.pair(uri, deviceName)
            PcPairing(uri.host, uri.port, token, uri.fingerprint, uri.name.ifBlank { pcName }, uri.mac)
        }.mapCatching {
            secrets.put(SecretKeys.PC_PAIRING, it.toJson())
            setPairing(it)
            it
        }.also { if (it.isSuccess) runCatching { refresh() } }
    }

    suspend fun unpair() {
        secrets.remove(SecretKeys.PC_PAIRING)
        setPairing(null)
    }

    /** Sends a magic packet to the limited and subnet broadcasts. Returns an explanation for the UI. */
    suspend fun wake(): String = withContext(Dispatchers.IO) {
        val p = _pairing.value ?: return@withContext "Pair a PC first"
        val mac = WakeOnLan.parseMac(p.mac) ?: return@withContext "The PC did not share its MAC address"
        val targets = mutableListOf<InetAddress>(InetAddress.getByName("255.255.255.255"))
        val cm = context.getSystemService(ConnectivityManager::class.java)
        cm.getLinkProperties(cm.activeNetwork)?.linkAddresses?.forEach { la ->
            val addr = la.address
            if (addr is Inet4Address) {
                WakeOnLan.subnetBroadcast(addr.address, la.prefixLength)?.let { targets += InetAddress.getByAddress(it) }
            }
        }
        val sent = WakeOnLan.send(mac, targets.distinct())
        if (sent > 0) "Wake-on-LAN packet sent. This only works on the same network." else "Couldn't send the packet (no Wi-Fi?)"
    }

    private companion object {
        const val POLL_MS = 10_000L
        const val OFFLINE_POLL_MS = 30_000L
    }
}
