package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.byPosition
import java.time.Instant
import java.time.temporal.ChronoUnit

/** [listUid] is the UID the task's list has once [ImportPlan.newLists] and [ImportPlan.adopted] are stored. */
data class PlannedTask(val task: Task, val listUid: String)

/**
 * What an import does. [adopted] are lists without tasks that take over what the file says about
 * the list of the same name. [updates] have the ids of the tasks they replace, new ones have none.
 * [cleanedUp] tasks were done so long ago that the app will soon delete them by itself.
 */
data class ImportPlan(
    val newLists: List<TaskList>,
    val adopted: List<TaskList>,
    val inserts: List<PlannedTask>,
    val updates: List<PlannedTask>,
    val unchanged: Int,
    val losses: Map<Loss, Int>,
    val cleanedUp: Int = 0,
) {
    val changesNothing: Boolean get() = newLists.isEmpty() && inserts.isEmpty() && updates.isEmpty()
}

/**
 * Brings [file] together with the stored [lists] and [tasks]. Nothing is ever deleted, and of two
 * versions of a task the newer one counts as a whole. [fallbackName] is for the list of tasks that
 * name none, if the calendar has no name. What was done before [cleanUpBefore] is about to go.
 */
fun planImport(
    file: IcsFile,
    fallbackName: String,
    lists: List<TaskList>,
    tasks: List<Task>,
    now: Instant,
    cleanUpBefore: Instant? = null,
    newUid: () -> String,
): ImportPlan {
    val places = ListPlaces(file, lists, tasks, now)
    val known = tasks.associateBy { it.uid }
    val storedUids = lists.associate { it.id to it.uid }
    var looseUid: String? = null

    val inserts = mutableListOf<PlannedTask>()
    val updates = mutableListOf<PlannedTask>()
    // Of the updates, those that come from another list.
    val moves = mutableListOf<PlannedTask>()
    var unchanged = 0
    for (read in file.tasks) {
        val stored = known[read.uid]
        val named = places.uids[read.listUid]
        if (stored == null) {
            val listUid = named
                ?: looseUid
                ?: places.byName(file.calendarName ?: fallbackName, newUid).also { looseUid = it }
            val blank = Task(uid = read.uid, listId = 0, title = "", createdAt = now, modifiedAt = now)
            inserts += PlannedTask(
                read.onto(blank).copy(createdAt = read.createdAt.orNow(now), modifiedAt = read.modifiedAt.orNow(now), position = read.position),
                listUid,
            )
            continue
        }
        val storedUid = storedUids.getValue(stored.listId)
        val listUid = named ?: storedUid
        val modifiedAt = read.modifiedAt.orNow(now)
        val newer = read.modifiedAt != null && modifiedAt.seconds() > stored.modifiedAt.seconds()
        // Without the second question a time in the future would be newer at every import.
        if (newer && (listUid != storedUid || !read.saysTheSameAs(stored))) {
            val task = read.onto(stored).copy(modifiedAt = modifiedAt)
            if (listUid == storedUid) updates += PlannedTask(task, listUid)
            else moves += PlannedTask(task.copy(position = read.position), listUid)
        } else {
            unchanged++
        }
    }
    val stored = lists.associate { list -> list.uid to tasks.filter { it.listId == list.id } }
    val manual = (lists + places.newLists + places.adopted).filter { it.sortOrder == SortOrder.MANUAL }.map { it.uid }
    fun arrange(arrivals: List<PlannedTask>) = arrivals.groupBy { it.listUid }.flatMap { (uid, tasks) ->
        placed(tasks, stored[uid].orEmpty(), uid in manual)
    }
    val arrivals = arrange(inserts + moves)
    val changes = updates + arrivals.filter { it.task.id != 0L }
    return ImportPlan(
        newLists = places.newLists,
        adopted = places.adopted,
        inserts = arrivals.filter { it.task.id == 0L },
        updates = changes,
        unchanged = unchanged,
        losses = file.losses,
        cleanedUp = if (cleanUpBefore == null) 0 else (arrivals.filter { it.task.id == 0L } + changes)
            .count { (task) -> task.completedAt?.let { it < cleanUpBefore } == true },
    )
}

/**
 * [arrivals] with their positions in a list with the tasks [stored]. An empty list takes the order
 * of the file. One with tasks keeps its own, if the user has made one, and gets the others on top.
 */
private fun placed(arrivals: List<PlannedTask>, stored: List<Task>, manual: Boolean): List<PlannedTask> {
    val own = manual || (stored.ifEmpty { arrivals.map { it.task } }).any { it.position != null }
    if (!own) return arrivals.map { it.copy(task = it.task.copy(position = null)) }
    val first = if (stored.isEmpty()) 0 else stored.minOf { it.position ?: 0 } - arrivals.size
    return arrivals.sortedWith { a, b -> byPosition.compare(a.task, b.task) }
        .mapIndexed { index, it -> it.copy(task = it.task.copy(position = first + index)) }
}

/** Which list of the app each list of the file is. */
private class ListPlaces(file: IcsFile, lists: List<TaskList>, tasks: List<Task>, private val now: Instant) {
    val newLists = mutableListOf<TaskList>()
    val adopted = mutableListOf<TaskList>()

    /** From the uid in the file to the one the list has after the import. */
    val uids = mutableMapOf<String?, String>()

    /** The stored lists that can still be found by their name; each is found once. */
    private val unclaimed = lists.toMutableList()

    init {
        val filled = tasks.map { it.listId }.toSet()
        val (known, others) = file.lists.partition { read -> lists.any { it.uid == read.uid } }
        for (read in known) {
            uids[read.uid] = read.uid
            unclaimed.removeAll { it.uid == read.uid }
        }
        for (read in others) {
            val same = claim(read.name)
            if (same != null && same.id in filled) {
                uids[read.uid] = same.uid
                continue
            }
            uids[read.uid] = read.uid
            if (same != null) {
                adopted += same.copy(uid = read.uid, color = read.color, sortOrder = read.sortOrder)
            } else {
                newLists += TaskList(
                    uid = read.uid, name = read.name, sortOrder = read.sortOrder, createdAt = now, color = read.color,
                )
            }
        }
    }

    /** The uid of the list called [name], which is made if there is none. */
    fun byName(name: String, newUid: () -> String): String =
        claim(name)?.uid ?: newUid().also { newLists += TaskList(uid = it, name = name, createdAt = now) }

    private fun claim(name: String): TaskList? =
        unclaimed.firstOrNull { it.name.equals(name, ignoreCase = true) }?.also { unclaimed -= it }
}

private fun IcsTask.onto(task: Task) = task.copy(
    title = title,
    note = note,
    due = due,
    recurrence = recurrence,
    remind = remind,
    important = important,
    completedAt = completedAt,
)

private fun IcsTask.saysTheSameAs(task: Task): Boolean =
    onto(task) == task.copy(completedAt = task.completedAt?.seconds())

/** No change lies in the future, whatever the clock of the other phone said. */
private fun Instant?.orNow(now: Instant): Instant = if (this == null || this > now) now else this

/** iCalendar knows nothing finer. */
private fun Instant.seconds(): Instant = truncatedTo(ChronoUnit.SECONDS)
