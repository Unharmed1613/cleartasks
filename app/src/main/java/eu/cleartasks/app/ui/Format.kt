package eu.cleartasks.app.ui

import android.content.Context
import android.text.format.DateFormat
import eu.cleartasks.app.core.Due
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The words that stand in for the dates next to today. */
data class DueWords(val today: String, val tomorrow: String)

/** How dates and times are written, as patterns of [DateTimeFormatter]. */
data class DuePatterns(val withoutYear: String, val withYear: String, val time: String)

/** The patterns this device writes [locale] with, its 12 or 24 hour setting included. */
fun deviceDuePatterns(context: Context, locale: Locale): DuePatterns {
    fun pattern(skeleton: String) = DateFormat.getBestDateTimePattern(locale, skeleton)
    return DuePatterns(
        withoutYear = pattern("EEEddMM"),
        withYear = pattern("EEEddMMy"),
        time = pattern(if (DateFormat.is24HourFormat(context)) "Hm" else "hm"),
    )
}

/** The due date as a row shows it; the year appears only when it is not the one of [today]. */
fun dueText(
    due: Due,
    today: LocalDate,
    locale: Locale,
    patterns: DuePatterns,
    words: DueWords,
): String {
    fun format(pattern: String) = DateTimeFormatter.ofPattern(pattern, locale)

    val date = when {
        due.date == today -> words.today
        due.date == today.plusDays(1) -> words.tomorrow
        due.date.year == today.year -> format(patterns.withoutYear).format(due.date)
        else -> format(patterns.withYear).format(due.date)
    }
    val time = due.time ?: return date
    return "$date, ${format(patterns.time).format(time)}"
}
