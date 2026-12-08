package io.github.ghostedlol.ultilauncher.data.google

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

class GoogleApiException(val code: Int, message: String) : IOException(message)

/** Minimal Gmail + Drive REST client (read-only metadata). Tokens are passed in and never stored or logged. */
@Singleton
class GoogleApi @Inject constructor() {

    suspend fun mail(token: String): MailSummary {
        val unread = parseUnreadCount(get("$GMAIL/labels/INBOX", token)) ?: 0
        if (unread == 0) return MailSummary(0, null, null)
        val list = get("$GMAIL/messages?labelIds=INBOX&labelIds=UNREAD&maxResults=1", token)
        val id = parseFirstMessageId(list) ?: return MailSummary(unread, null, null)
        val message = get("$GMAIL/messages/$id?format=metadata&metadataHeaders=From&metadataHeaders=Subject", token)
        val (from, subject) = parseMessageHeaders(message)
        return MailSummary(unread, senderName(from), subject?.takeIf { it.isNotBlank() })
    }

    suspend fun recentFiles(token: String): List<DriveFile> {
        val query = mapOf(
            "orderBy" to "viewedByMeTime desc",
            "pageSize" to "3",
            "q" to "trashed = false",
            "fields" to "files(id,name,mimeType,webViewLink,modifiedTime)",
        ).entries.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }
        return parseDriveFiles(get("$DRIVE/files?$query", token))
    }

    private suspend fun get(url: String, token: String): String = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.connectTimeout = 10_000
            conn.readTimeout = 15_000
            conn.setRequestProperty("Authorization", "Bearer $token")
            conn.setRequestProperty("Accept", "application/json")
            val code = conn.responseCode
            if (code !in 200..299) {
                // The error body can echo request details; report the status only.
                throw GoogleApiException(code, "Google API returned HTTP $code")
            }
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    private companion object {
        const val GMAIL = "https://gmail.googleapis.com/gmail/v1/users/me"
        const val DRIVE = "https://www.googleapis.com/drive/v3"
    }
}
