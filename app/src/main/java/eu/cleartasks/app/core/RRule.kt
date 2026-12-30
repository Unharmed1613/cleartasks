package eu.cleartasks.app.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** RFC 5545 weekday codes are the first two letters of the English names. */
private val DayOfWeek.code: String get() = name.take(2)

private val UNTIL_DATE = DateTimeFormatter.ofPattern("uuuuMMdd", Locale.ROOT)
private val UNTIL_TIME = DateTimeFormatter.ofPattern("'T'HHmmss", Locale.ROOT)

/** An end date is written with the [time] of the due date, as iCalendar wants it, if there is one. */
fun Recurrence.toRRule(time: LocalTime? = null): String = buildString {
    append("FREQ=$frequency;INTERVAL=$interval")
    when (frequency) {
        Frequency.DAILY -> Unit
        Frequency.WEEKLY -> append(";WKST=MO;BYDAY=${weekdays.sorted().joinToString(",") { it.code }}")
        Frequency.MONTHLY -> append(byMonthDay(monthDay!!))
        Frequency.YEARLY -> append(";BYMONTH=$month${byMonthDay(monthDay!!)}")
    }
    when (end) {
        null -> Unit
        is RecurrenceEnd.OnDate ->
            append(";UNTIL=${UNTIL_DATE.format(end.date)}${time?.let(UNTIL_TIME::format).orEmpty()}")
        is RecurrenceEnd.AfterCount -> append(";COUNT=${end.count}")
    }
}

/** A day that some months lack is written as "the last of the days from 28 up to it". */
private fun byMonthDay(day: Int): String =
    if (day <= 28) ";BYMONTHDAY=$day"
    else ";BYMONTHDAY=${(28..day).joinToString(",")};BYSETPOS=-1"

private const val FROM_DONE = "X-FROM=DONE"

/** For the database only: iCalendar knows no rule that counts from the check-off. */
fun Recurrence.toStoredRule(): String = toRRule() + if (fromDone) ";$FROM_DONE" else ""

/** Reads what [toStoredRule] writes, not RRULE in general. */
fun parseRRule(text: String): Recurrence {
    val parts = text.split(";").associate { it.substringBefore("=") to it.substringAfter("=") }
    val weekdays = parts["BYDAY"]?.split(",").orEmpty()
        .map { code -> DayOfWeek.entries.first { it.code == code } }
    return Recurrence(
        frequency = Frequency.valueOf(parts.getValue("FREQ")),
        interval = parts.getValue("INTERVAL").toInt(),
        weekdays = weekdays.toSet(),
        monthDay = parts["BYMONTHDAY"]?.split(",")?.maxOf { it.toInt() },
        month = parts["BYMONTH"]?.toInt(),
        end = parts["UNTIL"]?.let { RecurrenceEnd.OnDate(LocalDate.parse(it, UNTIL_DATE)) }
            ?: parts["COUNT"]?.let { RecurrenceEnd.AfterCount(it.toInt()) },
        fromDone = text.endsWith(FROM_DONE),
    )
}
