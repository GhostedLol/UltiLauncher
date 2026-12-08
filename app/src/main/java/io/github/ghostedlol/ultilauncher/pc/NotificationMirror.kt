package io.github.ghostedlol.ultilauncher.pc

import android.app.Notification
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.ghostedlol.ultilauncher.data.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

@EntryPoint
@InstallIn(SingletonComponent::class)
interface NotificationMirrorEntryPoint {
    fun settings(): SettingsRepository
    fun pc(): PcRepository
}

/**
 * Forwards notifications posted on this phone to the paired PC. Owned by the notification listener
 * service. Nothing is read or sent unless "Mirror notifications to PC" is on, a PC is paired and
 * the companion advertises the `notifications` capability.
 */
class NotificationMirror(private val context: Context) {
    private val entry = EntryPointAccessors.fromApplication(context.applicationContext, NotificationMirrorEntryPoint::class.java)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun close() = scope.cancel()

    /** Call from onNotificationPosted. Cheap when mirroring is off. */
    fun onPosted(service: NotificationListenerService, sbn: StatusBarNotification) {
        val n = sbn.notification
        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val ranking = NotificationListenerService.Ranking()
        val silent = runCatching { service.currentRanking.getRanking(sbn.key, ranking) }.getOrDefault(false) &&
            ranking.importance < android.app.NotificationManager.IMPORTANCE_DEFAULT
        val candidate = MirrorCandidate(
            packageName = sbn.packageName,
            title = title,
            text = text,
            ongoing = sbn.isOngoing,
            groupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            foregroundService = n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0,
            silent = silent,
        )
        val key = sbn.key
        val pkg = sbn.packageName
        scope.launch {
            val settings = entry.settings()
            if (!settings.mirrorNotifications.first()) return@launch
            if (!NotificationMirrorFilter.shouldMirror(true, context.packageName, settings.mirrorExcludedApps.first(), candidate)) return@launch
            val pc = entry.pc()
            if (Capability.NOTIFICATIONS !in pc.loadCapabilities()) return@launch
            val client = pc.client() ?: return@launch
            val label = runCatching {
                context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString()
            }.getOrDefault(pkg)
            // Failures are dropped on purpose: a toast on the PC is not worth retrying or logging.
            runCatching { client.mirrorNotification(label, title.take(200), text.take(1000), NotificationMirrorFilter.dedupeKey(key, title, text)) }
        }
    }
}
