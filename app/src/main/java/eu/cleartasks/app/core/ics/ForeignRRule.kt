package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.RecurrenceEnd
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

/** The parts a rule may have besides FREQ, INTERVAL and WKST. */
private val PARTS = mapOf(
    Frequency.DAILY to emptySet(),
    Frequency.WEEKLY to setOf("BYDAY"),
    Frequency.MONTHLY to setOf("BYMONTHDAY", "BYSETPOS"),
    Frequency.YEARLY to setOf("BYMONTH", "BYMONTHDAY", "BYSETPOS"),
)

/** The rule of another app for a task that is [due]; null when cleartasks has no such rule. [zone] is that of the phone. */
fun foreignRecurrence(rrule: String, due: Due, zone: ZoneId): Recurrence? {
    val written = rrule.uppercase(Locale.ROOT).split(";").filter { it.isNotBlank() }
        .map { it.substringBefore("=").trim() to it.substringAfter("=", "").trim() }
    val parts = written.toMap()
    if (parts.size != written.size) return null
    val rule = endless(parts - ENDS, due.date) ?: return null
    return when {
        ENDS.none { it in parts } -> rule
        ENDS.all { it in parts } -> null
        else -> end(parts, due, zone)?.let { rule.copy(end = it) }
    }
}

private val ENDS = setOf("UNTIL", "COUNT")

private fun end(parts: Map<String, String>, due: Due, zone: ZoneId): RecurrenceEnd? {
    val until = parts["UNTIL"]
        ?: return parts["COUNT"]?.toIntOrNull()?.takeIf { it in 1..RecurrenceEnd.MAX_COUNT }?.let(RecurrenceEnd::AfterCount)
    return try {
        if ('T' !in until) return RecurrenceEnd.OnDate(LocalDate.parse(until, DATE))
        val written = LocalDateTime.parse(until.removeSuffix("Z"), DATE_TIME)
        val last = if (until.endsWith("Z")) written.atZone(ZoneOffset.UTC).withZoneSameInstant(zone).toLocalDateTime() else written
        // On its last day it can be over before the task is due.
        val over = due.time != null && last.toLocalTime() < due.time
        RecurrenceEnd.OnDate(if (over) last.toLocalDate().minusDays(1) else last.toLocalDate())
    } catch (_: DateTimeException) {
        null
    }
}

private fun endless(parts: Map<String, String>, due: LocalDate): Recurrence? {
    val frequency = Frequency.entries.firstOrNull { it.name == parts["FREQ"] } ?: return null
    if (parts.keys.any { it !in PARTS.getValue(frequency) + setOf("FREQ", "INTERVAL", "WKST") }) return null
    val interval = (parts["INTERVAL"] ?: "1").toIntOrNull()?.takeIf { it in 1..99 } ?: return null

    return when (frequency) {
        Frequency.DAILY -> Recurrence(frequency, interval)
        Frequency.WEEKLY -> {
            val days = weekdays(parts["BYDAY"] ?: due.dayOfWeek.name.take(2)) ?: return null
            // Which days share a week matters once weeks are skipped.
            val sameWeeks = interval == 1 || days == setOf(due.dayOfWeek) || (parts["WKST"] ?: "MO") == "MO"
            if (sameWeeks) Recurrence(frequency, interval, weekdays = days) else null
        }
        Frequency.MONTHLY -> {
            val day = monthDay(parts, due) ?: return null
            Recurrence(frequency, interval, monthDay = day)
        }
        Frequency.YEARLY -> {
            // A day without a month would come every month.
            if ("BYMONTHDAY" in parts && "BYMONTH" !in parts) return null
            val month = (parts["BYMONTH"] ?: "${due.monthValue}").toIntOrNull()?.takeIf { it in 1..12 } ?: return null
            val day = monthDay(parts, due) ?: return null
            Recurrence(frequency, interval, monthDay = day, month = month)
        }
    }
}

/** Null if one of them is no plain weekday, such as the second Tuesday. */
private fun weekdays(text: String): Set<DayOfWeek>? = text.split(",")
    .map { code -> DayOfWeek.entries.firstOrNull { it.name.take(2) == code.trim() } ?: return null }
    .toSet()

private fun monthDay(parts: Map<String, String>, due: LocalDate): Int? {
    val days = parts["BYMONTHDAY"]?.split(",")?.map { it.trim().toIntOrNull() ?: return null }
    if ("BYSETPOS" in parts) {
        // The way cleartasks writes a day that some months lack.
        return days?.lastOrNull()?.takeIf { it in 29..31 && days == (28..it).toList() && parts["BYSETPOS"] == "-1" }
    }
    val day = if (days == null) due.dayOfMonth else days.singleOrNull()
    return if (day == -1) 31 else day?.takeIf { it in 1..31 }
}
