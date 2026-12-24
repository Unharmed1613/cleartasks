package eu.cleartasks.app.core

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
    /** The reminder for this due date has been shown; it never comes a second time. */
    val shown: Boolean = false,
    val createdAt: Instant,
    val modifiedAt: Instant,
    val completedAt: Instant? = null,
    val important: Boolean = false,
    val note: String = "",
    /** When a snoozed reminder comes back; null while none is snoozed. */
    val snoozedUntil: Instant? = null,
    /** The place in the user's own order of the list, the smallest on top; null while it has none. */
    val position: Long? = null,
)

/** [MANUAL] is the order the user has made. */
enum class SortOrder { DUE, NEWEST, OLDEST, TITLE, MANUAL }

data class TaskList(
    val id: Long = 0,
    val uid: String,
    val name: String,
    val sortOrder: SortOrder = SortOrder.DUE,
    val createdAt: Instant,
    val color: ListColor? = null,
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
