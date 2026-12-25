package eu.cleartasks.app.core

import java.text.Collator
import java.time.LocalDateTime

/** What a widget is about. */
sealed interface WidgetChoice {
    data object Today : WidgetChoice
    data class OfList(val listId: Long) : WidgetChoice
}

const val MAX_WIDGET_ROWS = 100

/**
 * [task] is as it was before the check-off if it was [justDone] in the widget. The list is named
 * where rows of several lists are mixed.
 */
data class WidgetRow(
    val task: Task,
    val overdue: Boolean,
    val listName: String?,
    val listColor: ListColor?,
    val justDone: Boolean,
)

/** [list] is null for Today; [more] says that not all tasks have a row. */
data class WidgetContent(val list: TaskList?, val rows: List<WidgetRow>, val more: Boolean)

/**
 * The rows in the order of the app. Those of [justDone] stay where they were among the [open]
 * tasks of all lists. Null when the list is gone.
 */
fun widgetContent(
    choice: WidgetChoice,
    lists: List<TaskList>,
    open: List<Task>,
    justDone: List<Task>,
    now: LocalDateTime,
    collator: Collator,
    language: String,
): WidgetContent? {
    // Reopened in the app, a task is open as it was; a recurring one has moved on.
    val done = justDone.filter { task -> open.none { it.id == task.id && it.due == task.due } }.toSet()
    // First, so that it keeps its place before its next date where both sort alike.
    val all = done.toList() + open
    val list: TaskList?
    val tasks: List<Task>
    when (choice) {
        WidgetChoice.Today -> {
            list = null
            tasks = todaySections(all, now).let { it.overdue + it.today }
        }
        is WidgetChoice.OfList -> {
            list = lists.firstOrNull { it.id == choice.listId } ?: return null
            tasks = all.filter { it.listId == list.id }.shownIn(list, collator, now, language)
        }
    }
    val byId = if (list == null) lists.associateBy { it.id } else emptyMap()
    return WidgetContent(
        list = list,
        rows = tasks.take(MAX_WIDGET_ROWS).map { task ->
            val justNow = task in done
            WidgetRow(
                task = task,
                overdue = !justNow && task.due?.isOverdue(now) == true,
                listName = byId[task.listId]?.name,
                listColor = byId[task.listId]?.color,
                justDone = justNow,
            )
        },
        more = tasks.size > MAX_WIDGET_ROWS,
    )
}

/** When the next of [openWithDue] becomes overdue, at midnight at the latest. */
fun nextWidgetChange(openWithDue: List<Task>, now: LocalDateTime): LocalDateTime {
    val midnight = now.toLocalDate().plusDays(1).atStartOfDay()
    return openWithDue.mapNotNull { task -> task.due?.let { due -> due.time?.let(due.date::atTime) } }
        .filter { it > now && it < midnight }
        .minOrNull() ?: midnight
}
