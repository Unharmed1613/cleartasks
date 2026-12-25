package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.byPosition
import eu.cleartasks.app.core.shopping.Good
import eu.cleartasks.app.core.tagKey
import eu.cleartasks.app.core.tagsByUse
import java.time.Instant
import java.time.temporal.ChronoUnit

/**
 * [listUid] is the UID the task's list has once [ImportPlan.newLists] and [ImportPlan.adopted] are
 * stored. With [onlySubtasks] nothing else about the task has changed.
 */
data class PlannedTask(val task: Task, val listUid: String, val onlySubtasks: Boolean = false)

/**
 * What an import does. [adopted] are lists without tasks that take over what the file says about
 * the list of the same name. [updates] have the ids of the tasks they replace, new ones have none.
 * [subtasks] are new or changed. [cleanedUp] tasks were done so long ago that the app will soon
 * delete them by itself.
 */
data class ImportPlan(
    val newLists: List<TaskList>,
    val adopted: List<TaskList>,
    val inserts: List<PlannedTask>,
    val updates: List<PlannedTask>,
    val unchanged: Int,
    val losses: Map<Loss, Int>,
    val cleanedUp: Int = 0,
    val subtasks: Int = 0,
    val goods: List<Good> = emptyList(),
) {
    val changesNothing: Boolean get() = newLists.isEmpty() && inserts.isEmpty() && updates.isEmpty() && goods.isEmpty()
    val updatedTasks: Int get() = updates.count { !it.onlySubtasks }
}

/**
 * Brings [file] together with the stored [lists], [tasks] and [goods]. Nothing is ever deleted, and
 * of two versions of a task or a subtask the newer one counts as a whole. [fallbackName] is for the
 * list of tasks that name none, if the calendar has no name. [language] is that of the app, for the
 * goods. What was done before [cleanUpBefore] is about to go.
 */
fun planImport(
    file: IcsFile,
    fallbackName: String,
    lists: List<TaskList>,
    tasks: List<Task>,
    goods: List<Good>,
    language: String,
    now: Instant,
    cleanUpBefore: Instant? = null,
    newUid: () -> String,
): ImportPlan {
    val places = ListPlaces(file, lists, tasks, now)
    val known = tasks.associateBy { it.uid }
    val storedUids = lists.associate { it.id to it.uid }
    val shopping = (lists + places.newLists + places.adopted).filter { it.kind == ListKind.SHOPPING }.map { it.uid }.toSet()
    val read = file.tasks.associateBy { it.uid }
    /** Null if the file names none. An entry stays an entry and a task a task. */
    fun listOf(task: IcsTask): String? {
        val named = places.uids[task.listUid]
        val storedUid = known[task.uid]?.let { storedUids.getValue(it.listId) } ?: return named
        return named?.takeIf { it in shopping == storedUid in shopping } ?: storedUid
    }
    val parents = Parents(file.tasks, tasks) { uid ->
        (known[uid]?.let { storedUids.getValue(it.listId) } ?: read[uid]?.let(::listOf)) !in shopping
    }
    val subtasks = file.tasks.filter { parents[it.uid] != null }.groupBy { parents[it.uid]!! }
    val spelling = Spelling(tasks)
    val changedGoods = changedGoods(file.goods, goods, now)
    val chosen = (goods + changedGoods).mapNotNull { good -> good.department?.let { good.key to it } }.toMap()
    val entries = Entries(
        tasks.map { storedUids.getValue(it.listId) to it }.filter { (listUid) -> listUid in shopping }, language, chosen,
    )
    var looseUid: String? = null

    val losses = file.losses.toMutableMap()
    fun lose(loss: Loss) = losses.merge(loss, 1, Int::plus)

    val inserts = mutableListOf<PlannedTask>()
    val updates = mutableListOf<PlannedTask>()
    // Of the updates, those that come from another list.
    val moves = mutableListOf<PlannedTask>()
    var unchanged = 0
    var changedSubtasks = 0
    fun withSubtasks(task: Task): Task {
        val merged = mergeRead(task, subtasks[task.uid].orEmpty(), now)
        changedSubtasks += merged.changed
        return task.copy(subtasks = merged.subtasks)
    }

    // The known ones first: a good they no longer stand for is free for a new entry.
    for (task in file.tasks.sortedBy { it.uid !in known }) {
        if (parents[task.uid] != null) {
            if (task.isMoreThanASubtask || task.important) lose(Loss.SUBTASK_DETAILS)
            continue
        }
        val stored = known[task.uid]
        val isEntry = listOf(task) in shopping
        if (isEntry && (task.isMoreThanASubtask || task.important || task.parentUid != null)) lose(Loss.GOODS_DETAILS)
        if (!isEntry && task.parentUid != null) lose(Loss.SUBTASK)
        fun onto(base: Task) =
            if (isEntry) base.copy(title = task.title, completedAt = task.completedAt, department = entries.department(task, stored, file.complete))
            else task.onto(base, spelling, file.complete)

        if (stored == null) {
            val listUid = listOf(task)
                ?: looseUid
                ?: places.byName(file.calendarName ?: fallbackName, newUid).also { looseUid = it }
            if (isEntry && !entries.claim(listUid, task.title, task.uid)) {
                unchanged++
                continue
            }
            val blank = Task(
                uid = task.uid, listId = 0, title = "", position = task.position,
                createdAt = task.createdAt.orNow(now), modifiedAt = task.modifiedAt.orNow(now),
            )
            inserts += PlannedTask(withSubtasks(onto(blank)), listUid)
            continue
        }
        val storedUid = storedUids.getValue(stored.listId)
        val listUid = listOf(task)!!
        val version = onto(stored)
        // Without the second question a time in the future would be newer at every import.
        val changes = task.isNewerThan(stored.modifiedAt, now) &&
            (listUid != storedUid || version != stored.copy(completedAt = stored.completedAt?.seconds())) &&
            (!isEntry || entries.claim(listUid, task.title, task.uid))
        if (!changes) {
            unchanged++
            val merged = withSubtasks(stored)
            if (merged != stored) updates += PlannedTask(merged, storedUid, onlySubtasks = true)
            continue
        }
        val merged = withSubtasks(version.copy(modifiedAt = task.modifiedAt.orNow(now)))
        if (listUid == storedUid) updates += PlannedTask(merged, listUid)
        else moves += PlannedTask(merged.copy(position = task.position), listUid)
    }
    for (task in subtasks.keys.filter { it !in read }.map(known::getValue)) {
        val merged = withSubtasks(task)
        if (merged != task) updates += PlannedTask(merged, storedUids.getValue(task.listId), onlySubtasks = true)
    }

    val stored = lists.associate { list -> list.uid to tasks.filter { it.listId == list.id } }
    val manual = (lists + places.newLists + places.adopted).filter { it.sortOrder == SortOrder.MANUAL }.map { it.uid }
    fun arrange(arrivals: List<PlannedTask>) = arrivals.groupBy { it.listUid }.flatMap { (uid, tasks) ->
        if (uid in shopping) tasks.map { it.copy(task = it.task.copy(position = null)) }
        else placed(tasks, stored[uid].orEmpty(), uid in manual)
    }
    val arrivals = arrange(inserts + moves)
    val changes = updates + arrivals.filter { it.task.id != 0L }
    return ImportPlan(
        newLists = places.newLists,
        adopted = places.adopted,
        inserts = arrivals.filter { it.task.id == 0L },
        updates = changes,
        unchanged = unchanged,
        losses = losses,
        cleanedUp = if (cleanUpBefore == null) 0 else (arrivals.filter { it.task.id == 0L } + changes)
            .count { (task, listUid) -> listUid !in shopping && task.completedAt?.let { it < cleanUpBefore } == true },
        subtasks = changedSubtasks,
        goods = changedGoods,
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
            val same = claim(read.name, read.kind)
            if (same != null && same.id in filled) {
                uids[read.uid] = same.uid
                continue
            }
            uids[read.uid] = read.uid
            if (same != null) {
                adopted += same.copy(
                    uid = read.uid, color = read.color, sortOrder = read.sortOrder, departments = read.departments,
                )
            } else {
                newLists += TaskList(
                    uid = read.uid, name = read.name, sortOrder = read.sortOrder, createdAt = now, color = read.color,
                    kind = read.kind, departments = read.departments,
                )
            }
        }
    }

    /** The uid of the list for tasks called [name], which is made if there is none. */
    fun byName(name: String, newUid: () -> String): String =
        claim(name, ListKind.TASKS)?.uid ?: newUid().also { newLists += TaskList(uid = it, name = name, createdAt = now) }

    private fun claim(name: String, kind: ListKind): TaskList? =
        unclaimed.firstOrNull { it.kind == kind && it.name.equals(name, ignoreCase = true) }?.also { unclaimed -= it }
}

/** Gives all tags of the same name the spelling that came first, that of the app before any other. */
private class Spelling(tasks: List<Task>) {
    private val names = tagsByUse(tasks).associateTo(mutableMapOf()) { tagKey(it.name) to it.name }

    fun of(tags: List<String>): List<String> = tags.map { names.getOrPut(tagKey(it)) { it } }
}

/** What a file that is not [complete] does not say stays as it is in [task], where the file may not know of it. */
private fun IcsTask.onto(task: Task, spelling: Spelling, complete: Boolean) = task.copy(
    title = title,
    note = note,
    due = due,
    recurrence = if (complete || recurrence?.end != null) recurrence else recurrence?.copy(end = task.recurrence?.end),
    remind = remind,
    important = important,
    completedAt = completedAt,
    tags = if (complete || tags.isNotEmpty()) spelling.of(tags) else task.tags,
)

/** The file knows nothing finer than seconds. */
internal fun IcsTask.isNewerThan(stored: Instant, now: Instant): Boolean =
    modifiedAt != null && modifiedAt.orNow(now).seconds() > stored.seconds()

/** No change lies in the future, whatever the clock of the other phone said. */
internal fun Instant?.orNow(now: Instant): Instant = if (this == null || this > now) now else this

internal fun Instant.seconds(): Instant = truncatedTo(ChronoUnit.SECONDS)
