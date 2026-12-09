package io.github.ghostedlol.ultilauncher.notifications

import android.app.ActivityOptions
import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Reads notifications (only after you grant access in system settings) for the messages,
 * notifications, Gmail and now-playing tiles. Nothing leaves the phone and nothing is logged, except notifications you chose to mirror to your own PC.
 */
class LauncherNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        instance = this
        NotificationStore.setConnected(true)
        refresh()
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
        NotificationStore.setConnected(false)
    }

    private val mirror by lazy { io.github.ghostedlol.ultilauncher.pc.NotificationMirror(applicationContext) }

    override fun onDestroy() {
        super.onDestroy()
        runCatching { mirror.close() }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        refresh()
        // Phase 7: forwarded to the paired PC only when the user turned mirroring on.
        if (sbn != null) runCatching { mirror.onPosted(this, sbn) }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) = refresh()

    private fun refresh() {
        val active = runCatching { activeNotifications }.getOrNull() ?: return
        NotificationStore.publish(active.mapNotNull { it.toItem() }.sortedByDescending { it.postTime })
    }

    private fun StatusBarNotification.toItem(): NotificationItem? {
        if (packageName == this@LauncherNotificationListener.packageName) return null
        val n = notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        if (n.flags and Notification.FLAG_FOREGROUND_SERVICE != 0) return null
        if (isOngoing) return null
        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))
            ?.toString().orEmpty()
        if (title.isBlank() && text.isBlank()) return null
        val messagingStyle = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n) != null
        return NotificationItem(
            key = key,
            packageName = packageName,
            title = title,
            text = text,
            postTime = postTime,
            isMessage = MessagingApps.isMessage(packageName, n.category, messagingStyle),
            contentIntent = n.contentIntent,
            autoCancel = n.flags and Notification.FLAG_AUTO_CANCEL != 0,
            category = n.category,
        )
    }

    companion object {
        @Volatile private var instance: LauncherNotificationListener? = null

        fun component(context: Context) = ComponentName(context, LauncherNotificationListener::class.java)

        fun hasAccess(context: Context): Boolean =
            context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

        /** Opens the notification the way tapping it in the shade would. */
        fun open(context: Context, item: NotificationItem): Boolean {
            val intent = item.contentIntent ?: return false
            val options = ActivityOptions.makeBasic().apply {
                if (Build.VERSION.SDK_INT >= 36) {
                    setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOW_IF_VISIBLE)
                } else if (Build.VERSION.SDK_INT >= 34) {
                    @Suppress("DEPRECATION")
                    setPendingIntentBackgroundActivityStartMode(ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED)
                }
            }
            val sent = try {
                intent.send(context, 0, null, null, null, null, options.toBundle())
                true
            } catch (_: PendingIntent.CanceledException) {
                false
            }
            if (sent && item.autoCancel) dismiss(item.key)
            return sent
        }

        fun dismiss(key: String) {
            runCatching { instance?.cancelNotification(key) }
        }

        fun dismissAll() {
            runCatching { instance?.cancelAllNotifications() }
        }
    }
}

/** In-memory notifications, shared between the listener service and the UI. */
object NotificationStore {
    private val _items = MutableStateFlow<List<NotificationItem>>(emptyList())
    val items: StateFlow<List<NotificationItem>> = _items.asStateFlow()

    private val _connected = MutableStateFlow(false)
    val connected: StateFlow<Boolean> = _connected.asStateFlow()

    internal fun publish(items: List<NotificationItem>) {
        _items.value = items
    }

    internal fun setConnected(value: Boolean) {
        _connected.value = value
        if (!value) _items.value = emptyList()
    }
}
