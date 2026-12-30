package eu.cleartasks.app.core

import eu.cleartasks.app.core.shopping.Department
import java.time.Instant

data class Task(
    val id: Long = 0,
    val uid: String,
    val listId: Long,
    val title: String,
    val due: Due? = null,
    val recurrence: Recurrence? = null,
    val remind: Boolean = false,
    /** This due date is dealt with: it has been reminded of, or must not be any more. */
    val reminded: Boolean = false,
    /** The reminder for this due date has been shown; it comes again only as [remindAgainAt] says. */
    val shown: Boolean = false,
    val createdAt: Instant,
    val modifiedAt: Instant,
    val completedAt: Instant? = null,
    val important: Boolean = false,
    val note: String = "",
    /** When a snoozed reminder comes back; null while none is snoozed. */
    val snoozedUntil: Instant? = null,
    /** When it was last reminded of; repeated reminders count from here. */
    val remindedAt: Instant? = null,
    /** The place in the user's own order of the list, the smallest on top; null while it has none. */
    val position: Long? = null,
    val subtasks: List<Subtask> = emptyList(),
    val tags: List<String> = emptyList(),
    /** Only in a shopping list. */
    val department: Department? = null,
)

/** [MANUAL] is the order the user has made. */
enum class SortOrder { DUE, NEWEST, OLDEST, TITLE, MANUAL }

/** The tasks of a [SHOPPING] list are the goods to buy: a title and a department, nothing else. */
enum class ListKind { TASKS, SHOPPING }

data class TaskList(
    val id: Long = 0,
    val uid: String,
    val name: String,
    val sortOrder: SortOrder = SortOrder.DUE,
    val createdAt: Instant,
    val color: ListColor? = null,
    val kind: ListKind = ListKind.TASKS,
    /** The order the departments of a shopping list are shown in; always all of them. */
    val departments: List<Department> = Department.entries,
)

/** A title as it is stored: on one line and without outer spaces. */
fun cleanTitle(raw: String): String = raw.lines().joinToString(" ").trim()

const val MAX_NOTE_LENGTH = 10_000

/** As much of [raw] as a note can hold; a character of two halves is not cut in the middle. */
fun limitNote(raw: String): String {
    val cut = raw.take(MAX_NOTE_LENGTH)
    return if (cut.length < raw.length && cut.last().isHighSurrogate()) cut.dropLast(1) else cut
}

/** A note as it is stored: without outer space, its line breaks kept. */
fun cleanNote(raw: String): String = raw.trim()
