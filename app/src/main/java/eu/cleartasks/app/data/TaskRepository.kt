package eu.cleartasks.app.data

import androidx.room.withTransaction
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.reminderAt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.UUID
import eu.cleartasks.app.core.checkOff as checkOffTask
import eu.cleartasks.app.core.reopen as reopenTask

/** What [TaskRepository.undo] needs to take a check-off back. */
class UndoToken internal constructor(internal val before: Task, internal val copyId: Long?)

/**
 * The only way to the stored lists and tasks. [onChanged] is called after a change has been
 * committed, and not by calls that changed nothing.
 */
class TaskRepository(
    private val db: TasksDb,
    private val settings: Settings,
    private val clock: () -> ZonedDateTime,
    private val onChanged: suspend () -> Unit,
) {
    private val listDao = db.lists()
    private val taskDao = db.tasks()

    val lists: Flow<List<TaskList>> = listDao.all().map { rows -> rows.map { it.toTaskList() } }

    /** Open and done. */
    fun tasks(listId: Long): Flow<List<Task>> =
        taskDao.inList(listId).map { rows -> rows.map { it.toTask() } }

    /** All lists. */
    val openWithDue: Flow<List<Task>> = taskDao.openWithDue().map { rows -> rows.map { it.toTask() } }

    suspend fun task(id: Long): Task? = taskDao.get(id)?.toTask()

    suspend fun ensureFirstList(name: String) {
        val added = db.withTransaction {
            (listDao.count() == 0).also { if (it) insertList(name) }
        }
        if (added) onChanged()
    }

    suspend fun addList(name: String): Long = insertList(name).also { onChanged() }

    suspend fun renameList(id: Long, name: String) {
        if (listDao.rename(id, name) > 0) onChanged()
    }

    suspend fun setSortOrder(id: Long, order: SortOrder) {
        if (listDao.setSortOrder(id, order.name) > 0) onChanged()
    }

    /** False for the last list, which stays. */
    suspend fun deleteList(id: Long): Boolean {
        var deleted = 0
        val allowed = db.withTransaction {
            (listDao.count() > 1).also { if (it) deleted = listDao.delete(id) }
        }
        if (deleted > 0) onChanged()
        return allowed
    }

    /** Open and done. */
    suspend fun taskCount(listId: Long): Int = taskDao.count(listId)

    /**
     * Inserts a task with id 0, updates any other; returns the id. A task that has been deleted
     * meanwhile is not brought back.
     */
    suspend fun save(task: Task): Long {
        val defaultTime = settings.defaultReminderTime.first()
        var changed = false
        val id = db.withTransaction {
            val now = clock()
            val new = task.id == 0L
            val stored = if (new) null else taskDao.get(task.id)?.toTask()
            if (!new && stored == null) return@withTransaction task.id

            val reminded =
                if (stored != null && stored.due == task.due && stored.remind == task.remind) {
                    stored.reminded
                } else {
                    isHandled(task, defaultTime, now)
                }
            val row = task.copy(reminded = reminded, modifiedAt = now.toInstant()).toEntity()
            changed = true
            if (new) {
                taskDao.insert(row)
            } else {
                taskDao.update(row)
                task.id
            }
        }
        if (changed) onChanged()
        return id
    }

    suspend fun delete(id: Long) {
        if (taskDao.delete(id) > 0) onChanged()
    }

    /** Null when the task is done or gone, or no longer due when the user saw it ([seenDue]). */
    suspend fun checkOff(id: Long, seenDue: Due?): UndoToken? {
        val token = db.withTransaction {
            val task = taskDao.get(id)?.toTask()
            if (task == null || task.completedAt != null || task.due != seenDue) {
                return@withTransaction null
            }
            val result = checkOffTask(task, clock(), ::newUid)
            taskDao.update(result.task.toEntity())
            val copyId = result.doneCopy?.let { taskDao.insert(it.toEntity()) }
            UndoToken(before = task, copyId = copyId)
        }
        if (token != null) onChanged()
        return token
    }

    /** Does nothing once the task, or the list it was in, has been deleted. */
    suspend fun undo(token: UndoToken) {
        val changed = db.withTransaction {
            val current = taskDao.get(token.before.id)
            val before = token.before.toEntity()
            if (current == null || !listDao.exists(before.listId)) return@withTransaction false
            taskDao.update(before)
            val copyDeleted = token.copyId != null && taskDao.delete(token.copyId) > 0
            copyDeleted || current != before
        }
        if (changed) onChanged()
    }

    suspend fun reopen(id: Long) {
        val defaultTime = settings.defaultReminderTime.first()
        val changed = db.withTransaction {
            val task = taskDao.get(id)?.toTask()
            if (task?.completedAt == null) return@withTransaction false
            taskDao.update(reopenTask(task, clock(), defaultTime).toEntity())
            true
        }
        if (changed) onChanged()
    }

    suspend fun clearDone(listId: Long) {
        if (taskDao.deleteDone(listId) > 0) onChanged()
    }

    /** Open, with a due date, to be reminded of and not yet dealt with. */
    suspend fun remindable(): List<Task> = taskDao.remindable().map { it.toTask() }

    /** Does not call [onChanged]: it is the reminders themselves that call this. */
    suspend fun markReminded(ids: List<Long>) {
        // Old Android versions limit the number of values in one statement.
        db.withTransaction { ids.chunked(900).forEach { taskDao.markReminded(it) } }
    }

    /** Tasks without a time whose reminder the new time puts in the past are not reminded of. */
    suspend fun setDefaultReminderTime(time: LocalTime) {
        val timeChanged = settings.defaultReminderTime.first() != time
        settings.setDefaultReminderTime(time)
        val marked = db.withTransaction {
            val now = clock()
            val passed = taskDao.remindable().map { it.toTask() }
                .filter { it.due?.time == null && isHandled(it, time, now) }
                .map { it.id }
            markReminded(passed)
            passed.size
        }
        if (timeChanged || marked > 0) onChanged()
    }

    private suspend fun insertList(name: String): Long =
        listDao.insert(TaskList(uid = newUid(), name = name, createdAt = clock().toInstant()).toEntity())

    /** The reminder's moment has come, so it must not be shown any more. */
    private fun isHandled(task: Task, defaultTime: LocalTime, now: ZonedDateTime): Boolean {
        val reminder = reminderAt(task, defaultTime)
        return reminder != null && reminder <= now.toLocalDateTime()
    }

    private fun newUid(): String = UUID.randomUUID().toString()
}
