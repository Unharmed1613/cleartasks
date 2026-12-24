package eu.cleartasks.app.ui

import android.content.Context
import android.text.format.DateFormat
import eu.cleartasks.app.R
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

/** [dueText] outside of the screens: with the words, the language and the patterns of [context]. */
fun relativeDueText(context: Context, due: Due, today: LocalDate): String {
    val locale = context.resources.configuration.locales[0]
    val words = DueWords(context.getString(R.string.today), context.getString(R.string.tomorrow))
    return dueText(due, today, locale, deviceDuePatterns(context, locale), words)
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

    val date = when (due.date) {
        today -> words.today
        today.plusDays(1) -> words.tomorrow
        else -> dateText(due.date, today, locale, patterns)
    }
    val time = due.time ?: return date
    return date + separator(locale) + format(patterns.time).format(time)
}

/** A day as the heading of its tasks; tomorrow is a word and a date. */
fun dayText(date: LocalDate, today: LocalDate, locale: Locale, patterns: DuePatterns, words: DueWords): String {
    val written = dateText(date, today, locale, patterns)
    return if (date == today.plusDays(1)) words.tomorrow + separator(locale) + written else written
}

/** What stands between a day and its time. */
private fun separator(locale: Locale) = when (locale.language) {
    "ar" -> "، "
    "zh" -> " "
    else -> ", "
}

/** Names one after the other, as in "Mon, Fri". */
fun enumerated(names: List<String>, locale: Locale): String = names.joinToString(
    when (locale.language) {
        "ar" -> "، "
        "zh" -> "、"
        else -> ", "
    },
)

private fun dateText(date: LocalDate, today: LocalDate, locale: Locale, patterns: DuePatterns): String =
    DateTimeFormatter.ofPattern(if (date.year == today.year) patterns.withoutYear else patterns.withYear, locale)
        .format(date)
