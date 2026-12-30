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
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.UndoToken
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/** Where other apps find the tasks. */
fun tasksUri(context: Context): Uri = Uri.parse("content://${context.packageName}.tasks")

/**
 * The open tasks for other apps, in the form of OpenTasks (ADR 0004). They can read them and check
 * them off, and take that back, once the user has allowed it; the permissions are in the manifest. Shopping lists stay
 * out. SQL filters are not understood and refused, so that nobody takes all tasks for the filtered ones.
 */
open class TasksProvider : ContentProvider() {
    protected open val repository: TaskRepository
        get() = (context!!.applicationContext as App).repository

    /** The last check-off of each task. In memory only: without the app there is nothing to undo. */
    private val checkedOff = ConcurrentHashMap<Long, UndoToken>()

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

    /**
     * Checks a task off, or takes the last check-off that came through here back; there are no other
     * changes. Zero when the task is gone, done or due at another time by now, or there is nothing to take back.
     */
    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
        require(selection == null) { "Filters are not supported" }
        val path = uri.pathSegments
        if (path.size != 2 || path[0] != TaskColumns.TASKS) unknown(uri)
        val id = path[1].toLongOrNull() ?: unknown(uri)
        val status = values?.takeIf { it.keySet() == setOf(TaskColumns.STATUS) }?.getAsInteger(TaskColumns.STATUS)
        require(status == TaskColumns.STATUS_COMPLETED || status == TaskColumns.STATUS_NEEDS_ACTION) { "Tasks can only be checked off" }
        val seen = uri.getQueryParameter(TaskColumns.SEEN_DUE)
        if (status == TaskColumns.STATUS_NEEDS_ACTION) return takeBack(id, seen)
        return runBlocking {
            val task = repository.task(id) ?: return@runBlocking 0
            val list = repository.lists.first().firstOrNull { it.id == task.listId }
            if (list?.kind != ListKind.TASKS) return@runBlocking 0
            if (!task.wasSeen(seen)) return@runBlocking 0
            val token = repository.checkOff(id, task.due) ?: return@runBlocking 0
            checkedOff[id] = token
            1
        }
    }

    /** [seen] is the due date from before the check-off, so a late call does not take back another one. */
    private fun takeBack(id: Long, seen: String?): Int {
        val token = checkedOff[id]?.takeIf { it.before.wasSeen(seen) } ?: return 0
        if (!checkedOff.remove(id, token)) return 0
        return runBlocking {
            if (repository.task(id) == null) return@runBlocking 0
            repository.undo(token)
            1
        }
    }

    private fun Task.wasSeen(due: String?): Boolean =
        due == null || due == this.due?.millis(ZoneId.systemDefault())?.toString()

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
