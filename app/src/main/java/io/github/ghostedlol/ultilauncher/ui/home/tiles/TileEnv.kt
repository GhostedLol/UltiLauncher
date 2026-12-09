package io.github.ghostedlol.ultilauncher.ui.home.tiles

import androidx.compose.runtime.Immutable
import io.github.ghostedlol.ultilauncher.data.apps.AppEntry
import io.github.ghostedlol.ultilauncher.data.calendar.CalendarEvent
import io.github.ghostedlol.ultilauncher.data.device.DeviceStatus
import io.github.ghostedlol.ultilauncher.data.google.GoogleState
import io.github.ghostedlol.ultilauncher.data.media.NowPlaying
import io.github.ghostedlol.ultilauncher.data.quick.QuickKind
import io.github.ghostedlol.ultilauncher.data.quick.QuickState
import io.github.ghostedlol.ultilauncher.data.microsoft.MicrosoftState
import io.github.ghostedlol.ultilauncher.data.stocks.Quote
import io.github.ghostedlol.ultilauncher.data.tiles.TileConfig
import io.github.ghostedlol.ultilauncher.data.weather.Weather
import io.github.ghostedlol.ultilauncher.notifications.NotificationItem
import io.github.ghostedlol.ultilauncher.pc.CodeModel
import io.github.ghostedlol.ultilauncher.pc.CodeTileState
import io.github.ghostedlol.ultilauncher.pc.PcLinkState

sealed interface CalendarState {
    data object NeedsPermission : CalendarState
    data object Loading : CalendarState
    data class Ready(val events: List<CalendarEvent>) : CalendarState
}

sealed interface WeatherState {
    data object NeedsPermission : WeatherState
    data object Loading : WeatherState
    data object Unavailable : WeatherState
    data class Ready(val weather: Weather) : WeatherState
}

sealed interface PhotosState {
    data object NeedsPermission : PhotosState
    data class Ready(val photos: List<android.net.Uri>) : PhotosState
}

/** Everything the tiles read. Defaults are honest empty states (used by previews and tests). */
@Immutable
data class TileData(
    val partOfDay: String = "evening",
    val apps: List<AppEntry> = emptyList(),
    val notificationAccess: Boolean = false,
    val notifications: List<NotificationItem> = emptyList(),
    val nowPlaying: NowPlaying? = null,
    val calendar: CalendarState = CalendarState.NeedsPermission,
    /** Symbol → quote; a missing key means loading, a null value means unavailable. */
    val quotes: Map<String, Quote?> = emptyMap(),
    val weather: WeatherState = WeatherState.NeedsPermission,
    val device: DeviceStatus? = null,
    /** False until the first real notification state has arrived (home hides the tile until then). */
    val notificationsReady: Boolean = true,
    /** Quick toggles and brightness, for the shade tiles. */
    val quick: QuickState = QuickState(),
    /** Whether a Claude API key is saved (the shade's notification summary needs one). */
    val claudeKey: Boolean = false,
    val themeName: String = "",
    val microsoft: MicrosoftState = MicrosoftState.SignedOut,
    val pc: PcLinkState = PcLinkState.NotPaired,
    /** Claude Code on the paired PC (Code tab of the Claude tile). */
    val code: CodeTileState = CodeTileState(),
    val google: GoogleState = GoogleState(),
    /** Apps used last, newest first (Recent apps tile). */
    val recentApps: List<AppEntry> = emptyList(),
    /** Open apps, browser tabs and mini Claude from the tab bar (Continue tile). */
    val openTabs: List<io.github.ghostedlol.ultilauncher.shell.ShellTab> = emptyList(),
    /** Your favourite apps (home row), in order; the messages tile uses the chat apps among them. */
    val favourites: List<io.github.ghostedlol.ultilauncher.data.apps.AppEntry> = emptyList(),
    val photos: PhotosState = PhotosState.NeedsPermission,
) {
    private val byPackage: Map<String, AppEntry> by lazy { apps.groupBy { it.packageName }.mapValues { it.value.first() } }

    fun app(packageName: String): AppEntry? = byPackage[packageName]

    fun isInstalled(packageName: String) = packageName in byPackage
}

/** Everything the tiles can do. Defaults are no-ops for previews and screenshot tests. */
@Immutable
data class TileActions(
    val openApp: (String) -> Unit = {},
    val openUrl: (String) -> Unit = {},
    val launch: (AppEntry) -> Unit = {},
    val expand: (TileConfig) -> Unit = {},
    /** Opens mini Claude with [String] as the prompt (blank opens a new chat). */
    val askClaude: (TileConfig, String) -> Unit = { _, _ -> },
    /** Opens mini Claude at a claude.ai path such as "projects" or "code". */
    val openClaudePath: (TileConfig, String) -> Unit = { _, _ -> },
    val voiceInput: ((String) -> Unit) -> Unit = {},
    val openNotification: (NotificationItem) -> Unit = {},
    val dismissNotification: (NotificationItem) -> Unit = {},
    val dismissAllNotifications: () -> Unit = {},
    val requestNotificationAccess: () -> Unit = {},
    val requestCalendar: () -> Unit = {},
    val openCalendarEvent: (CalendarEvent) -> Unit = {},
    val newCalendarEvent: () -> Unit = {},
    val requestLocation: () -> Unit = {},
    val refreshWeather: () -> Unit = {},
    val mediaPlayPause: () -> Unit = {},
    val mediaNext: () -> Unit = {},
    val mediaPrevious: () -> Unit = {},
    val mediaOpen: () -> Unit = {},
    val mediaSeek: (Long) -> Unit = {},
    val mediaCustomAction: (String) -> Unit = {},
    val mediaQueueItem: (Long) -> Unit = {},
    val setTileSetting: (TileConfig, String, String) -> Unit = { _, _, _ -> },
    val openTileSettings: (TileConfig) -> Unit = {},
    /** Shade tiles. */
    val quickToggle: (QuickKind) -> Unit = {},
    val setBrightness: (Float) -> Unit = {},
    val allowSystemBrightness: () -> Unit = {},
    val openOptions: () -> Unit = {},
    /** Edit the layout of the surface the tile sits on. */
    val editLayout: () -> Unit = {},
    val toast: (String) -> Unit = {},
    /** Starts Microsoft sign-in (or, when not configured, explains how to set it up). */
    val connectMicrosoft: () -> Unit = {},
    /** PC link tile: push the phone clipboard to the PC; open the file picker to send files. */
    val pcClipboard: () -> Unit = {},
    val pcSend: () -> Unit = {},
    /** Code tab: start a Claude Code session (folder path, task, model) on the paired PC. */
    val codeStart: (String, String, CodeModel) -> Unit = { _, _, _ -> },
    val codeOpenSessions: () -> Unit = {},
    /** Google sign-in and permission flow (see ui/google/GoogleController). */
    val googleConnect: () -> Unit = {},
    val openAuthenticator: () -> Unit = {},
    /** Brings a tab-bar tab (app, browser tab, mini Claude) to the front. */
    val openTab: (String) -> Unit = {},
    /** Replies inline through the notification's own Reply action. */
    val replyNotification: (io.github.ghostedlol.ultilauncher.notifications.NotificationItem, String) -> Unit = { _, _ -> },
    val openPcRemote: () -> Unit = {},
    val openSystemSettings: (io.github.ghostedlol.ultilauncher.system.SettingsShortcut) -> Unit = {},
    /** Starts a timer of this many minutes in the Clock app (0 opens the Clock app's timers). */
    val startTimer: (Int) -> Unit = {},
    val openClock: () -> Unit = {},
    val requestPhotos: () -> Unit = {},
    /** Opens one photo, or the gallery when null. */
    val openPhoto: (android.net.Uri?) -> Unit = {},
)
