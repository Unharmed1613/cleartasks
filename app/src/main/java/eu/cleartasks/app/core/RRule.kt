package eu.cleartasks.app.core

import java.time.DayOfWeek

/** RFC 5545 weekday codes are the first two letters of the English names. */
private val DayOfWeek.code: String get() = name.take(2)

fun Recurrence.toRRule(): String = buildString {
    append("FREQ=$frequency;INTERVAL=$interval")
    when (frequency) {
        Frequency.DAILY -> Unit
        Frequency.WEEKLY -> append(";WKST=MO;BYDAY=${weekdays.sorted().joinToString(",") { it.code }}")
        Frequency.MONTHLY -> append(byMonthDay(monthDay!!))
        Frequency.YEARLY -> append(";BYMONTH=$month${byMonthDay(monthDay!!)}")
    }
}

/** A day that some months lack is written as "the last of the days from 28 up to it". */
private fun byMonthDay(day: Int): String =
    if (day <= 28) ";BYMONTHDAY=$day"
    else ";BYMONTHDAY=${(28..day).joinToString(",")};BYSETPOS=-1"

/** Reads what [toRRule] writes, not RRULE in general. */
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
    )
}
