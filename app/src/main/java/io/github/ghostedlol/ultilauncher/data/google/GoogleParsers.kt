package io.github.ghostedlol.ultilauncher.data.google

import org.json.JSONObject
import java.time.Instant

/** Pure parsing of Gmail and Drive REST responses, kept apart from networking so it can be unit-tested. */

data class MailSummary(
    val unread: Int,
    /** Display name (or address) of the newest unread sender; null when nothing is unread. */
    val sender: String?,
    val subject: String?,
)

enum class DriveKind { Doc, Sheet, Slides, Form, Pdf, Image, Video, Folder, Other }

data class DriveFile(
    val id: String,
    val name: String,
    val mimeType: String,
    val webViewLink: String?,
    val modifiedTime: Long?,
) {
    val kind: DriveKind get() = driveKind(mimeType)
}

fun driveKind(mimeType: String): DriveKind = when {
    mimeType == "application/vnd.google-apps.document" -> DriveKind.Doc
    mimeType == "application/vnd.google-apps.spreadsheet" -> DriveKind.Sheet
    mimeType == "application/vnd.google-apps.presentation" -> DriveKind.Slides
    mimeType == "application/vnd.google-apps.form" -> DriveKind.Form
    mimeType == "application/vnd.google-apps.folder" -> DriveKind.Folder
    mimeType == "application/pdf" -> DriveKind.Pdf
    mimeType.startsWith("image/") -> DriveKind.Image
    mimeType.startsWith("video/") -> DriveKind.Video
    mimeType.contains("wordprocessingml") || mimeType == "application/msword" -> DriveKind.Doc
    mimeType.contains("spreadsheetml") || mimeType == "application/vnd.ms-excel" -> DriveKind.Sheet
    mimeType.contains("presentationml") || mimeType == "application/vnd.ms-powerpoint" -> DriveKind.Slides
    else -> DriveKind.Other
}

/** `users/me/labels/INBOX` → messagesUnread, or null if the field is missing. */
fun parseUnreadCount(json: String): Int? = runCatching {
    JSONObject(json).takeIf { it.has("messagesUnread") }?.getInt("messagesUnread")
}.getOrNull()

/** `users/me/messages` → id of the first message, or null for an empty result. */
fun parseFirstMessageId(json: String): String? = runCatching {
    JSONObject(json).optJSONArray("messages")?.optJSONObject(0)?.optString("id")?.takeIf { it.isNotEmpty() }
}.getOrNull()

/** `messages.get?format=metadata` → (From, Subject) header values. */
fun parseMessageHeaders(json: String): Pair<String?, String?> = runCatching {
    val headers = JSONObject(json).optJSONObject("payload")?.optJSONArray("headers")
    var from: String? = null
    var subject: String? = null
    if (headers != null) {
        for (i in 0 until headers.length()) {
            val h = headers.getJSONObject(i)
            when (h.optString("name").lowercase()) {
                "from" -> from = h.optString("value")
                "subject" -> subject = h.optString("value")
            }
        }
    }
    from to subject
}.getOrDefault(null to null)

/** `"Ada Lovelace" <ada@example.com>` → `Ada Lovelace`; a bare address stays as is. */
fun senderName(from: String?): String? {
    val raw = from?.trim().orEmpty()
    if (raw.isEmpty()) return null
    val lt = raw.indexOf('<')
    val name = (if (lt >= 0) raw.substring(0, lt) else raw).trim().trim('"').trim()
    if (name.isNotEmpty()) return name
    return raw.removePrefix("<").removeSuffix(">").trim().ifEmpty { null }
}

/** `drive/v3/files` → files, skipping entries without an id or name. */
fun parseDriveFiles(json: String): List<DriveFile> = runCatching {
    val arr = JSONObject(json).optJSONArray("files") ?: return@runCatching emptyList()
    buildList {
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val id = o.optString("id")
            val name = o.optString("name")
            if (id.isEmpty() || name.isEmpty()) continue
            add(
                DriveFile(
                    id = id,
                    name = name,
                    mimeType = o.optString("mimeType"),
                    webViewLink = o.optString("webViewLink").takeIf { it.isNotEmpty() },
                    modifiedTime = o.optString("modifiedTime").takeIf { it.isNotEmpty() }
                        ?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() },
                ),
            )
        }
    }
}.getOrDefault(emptyList())
