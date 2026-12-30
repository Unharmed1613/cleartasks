package eu.cleartasks.app.ui.edit

import android.os.Bundle
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.RecurrenceEnd
import eu.cleartasks.app.core.SubtaskDraft
import eu.cleartasks.app.core.shopping.Department
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/*
 * The open sheet as saved state. Only texts and numbers, so that a later version of the app, in
 * which R8 has named the classes anew, can still read it.
 */

fun Editor.toBundle() = Bundle().also {
    it.putBundle("draft", draft.toBundle())
    it.putBundle("original", original.toBundle())
    presetDays?.let { days -> it.putInt("presetDays", days) }
    it.putBoolean("askingDiscard", askingDiscard)
    next?.let { id -> it.putLong("next", id) }
    it.putStringArrayList("ignored", ArrayList(ignored))
    it.putBoolean("noteOpen", noteOpen)
    it.putStringArrayList("ignoredTags", ArrayList(ignoredTags))
    lines?.let { lines -> it.putStringArrayList("lines", ArrayList(lines)) }
    it.putBoolean("asOne", asOne)
    it.putString("kind", kind.name)
    it.putString("sortedInto", sortedInto?.name)
}

/** Null for anything this version cannot read: better no sheet than half a task. */
fun Bundle.toEditor(): Editor? = runCatching {
    Editor(
        draft = getBundle("draft")!!.toDraft(),
        original = getBundle("original")!!.toDraft(),
        presetDays = when {
            containsKey("presetDays") -> getInt("presetDays")
            // Up to version 1.1 there was only the Today tab to come from.
            getBoolean("fromToday") -> 0
            else -> null
        },
        askingDiscard = getBoolean("askingDiscard"),
        next = if (containsKey("next")) getLong("next") else null,
        // Version 1.0 saved none of what follows, nor the last three of a draft.
        ignored = getStringArrayList("ignored").orEmpty().toSet(),
        noteOpen = getBoolean("noteOpen"),
        // Up to version 1.3 there were neither tags nor lines nor shopping lists.
        ignoredTags = getStringArrayList("ignoredTags").orEmpty().toSet(),
        lines = getStringArrayList("lines"),
        asOne = getBoolean("asOne"),
        kind = getString("kind")?.let(ListKind::valueOf) ?: ListKind.TASKS,
        sortedInto = getString("sortedInto")?.let(Department::valueOf),
    )
}.getOrNull()

private fun EditDraft.toBundle() = Bundle().also {
    it.putLong("taskId", taskId)
    it.putString("title", title)
    it.putLong("listId", listId)
    it.putString("date", date?.toString())
    it.putString("time", time?.toString())
    it.putBoolean("remind", remind)
    it.putBoolean("datePreset", datePreset)
    it.putBoolean("important", important)
    it.putString("note", note)
    it.putStringArrayList("tags", ArrayList(tags))
    it.putString("department", department?.name)
    it.putStringArrayList("subtaskUids", ArrayList(subtasks.map(SubtaskDraft::uid)))
    it.putStringArrayList("subtaskTitles", ArrayList(subtasks.map(SubtaskDraft::title)))
    it.putBooleanArray("subtasksDone", subtasks.map(SubtaskDraft::done).toBooleanArray())
    recurrence?.let { rule ->
        it.putString("frequency", rule.frequency.name)
        it.putInt("interval", rule.interval)
        it.putBoolean("fromDone", rule.fromDone)
        it.putStringArrayList("weekdays", ArrayList(rule.weekdays.map(DayOfWeek::name)))
        // 0 stands for none: no month and no day of one has that number.
        it.putInt("monthDay", rule.monthDay ?: 0)
        it.putInt("month", rule.month ?: 0)
        when (val end = rule.end) {
            null -> Unit
            is RecurrenceEnd.OnDate -> it.putString("endDate", end.date.toString())
            is RecurrenceEnd.AfterCount -> it.putInt("endCount", end.count)
        }
    }
}

private fun Bundle.toDraft() = EditDraft(
    taskId = getLong("taskId"),
    title = getString("title")!!,
    listId = getLong("listId"),
    date = getString("date")?.let(LocalDate::parse),
    time = getString("time")?.let(LocalTime::parse),
    recurrence = getString("frequency")?.let { frequency ->
        Recurrence(
            frequency = Frequency.valueOf(frequency),
            interval = getInt("interval"),
            weekdays = getStringArrayList("weekdays")!!.map(DayOfWeek::valueOf).toSet(),
            monthDay = getInt("monthDay").takeIf { it != 0 },
            month = getInt("month").takeIf { it != 0 },
            // Up to version 1.3 no rule had an end.
            end = getString("endDate")?.let { RecurrenceEnd.OnDate(LocalDate.parse(it)) }
                ?: getInt("endCount").takeIf { it != 0 }?.let { RecurrenceEnd.AfterCount(it) },
            fromDone = getBoolean("fromDone"),
        )
    },
    remind = getBoolean("remind"),
    datePreset = getBoolean("datePreset"),
    important = getBoolean("important"),
    note = getString("note").orEmpty(),
    // Up to version 1.3 there were neither tags nor subtasks.
    tags = getStringArrayList("tags").orEmpty(),
    department = getString("department")?.let(Department::valueOf),
    subtasks = getStringArrayList("subtaskUids").orEmpty().mapIndexed { index, uid ->
        SubtaskDraft(uid, getStringArrayList("subtaskTitles")!![index], getBooleanArray("subtasksDone")!![index])
    },
)
