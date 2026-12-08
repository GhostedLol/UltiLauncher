package io.github.ghostedlol.ultilauncher.data

import io.github.ghostedlol.ultilauncher.data.google.DriveKind
import io.github.ghostedlol.ultilauncher.data.google.driveKind
import io.github.ghostedlol.ultilauncher.data.google.parseDriveFiles
import io.github.ghostedlol.ultilauncher.data.google.parseFirstMessageId
import io.github.ghostedlol.ultilauncher.data.google.parseMessageHeaders
import io.github.ghostedlol.ultilauncher.data.google.parseUnreadCount
import io.github.ghostedlol.ultilauncher.data.google.senderName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GoogleParsersTest {

    @Test
    fun unreadCount() {
        assertEquals(12, parseUnreadCount("""{"id":"INBOX","messagesUnread":12,"messagesTotal":300}"""))
        assertNull(parseUnreadCount("""{"id":"INBOX"}"""))
        assertNull(parseUnreadCount("not json"))
    }

    @Test
    fun firstMessage() {
        assertEquals("abc", parseFirstMessageId("""{"messages":[{"id":"abc","threadId":"t"}],"resultSizeEstimate":1}"""))
        assertNull(parseFirstMessageId("""{"resultSizeEstimate":0}"""))
    }

    @Test
    fun headersAndSender() {
        val json = """{"id":"abc","payload":{"headers":[{"name":"Subject","value":"Lunch?"},{"name":"From","value":"\"Ada Lovelace\" <ada@example.com>"}]}}"""
        val (from, subject) = parseMessageHeaders(json)
        assertEquals("Lunch?", subject)
        assertEquals("Ada Lovelace", senderName(from))
        assertEquals("bob@example.com", senderName("<bob@example.com>"))
        assertEquals("bob@example.com", senderName("bob@example.com"))
        assertNull(senderName(""))
        assertEquals(null to null, parseMessageHeaders("{}"))
    }

    @Test
    fun driveFiles() {
        val json = """{"files":[
            {"id":"1","name":"Budget","mimeType":"application/vnd.google-apps.spreadsheet","webViewLink":"https://docs.google.com/x","modifiedTime":"2026-01-02T03:04:05.000Z"},
            {"id":"","name":"skipped","mimeType":"x"},
            {"id":"2","name":"Photo.jpg","mimeType":"image/jpeg"}]}"""
        val files = parseDriveFiles(json)
        assertEquals(2, files.size)
        assertEquals(DriveKind.Sheet, files[0].kind)
        assertEquals("https://docs.google.com/x", files[0].webViewLink)
        assertEquals(java.time.Instant.parse("2026-01-02T03:04:05Z").toEpochMilli(), files[0].modifiedTime)
        assertEquals(DriveKind.Image, files[1].kind)
        assertNull(files[1].webViewLink)
        assertEquals(emptyList<Any>(), parseDriveFiles("garbage"))
    }

    @Test
    fun kinds() {
        assertEquals(DriveKind.Doc, driveKind("application/vnd.google-apps.document"))
        assertEquals(DriveKind.Slides, driveKind("application/vnd.openxmlformats-officedocument.presentationml.presentation"))
        assertEquals(DriveKind.Pdf, driveKind("application/pdf"))
        assertEquals(DriveKind.Folder, driveKind("application/vnd.google-apps.folder"))
        assertEquals(DriveKind.Other, driveKind("application/zip"))
    }
}
