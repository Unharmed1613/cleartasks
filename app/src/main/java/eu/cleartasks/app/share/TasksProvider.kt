package eu.cleartasks.app.share

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import eu.cleartasks.app.App
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.data.TaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.time.ZoneId

/** Where other apps find the tasks. */
fun tasksUri(context: Context): Uri = Uri.parse("content://${context.packageName}.tasks")

/**
 * The open tasks for other apps, in the form of OpenTasks (ADR 0004). They can read them and check
 * them off, once the user has allowed it; the permissions are in the manifest. Shopping lists stay
 * out. SQL filters are not understood and refused, so that nobody takes all tasks for the filtered ones.
 */
open class TasksProvider : ContentProvider() {
    protected open val repository: TaskRepository
        get() = (context!!.applicationContext as App).repository

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor {
        require(selection == null && sortOrder == null) { "Filters and orders are not supported" }
        val path = uri.pathSegments
        val id = if (path.size == 2) path[1].toLongOrNull() ?: unknown(uri) else null
        if (path.size !in 1..2) unknown(uri)
        val lists = runBlocking { repository.lists.first() }.filter { it.kind == ListKind.TASKS }
        val (known, rows) = when (path[0]) {
            TaskColumns.LISTS -> TaskColumns.OF_LISTS to lists.map { it.row() }
            TaskColumns.TASKS -> TaskColumns.OF_TASKS to tasks(lists.associateBy { it.id })
            else -> unknown(uri)
        }
        val columns = projection?.toList() ?: known
        require(known.containsAll(columns)) { "Unknown columns: ${columns - known.toSet()}" }
        val cursor = MatrixCursor(columns.toTypedArray())
        rows.filter { id == null || it[TaskColumns.ID] == id }
            .forEach { row -> cursor.addRow(columns.map { row[it] }) }
        cursor.setNotificationUri(context!!.contentResolver, uri)
        return cursor
    }

    private fun tasks(lists: Map<Long, TaskList>): List<Map<String, Any?>> {
        val zone = ZoneId.systemDefault()
        return runBlocking { repository.allTasks.first() }
            .filter { it.completedAt == null }
            .mapNotNull { task -> lists[task.listId]?.let { task.row(it, zone) } }
    }

    /** Checks a task off, the only change there is. Zero when it is gone, done or due at another time by now. */
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
        require(selection == null) { "Filters are not supported" }
        val path = uri.pathSegments
        if (path.size != 2 || path[0] != TaskColumns.TASKS) unknown(uri)
        val id = path[1].toLongOrNull() ?: unknown(uri)
        require(
            values != null && values.keySet() == setOf(TaskColumns.STATUS) &&
                values.getAsInteger(TaskColumns.STATUS) == TaskColumns.STATUS_COMPLETED,
        ) { "Tasks can only be checked off" }
        return runBlocking {
            val task = repository.task(id) ?: return@runBlocking 0
            val list = repository.lists.first().firstOrNull { it.id == task.listId }
            if (list?.kind != ListKind.TASKS) return@runBlocking 0
            val seen = uri.getQueryParameter(TaskColumns.SEEN_DUE)
            if (seen != null && seen != task.due?.millis(ZoneId.systemDefault())?.toString()) return@runBlocking 0
            if (repository.checkOff(id, task.due) == null) 0 else 1
        }
    }

    override fun getType(uri: Uri): String {
        val table = uri.pathSegments.firstOrNull()?.takeIf { it == TaskColumns.LISTS || it == TaskColumns.TASKS } ?: unknown(uri)
        return if (uri.pathSegments.size == 2) "vnd.android.cursor.item/vnd.cleartasks.$table"
        else "vnd.android.cursor.dir/vnd.cleartasks.$table"
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri = throw UnsupportedOperationException("Tasks can only be checked off")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Tasks can only be checked off")

    private fun unknown(uri: Uri): Nothing = throw IllegalArgumentException("Unknown address: $uri")
}

/** The task that an address of [TasksProvider] stands for. */
internal fun taskIdOf(uri: Uri): Long? =
    uri.takeIf { it.pathSegments.size == 2 && it.pathSegments[0] == TaskColumns.TASKS }
        ?.let { runCatching { ContentUris.parseId(it) }.getOrNull() }
