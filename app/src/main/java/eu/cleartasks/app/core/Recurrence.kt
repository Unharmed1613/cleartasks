package eu.cleartasks.app.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

enum class Frequency { DAILY, WEEKLY, MONTHLY, YEARLY }

/** When a recurrence stops by itself. */
sealed interface RecurrenceEnd {
    /** The last date that still counts. */
    data class OnDate(val date: LocalDate) : RecurrenceEnd

    /** How often the task is still to be checked off, the current due date included. */
    data class AfterCount(val count: Int) : RecurrenceEnd {
        init {
            require(count in 1..MAX_COUNT) { "count must be in 1..$MAX_COUNT, was $count" }
        }
    }

    companion object {
        const val MAX_COUNT = 999
    }
}

/**
 * monthDay: original day for MONTHLY and YEARLY; month: only YEARLY; weekdays: only WEEKLY, never empty there.
 * fromDone: the next date counts from the day of the check-off, not from the due date; never with weekdays.
 */
data class Recurrence(
    val frequency: Frequency,
    val interval: Int = 1,
    val weekdays: Set<DayOfWeek> = emptySet(),
    val monthDay: Int? = null,
    val month: Int? = null,
    val end: RecurrenceEnd? = null,
    val fromDone: Boolean = false,
) {
    init {
        require(interval in 1..99) { "interval must be in 1..99, was $interval" }
        require(frequency != Frequency.WEEKLY || weekdays.isNotEmpty()) { "WEEKLY needs weekdays" }
        require(frequency != Frequency.WEEKLY || !fromDone) { "WEEKLY counts from its weekdays" }
        if (frequency == Frequency.MONTHLY || frequency == Frequency.YEARLY) {
            require(monthDay in 1..31) { "$frequency needs a monthDay in 1..31, was $monthDay" }
        }
        if (frequency == Frequency.YEARLY) {
            require(month in 1..12) { "YEARLY needs a month in 1..12, was $month" }
        }
    }
}

fun recurrenceFrom(
    frequency: Frequency,
    interval: Int,
    weekdays: Set<DayOfWeek>,
    date: LocalDate,
): Recurrence = Recurrence(
    frequency = frequency,
    interval = interval,
    weekdays = if (frequency == Frequency.WEEKLY) weekdays else emptySet(),
    monthDay = date.dayOfMonth.takeIf { frequency == Frequency.MONTHLY || frequency == Frequency.YEARLY },
    month = date.monthValue.takeIf { frequency == Frequency.YEARLY },
)

/** The rule after the user changed the due date by hand. */
fun Recurrence.reanchored(date: LocalDate): Recurrence =
    recurrenceFrom(frequency, interval, weekdays, date).copy(end = end, fromDone = fromDone)

/**
 * The first date of the rule that is after [due] and in the future: without a time that means
 * tomorrow at the earliest, with a time it can still be today.
 */
fun Recurrence.nextDue(due: Due, now: LocalDateTime): Due = generateSequence(0L) { it + 1 }
    .flatMap { datesInPeriod(due.date, it * interval) }
    .filter { it > due.date }
    .map { Due(it, due.time) }
    .first { if (it.time == null) it.date > now.toLocalDate() else it.date.atTime(it.time) > now }

/**
 * The next due date and the rule from then on, or null when there is none left. Dates that were
 * skipped do not count.
 */
fun Recurrence.advanced(due: Due, now: LocalDateTime): Pair<Due, Recurrence>? = endedBy(nextDue(due, now))

/** As [advanced], for a task that is checked off [now]: here it matters what the rule counts from. */
fun Recurrence.checkedOff(due: Due, now: LocalDateTime): Pair<Due, Recurrence>? {
    if (!fromDone) return advanced(due, now)
    val today = now.toLocalDate()
    val next = when (frequency) {
        Frequency.DAILY, Frequency.WEEKLY -> today.plusDays(interval.toLong())
        Frequency.MONTHLY -> today.plusMonths(interval.toLong())
        Frequency.YEARLY -> today.plusYears(interval.toLong())
    }
    return endedBy(Due(next, due.time))?.let { (due, rule) -> due to rule.reanchored(next) }
}

private fun Recurrence.endedBy(next: Due): Pair<Due, Recurrence>? {
    return when (end) {
        null -> next to this
        is RecurrenceEnd.OnDate -> if (next.date > end.date) null else next to this
        is RecurrenceEnd.AfterCount ->
            if (end.count == 1) null else next to copy(end = RecurrenceEnd.AfterCount(end.count - 1))
    }
}

/** The rule's dates in the day, week, month or year that lies [offset] periods after that of [from]. */
private fun Recurrence.datesInPeriod(from: LocalDate, offset: Long): Sequence<LocalDate> =
    when (frequency) {
        Frequency.DAILY -> sequenceOf(from.plusDays(offset))
        Frequency.WEEKLY -> {
            val monday = from.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(offset)
            weekdays.sorted().asSequence().map { monday.with(it) }
        }
        Frequency.MONTHLY -> sequenceOf(YearMonth.from(from).plusMonths(offset).atClampedDay(monthDay!!))
        Frequency.YEARLY ->
            sequenceOf(YearMonth.of(from.year, month!!).plusYears(offset).atClampedDay(monthDay!!))
    }

/** [day], or the last day of a month that is shorter than that. */
private fun YearMonth.atClampedDay(day: Int): LocalDate = atDay(minOf(day, lengthOfMonth()))

/** The first of [weekdays] from [today] on, today included. */
fun firstMatchingDate(weekdays: Set<DayOfWeek>, today: LocalDate): LocalDate =
    generateSequence(today) { it.plusDays(1) }.take(7).first { it.dayOfWeek in weekdays }
