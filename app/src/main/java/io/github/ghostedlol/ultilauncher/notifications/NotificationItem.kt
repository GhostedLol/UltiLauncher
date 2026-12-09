package io.github.ghostedlol.ultilauncher.notifications

import android.app.PendingIntent

/** A posted notification, reduced to what the tiles show. Never logged or stored. */
data class NotificationItem(
    val key: String,
    val packageName: String,
    val title: String,
    val text: String,
    val postTime: Long,
    val isMessage: Boolean,
    val contentIntent: PendingIntent?,
    val autoCancel: Boolean,
    /** [android.app.Notification.category], when the app set one. */
    val category: String? = null,
    /** The app's inline "Reply" action, when it offers one. */
    val reply: ReplyAction? = null,
)

/** A notification's free-text reply action: fill [resultKey] and send [intent]. */
data class ReplyAction(val intent: PendingIntent, val resultKey: String, val label: String)

object MessagingApps {
    /** Packages treated as messaging even when they don't mark notifications as messages. */
    val packages = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging", "com.samsung.android.messaging",
        "com.discord", "com.google.android.gm", "org.telegram.messenger", "org.thoughtcrime.securesms", "com.facebook.orca",
        "com.viber.voip", "com.Slack", "com.microsoft.teams", "com.microsoft.office.outlook", "com.instagram.android",
        "com.snapchat.android", "com.google.android.apps.dynamite", "jp.naver.line.android",
    )

    /** Shortcuts shown on the messages tile, in this order, when installed. */
    val shortcuts = listOf(
        "com.whatsapp", "com.google.android.apps.messaging", "com.discord", "com.google.android.gm",
        "com.facebook.orca", "org.telegram.messenger", "org.thoughtcrime.securesms", "com.instagram.android",
        "com.snapchat.android", "com.microsoft.teams", "com.Slack",
    )

    fun isMessage(packageName: String, category: String?, hasMessagingStyle: Boolean): Boolean =
        category == "msg" || category == "email" || hasMessagingStyle || packageName in packages
}
