package io.github.ghostedlol.ultilauncher.pc

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/** Progress of a multi-file transfer. [sent] and [total] are bytes of the current file (total -1 if unknown). */
data class TransferProgress(val index: Int, val count: Int, val name: String, val sent: Long, val total: Long)

/** Moving files and clipboard text between this phone and the paired PC. */
@Singleton
class PcTransfers @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: PcRepository,
) {
    private fun requireClient(): PcClient = repository.client() ?: throw PcException("No PC paired")

    suspend fun upload(uris: List<Uri>, onProgress: (TransferProgress) -> Unit): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val client = requireClient()
            uris.forEachIndexed { index, uri ->
                val (name, size) = describe(uri)
                onProgress(TransferProgress(index, uris.size, name, 0, size))
                val input = context.contentResolver.openInputStream(uri) ?: throw PcException("Can't read $name")
                input.use { client.upload(name, size, it) { sent -> onProgress(TransferProgress(index, uris.size, name, sent, size)) } }
            }
            uris.size
        }
    }

    suspend fun sendText(text: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching { requireClient().setClipboard(text) }
    }

    suspend fun pcClipboard(): Result<String> = withContext(Dispatchers.IO) {
        runCatching { requireClient().getClipboard() }
    }

    suspend fun queued(): Result<List<PcFile>> = withContext(Dispatchers.IO) {
        runCatching { requireClient().listFiles() }
    }

    /** Saves a queued file into Downloads/UltiLauncher with MediaStore, then tells the PC it can forget it. */
    suspend fun receive(file: PcFile, onProgress: (TransferProgress) -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val client = requireClient()
            saveToDownloads(file.name) { out -> client.download(file.id, out) { n -> onProgress(TransferProgress(0, 1, file.name, n, file.size)) } }
            runCatching { client.forgetFile(file.id) }
            Unit
        }
    }

    /** Downloads any file from the PC's file browser into Downloads/UltiLauncher. */
    suspend fun receivePath(entry: PcEntry, onProgress: (TransferProgress) -> Unit): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val client = requireClient()
            saveToDownloads(entry.name) { out -> client.downloadPath(entry.path, out) { n -> onProgress(TransferProgress(0, 1, entry.name, n, entry.size)) } }
        }
    }

    private fun saveToDownloads(name: String, write: (java.io.OutputStream) -> Unit) {
        val resolver = context.contentResolver
        val ext = name.substringAfterLast('.', "").lowercase()
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "application/octet-stream"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, mime)
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/UltiLauncher")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val target = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: throw PcException("Can't create the file in Downloads")
        try {
            val out = resolver.openOutputStream(target) ?: throw PcException("Can't write to Downloads")
            out.use(write)
            resolver.update(target, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(target, null, null)
            throw e
        }
    }

    private fun describe(uri: Uri): Pair<String, Long> {
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        var size = -1L
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                c.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 && !c.isNull(it) }?.let { name = c.getString(it) }
                c.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !c.isNull(it) }?.let { size = c.getLong(it) }
            }
        }
        return name to size
    }
}
