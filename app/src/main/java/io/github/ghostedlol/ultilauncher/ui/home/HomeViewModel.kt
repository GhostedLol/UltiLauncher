package io.github.ghostedlol.ultilauncher.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.ghostedlol.ultilauncher.data.apps.AppCategory
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.apps.AppRepository
import io.github.ghostedlol.ultilauncher.data.apps.drawerGroups
import io.github.ghostedlol.ultilauncher.data.apps.drawerGroups
import io.github.ghostedlol.ultilauncher.data.calendar.CalendarEvent
import io.github.ghostedlol.ultilauncher.data.calendar.CalendarRepository
import io.github.ghostedlol.ultilauncher.data.device.DeviceRepository
import io.github.ghostedlol.ultilauncher.data.favourites.FavouritesRepository
import io.github.ghostedlol.ultilauncher.data.google.GoogleRepository
import io.github.ghostedlol.ultilauncher.data.media.MediaRepository
import io.github.ghostedlol.ultilauncher.data.microsoft.MicrosoftRepository
import io.github.ghostedlol.ultilauncher.data.settings.SettingsRepository
import io.github.ghostedlol.ultilauncher.data.stocks.Quote
import io.github.ghostedlol.ultilauncher.data.stocks.StocksRepository
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.tiles.TileType
import io.github.ghostedlol.ultilauncher.data.weather.WeatherRepository
import io.github.ghostedlol.ultilauncher.notifications.LauncherNotificationListener
import io.github.ghostedlol.ultilauncher.notifications.NotificationItem
import io.github.ghostedlol.ultilauncher.notifications.NotificationStore
import io.github.ghostedlol.ultilauncher.pc.PcRepository
import io.github.ghostedlol.ultilauncher.pc.PcTransfers
import io.github.ghostedlol.ultilauncher.system.Opener
import io.github.ghostedlol.ultilauncher.time.TimeTicks
import io.github.ghostedlol.ultilauncher.ui.home.tiles.CalendarState
import io.github.ghostedlol.ultilauncher.ui.home.tiles.TileData
import io.github.ghostedlol.ultilauncher.ui.home.tiles.WeatherState
import io.github.ghostedlol.ultilauncher.ui.home.tiles.symbols
import io.github.ghostedlol.ultilauncher.ui.theme.LauncherThemeChoice
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    timeTicks: TimeTicks,
    private val appRepository: AppRepository,
    private val favouritesRepository: FavouritesRepository,
    private val settings: SettingsRepository,
    private val calendarRepository: CalendarRepository,
    private val stocksRepository: StocksRepository,
    private val weatherRepository: WeatherRepository,
    private val mediaRepository: MediaRepository,
    deviceRepository: DeviceRepository,
    val microsoft: MicrosoftRepository,
    private val pcRepository: PcRepository,
    private val pcTransfers: PcTransfers,
    private val codeRepository: io.github.ghostedlol.ultilauncher.pc.CodeRepository,
    private val googleRepository: GoogleRepository,
    val opener: Opener,
    notificationRepository: io.github.ghostedlol.ultilauncher.notifications.NotificationRepository,
    private val backup: io.github.ghostedlol.ultilauncher.data.settings.BackupRepository,
    private val appManager: io.github.ghostedlol.ultilauncher.shell.apps.AppManager,
    val photosRepository: io.github.ghostedlol.ultilauncher.data.photos.PhotosRepository,
) : ViewModel() {

    private val whileShown = SharingStarted.WhileSubscribed(5_000)

    /** Null until the first reading arrives (immediately on subscribe). */
    val header: StateFlow<HeaderState?> = timeTicks.readings()
        .map { HeaderState.from(it.now, it.is24Hour, Locale.getDefault()) }
        .stateIn(viewModelScope, whileShown, null)

    /** App keys the user hid from the drawer and search. */
    private val hiddenKeys: StateFlow<Set<String>> = settings.hiddenApps
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** Battery for the header (the status bar is hidden on home). Null until the first reading. */
    val battery: StateFlow<io.github.ghostedlol.ultilauncher.data.device.BatteryLevel?> =
        io.github.ghostedlol.ultilauncher.data.device.batteryLevels(context)
            .stateIn(viewModelScope, whileShown, null)

    /** Null while apps load. Hidden apps are left out; a Recent card leads. */
    val drawer: StateFlow<List<Pair<AppCategory, List<AppEntry>>>?> = combine(appRepository.apps, appManager.recent, hiddenKeys) { apps, recent, hidden ->
        apps?.filterNot { it.key in hidden }?.let { drawerGroups(it, recent) }
    }.stateIn(viewModelScope, whileShown, null)

    /** Up to four apps opened most recently, for the top of the drawer. */
    val recentApps: StateFlow<List<AppEntry>> = combine(appRepository.apps, appManager.open, hiddenKeys) { apps, open, hidden ->
        val all = apps.orEmpty()
        open.sortedByDescending { it.lastUsed }
            .mapNotNull { o ->
                all.firstOrNull { it.packageName == o.packageName && it.userSerial == o.userSerial && (o.className == null || it.className == o.className) }
                    ?: all.firstOrNull { it.packageName == o.packageName && it.userSerial == o.userSerial }
            }
            .filterNot { it.key in hidden }
            .distinctBy { it.key }
            .take(4)
    }.stateIn(viewModelScope, whileShown, emptyList())

    /** Hidden apps, for the list in Launcher options. */
    val hiddenApps: StateFlow<List<AppEntry>> = combine(appRepository.apps, hiddenKeys) { apps, hidden ->
        apps.orEmpty().filter { it.key in hidden }
    }.stateIn(viewModelScope, whileShown, emptyList())

    fun setHidden(entry: AppEntry, hidden: Boolean) {
        viewModelScope.launch {
            settings.setHidden(entry.key, hidden)
            if (hidden) _messages.tryEmit("${entry.label} is hidden. Unhide it in Launcher options.")
        }
    }

    /** Wallpaper, icon shape and dots. */
    val look: StateFlow<io.github.ghostedlol.ultilauncher.data.settings.Look> = settings.look
        .stateIn(viewModelScope, SharingStarted.Eagerly, io.github.ghostedlol.ultilauncher.data.settings.Look())

    fun setWallpaper(on: Boolean) { viewModelScope.launch { settings.setWallpaper(on) } }
    fun setWallpaperDim(dim: Float) { viewModelScope.launch { settings.setWallpaperDim(dim) } }
    fun setIconShape(shape: io.github.ghostedlol.ultilauncher.data.settings.IconShape) { viewModelScope.launch { settings.setIconShape(shape) } }
    fun setNotificationDots(on: Boolean) { viewModelScope.launch { settings.setNotificationDots(on) } }

    val doubleTap: StateFlow<io.github.ghostedlol.ultilauncher.data.settings.DoubleTapAction> = settings.doubleTap
        .stateIn(viewModelScope, SharingStarted.Eagerly, io.github.ghostedlol.ultilauncher.data.settings.DoubleTapAction.Lock)

    val edgeSwipe: StateFlow<io.github.ghostedlol.ultilauncher.data.settings.DoubleTapAction> = settings.edgeSwipe
        .stateIn(viewModelScope, SharingStarted.Eagerly, io.github.ghostedlol.ultilauncher.data.settings.DoubleTapAction.Off)

    fun setEdgeSwipe(action: io.github.ghostedlol.ultilauncher.data.settings.DoubleTapAction) {
        viewModelScope.launch { settings.setEdgeSwipe(action) }
    }

    fun setDoubleTap(action: io.github.ghostedlol.ultilauncher.data.settings.DoubleTapAction) {
        viewModelScope.launch { settings.setDoubleTap(action) }
    }

    /** Null while loading, so the welcome screen never flashes for people who finished it. */
    val onboarded: StateFlow<Boolean?> = settings.onboarded.map<Boolean, Boolean?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun finishOnboarding() { viewModelScope.launch { settings.setOnboarded() } }

    /** Package → notification count, for dots on app icons. */
    val badges: StateFlow<Map<String, Int>> = notificationRepository.unreadByPackage

    fun exportBackup(uri: android.net.Uri) {
        viewModelScope.launch {
            backup.export(uri)
                .onSuccess { _messages.tryEmit("Backed up $it settings") }
                .onFailure { _messages.tryEmit(it.message ?: "Backup failed") }
        }
    }

    fun importBackup(uri: android.net.Uri) {
        viewModelScope.launch {
            backup.import(uri)
                .onSuccess { _messages.tryEmit("Restored $it settings") }
                .onFailure { _messages.tryEmit(it.message ?: "Restore failed") }
        }
    }

    val allApps: StateFlow<List<AppEntry>?> = appRepository.apps

    /** Null while loading; uninstalled favourites drop out. */
    val favourites: StateFlow<List<AppEntry>?> = combine(
        appRepository.apps.filterNotNull(),
        favouritesRepository.keys,
    ) { apps, keys ->
        keys?.mapNotNull { key -> apps.firstOrNull { it.key == key } }
    }.stateIn(viewModelScope, whileShown, null)

    val theme: StateFlow<LauncherThemeChoice> = settings.theme
        .stateIn(viewModelScope, SharingStarted.Eagerly, LauncherThemeChoice.Default)

    /** Null until the setting loads, so the row never flashes in and out. */
    val showFavourites: StateFlow<Boolean?> = settings.showFavourites.map<Boolean, Boolean?> { it }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setShowFavourites(show: Boolean) {
        viewModelScope.launch { settings.setShowFavourites(show) }
    }

    /** Haptics option; on until the setting loads. */
    val haptics: StateFlow<Boolean> = settings.haptics
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    fun setHaptics(on: Boolean) {
        viewModelScope.launch { settings.setHaptics(on) }
    }

    /** Null while loading. */
    val tourDone: StateFlow<Boolean?> = settings.tourDone.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun setTourDone(done: Boolean) {
        viewModelScope.launch { settings.setTourDone(done) }
    }

    /** Null while the layout loads. */
    val tiles: StateFlow<List<TileConfig>?> = settings.tiles.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Bumped on resume and after a permission prompt, so permission-gated data re-checks. */
    private val permissionChecks = MutableStateFlow(0)

    private val calendar: Flow<CalendarState> = permissionChecks.flatMapLatest {
        if (!calendarRepository.hasPermission()) flowOf(CalendarState.NeedsPermission)
        else calendarRepository.upcoming().map<List<CalendarEvent>, CalendarState> { CalendarState.Ready(it) }.onStart { emit(CalendarState.Loading) }
    }.distinctUntilChanged()

    private val weatherRefresh = MutableStateFlow(0)

    private val weather: Flow<WeatherState> = combine(
        tiles.map { list -> list.orEmpty().any { it.type == TileType.Weather } }.distinctUntilChanged(),
        permissionChecks,
        weatherRefresh,
    ) { wanted, _, _ -> wanted }.flatMapLatest { wanted ->
        when {
            !wanted -> flowOf(WeatherState.Unavailable)
            !weatherRepository.hasPermission() -> flowOf(WeatherState.NeedsPermission)
            else -> flow {
                emit(WeatherState.Loading)
                while (true) {
                    emit(weatherRepository.current()?.let { WeatherState.Ready(it) } ?: WeatherState.Unavailable)
                    delay(WEATHER_REFRESH_MS)
                }
            }
        }
    }

    private val quotes: Flow<Map<String, Quote?>> = tiles
        .map { list -> list.orEmpty().filter { it.type == TileType.Stocks }.flatMap { it.symbols() }.distinct() }
        .distinctUntilChanged()
        .flatMapLatest { symbols ->
            if (symbols.isEmpty()) flowOf(emptyMap())
            else flow {
                emit(emptyMap())
                while (true) {
                    emit(symbols.zip(stocksRepository.quotes(symbols)).toMap())
                    delay(STOCKS_REFRESH_MS)
                }
            }
        }

    private val notificationAccess: Flow<Boolean> = combine(NotificationStore.connected, permissionChecks) { connected, _ ->
        connected || LauncherNotificationListener.hasAccess(context)
    }.distinctUntilChanged()

    private data class Live(
        val apps: List<AppEntry>,
        val access: Boolean,
        val notifications: List<NotificationItem>,
        val nowPlaying: io.github.ghostedlol.ultilauncher.data.media.NowPlaying?,
        val calendar: CalendarState,
    )

    private val live = combine(
        appRepository.apps.map { it.orEmpty() },
        notificationAccess,
        NotificationStore.items,
        mediaRepository.nowPlaying.onStart { emit(null) },
        calendar,
    ) { apps, access, notifications, playing, cal -> Live(apps, access, notifications, playing, cal) }

    /** Polls the battery only while a Device tile is on home (and home is being collected). */
    private val deviceStatus = tiles
        .map { list -> list.orEmpty().any { it.type == TileType.Device } }
        .distinctUntilChanged()
        .flatMapLatest { wanted ->
            if (wanted) {
                deviceRepository.status.map { it as io.github.ghostedlol.ultilauncher.data.device.DeviceStatus? }.onStart { emit(null) }
            } else {
                flowOf(null)
            }
        }

    private val tileDataBase: Flow<TileData> = combine(
        live,
        quotes,
        weather,
        deviceStatus,
        header,
    ) { l, q, w, device, h ->
        TileData(
            partOfDay = h?.partOfDay ?: "evening",
            apps = l.apps,
            notificationAccess = l.access,
            notifications = l.notifications,
            nowPlaying = l.nowPlaying,
            calendar = l.calendar,
            quotes = q,
            weather = w,
            device = device,
            notificationsReady = true,
        )
    }

    /** The drawer's Recent card, also used by the Recent apps tile. */
    private val recentCard: Flow<List<AppEntry>> = drawer.map { groups ->
        groups?.firstOrNull { it.first == AppCategory.Recent }?.second.orEmpty()
    }.distinctUntilChanged()

    /** Newest photos once access is granted; re-checked with the other permissions. */
    private val photos: Flow<io.github.ghostedlol.ultilauncher.ui.home.tiles.PhotosState> = permissionChecks.flatMapLatest {
        if (!photosRepository.hasPermission()) flowOf(io.github.ghostedlol.ultilauncher.ui.home.tiles.PhotosState.NeedsPermission)
        else photosRepository.latest().map { io.github.ghostedlol.ultilauncher.ui.home.tiles.PhotosState.Ready(it) }
    }.distinctUntilChanged()

    /** Google's state, re-fetched every [GOOGLE_REFRESH_MS] only while home is being collected (not while stopped). */
    private val googleWhileShown: Flow<io.github.ghostedlol.ultilauncher.data.google.GoogleState> = channelFlow {
        val ticker = launch {
            while (true) {
                delay(GOOGLE_REFRESH_MS)
                googleRepository.refresh()
            }
        }
        try {
            googleRepository.state.collect { send(it) }
        } finally {
            ticker.cancel()
        }
    }

    val tileData: StateFlow<TileData> = combine(tileDataBase, googleWhileShown) { data, google -> data.copy(google = google) }
        .combine(microsoft.state) { data, ms -> data.copy(microsoft = ms) }
        .combine(pcRepository.state) { data, pc -> data.copy(pc = pc) }
        .combine(codeRepository.tile) { data, code -> data.copy(code = code) }
        .combine(recentCard) { data, recent -> data.copy(recentApps = recent) }
        .combine(photos) { data, p -> data.copy(photos = p) }
        .stateIn(viewModelScope, whileShown, TileData(notificationsReady = false))

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages

    private val _homePresses = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Fires when Home is pressed while the launcher is already showing. */
    val homePresses: SharedFlow<Unit> = _homePresses

    init {
        viewModelScope.launch { seedFavourites() }
    }

    /** First run: phone, messages, browser, camera and Photos, whichever are installed. */
    private suspend fun seedFavourites() {
        if (favouritesRepository.keys.first() != null) return
        val apps = appRepository.apps.filterNotNull().first()
        val keys = favouritesRepository.defaultPackages().mapNotNull { pkg ->
            apps.filter { it.packageName == pkg }.minByOrNull { it.userSerial }?.key
        }
        favouritesRepository.set(keys)
    }

    fun onHomePressed() {
        _homePresses.tryEmit(Unit)
    }

    fun recheckPermissions() {
        permissionChecks.value++
        googleRepository.refresh()
        // Runs on every resume; the repository skips the network when it refreshed a minute ago.
        if (tiles.value.orEmpty().any { it.type == TileType.Microsoft }) {
            viewModelScope.launch { microsoft.refresh() }
        }
    }

    /** Interactive Microsoft sign-in; only ever called from a tap. */
    fun connectMicrosoft(activity: android.app.Activity?) {
        if (activity == null) return
        viewModelScope.launch { microsoft.connect(activity)?.let { _messages.tryEmit(it) } }
    }

    fun disconnectMicrosoft() {
        viewModelScope.launch {
            microsoft.disconnect()
            _messages.tryEmit("Microsoft account disconnected")
        }
    }

    fun refreshWeather() {
        weatherRefresh.value++
    }

    fun message(text: String) {
        _messages.tryEmit(text)
    }

    // Apps

    fun launch(entry: AppEntry) = appRepository.launch(entry)

    fun openAppInfo(entry: AppEntry) = appRepository.openAppInfo(entry)

    fun uninstall(entry: AppEntry) = appRepository.uninstall(entry)

    fun addFavourite(entry: AppEntry) {
        viewModelScope.launch {
            val added = favouritesRepository.add(entry.key)
            _messages.tryEmit(
                if (added) "Added ${entry.label} to favourites" else "Favourites are full. Remove one first.",
            )
        }
    }

    fun removeFavourite(entry: AppEntry) {
        viewModelScope.launch { favouritesRepository.remove(entry.key) }
    }

    fun setCategory(entry: AppEntry, category: AppCategory?) {
        viewModelScope.launch { settings.setCategory(entry.key, category) }
    }

    // Theme and tiles

    fun setTheme(theme: LauncherThemeChoice) {
        viewModelScope.launch { settings.setTheme(theme) }
    }

    fun addTile(type: TileType) {
        viewModelScope.launch { settings.updateTiles { it + TileConfig.new(type) } }
        _messages.tryEmit("Added ${type.label} at the bottom")
    }

    fun removeTile(tile: TileConfig) {
        viewModelScope.launch { settings.updateTiles { list -> list.filterNot { it.id == tile.id } } }
    }

    fun moveTile(tile: TileConfig, by: Int) {
        viewModelScope.launch {
            settings.updateTiles { list ->
                val from = list.indexOfFirst { it.id == tile.id }
                val to = (from + by).coerceIn(0, list.lastIndex)
                if (from < 0 || from == to) list
                else list.toMutableList().apply { add(to, removeAt(from)) }
            }
        }
    }

    fun cycleSize(tile: TileConfig) {
        viewModelScope.launch {
            settings.updateTiles { list ->
                list.map {
                    if (it.id != tile.id) it
                    else {
                        val sizes = it.type.sizes
                        it.copy(size = sizes[(sizes.indexOf(it.size) + 1) % sizes.size])
                    }
                }
            }
        }
    }

    fun setTileSettings(tile: TileConfig, values: Map<String, String>) {
        viewModelScope.launch {
            settings.updateTiles { list -> list.map { if (it.id == tile.id) it.copy(settings = it.settings + values) else it } }
        }
    }

    private var pendingSetting: Job? = null

    /** For typing (notes): saves after a short pause. */
    fun setTileSettingDebounced(tile: TileConfig, key: String, value: String) {
        pendingSetting?.cancel()
        pendingSetting = viewModelScope.launch {
            delay(400)
            setTileSettings(tile, mapOf(key to value))
        }
    }

    fun resetTiles() {
        viewModelScope.launch { settings.resetTiles() }
    }

    // Media

    // PC link (the full view has its own ViewModel in the pc package)

    /** Poll the PC's status only while the home screen is on screen. */
    fun setPcPolling(on: Boolean) = pcRepository.setPolling(on)

    fun codeStart(folder: String, task: String, model: io.github.ghostedlol.ultilauncher.pc.CodeModel) {
        viewModelScope.launch {
            codeRepository.start(task, folder, model.model)
                .onSuccess { _messages.tryEmit("Claude Code started on the PC") }
                .onFailure { _messages.tryEmit(it.message ?: "Couldn't start the session") }
        }
    }

    fun pcPushClipboard(text: String?) {
        if (text.isNullOrEmpty()) {
            _messages.tryEmit("Your clipboard is empty")
            return
        }
        viewModelScope.launch {
            pcTransfers.sendText(text)
                .onSuccess { _messages.tryEmit("Clipboard sent to the PC") }
                .onFailure { _messages.tryEmit(it.message ?: "Couldn't reach the PC") }
        }
    }

    fun pcUpload(uris: List<android.net.Uri>) {
        if (uris.isEmpty()) return
        _messages.tryEmit("Sending to the PC...")
        viewModelScope.launch {
            pcTransfers.upload(uris) { }
                .onSuccess { _messages.tryEmit(if (it == 1) "Sent 1 file to the PC" else "Sent $it files to the PC") }
                .onFailure { _messages.tryEmit(it.message ?: "Couldn't reach the PC") }
        }
    }

    fun mediaPlayPause() = mediaRepository.playPause()
    fun mediaNext() { mediaRepository.next() }
    fun mediaPrevious() { mediaRepository.previous() }
    fun mediaOpen() = mediaRepository.open()
    fun mediaSeek(positionMs: Long) = mediaRepository.seekTo(positionMs)
    fun mediaCustomAction(id: String) = mediaRepository.customAction(id)
    fun mediaQueueItem(id: Long) = mediaRepository.skipToQueueItem(id)

    fun calendarViewIntent(event: CalendarEvent) = calendarRepository.viewIntent(event)
    fun calendarNewIntent() = calendarRepository.newEventIntent()

    private companion object {
        const val WEATHER_REFRESH_MS = 30 * 60_000L
        const val GOOGLE_REFRESH_MS = 10 * 60_000L
        const val STOCKS_REFRESH_MS = 5 * 60_000L
    }
}
