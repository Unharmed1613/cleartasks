package eu.cleartasks.app.core

import eu.cleartasks.app.core.shopping.byDepartment
import java.text.Collator
import java.time.LocalDate
import java.time.LocalDateTime

/** Earliest first and a day before its times; tasks without a due date follow, newest first. */
internal val byDue: Comparator<Task> =
    compareBy<Task, LocalDate?>(nullsLast()) { it.due?.date }
        .thenBy(nullsFirst()) { it.due?.time }
        .thenByDescending { task -> task.createdAt.takeIf { task.due == null } }
        .thenBy { it.id }

/** Like [byDue], with what is overdue at [now] on top: a time that has passed goes before the rest of its day. */
internal fun byDueSeen(now: LocalDateTime): Comparator<Task> =
    compareByDescending<Task> { it.due?.isOverdue(now) == true }.then(byDue)

internal val importantFirst: Comparator<Task> = compareByDescending { it.important }

/** Important tasks first; [order] holds among them and among the others. */
fun List<Task>.sortedFor(order: SortOrder, collator: Collator, now: LocalDateTime): List<Task> =
    sortedWith(importantFirst.then(order.comparator(collator, now)))

/** The open tasks of [list] as it shows them; a shopping list goes by its departments. */
fun List<Task>.shownIn(list: TaskList, collator: Collator, now: LocalDateTime, language: String): List<Task> =
    when (list.kind) {
        ListKind.TASKS -> sortedFor(list.sortOrder, collator, now)
        ListKind.SHOPPING -> byDepartment(list.departments, collator, language).flatMap { (_, tasks) -> tasks }
    }

internal fun SortOrder.comparator(collator: Collator, now: LocalDateTime): Comparator<Task> = when (this) {
    SortOrder.DUE -> byDueSeen(now)
    SortOrder.NEWEST -> compareByDescending<Task> { it.createdAt }.thenBy { it.id }
    SortOrder.OLDEST -> compareBy<Task> { it.createdAt }.thenBy { it.id }
    SortOrder.TITLE -> Comparator<Task> { a, b -> collator.compare(a.title, b.title) }.thenBy { it.id }
    SortOrder.MANUAL -> byPosition
}

fun List<Task>.doneNewestFirst(): List<Task> =
    sortedWith(compareByDescending<Task> { it.completedAt }.thenBy { it.id })

data class TodaySections(val overdue: List<Task>, val today: List<Task>)

/** The open tasks that are overdue, and those still due on the day of [now], important ones first. */
fun todaySections(open: List<Task>, now: LocalDateTime): TodaySections {
    val (overdue, coming) = open.filter { it.due != null }
        .sortedWith(importantFirst.then(byDue))
        .partition { it.due!!.isOverdue(now) }
    return TodaySections(overdue, coming.filter { it.due!!.date == now.toLocalDate() })
}
