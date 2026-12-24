package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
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

/** The uid of the list a task is in. */
internal const val TASK_LIST = "X-CLEARTASKS-LIST"

/** Its place in the user's own order of that list. */
internal const val TASK_POSITION = "X-CLEARTASKS-POSITION"

internal val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuuMMdd", Locale.ROOT)
internal val DATE_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("uuuuMMdd'T'HHmmss", Locale.ROOT)

/**
 * All [lists] and [tasks] as one calendar. A due date is written in local time, as it is meant. A
 * snoozed reminder belongs to this phone and stays out. [defaultTime] is when a task without a
 * time is reminded of.
 */
fun writeIcs(lists: List<TaskList>, tasks: List<Task>, defaultTime: LocalTime, now: Instant): String {
    val uids = lists.associate { it.id to it.uid }
    val lines = buildList {
        add("BEGIN:VCALENDAR")
        add("VERSION:2.0")
        add("PRODID:-//clearapps//cleartasks//EN")
        lists.forEach { add(definition(it)) }
        tasks.forEach { addTask(it, uids.getValue(it.listId), defaultTime, now) }
        add("END:VCALENDAR")
    }
    return lines.joinToString("") { foldLine(it) + "\r\n" }
}

private fun definition(list: TaskList): String {
    val color = list.color?.let { ";$LIST_COLOR=$it" }.orEmpty()
    return "$LIST_DEFINITION;$LIST_UID=\"${list.uid}\"$color;$LIST_SORT=${list.sortOrder}:${escapeText(list.name)}"
}

private fun MutableList<String>.addTask(task: Task, listUid: String, defaultTime: LocalTime, now: Instant) {
    add("BEGIN:VTODO")
    add("UID:${escapeText(task.uid)}")
    add("DTSTAMP:${stamp(now)}")
    add("CREATED:${stamp(task.createdAt)}")
    add("LAST-MODIFIED:${stamp(task.modifiedAt)}")
    add("SUMMARY:${escapeText(task.title)}")
    if (task.note.isNotEmpty()) add("DESCRIPTION:${escapeText(task.note)}")
    task.due?.let { add(dueLine(it)) }
    task.recurrence?.let { add("RRULE:${it.toRRule()}") }
    add("PRIORITY:${if (task.important) 1 else 0}")
    add("STATUS:${if (task.completedAt == null) "NEEDS-ACTION" else "COMPLETED"}")
    task.completedAt?.let { add("COMPLETED:${stamp(it)}") }
    add("$TASK_LIST:${escapeText(listUid)}")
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

private fun dueLine(due: Due): String =
    if (due.time == null) "DUE;VALUE=DATE:${DATE.format(due.date)}"
    else "DUE:${DATE_TIME.format(due.date.atTime(due.time))}"

private fun stamp(moment: Instant): String = DATE_TIME.format(moment.atOffset(ZoneOffset.UTC)) + "Z"
