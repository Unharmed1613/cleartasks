package eu.cleartasks.app.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.TemporalAdjusters

/** The headings of a list sorted by due date, from top to bottom. */
enum class DueSection { IMPORTANT, OVERDUE, TODAY, TOMORROW, THIS_WEEK, LATER, NO_DATE }

data class SectionOfTasks(val section: DueSection, val tasks: List<Task>)

/**
 * The [open] tasks of a list in the order of [SortOrder.DUE], under their headings. Empty ones are
 * left out, and without a single due date there are none. [weekStart] is the first day of a week.
 */
fun dueSections(open: List<Task>, now: LocalDateTime, weekStart: DayOfWeek): List<SectionOfTasks> {
    if (open.none { it.due != null }) return emptyList()
    val today = now.toLocalDate()
    val lastOfWeek = today.with(TemporalAdjusters.nextOrSame(weekStart.minus(1)))
    return open.sortedWith(importantFirst.then(byDueSeen(now)))
        .groupBy { if (it.important) DueSection.IMPORTANT else sectionOf(it.due, now, today, lastOfWeek) }
        .toSortedMap()
        .map { (section, tasks) -> SectionOfTasks(section, tasks) }
}

private fun sectionOf(due: Due?, now: LocalDateTime, today: LocalDate, lastOfWeek: LocalDate): DueSection = when {
    due == null -> DueSection.NO_DATE
    due.isOverdue(now) -> DueSection.OVERDUE
    due.date == today -> DueSection.TODAY
    due.date == today.plusDays(1) -> DueSection.TOMORROW
    due.date <= lastOfWeek -> DueSection.THIS_WEEK
    else -> DueSection.LATER
}
