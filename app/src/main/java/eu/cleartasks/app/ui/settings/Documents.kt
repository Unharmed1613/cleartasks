package eu.cleartasks.app.ui.settings

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import eu.cleartasks.app.backup.MAX_BACKUP_BYTES
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException

const val MAX_IMPORT_BYTES = MAX_BACKUP_BYTES

/** The files the user picks in Android's dialogs. Whatever goes wrong is thrown. */
interface Documents {
    suspend fun write(uri: Uri, text: String)

    /** Null above [MAX_IMPORT_BYTES]. */
    suspend fun read(uri: Uri): ByteArray?
    suspend fun name(uri: Uri): String?
}

class SystemDocuments(context: Context) : Documents {
    private val resolver = context.contentResolver

    override suspend fun write(uri: Uri, text: String) = withContext(Dispatchers.IO) {
        // Truncated, because the user may have picked an existing, longer file.
        val stream = resolver.openOutputStream(uri, "wt") ?: throw FileNotFoundException("$uri")
        try {
            stream.use { it.write(text.toByteArray()) }
        } catch (e: Exception) {
            // Half a file would look like a whole one.
            runCatching { DocumentsContract.deleteDocument(resolver, uri) }
            throw e
        }
    }

    override suspend fun read(uri: Uri): ByteArray? = withContext(Dispatchers.IO) {
        val stream = resolver.openInputStream(uri) ?: throw FileNotFoundException("$uri")
        stream.use {
            val bytes = ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = it.read(buffer)
                if (count < 0) break
                bytes.write(buffer, 0, count)
                if (bytes.size() > MAX_IMPORT_BYTES) return@withContext null
            }
            bytes.toByteArray()
        }
    }

    override suspend fun name(uri: Uri): String? = withContext(Dispatchers.IO) {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }
    }
}
