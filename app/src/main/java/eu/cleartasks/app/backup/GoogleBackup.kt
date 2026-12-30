package eu.cleartasks.app.backup

import android.annotation.SuppressLint
import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteException
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.content.edit
import java.io.File

/**
 * Whether Android may put the tasks into the user's Google account. In preferences of its own, as the agent
 * runs without [eu.cleartasks.app.App] and has to know at once.
 */
class GoogleBackup(context: Context, apiLevel: Int = Build.VERSION.SDK_INT) {
    private val preferences = context.getSharedPreferences("google_backup", Context.MODE_PRIVATE)

    /** Android 8 cannot tell whether a backup is encrypted. */
    val available: Boolean = apiLevel >= Build.VERSION_CODES.P

    var on: Boolean
        get() = available && preferences.getBoolean("on", false)
        // At once: the agent may run in another process.
        set(value) = preferences.edit(commit = true) { putBoolean("on", value) }

    /** Android has filled the app, and some of the settings are still about the old phone. */
    var restored: Boolean
        get() = preferences.getBoolean("restored", false)
        set(value) = preferences.edit(commit = true) { putBoolean("restored", value) }
}

/**
 * Nothing leaves the phone unless the switch is [on], not even straight to a new phone. What goes to a server
 * must also be encrypted on the phone, which takes a screen lock.
 */
@SuppressLint("InlinedApi")
internal fun mayLeave(on: Boolean, apiLevel: Int, transportFlags: Int): Boolean {
    val safe = BackupAgent.FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED or BackupAgent.FLAG_DEVICE_TO_DEVICE_TRANSFER
    return on && apiLevel >= Build.VERSION_CODES.P && transportFlags and safe != 0
}

/** Hands the files named in the backup rules to Android, if [mayLeave] says so. */
class TasksBackupAgent : BackupAgent() {
    override fun onFullBackup(data: FullBackupDataOutput) {
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) data.transportFlags else 0
        if (!mayLeave(GoogleBackup(this).on, Build.VERSION.SDK_INT, flags)) return
        gatherChanges()
        super.onFullBackup(data)
    }

    /** Brings what is still in the log of the database into its file, so that both are copied as one state. */
    private fun gatherChanges() {
        val file = getDatabasePath(DATABASE)
        if (!file.exists()) return
        try {
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
                db.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { it.moveToFirst() }
            }
        } catch (e: SQLiteException) {
            // The log is copied too.
            Log.w("TasksBackupAgent", "Cannot gather the changes", e)
        }
    }

    /** The log of the database that was here before must not be taken for that of the restored one. */
    override fun onRestoreFile(
        data: ParcelFileDescriptor, size: Long, destination: File?, type: Int, mode: Long, mtime: Long,
    ) {
        if (destination?.name == DATABASE) {
            listOf("-wal", "-shm").forEach { File(destination.path + it).delete() }
        }
        super.onRestoreFile(data, size, destination, type, mode, mtime)
    }

    override fun onRestoreFinished() {
        GoogleBackup(this).restored = true
    }

    // Only for key-value backups, which the manifest rules out.
    override fun onBackup(old: ParcelFileDescriptor?, data: BackupDataOutput?, new: ParcelFileDescriptor?) = Unit

    override fun onRestore(data: BackupDataInput?, appVersionCode: Int, new: ParcelFileDescriptor?) = Unit
}

private const val DATABASE = "tasks.db"
