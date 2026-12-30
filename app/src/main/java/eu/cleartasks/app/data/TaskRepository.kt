package eu.cleartasks.app.data

import androidx.room.withTransaction
import eu.cleartasks.app.core.CleanUp
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.RemindAgain
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.TagCount
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.before
import eu.cleartasks.app.core.checkOff as checkOffTask
import eu.cleartasks.app.core.cleanTag
import eu.cleartasks.app.core.countTags
import eu.cleartasks.app.core.ics.IcsFile
import eu.cleartasks.app.core.ics.ImportPlan
import eu.cleartasks.app.core.ics.planImport
import eu.cleartasks.app.core.ics.writeIcs
import eu.cleartasks.app.core.moved
import eu.cleartasks.app.core.placedAsShown
import eu.cleartasks.app.core.reminderAt
import eu.cleartasks.app.core.reopen as reopenTask
import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.core.shopping.Good
import eu.cleartasks.app.core.tagKey
import eu.cleartasks.app.core.undoneSubtasks
import eu.cleartasks.app.core.unifyTags
import java.text.Collator
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** What [TaskRepository.undo] needs to take a check-off or a snooze back. */
class UndoToken internal constructor(
    internal val before: Task,
    internal val after: Task,
    internal val copyId: Long?,
)

/** What [TaskRepository.undoSwitch] needs to bring back the order a list had before a task was dragged. */
class SwitchedOrder internal constructor(
    val listId: Long,
    internal val order: SortOrder,
    internal val positions: Map<Long, Long?>,
)

/** A task has been moved; [switched] if that made the order of its list the user's own. */
class Moved internal constructor(val switched: SwitchedOrder?)

/** All lists and tasks as an iCalendar file; [count] is the number of tasks. */
data class ExportedTasks(val text: String, val count: Int)

/** [remindersAhead]: an open task that was imported is still to be reminded of. */
data class ImportDone(val plan: ImportPlan, val remindersAhead: Boolean)

/**
 * The only way to the stored lists and tasks. [onChanged] is called after a change has been
 * committed, and not by calls that changed nothing. A change that has been started is finished,
 * [onChanged] included, even when the caller is cancelled: a screen that closes must not leave
 * the reminders behind what is stored.
 */
class TaskRepository(
    private val db: TasksDb,
    private val settings: Settings,
    private val clock: () -> ZonedDateTime,
    private val language: () -> String = { Locale.getDefault().language },
    private val onChanged: suspend () -> Unit,
) {
    private val listDao = db.lists()
    private val taskDao = db.tasks()
    private val shopping = ShoppingStore(listDao, taskDao, db.goods(), language)

    val lists: Flow<List<TaskList>> = listDao.all().map { rows -> rows.map { it.toTaskList() } }

    /** Open and done. */
    fun tasks(listId: Long): Flow<List<Task>> =
        taskDao.inList(listId).map { rows -> rows.map { it.toTask() } }

    /** All lists. */
    val openWithDue: Flow<List<Task>> = taskDao.openWithDue().map { rows -> rows.map { it.toTask() } }

    /** All lists, open and done. */
    val allTasks: Flow<List<Task>> = taskDao.all().map { rows -> rows.map { it.toTask() } }

    /** All tags that a task has, the most used first. */
    val tags: Flow<List<TagCount>> =
        taskDao.tags().map { rows -> countTags(rows.flatMap(::tagsOf)) }.distinctUntilChanged()

    suspend fun task(id: Long): Task? = taskDao.get(id)?.toTask()

    suspend fun ensureFirstList(name: String): Unit = withContext(NonCancellable) {
        val added = db.withTransaction {
            (listDao.countForTasks() == 0).also { if (it) insertList(name) }
        }
        if (added) onChanged()
    }

    suspend fun addList(name: String, kind: ListKind = ListKind.TASKS): Long = withContext(NonCancellable) {
        insertList(name, kind).also { onChanged() }
    }

    /** The list for tasks of this name, which is added if there is none. */
    suspend fun listNamed(name: String): Long = withContext(NonCancellable) {
        var added = false
        val id = db.withTransaction {
            lists.first().firstOrNull { it.kind == ListKind.TASKS && it.name == name }?.id
                ?: insertList(name).also { added = true }
        }
        if (added) onChanged()
        id
    }

    suspend fun renameList(id: Long, name: String): Unit = withContext(NonCancellable) {
        if (listDao.rename(id, name) > 0) onChanged()
    }

    /**
     * The user's own order starts out as the one that was shown. Once an open task has a place in it,
     * it is the user's, and only shown again.
     */
    suspend fun setSortOrder(id: Long, order: SortOrder): Unit = withContext(NonCancellable) {
        val changed = db.withTransaction {
            val old = listDao.sortOrder(id) ?: return@withTransaction false
            if (listDao.setSortOrder(id, order.name) == 0) return@withTransaction false
            val tasks = tasks(id).first()
            val open = tasks.filter { it.completedAt == null }
            if (order == SortOrder.MANUAL && open.none { it.position != null }) {
                // Above the done tasks that have a place, as after an import.
                val first = (tasks.mapNotNull { it.position }.minOrNull() ?: 0) - open.size
                open.placedAsShown(SortOrder.valueOf(old), Collator.getInstance(), clock().toLocalDateTime(), first)
                    .forEach { taskDao.setPosition(it.id, it.position) }
            }
            true
        }
        if (changed) onChanged()
    }

    /**
     * Puts an open task next to its [neighbour] in the user's own order; null where that means
     * nothing any more. A list in another order takes over the one that was shown, in place of an
     * older one of the user's. The task does not count as changed: at an import a version that was
     * only moved would win over one with other content.
     */
    suspend fun moveTask(id: Long, neighbour: Long, below: Boolean): Moved? = withContext(NonCancellable) {
        val moved = db.withTransaction {
            val listId = taskDao.get(id)?.task?.listId ?: return@withTransaction null
            val order = SortOrder.valueOf(listDao.sortOrder(listId)!!)
            val tasks = tasks(listId).first()
            val shown = if (order == SortOrder.MANUAL) tasks else {
                val (open, done) = tasks.partition { it.completedAt == null }
                open.placedAsShown(order, Collator.getInstance(), clock().toLocalDateTime()) + done
            }
            val changes = shown.moved(id, neighbour, below) ?: return@withTransaction null
            // Later ones win: a task that has moved goes by its last place.
            val placed = if (order == SortOrder.MANUAL) changes else shown + changes
            placed.forEach { taskDao.setPosition(it.id, it.position) }
            if (order == SortOrder.MANUAL) return@withTransaction Moved(null)
            listDao.setSortOrder(listId, SortOrder.MANUAL.name)
            Moved(SwitchedOrder(listId, order, tasks.associate { it.id to it.position }))
        }
        if (moved != null) onChanged()
        moved
    }

    /** The list is sorted as before, and an older order of the user's own is back. */
    suspend fun undoSwitch(switched: SwitchedOrder): Unit = withContext(NonCancellable) {
        val changed = db.withTransaction {
            // Sorted in another way since then, the list stays so.
            if (listDao.sortOrder(switched.listId) != SortOrder.MANUAL.name) return@withTransaction false
            listDao.setSortOrder(switched.listId, switched.order.name)
            switched.positions.forEach { (id, position) -> taskDao.setPosition(id, position) }
            true
        }
        if (changed) onChanged()
    }

    /** The only two ways to write a task: with its subtasks. */
    private suspend fun insert(task: Task): Long =
        taskDao.insert(task.toEntity()).also { taskDao.insertSubtasks(task.subtaskEntities(it)) }

    private suspend fun update(task: Task) {
        taskDao.update(task.toEntity())
        val subtasks = task.subtaskEntities(task.id)
        if (taskDao.subtasks(task.id) == subtasks) return
        taskDao.deleteSubtasks(task.id)
        taskDao.insertSubtasks(subtasks)
    }

    /** [task] at the top of its list, if that has an order of the user's own. */
    private suspend fun onTop(task: Task): Task {
        val top = taskDao.topPosition(task.listId)
        val own = top != null || listDao.sortOrder(task.listId) == SortOrder.MANUAL.name
        return task.copy(position = if (own) (top ?: 0) - 1 else null)
    }

    /** A task that is back keeps its place; one that never had any comes to the top. */
    private suspend fun inPlace(task: Task): Task = if (task.position == null) onTop(task) else task

    suspend fun setListColor(id: Long, color: ListColor?): Unit = withContext(NonCancellable) {
        if (listDao.setColor(id, color?.name) > 0) onChanged()
    }

    /** False for the last list for tasks, which stays. */
    suspend fun deleteList(id: Long): Boolean = withContext(NonCancellable) {
        var deleted = 0
        val allowed = db.withTransaction {
            (shopping.isShoppingList(id) || listDao.countForTasks() > 1).also { if (it) deleted = listDao.delete(id) }
        }
        if (deleted > 0) onChanged()
        allowed
    }

    /** Open and done. */
    suspend fun taskCount(listId: Long): Int = taskDao.count(listId)

    /**
     * Inserts a task with id 0, updates any other; returns the id. A task that has been deleted
     * meanwhile is not brought back.
     */
    suspend fun save(task: Task): Long = withContext(NonCancellable) {
        val defaultTime = settings.defaultReminderTime.first()
        var changed = false
        val id = db.withTransaction {
            val now = clock()
            val new = task.id == 0L
            val stored = if (new) null else taskDao.get(task.id)?.toTask()
            if (!new && stored == null) return@withTransaction task.id

            val placed = when {
                stored == null -> onTop(task)
                // A task would lose its date on a shopping list, so it stays where it is.
                stored.listId == task.listId || listDao.kind(task.listId) != listDao.kind(stored.listId) ->
                    task.copy(listId = stored.listId, position = stored.position)
                else -> onTop(task)
            }
            val tagged = if (task.tags.isEmpty() || task.tags == stored?.tags) placed
                else placed.copy(tags = unifyTags(task.tags, tags.first().map { it.name }))
            val reminding = withReminderOf(stored, tagged, defaultTime, now)
            // Another order of the subtasks alone does not count as a change, as with tasks.
            val onlyMoved = stored != null && reminding.subtasks != stored.subtasks &&
                reminding.copy(subtasks = stored.subtasks) == stored &&
                reminding.subtasks.toSet() == stored.subtasks.toSet()
            val saved = if (onlyMoved) reminding else reminding.copy(modifiedAt = now.toInstant())
            changed = true
            if (new) {
                insert(saved)
            } else {
                update(saved)
                task.id
            }
        }
        if (changed) onChanged()
        id
    }

    /** Inserts new tasks of one list, which stand there in this order. */
    suspend fun addTasks(tasks: List<Task>): Entered = withContext(NonCancellable) {
        val defaultTime = settings.defaultReminderTime.first()
        val added = db.withTransaction {
            val now = clock()
            val names = this@TaskRepository.tags.first().map { it.name }.toMutableList()
            val last = tasks.lastOrNull()?.let { onTop(it).position }
            tasks.mapIndexed { index, task ->
                val tags = unifyTags(task.tags, names)
                names += tags
                val placed = task.copy(position = last?.let { it - tasks.lastIndex + index }, tags = tags)
                val id = insert(withReminderOf(null, placed, defaultTime, now).copy(modifiedAt = now.toInstant()))
                taskDao.get(id)!!.toTask()
            }
        }
        if (added.isNotEmpty()) onChanged()
        Entered(added)
    }

    /** Takes back what was entered; what has been changed since stays. */
    suspend fun undoEntered(entered: Entered): Unit = withContext(NonCancellable) {
        if (db.withTransaction { shopping.undo(entered) }) onChanged()
    }

    /**
     * Puts [lines] on a shopping list, where each good stands once: one that is there takes the new
     * quantity over, and one that was bought comes back. Null if there is no such list.
     */
    suspend fun addGoods(listId: Long, lines: List<String>): GoodsEntered? = withContext(NonCancellable) {
        db.withTransaction { shopping.add(listId, lines, clock().toInstant()) }?.also { onChanged() }
    }

    /** Changes an entry of a shopping list. Null when it is gone. A null [department] is not touched. */
    suspend fun saveGoods(id: Long, listId: Long, title: String, department: Department?): GoodsEntered? =
        withContext(NonCancellable) {
            db.withTransaction { shopping.save(id, listId, title, department, clock().toInstant()) }
                ?.also { onChanged() }
        }

    /** All goods that have ever been entered, the forgotten ones too. */
    val goods: Flow<List<Good>> = db.goods().all().map { rows -> rows.map { it.toGood() } }

    /** The good is not suggested any more until it is entered again. */
    suspend fun forgetGood(key: String): Unit = db.goods().forget(key)

    suspend fun setDepartments(listId: Long, order: List<Department>): Unit = withContext(NonCancellable) {
        if (listDao.setDepartments(listId, order.stored()) > 0) onChanged()
    }

    /**
     * Gives a tag another name, or joins it with the tag that has this name already, which keeps
     * its spelling. Returns the number of tasks changed.
     */
    suspend fun renameTag(from: String, to: String): Int {
        val name = cleanTag(to) ?: return 0
        return changeTag(from) { known ->
            known.firstOrNull { tagKey(it) == tagKey(name) && tagKey(it) != tagKey(from) } ?: name
        }
    }

    /** Takes a tag from all tasks, which stay. Returns their number. */
    suspend fun deleteTag(name: String): Int = changeTag(name) { null }

    /** [to] gets the names of all tags; null takes the tag away. */
    private suspend fun changeTag(from: String, to: (List<String>) -> String?): Int = withContext(NonCancellable) {
        val changed = db.withTransaction {
            val now = clock().toInstant()
            val name = to(tags.first().map { it.name })
            allTasks.first().mapNotNull { task ->
                val tags = task.tags.mapNotNull { if (tagKey(it) == tagKey(from)) name else it }.distinctBy(::tagKey)
                task.copy(tags = tags, modifiedAt = now).takeIf { tags != task.tags }
            }.onEach { update(it) }.size
        }
        if (changed > 0) onChanged()
        changed
    }

    suspend fun exportIcs(): ExportedTasks {
        val defaultTime = settings.defaultReminderTime.first()
        return db.withTransaction {
            val tasks = allTasks.first()
            val goods = goods.first().sortedBy { it.key }
            ExportedTasks(writeIcs(lists.first(), tasks, goods, defaultTime, clock().toInstant()), tasks.size)
        }
    }

    /** What [importFile] would do now; stores nothing. */
    suspend fun previewImport(file: IcsFile, fallbackName: String): ImportPlan =
        db.withTransaction { plan(file, fallbackName, clock()) }

    /** All of it or nothing. Plans anew, because something may have changed since the preview. */
    suspend fun importFile(file: IcsFile, fallbackName: String): ImportDone = withContext(NonCancellable) {
        val defaultTime = settings.defaultReminderTime.first()
        val done = db.withTransaction {
            val now = clock()
            val plan = plan(file, fallbackName, now)
            if (plan.changesNothing) return@withTransaction ImportDone(plan, remindersAhead = false)

            plan.adopted.forEach { listDao.update(it.toEntity()) }
            plan.newLists.forEach { listDao.insert(it.toEntity()) }
            plan.goods.forEach { db.goods().put(it.toEntity()) }
            val listIds = lists.first().associate { it.uid to it.id }
            var ahead = false
            for ((planned, listUid) in plan.inserts + plan.updates) {
                val stored = if (planned.id == 0L) null else taskDao.get(planned.id)?.toTask()
                val task = imported(stored, planned.copy(listId = listIds.getValue(listUid)), defaultTime, now)
                if (stored == null) insert(task) else update(task)
                if (reminderAt(task, defaultTime) != null && !task.reminded) ahead = true
            }
            ImportDone(plan, ahead)
        }
        if (!done.plan.changesNothing) onChanged()
        done
    }

    private suspend fun plan(file: IcsFile, fallbackName: String, now: ZonedDateTime): ImportPlan =
        planImport(
            file, fallbackName, lists.first(), allTasks.first(), goods.first(), language(), now.toInstant(),
            cleanUpBefore = settings.cleanUp.first().before(now), newUid = ::newUid,
        )

    /** A reminder whose moment has passed does not come any more, unless it is snoozed. */
    private fun imported(stored: Task?, task: Task, defaultTime: LocalTime, now: ZonedDateTime): Task {
        val kept = withReminderOf(stored, task, defaultTime, now)
        if (kept.completedAt != null) return kept.copy(snoozedUntil = null)
        return kept.copy(reminded = kept.reminded || kept.snoozedUntil == null && isHandled(kept, defaultTime, now))
    }

    /** [task] with what is known about its reminder from [stored], which it is to replace. */
    private fun withReminderOf(stored: Task?, task: Task, defaultTime: LocalTime, now: ZonedDateTime): Task {
        val shown = stored != null && stored.due == task.due && stored.shown
        val reminded =
            if (stored != null && stored.due == task.due && stored.remind == task.remind) {
                stored.reminded
            } else {
                shown || isHandled(task, defaultTime, now)
            }
        // A snooze is about the due date it was tapped for.
        val snoozedUntil = stored?.takeIf { it.due == task.due && it.remind && task.remind }?.snoozedUntil
        // A task that was done and comes back open counts anew, as after undoing the check-off.
        val remindedAt = stored?.takeIf {
            it.completedAt == null && it.due == task.due && it.remind == task.remind && it.important == task.important &&
                it.recurrence == task.recurrence
        }?.remindedAt
        return task.copy(reminded = reminded, shown = shown, snoozedUntil = snoozedUntil, remindedAt = remindedAt)
    }

    /** Null when the task was gone already. */
    suspend fun delete(id: Long): DeletedTask? = withContext(NonCancellable) {
        val deleted = db.withTransaction {
            taskDao.get(id)?.also { taskDao.delete(id) }?.let { DeletedTask(it.toTask()) }
        }
        if (deleted != null) onChanged()
        deleted
    }

    /**
     * Null when the task is done or gone, or no longer due when it was seen ([seenDue]), or not [allowed]
     * to go, which is asked last.
     */
    suspend fun deleteOpen(id: Long, seenDue: Due?, allowed: (DeletedTask) -> Boolean): DeletedTask? =
        withContext(NonCancellable) {
            val deleted = db.withTransaction {
                taskDao.get(id)?.toTask()
                    ?.takeIf { it.completedAt == null && it.due == seenDue }
                    ?.let(::DeletedTask)
                    ?.takeIf(allowed)
                    ?.also { taskDao.delete(id) }
            }
            if (deleted != null) onChanged()
            deleted
        }

    /** Brings the very task back, unless it is there already, as after an import, or its list is gone. */
    suspend fun undoDelete(deleted: DeletedTask): Unit = withContext(NonCancellable) {
        val task = deleted.task
        val restored = db.withTransaction {
            (listDao.exists(task.listId) && taskDao.get(task.id) == null && !taskDao.exists(task.uid) &&
                !shopping.hasTwin(task))
                .also { if (it) insert(inPlace(task)) }
        }
        if (restored) onChanged()
    }

    /**
     * The reminder comes back at [until]; the due date stays. Null when the task is done, gone or
     * silent, or no longer due when the reminder said ([seenDue]).
     */
    suspend fun snooze(id: Long, seenDue: Due?, until: Instant): UndoToken? = withContext(NonCancellable) {
        val token = db.withTransaction {
            val task = taskDao.get(id)?.toTask()
            if (task == null || task.completedAt != null || !task.remind || task.due != seenDue) {
                return@withTransaction null
            }
            val snoozed = task.copy(snoozedUntil = until, reminded = false)
            update(snoozed)
            // As it is stored, in milliseconds.
            UndoToken(before = task, after = taskDao.get(id)!!.toTask(), copyId = null)
        }
        if (token != null) onChanged()
        token
    }

    /** Null when the task is done or gone, or no longer due when the user saw it ([seenDue]). */
    suspend fun checkOff(id: Long, seenDue: Due?): UndoToken? = withContext(NonCancellable) {
        val token = db.withTransaction {
            val task = taskDao.get(id)?.toTask()
            if (task == null || task.completedAt != null || task.due != seenDue) {
                return@withTransaction null
            }
            val result = checkOffTask(task, clock(), ::newUid)
            update(result.task)
            val copyId = result.doneCopy?.let { insert(it) }
            shopping.bought(task, clock().toInstant())
            UndoToken(before = task, after = result.task, copyId = copyId)
        }
        if (token != null) onChanged()
        token
    }

    /**
     * Takes back what checking off or snoozing changed; what was edited since stays. Does nothing
     * once the task, or the list it was in, has been deleted.
     */
    suspend fun undo(token: UndoToken): Unit = withContext(NonCancellable) {
        val defaultTime = settings.defaultReminderTime.first()
        val changed = db.withTransaction {
            val current = taskDao.get(token.before.id)?.toTask()
            if (current == null || !listDao.exists(token.before.listId)) return@withTransaction false
            val restored =
                if (token.after.snoozedUntil != null) unsnoozed(current, token)
                else inPlace(undone(current, token, defaultTime))
            if (restored.completedAt != null || !shopping.joinTwin(restored, clock().toInstant())) update(restored)
            val copyDeleted = token.copyId != null && taskDao.delete(token.copyId) > 0
            copyDeleted || restored != current
        }
        if (changed) onChanged()
    }

    /** Only while the snooze still stands: checking off, for one, has ended it. */
    private fun unsnoozed(current: Task, token: UndoToken): Task {
        if (current.due != token.after.due || current.snoozedUntil != token.after.snoozedUntil) return current
        return current.copy(
            snoozedUntil = token.before.snoozedUntil, reminded = token.before.reminded, remindedAt = null,
        )
    }

    private fun undone(current: Task, token: UndoToken, defaultTime: LocalTime): Task {
        val before = token.before
        var task = current.copy(
            completedAt = before.completedAt,
            recurrence = countedBack(current.recurrence, token),
            subtasks = undoneSubtasks(current.subtasks, before.subtasks, token.after.subtasks),
            // An edit since the check-off is the last change, and stays that. Stored are milliseconds.
            modifiedAt =
                if (current.modifiedAt.toEpochMilli() == token.after.modifiedAt.toEpochMilli()) before.modifiedAt
                else current.modifiedAt,
            remindedAt = null,
        )
        // A due date set since then has its own state of reminding.
        if (current.due != token.after.due) return task
        task = task.copy(
            due = before.due,
            shown = before.shown,
            snoozedUntil = before.snoozedUntil.takeIf { current.remind },
        )
        val reminded =
            if (current.remind == before.remind) before.reminded
            else before.shown || isHandled(task, defaultTime, clock())
        return task.copy(reminded = reminded)
    }

    /** The end of the rule as it was before the check-off, unless it has been changed since. */
    private fun countedBack(current: Recurrence?, token: UndoToken): Recurrence? {
        val after = token.after.recurrence
        return when {
            current == after -> token.before.recurrence
            current != null && after != null && current.end == after.end ->
                current.copy(end = token.before.recurrence?.end)
            else -> current
        }
    }

    /**
     * Checks a subtask off or opens it again, which counts as a change of its task too. False when
     * that changes nothing: it is so already, one of the two is gone, or the task is done.
     */
    suspend fun setSubtaskDone(taskId: Long, uid: String, done: Boolean): Boolean = withContext(NonCancellable) {
        val changed = db.withTransaction {
            val task = taskDao.get(taskId)?.toTask()?.takeIf { it.completedAt == null } ?: return@withTransaction false
            val subtask = task.subtasks.firstOrNull { it.uid == uid } ?: return@withTransaction false
            if ((subtask.completedAt != null) == done) return@withTransaction false
            val now = clock().toInstant()
            val toggled = subtask.copy(completedAt = now.takeIf { done }, modifiedAt = now)
            update(task.copy(modifiedAt = now, subtasks = task.subtasks.map { if (it == subtask) toggled else it }))
            true
        }
        if (changed) onChanged()
        changed
    }

    suspend fun reopen(id: Long): Unit = withContext(NonCancellable) {
        val defaultTime = settings.defaultReminderTime.first()
        val changed = db.withTransaction {
            val task = taskDao.get(id)?.toTask()
            if (task?.completedAt == null) return@withTransaction false
            val open = inPlace(reopenTask(task, clock(), defaultTime))
            if (!shopping.joinTwin(open, clock().toInstant())) update(open)
            true
        }
        if (changed) onChanged()
    }

    suspend fun clearDone(listId: Long): Unit = withContext(NonCancellable) {
        if (taskDao.deleteDone(listId) > 0) onChanged()
    }

    /** How many done tasks [choice] would delete at once. */
    suspend fun cleanUpCount(choice: CleanUp): Int =
        choice.before(clock())?.let { taskDao.countDoneBefore(it.toEpochMilli()) } ?: 0

    suspend fun setCleanUp(choice: CleanUp): Unit = withContext(NonCancellable) {
        settings.setCleanUp(choice)
        cleanUp()
    }

    /**
     * Deletes what has been done for as long as the user has set. Does not call [onChanged], which
     * leads here; no reminder and no widget is about a task done that long ago.
     */
    suspend fun cleanUp() {
        settings.cleanUp.first().before(clock())?.let { taskDao.deleteDoneBefore(it.toEpochMilli()) }
    }

    /**
     * Open, with a due date and to be reminded of: those not yet dealt with, and the important and the
     * recurring ones, which can be reminded of again.
     */
    suspend fun remindable(): List<Task> = taskDao.remindable().map { it.toTask() }

    /**
     * Tasks dealt with before anyone noted when, as before an update, count from [now] on, so that they
     * do not all sound at once. So do those from a later moment: the clock has been set back. Does not
     * call [onChanged], as [markReminded].
     */
    suspend fun startCounting(now: Instant) = taskDao.startCounting(now.toEpochMilli())

    /** The next reminder of all tasks counts from now on, so that none sounds at once. */
    suspend fun setRemindAgain(choice: RemindAgain): Unit = withContext(NonCancellable) {
        if (settings.remindAgain.first() == choice) return@withContext
        // First, or a planning in between would count the new interval from the old moments.
        taskDao.countAnew()
        settings.setRemindAgain(choice)
        onChanged()
    }

    /**
     * The reminders for [shown] have been shown [now]. Does not call [onChanged]: it is the reminders
     * themselves that call this.
     */
    suspend fun markReminded(shown: List<Task>, now: Instant) {
        db.withTransaction {
            shown.map { it.toEntity() }
                .forEach { taskDao.markShown(it.id, it.dueDate, it.dueTime, it.snoozedUntil, now.toEpochMilli()) }
        }
    }

    /**
     * Leaves snoozed reminders alone.
     *
     * Tasks without a time whose reminder the new time puts in the past are not reminded of. One
     * that was due already under the old time, and has not been shown yet, still is. One that was
     * dealt with without being shown, and now lies ahead, is reminded of after all.
     */
    suspend fun setDefaultReminderTime(time: LocalTime): Unit = withContext(NonCancellable) {
        val old = settings.defaultReminderTime.first()
        if (old == time) return@withContext
        settings.setDefaultReminderTime(time)
        db.withTransaction {
            val now = clock()
            val passed = taskDao.notReminded().map { it.toTask() }
                .filter { it.due?.time == null && it.snoozedUntil == null }
                .filter { !isHandled(it, old, now) && isHandled(it, time, now) }
                .map { it.toEntity() }
            passed.forEach { taskDao.markReminded(it.id, it.dueDate, it.dueTime) }
            taskDao.passedUnshown().map { it.toTask() }
                .filterNot { isHandled(it, time, now) }
                .forEach { update(it.copy(reminded = false, remindedAt = null)) }
        }
        onChanged()
    }

    private suspend fun insertList(name: String, kind: ListKind = ListKind.TASKS): Long =
        listDao.insert(TaskList(uid = newUid(), name = name, createdAt = clock().toInstant(), kind = kind).toEntity())

    /** The reminder's moment has come, so it must not be shown any more. */
    private fun isHandled(task: Task, defaultTime: LocalTime, now: ZonedDateTime): Boolean {
        val reminder = reminderAt(task, defaultTime)
        return reminder != null && reminder <= now.toLocalDateTime()
    }

    private fun newUid(): String = UUID.randomUUID().toString()
}
