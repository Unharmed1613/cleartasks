package eu.cleartasks.app.share

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Tables, columns and values as in the TaskContract of OpenTasks, as far as they are offered. */
internal object TaskColumns {
    const val LISTS = "tasklists"
    const val TASKS = "tasks"

    const val ID = "_id"
    const val UID = "_uid"
    const val LIST_NAME = "list_name"
    /** An ARGB number, or null. */
    const val LIST_COLOR = "list_color"
    const val LIST_ID = "list_id"
    const val TITLE = "title"
    const val DUE = "due"
    const val IS_ALLDAY = "is_allday"
    const val STATUS = "status"

    const val STATUS_NEEDS_ACTION = 0
    const val STATUS_COMPLETED = 2

    val OF_LISTS = listOf(ID, UID, LIST_NAME, LIST_COLOR)
    val OF_TASKS = listOf(ID, UID, LIST_ID, TITLE, DUE, IS_ALLDAY, STATUS, LIST_NAME, LIST_COLOR)

    /** Of our own: the [DUE] the user saw when checking off, so that a second tap does not meet the next date. */
    const val SEEN_DUE = "seen_due"
}

/** Milliseconds since the epoch; a day without a time is its midnight in UTC, as OpenTasks has it. */
internal fun Due.millis(zone: ZoneId): Long =
    date.atTime(time ?: LocalTime.MIDNIGHT).atZone(if (time == null) ZoneOffset.UTC else zone).toInstant().toEpochMilli()

internal fun TaskList.row(): Map<String, Any?> = mapOf(
    TaskColumns.ID to id,
    TaskColumns.UID to uid,
    TaskColumns.LIST_NAME to name,
    TaskColumns.LIST_COLOR to color?.argb,
)

internal fun Task.row(list: TaskList, zone: ZoneId): Map<String, Any?> = mapOf(
    TaskColumns.ID to id,
    TaskColumns.UID to uid,
    TaskColumns.LIST_ID to listId,
    TaskColumns.TITLE to title,
    TaskColumns.DUE to due?.millis(zone),
    TaskColumns.IS_ALLDAY to if (due?.time == null) 1 else 0,
    TaskColumns.STATUS to if (completedAt == null) TaskColumns.STATUS_NEEDS_ACTION else TaskColumns.STATUS_COMPLETED,
    TaskColumns.LIST_NAME to list.name,
    TaskColumns.LIST_COLOR to list.color?.argb,
)

/** As in the light theme, where white text can be read on them. */
private val ListColor.argb: Int
    get() = when (this) {
        ListColor.RED -> 0xFFC62828
        ListColor.ORANGE -> 0xFFC75300
        ListColor.YELLOW -> 0xFF8F6B00
        ListColor.GREEN -> 0xFF2E7D32
        ListColor.TEAL -> 0xFF00796B
        ListColor.BLUE -> 0xFF1F6FC4
        ListColor.PURPLE -> 0xFF7B3FB5
        ListColor.PINK -> 0xFFB8337A
    }.toInt()
