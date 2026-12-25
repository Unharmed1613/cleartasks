package eu.cleartasks.app.core

import java.time.Instant

/** A step of a [Task]. Its place is that in [Task.subtasks]. */
data class Subtask(
    val uid: String,
    val title: String,
    val completedAt: Instant? = null,
    val createdAt: Instant,
    val modifiedAt: Instant,
)

const val MAX_SUBTASKS = 100

data class SubtaskCount(val done: Int, val all: Int)

/** Null for a task without subtasks. */
val Task.subtaskCount: SubtaskCount?
    get() = if (subtasks.isEmpty()) null else SubtaskCount(subtasks.count { it.completedAt != null }, subtasks.size)

/** A subtask in the edit sheet. It cannot be checked off there, so [done] is only shown. */
data class SubtaskDraft(val uid: String, val title: String, val done: Boolean = false)

fun Task.subtaskDrafts(): List<SubtaskDraft> = subtasks.map { SubtaskDraft(it.uid, it.title, it.completedAt != null) }

/**
 * [stored], the subtasks as they are now, with what the sheet has changed between [original] and
 * [draft]. Everything else that has happened to them meanwhile stays. One without a title goes.
 */
fun mergeSubtasks(
    stored: List<Subtask>, draft: List<SubtaskDraft>, original: List<SubtaskDraft>, now: Instant,
): List<Subtask> {
    val known = stored.associateBy { it.uid }
    val opened = original.associateBy { it.uid }
    val kept = draft.mapNotNull { row ->
        val title = cleanTitle(row.title)
        val subtask = known[row.uid]
        val before = opened[row.uid]
        when {
            title.isEmpty() -> null
            subtask == null -> if (before == null) Subtask(row.uid, title, null, now, now) else null
            row.title == before?.title || title == subtask.title -> subtask
            else -> subtask.copy(title = title, modifiedAt = now)
        }
    }
    val seen = (draft.map { it.uid } + opened.keys).toSet()
    return kept + stored.filter { it.uid !in seen }
}

/** The subtasks once their task is done, all of them checked off. */
internal fun List<Subtask>.allDone(at: Instant): List<Subtask> =
    map { if (it.completedAt != null) it else it.copy(completedAt = at, modifiedAt = at) }

/** The subtasks for the next date of a recurring task. */
internal fun List<Subtask>.allOpen(at: Instant): List<Subtask> =
    map { if (it.completedAt == null) it else it.copy(completedAt = null, modifiedAt = at) }

/**
 * The subtasks [current] as they were [before] their task was checked off, which made them [after].
 * Only the check-off is taken back: one that was checked off or opened by hand since stays so.
 */
fun undoneSubtasks(current: List<Subtask>, before: List<Subtask>, after: List<Subtask>): List<Subtask> {
    val old = before.associateBy { it.uid }
    val made = after.associateBy { it.uid }
    return current.map { subtask ->
        val was = old[subtask.uid]
        val became = made[subtask.uid]
        if (was == null || became == null || !same(subtask.completedAt, became.completedAt)) return@map subtask
        subtask.copy(
            completedAt = was.completedAt,
            modifiedAt = if (same(subtask.modifiedAt, became.modifiedAt)) was.modifiedAt else subtask.modifiedAt,
        )
    }
}

/** Stored are milliseconds. */
private fun same(one: Instant?, other: Instant?) = one?.toEpochMilli() == other?.toEpochMilli()
