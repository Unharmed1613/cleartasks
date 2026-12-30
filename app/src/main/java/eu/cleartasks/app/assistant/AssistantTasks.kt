package eu.cleartasks.app.assistant

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.MAX_FOUND
import eu.cleartasks.app.core.MAX_LINES
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.Wanted
import eu.cleartasks.app.core.cleanNote
import eu.cleartasks.app.core.cleanTitle
import eu.cleartasks.app.core.limitNote
import eu.cleartasks.app.core.listForNewTask
import eu.cleartasks.app.core.listsCalled
import eu.cleartasks.app.core.openTasks
import eu.cleartasks.app.core.splitLines
import eu.cleartasks.app.data.MAX_DELETED_TEXT
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The assistant has asked for something that can mean several things, or nothing. */
class NotUnderstood(message: String) : Exception(message)

/** There is no such list or open task. */
class NotThere(message: String) : Exception(message)

/** The task must not be deleted, as the user could not bring it back. */
class NotAllowed(message: String) : Exception(message)

/**
 * What an assistant can do with the tasks. Nothing is guessed: what is not clear is refused, with a
 * message for the assistant. Notes are never handed out.
 */
class AssistantTasks(
    private val repository: TaskRepository,
    private val settings: Settings,
    private val firstListName: () -> String,
    private val clock: () -> ZonedDateTime,
    private val notice: DeletionNotice,
) {
    // One deletion after the other, so that each sees how many notices there are.
    private val deleting = Mutex()

    suspend fun lists(): List<AssistantList> =
        repository.lists.first().map { AssistantList(it.name, it.kind == ListKind.SHOPPING) }

    suspend fun find(listName: String?, from: LocalDate?, to: LocalDate?, titleWords: String?): FoundTasks {
        val lists = repository.lists.first()
        val listId = listName.given()?.let { listCalled(it, lists).id }
        val names = lists.associate { it.id to it.name }
        val found = openTasks(repository.allTasks.first(), Wanted(listId, from, to, titleWords))
        return FoundTasks(found.take(MAX_FOUND).map { it.answer(names[it.listId].orEmpty()) }, found.size)
    }

    suspend fun create(
        title: String, date: LocalDate?, time: LocalTime?, note: String?, important: Boolean, listName: String?,
    ): AssistantTask {
        val clean = cleanTitle(title)
        if (clean.isEmpty()) throw NotUnderstood("A task needs a title.")
        val due = due(date, time)
        val list = listName.given()?.let { listCalled(it, repository.lists.first()) } ?: defaultList()
        if (list.kind != ListKind.TASKS) {
            throw NotUnderstood("“${list.name}” is a shopping list. Use addToShoppingList for it.")
        }
        val now = clock().toInstant()
        val task = Task(
            uid = UUID.randomUUID().toString(),
            listId = list.id,
            title = clean,
            due = due,
            remind = due != null,
            important = important,
            note = cleanNote(limitNote(note.orEmpty())),
            createdAt = now,
            modifiedAt = now,
        )
        return task.copy(id = repository.save(task)).answer(list.name)
    }

    suspend fun addGoods(items: List<String>, listName: String?): AddedItems {
        val lines = items.flatMap(::splitLines)
        if (lines.isEmpty()) throw NotUnderstood("There is no item to add.")
        if (lines.size > MAX_LINES) throw NotUnderstood("At most $MAX_LINES items can be added at once.")
        val lists = repository.lists.first()
        val shopping = lists.filter { it.kind == ListKind.SHOPPING }
        val named = listName.given()
        val list = when {
            named != null -> listCalled(named, lists)
            shopping.isEmpty() -> throw NotThere("The user has no shopping list.")
            shopping.size > 1 -> throw NotUnderstood("There are several shopping lists: ${shopping.names()}. Say which one.")
            else -> shopping.single()
        }
        if (list.kind != ListKind.SHOPPING) {
            throw NotUnderstood("“${list.name}” is not a shopping list. Use createTask for it.")
        }
        repository.addGoods(list.id, lines) ?: throw NotThere("This list is gone.")
        return AddedItems(list.name, lines)
    }

    suspend fun checkOff(id: Long, date: LocalDate?, time: LocalTime?): CheckedOffTask {
        val token = repository.checkOff(id, due(date, time)) ?: throw notOpen()
        val next = token.after.due.takeIf { token.after.completedAt == null }
        return CheckedOffTask(token.before.title, next?.date, next?.time)
    }

    /**
     * Only with a notice that brings the task back. It is shown just before the task goes, so that it is there
     * even if the caller gives up or the process dies; as long as the task is there, it does nothing.
     */
    suspend fun delete(id: Long, date: LocalDate?, time: LocalTime?): RemovedTask = withContext(NonCancellable) {
        val due = due(date, time)
        deleting.withLock {
            if (!notice.possible) {
                throw NotAllowed("Nothing was deleted: cleartasks cannot show the user a notification to undo it.")
            }
            var shown = false
            val deleted = try {
                repository.deleteOpen(id, due) { task ->
                    if (task.toText().length > MAX_DELETED_TEXT) {
                        throw NotAllowed("Nothing was deleted: this task is too large to be brought back.")
                    }
                    notice.show(task)
                    shown = true
                    true
                } ?: throw notOpen()
            } finally {
                // The task is still there if the database could not let it go.
                if (shown && repository.task(id) != null) notice.cancel(id)
            }
            RemovedTask(deleted.task.title)
        }
    }

    private fun notOpen() =
        NotThere("This task is not open any more or has another date. Call findTasks again.")

    private fun due(date: LocalDate?, time: LocalTime?): Due? {
        if (date == null && time != null) throw NotUnderstood("A time needs a date.")
        return date?.let { Due(it, time) }
    }

    /** The list new tasks go to. The first one is made here if the app has not been opened yet. */
    private suspend fun defaultList(): TaskList {
        repository.ensureFirstList(firstListName())
        return listForNewTask(repository.lists.first(), settings.defaultListId.first(), settings.lastTaskListId.first())
            ?: throw NotThere("The user has no list for tasks.")
    }

    private fun listCalled(name: String, lists: List<TaskList>): TaskList {
        val called = listsCalled(name, lists)
        return when (called.size) {
            0 -> throw NotThere("There is no such list. The lists are: ${lists.names()}.")
            1 -> called.single()
            else -> throw NotUnderstood("There are several lists of this name.")
        }
    }

    /** Assistants fill in an empty text for what they leave out. */
    private fun String?.given(): String? = this?.takeIf { it.isNotBlank() }

    private fun List<TaskList>.names() = joinToString { "“${it.name}”" }

    private fun Task.answer(listName: String) = AssistantTask(
        id, title, due?.date, due?.time, listName, important,
        subtasks.map { AssistantSubtask(it.title, it.completedAt != null) },
    )
}
