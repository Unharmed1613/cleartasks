package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.MAX_SUBTASKS
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.Task
import java.time.Instant

/** What a subtask has no room for. */
internal val IcsTask.isMoreThanASubtask: Boolean
    get() = due != null || note.isNotEmpty() || tags.isNotEmpty() || recurrence != null

/**
 * Tells which tasks of a file are subtasks, and of which task. A uid keeps the kind it has in the
 * app. Below a subtask there is nothing, so whatever hangs there goes to its task.
 */
internal class Parents(read: List<IcsTask>, stored: List<Task>, private val takesSubtasks: (uid: String) -> Boolean) {
    private val read = read.associateBy { it.uid }
    private val stored = stored.associateBy { it.uid }
    private val inApp = stored.flatMap { task -> task.subtasks.map { it.uid to task.uid } }.toMap()
    private val sizes = mutableMapOf<String, Int>()

    /** The uid of the task for a subtask, null for what is a task itself. */
    private val found = mutableMapOf<String, String?>()

    init {
        read.forEach { find(it.uid) }
    }

    operator fun get(uid: String): String? = found[uid]

    private fun find(from: String) {
        val path = linkedSetOf<String>()
        var uid: String? = from
        while (uid != null && uid !in found && path.add(uid)) uid = parent(uid)
        // Those in a circle are all tasks.
        if (uid != null && uid !in found) path.dropWhile { it != uid }.forEach { found[it] = null }
        path.toList().asReversed().filter { it !in found }.forEach { found[it] = decide(it) }
    }

    /** What the file says, unless [uid] is no subtask anyway or the app knows better. */
    private fun parent(uid: String): String? =
        if (uid in stored || uid in inApp) null else read[uid]?.takeIf { !it.isMoreThanASubtask }?.parentUid

    private fun decide(uid: String): String? {
        if (uid in stored) return null
        inApp[uid]?.let { return it }
        val parent = parent(uid)?.takeIf { it in read || it in stored || it in inApp } ?: return null
        val task = found[parent] ?: parent
        val size = sizes[task] ?: stored[task]?.subtasks?.size ?: 0
        if (!takesSubtasks(task) || size == MAX_SUBTASKS) return null
        sizes[task] = size + 1
        return task
    }
}

/** The [subtasks] of a task after the import; [changed] of them are new or have changed. */
internal class MergedSubtasks(val subtasks: List<Subtask>, val changed: Int)

/** Brings the subtasks of [task] together with those that were [read] for it. New ones go to the end. */
internal fun mergeRead(task: Task, read: List<IcsTask>, now: Instant): MergedSubtasks {
    val versions = read.sortedBy { it.subPosition ?: Int.MAX_VALUE }.associateBy { it.uid }
    val known = task.subtasks.map { it.uid }.toSet()
    val updated = task.subtasks.map { versions[it.uid]?.replacing(it, task, now) ?: it }
    val new = versions.values.filter { it.uid !in known }.map {
        Subtask(it.uid, it.title, it.completedAt ?: task.completedAt, it.createdAt.orNow(now), it.modifiedAt.orNow(now))
    }
    val changed = new.size + updated.zip(task.subtasks).count { (after, before) -> after != before }
    val all = updated + new
    return MergedSubtasks(
        // Nothing is left to do in a task that is done.
        if (task.completedAt == null) all
        else all.map { if (it.completedAt != null) it else it.copy(completedAt = task.completedAt, modifiedAt = now) },
        changed,
    )
}

/** Null if [stored] is as new, or says the same. */
private fun IcsTask.replacing(stored: Subtask, task: Task, now: Instant): Subtask? {
    if (!isNewerThan(stored.modifiedAt, now)) return null
    val done = completedAt ?: task.completedAt
    if (title == stored.title && done?.seconds() == stored.completedAt?.seconds()) return null
    return stored.copy(title = title, completedAt = done, modifiedAt = modifiedAt.orNow(now))
}
