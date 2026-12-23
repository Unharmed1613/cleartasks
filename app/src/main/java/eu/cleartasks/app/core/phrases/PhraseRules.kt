package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/** What a recognized text says. */
internal sealed interface Meaning {
    data class Day(val date: LocalDate) : Meaning
    data class Time(val time: LocalTime) : Meaning
    data class Repeat(val repeat: PhraseRepeat) : Meaning
}

internal enum class Kind { DAY, TIME, REPEAT, NONE }

/**
 * One way to write something. [read] gets the groups of the match, null for those that are not
 * there, and today's date. Where it returns null, the text means nothing, nor does a part of it.
 */
internal class Rule(
    val kind: Kind,
    pattern: String,
    val read: (groups: List<String?>, today: LocalDate) -> Meaning?,
) {
    val regex = phraseRegex(pattern)
}

/** Text that is no date, whatever it holds. */
internal fun notADate(pattern: String) = Rule(Kind.NONE, pattern) { _, _ -> null }

/**
 * The rules of one language. [daytimes] are the words that after a day name a part of it, [until]
 * those that join two days or times into a span; both are alternatives of a pattern.
 */
internal class PhraseRules(val rules: List<Rule>, val daytimes: String, val until: String)

/** English counts in every language. */
internal fun rulesFor(language: String): List<PhraseRules> = when (language) {
    "de" -> listOf(englishRules, germanRules)
    else -> listOf(englishRules)
}

private const val SPACE = "[\\s\\u00a0]"

/** In a rule's pattern a space stands for any number of spaces, and " ?" for none as well. */
internal fun spaced(pattern: String) = pattern.replace(" ?", "$SPACE*").replace(" ", "$SPACE+")

// Not \b: Android and the JVM disagree on whether an umlaut is a part of a word.
private const val START = "(?<![\\p{L}\\p{N}/_-])(?<!\\p{N}[.,:])"
internal const val END = "(?![\\p{L}\\p{N}/_-])(?![.,:'’][\\p{L}\\p{N}])"

/** [pattern] as whole words only. */
private fun phraseRegex(pattern: String) =
    Regex("$START(?:${spaced(pattern)})$END", RegexOption.IGNORE_CASE)

internal fun String.lower() = lowercase(Locale.ROOT)

internal fun timeOf(hour: String?, minute: String?): Meaning? {
    val h = hour!!.toInt()
    val m = minute?.toInt() ?: 0
    return if (h in 0..23 && m in 0..59) Meaning.Time(LocalTime.of(h, m)) else null
}

/** Without a [year] the next such day, today included. A day that has passed or never comes is none. */
internal fun dayOf(day: Int, month: Int, year: Int?, today: LocalDate): Meaning? {
    // February 29 can be eight years away.
    val years = if (year != null) year..year else today.year..today.year + 8
    return years.firstNotNullOfOrNull { y ->
        runCatching { LocalDate.of(y, month, day) }.getOrNull()?.takeIf { it >= today }
    }?.let(Meaning::Day)
}

/** The first [day] after [today]. */
internal fun nextWeekday(day: DayOfWeek, today: LocalDate): Meaning =
    Meaning.Day(generateSequence(today.plusDays(1)) { it.plusDays(1) }.first { it.dayOfWeek == day })

/** A written count; nothing and words such as "a" are one. More digits than count anywhere are too many. */
internal fun String?.toCount(): Int = when {
    this == null || !first().isDigit() -> 1
    else -> toIntOrNull() ?: Int.MAX_VALUE
}

/** The day [count] days, weeks, months or years from [today]. */
internal fun inPeriods(count: Int, unit: Frequency, today: LocalDate): Meaning? {
    if (count !in 1..999) return null
    val periods = count.toLong()
    return Meaning.Day(
        when (unit) {
            Frequency.DAILY -> today.plusDays(periods)
            Frequency.WEEKLY -> today.plusWeeks(periods)
            Frequency.MONTHLY -> today.plusMonths(periods)
            Frequency.YEARLY -> today.plusYears(periods)
        },
    )
}

internal fun repeating(frequency: Frequency, interval: Int = 1): Meaning? =
    if (interval in 1..99) Meaning.Repeat(PhraseRepeat(frequency, interval)) else null

/** Weekly on the days that [text] names. */
internal fun onWeekdays(text: String, names: Map<String, DayOfWeek>): Meaning {
    val days = Regex("\\p{L}+").findAll(text).mapNotNull { names[it.value.lower()] }.toSet()
    return Meaning.Repeat(PhraseRepeat(Frequency.WEEKLY, weekdays = days))
}
