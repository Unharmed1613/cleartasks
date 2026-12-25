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
    val pattern: String,
    val read: (groups: List<String?>, today: LocalDate) -> Meaning?,
)

/** Text that is no date, whatever it holds. */
internal fun notADate(pattern: String) = Rule(Kind.NONE, pattern) { _, _ -> null }

/**
 * The rules of one language. [daytimes] are the words that after a day name a part of it, [until]
 * those that join two days or times into a span; both are alternatives of a pattern.
 *
 * [spelling] is applied to each character of a title before anything is looked for, so patterns and
 * names are written in its results. A language that is not [spaced] puts its words side by side.
 *
 * A time counts for nothing beside a day that is named but not understood: "tomorrow evening, cinema
 * 19:30" is not about today. So a rule for a [Kind.DAY] that reads as null is of use too.
 */
internal class PhraseRules(
    rules: List<Rule>,
    val daytimes: String,
    val until: String,
    val spelling: (Char) -> Char = { it },
    val spaced: Boolean = true,
) {
    val regexes: List<Pair<Rule, Regex>> = rules.map { it to phraseRegex(it.pattern, spaced) }
}

/**
 * The digits of every script as 0 to 9, and each character of the first of a pair, small or capital,
 * as the second: accents that may be missing.
 */
internal fun spellingOf(vararg pairs: Pair<String, Char>): (Char) -> Char {
    val letters = buildMap {
        for ((from, to) in pairs) for (char in from) {
            put(char, to)
            put(char.uppercaseChar(), to)
        }
    }
    return { char -> letters[char] ?: if (char.isDigit()) '0' + char.digitToInt() else char }
}

/** English counts in every language. */
internal fun rulesFor(language: String): List<PhraseRules> = when (language) {
    "de" -> listOf(englishRules, germanRules)
    "ar" -> listOf(englishRules, arabicRules)
    "es" -> listOf(englishRules, spanishRules)
    "fr" -> listOf(englishRules, frenchRules)
    "hi" -> listOf(englishRules, hindiRules)
    // The older code is what Android says.
    "in", "id" -> listOf(englishRules, indonesianRules)
    "it" -> listOf(englishRules, italianRules)
    "nl" -> listOf(englishRules, dutchRules)
    "pl" -> listOf(englishRules, polishRules)
    "pt" -> listOf(englishRules, portugueseRules)
    "ru" -> listOf(englishRules, russianRules)
    "sl" -> listOf(englishRules, slovenianRules)
    "tr" -> listOf(englishRules, turkishRules)
    "uk" -> listOf(englishRules, ukrainianRules)
    "zh" -> listOf(englishRules, chineseRules)
    else -> listOf(englishRules)
}

private const val SPACE = "[\\s\\u00a0]"

/** In a rule's pattern a space stands for any number of spaces, and " ?" for none as well. */
internal fun spaced(pattern: String) = pattern.replace(" ?", "$SPACE*").replace(" ", "$SPACE+")

/** Vowel signs of Hindi and Arabic: a word goes on with them, though they are no letters. */
private const val SIGNS = "\\u0900-\\u0903\\u093a-\\u094f\\u0962\\u0963\\u064b-\\u065f\\u0670"

// Not \b: Android and the JVM disagree on whether an umlaut is a part of a word.
private const val START = "(?<![\\p{L}\\p{N}$SIGNS/_-])(?<!\\p{N}[.,:])"
internal const val END = "(?![\\p{L}\\p{N}$SIGNS/_-])(?![.,:'’][\\p{L}\\p{N}])"

/** Side by side with other words, only a number must not be cut out of a longer one. */
private const val NUMBER_START = "(?:(?<![0-9])(?<![0-9][.,:/-])|(?![0-9]))"
private const val NUMBER_END = "(?:(?![0-9])(?![.,:/-][0-9])|(?<![0-9]))"

/** [pattern] as whole words only, if the language has [words] between spaces. */
private fun phraseRegex(pattern: String, words: Boolean): Regex {
    val (start, end) = if (words) START to END else NUMBER_START to NUMBER_END
    return Regex("$start(?:${spaced(pattern)})$end", RegexOption.IGNORE_CASE)
}

internal fun String.lower() = lowercase(Locale.ROOT)

internal fun timeOf(hour: String?, minute: String?): Meaning? {
    val h = hour!!.toInt()
    val m = minute?.toInt() ?: 0
    return if (h in 0..23 && m in 0..59) Meaning.Time(LocalTime.of(h, m)) else null
}

/** A part of the day named beside an hour. */
internal enum class DayPart { MORNING, NOON, AFTERNOON, EVENING, NIGHT }

/**
 * A time that may stand on a 12 hour clock. A full hour from 1 to 12 without a [part] is none: it
 * is as often meant for the evening. With minutes the clock has 24 hours. A [part] that does not go
 * with the hour leaves it open too.
 */
internal fun hourOf(hour: String?, minute: String?, part: DayPart?): Meaning? {
    val h = hour!!.toInt()
    val inDay = when (part) {
        null -> h.takeIf { minute != null || it !in 1..12 }
        DayPart.MORNING -> h.takeIf { it in 1..11 }
        DayPart.NOON -> if (h in 1..3) h + 12 else h.takeIf { it in 11..15 }
        DayPart.AFTERNOON -> if (h in 1..11) h + 12 else h.takeIf { it in 12..19 }
        DayPart.EVENING -> if (h in 5..11) h + 12 else h.takeIf { it in 17..23 }
        DayPart.NIGHT -> if (h in 7..11) h + 12 else h.takeIf { it in 0..4 || it in 19..23 }
    }
    return inDay?.let { timeOf("$it", minute) }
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
    // Longer names first: one may begin like another.
    val name = Regex(names.keys.sortedByDescending { it.length }.joinToString("|"))
    val days = name.findAll(text.lower()).map { names.getValue(it.value) }.toSet()
    return Meaning.Repeat(PhraseRepeat(Frequency.WEEKLY, weekdays = days))
}
