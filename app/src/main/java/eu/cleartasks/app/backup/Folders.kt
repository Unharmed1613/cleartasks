package eu.cleartasks.app.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.system.ErrnoException
import android.system.OsConstants
import androidx.core.net.toUri
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.io.InputStream

/** The folder is gone, or the app may no longer use it. Only choosing one again helps. */
class FolderGoneException(cause: Throwable? = null) : IOException("No folder", cause)

/** The folder on the phone that the user has picked, named by the address that Android gave for it. */
interface FolderAccess {
    /** Keeps the access for good and returns what the user knows the folder as. */
    @Throws(IOException::class)
    fun keep(folder: String): String

    /** Gives the access back. The files stay. */
    fun release(folder: String)

    fun filesIn(folder: String): BackupFiles
}

private const val ACCESS = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
private const val PHONE_STORAGE = "com.android.externalstorage.documents"

class SystemFolders(private val context: Context) : FolderAccess {
    override fun keep(folder: String): String = reaching {
        val tree = folder.toUri()
        context.contentResolver.takePersistableUriPermission(tree, ACCESS)
        nameOf(tree)
    }

    override fun release(folder: String) = try {
        context.contentResolver.releasePersistableUriPermission(folder.toUri(), ACCESS)
    } catch (_: SecurityException) {
        // Android has taken it back already.
    }

    override fun filesIn(folder: String): BackupFiles = FolderFiles(TreeDocuments(context, folder.toUri()))

    /** The path, where that can be told: many folders are called the same. */
    private fun nameOf(tree: Uri): String {
        val id = DocumentsContract.getTreeDocumentId(tree)
        val path = if (tree.authority == PHONE_STORAGE) id.substringAfter(':') else ""
        return path.ifEmpty {
            val folder = DocumentsContract.buildDocumentUriUsingTree(tree, id)
            context.contentResolver.query(folder, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: id
        }
    }
}

/** The files in a folder, as far as Android's storage goes: each by a handle that a new name may change. */
internal interface Documents<D> {
    /** By their names; folders are left out. */
    fun all(): Map<String, D>
    fun create(name: String): D
    fun read(document: D): ByteArray
    fun write(document: D, content: ByteArray)
    fun rename(document: D, name: String)

    /** One that is gone already is fine. */
    fun remove(document: D)
}

/** Neither is a name that a backup can have. */
private const val NEW = ".part.ics"
private const val OLD = ".old.ics"

internal class FolderFiles<D>(private val documents: Documents<D>) : BackupFiles {
    override suspend fun list(): List<String> = reaching { documents.all().keys.toList() }

    override suspend fun read(name: String): ByteArray =
        reaching { documents.read(documents.all()[name] ?: throw IOException("No $name")) }

    /** The old file goes only once the new one is whole and in its place. */
    override suspend fun write(name: String, content: ByteArray) = reaching {
        recover(name)
        try {
            val made = documents.create(aside(name, NEW))
            documents.write(made, content)
            if (!documents.read(made).contentEquals(content)) throw IOException("Not all was written")
            documents.all()[name]?.let { documents.rename(it, aside(name, OLD)) }
            documents.rename(made, name)
            if (name !in documents.all()) throw IOException("Not renamed")
        } catch (e: Exception) {
            try {
                recover(name)
            } catch (_: Exception) {
                // The next time.
            }
            throw e
        }
        documents.all()[aside(name, OLD)]?.let(documents::remove)
        Unit
    }

    override suspend fun delete(name: String) = reaching { documents.all()[name]?.let(documents::remove) ?: Unit }

    /** Puts back or clears away what a backup of this installation left that did not get to its end. */
    private fun recover(name: String) {
        val installation = name.removeSuffix(".ics").takeLast(5)
        val files = documents.all()
        for ((left, document) in files) {
            if (left.endsWith("$installation$NEW")) documents.remove(document)
            if (!left.endsWith("$installation$OLD")) continue
            val home = left.removeSuffix(OLD) + ".ics"
            if (home in files) documents.remove(document) else documents.rename(document, home)
        }
    }

    private fun aside(name: String, state: String) = name.removeSuffix(".ics") + state
}

private class TreeDocuments(context: Context, private val tree: Uri) : Documents<Uri> {
    private val resolver = context.contentResolver

    override fun all(): Map<String, Uri> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE)
        // No answer must not pass for an empty folder.
        val cursor = resolver.query(children, columns, null, null, null) ?: throw FolderGoneException()
        return cursor.use {
            buildMap {
                while (it.moveToNext()) {
                    if (it.getString(2) == Document.MIME_TYPE_DIR) continue
                    val name = it.getString(1) ?: continue
                    put(name, DocumentsContract.buildDocumentUriUsingTree(tree, it.getString(0)))
                }
            }
        }
    }

    override fun create(name: String): Uri {
        val folder = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        return DocumentsContract.createDocument(resolver, folder, "text/calendar", name) ?: throw FolderGoneException()
    }

    override fun read(document: Uri): ByteArray =
        (resolver.openInputStream(document) ?: throw IOException("Cannot read")).use { it.readBackup() }

    override fun write(document: Uri, content: ByteArray) =
        (resolver.openOutputStream(document, "wt") ?: throw IOException("Cannot write")).use { it.write(content) }

    override fun rename(document: Uri, name: String) {
        DocumentsContract.renameDocument(resolver, document, name)
    }

    override fun remove(document: Uri) {
        try {
            DocumentsContract.deleteDocument(resolver, document)
        } catch (_: FileNotFoundException) {
            // Gone already.
        }
    }
}

private fun InputStream.readBackup(): ByteArray {
    val content = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) return content.toByteArray()
        content.write(buffer, 0, count)
        if (content.size() > MAX_BACKUP_BYTES) throw IOException("The file is too long")
    }
}

/** Android's storage answers in many ways that a folder is not there. */
private inline fun <T> reaching(block: () -> T): T = try {
    block()
} catch (e: FileNotFoundException) {
    throw FolderGoneException(e)
} catch (e: IOException) {
    throw if (generateSequence<Throwable>(e) { it.cause }.any { it.isForWantOfRoom }) StorageFullException() else e
} catch (e: SecurityException) {
    throw FolderGoneException(e)
} catch (e: IllegalArgumentException) {
    throw FolderGoneException(e)
} catch (e: IllegalStateException) {
    throw IOException(e)
} catch (e: UnsupportedOperationException) {
    throw IOException(e)
}

private val Throwable.isForWantOfRoom: Boolean
    get() = this is ErrnoException && (errno == OsConstants.ENOSPC || errno == OsConstants.EDQUOT)
