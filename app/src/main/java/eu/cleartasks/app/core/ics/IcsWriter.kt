package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.shopping.Good
import eu.cleartasks.app.core.toRRule
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Describes a list at the start of the file: its name, with the rest as parameters. */
internal const val LIST_DEFINITION = "X-CLEARTASKS-LISTDEF"
internal const val LIST_UID = "X-UID"
internal const val LIST_COLOR = "X-COLOR"
internal const val LIST_SORT = "X-SORT"
internal const val LIST_KIND = "X-KIND"
internal const val LIST_DEPARTMENTS = "X-DEPARTMENTS"

/** From [COMPLETE_FORMAT] on, what a file does not say about a task is not there. */
internal const val FORMAT = "X-CLEARTASKS-FORMAT"
internal const val COMPLETE_FORMAT = 2

/** A remembered good: its name, with the rest as parameters. */
internal const val GOOD = "X-CLEARTASKS-GOOD"
internal const val GOOD_DEPARTMENT = "X-DEPARTMENT"
internal const val GOOD_ENTERED = "X-ENTERED"
internal const val GOOD_BOUGHT = "X-BOUGHT"
internal const val GOOD_FORGOTTEN = "X-FORGOTTEN"

/** The uid of the list a task is in. */
internal const val TASK_LIST = "X-CLEARTASKS-LIST"

/** Its place in the user's own order of that list. */
internal const val TASK_POSITION = "X-CLEARTASKS-POSITION"

/** Beside an RRULE that counts from the check-off, which other apps take for one from the due date. */
internal const val REPEAT_FROM = "X-CLEARTASKS-REPEAT-FROM"
internal const val FROM_DONE = "DONE"
internal const val TASK_DEPARTMENT = "X-CLEARTASKS-DEPARTMENT"

/** The place of a subtask among those of its task. */
internal const val SUBTASK_POSITION = "X-CLEARTASKS-SUBPOSITION"

internal val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuuMMdd", Locale.ROOT)
internal val DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss", Locale.ROOT)

/**
 * All [lists], [tasks] and [goods] as one calendar. A due date is written in local time, as it is meant. A
 * snoozed reminder belongs to this phone and stays out. [defaultTime] is when a task without a
 * time is reminded of.
 */
fun writeIcs(
    lists: List<TaskList>, tasks: List<Task>, goods: List<Good>, defaultTime: LocalTime, now: Instant,
): String {
    val uids = lists.associate { it.id to it.uid }
    val lines = buildList {
        add("BEGIN:VCALENDAR")
        add("VERSION:2.0")
        add("PRODID:-//clearapps//cleartasks//EN")
        add("$FORMAT:$COMPLETE_FORMAT")
        lists.forEach { add(definition(it)) }
        goods.forEach { add(definition(it)) }
        for (task in tasks) {
            val listUid = uids.getValue(task.listId)
            addTask(task, listUid, defaultTime, now)
            task.subtasks.forEachIndexed { index, it -> addSubtask(it, index, task.uid, listUid, now) }
        }
        add("END:VCALENDAR")
    }
    return lines.joinToString("") { foldLine(it) + "\r\n" }
}

private fun definition(list: TaskList): String {
    val color = list.color?.let { ";$LIST_COLOR=$it" }.orEmpty()
    val departments = list.departments.joinToString(",") { it.name }
    val kind = if (list.kind == ListKind.TASKS) "" else ";$LIST_KIND=${list.kind};$LIST_DEPARTMENTS=\"$departments\""
    return "$LIST_DEFINITION;$LIST_UID=\"${list.uid}\"$color;$LIST_SORT=${list.sortOrder}$kind:${escapeText(list.name)}"
}

private fun definition(good: Good): String = buildString {
    append(GOOD)
    good.department?.let { append(";$GOOD_DEPARTMENT=$it") }
    append(";$GOOD_ENTERED=${stamp(good.enteredAt)}")
    good.boughtAt?.let { append(";$GOOD_BOUGHT=${stamp(it)}") }
    if (good.forgotten) append(";$GOOD_FORGOTTEN=TRUE")
    append(":${escapeText(good.name)}")
}

private fun MutableList<String>.addTask(task: Task, listUid: String, defaultTime: LocalTime, now: Instant) {
    addStart(task.uid, task.title, task.createdAt, task.modifiedAt, now)
    if (task.note.isNotEmpty()) add("DESCRIPTION:${escapeText(task.note)}")
    task.due?.let { add(dueLine(it)) }
    task.recurrence?.let { add("RRULE:${it.toRRule(task.due?.time)}") }
    if (task.recurrence?.fromDone == true) add("$REPEAT_FROM:$FROM_DONE")
    add("PRIORITY:${if (task.important) 1 else 0}")
    addState(task.completedAt)
    // A tag has no character that would need escaping.
    if (task.tags.isNotEmpty()) add("CATEGORIES:${task.tags.joinToString(",")}")
    add("$TASK_LIST:${escapeText(listUid)}")
    task.department?.let { add("$TASK_DEPARTMENT:$it") }
    task.position?.let { add("$TASK_POSITION:$it") }
    if (task.due != null && task.remind) {
        // A date alone ends at its midnight, from which the reminder counts.
        val after = if (task.due.time == null) defaultTime else LocalTime.MIDNIGHT
        add("BEGIN:VALARM")
        add("ACTION:DISPLAY")
        add("DESCRIPTION:${escapeText(task.title)}")
        add("TRIGGER;RELATED=END:${Duration.ofSeconds(after.toSecondOfDay().toLong())}")
        add("END:VALARM")
    }
    add("END:VTODO")
}

private fun MutableList<String>.addSubtask(subtask: Subtask, index: Int, taskUid: String, listUid: String, now: Instant) {
    addStart(subtask.uid, subtask.title, subtask.createdAt, subtask.modifiedAt, now)
    addState(subtask.completedAt)
    add("RELATED-TO:${escapeText(taskUid)}")
    add("$TASK_LIST:${escapeText(listUid)}")
    add("$SUBTASK_POSITION:$index")
    add("END:VTODO")
}

private fun MutableList<String>.addStart(uid: String, title: String, createdAt: Instant, modifiedAt: Instant, now: Instant) {
    add("BEGIN:VTODO")
    add("UID:${escapeText(uid)}")
    add("DTSTAMP:${stamp(now)}")
    add("CREATED:${stamp(createdAt)}")
    add("LAST-MODIFIED:${stamp(modifiedAt)}")
    add("SUMMARY:${escapeText(title)}")
}

private fun MutableList<String>.addState(completedAt: Instant?) {
    add("STATUS:${if (completedAt == null) "NEEDS-ACTION" else "COMPLETED"}")
    completedAt?.let { add("COMPLETED:${stamp(it)}") }
}

private fun dueLine(due: Due): String =
    if (due.time == null) "DUE;VALUE=DATE:${DATE.format(due.date)}"
    else "DUE:${DATE_TIME.format(due.date.atTime(due.time))}"

private fun stamp(moment: Instant): String = DATE_TIME.format(moment.atOffset(ZoneOffset.UTC)) + "Z"
