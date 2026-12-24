package eu.cleartasks.app.core

import java.time.LocalDate

/** The tasks due on [date], important ones first. */
data class DaySection(val date: LocalDate, val tasks: List<Task>)

/** How many days after today are upcoming. */
private const val UPCOMING_DAYS = 7L

/** The [open] tasks due from tomorrow on, day by day; days without any are left out. */
fun upcomingSections(open: List<Task>, today: LocalDate): List<DaySection> {
    val days = today.plusDays(1)..today.plusDays(UPCOMING_DAYS)
    return open.filter { it.due != null && it.due.date in days }
        .sortedWith(importantFirst.then(byDue))
        .groupBy { it.due!!.date }
        .toSortedMap()
        .map { (date, tasks) -> DaySection(date, tasks) }
}
