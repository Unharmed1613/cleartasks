package eu.cleartasks.app.core

import java.text.Collator
import java.time.LocalDate
import java.time.LocalDateTime

/** Earliest first and a day before its times; tasks without a due date follow, newest first. */
internal val byDue: Comparator<Task> =
    compareBy<Task, LocalDate?>(nullsLast()) { it.due?.date }
        .thenBy(nullsFirst()) { it.due?.time }
        .thenByDescending { task -> task.createdAt.takeIf { task.due == null } }
        .thenBy { it.id }

internal val importantFirst: Comparator<Task> = compareByDescending { it.important }

/** Important tasks first; [order] holds among them and among the others. */
fun List<Task>.sortedFor(order: SortOrder, collator: Collator): List<Task> =
    sortedWith(importantFirst.then(order.comparator(collator)))

internal fun SortOrder.comparator(collator: Collator): Comparator<Task> = when (this) {
    SortOrder.DUE -> byDue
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
