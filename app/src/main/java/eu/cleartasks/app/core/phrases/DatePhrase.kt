package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.firstMatchingDate
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class PhraseRepeat(
    val frequency: Frequency,
    val interval: Int = 1,
    val weekdays: Set<DayOfWeek> = emptySet(),
)

/**
 * The date phrase of a title. [parts] are the recognized places in the title, in order. [date] is
 * final; a null [time] says nothing about a time.
 */
data class DatePhrase(
    val parts: List<IntRange>,
    val date: LocalDate,
    val time: LocalTime?,
    val repeat: PhraseRepeat?,
)

/**
 * The date phrase in [title], if there is one and something is left without it. [language] is an
 * ISO 639 code; English always counts too. [chosen] is a date the user has set. [ignored] holds
 * texts from [phraseTexts] or [texts] that are to stay in the title. [earliest] stands in for today
 * when nothing names a day.
 */
fun findDatePhrase(
    title: String,
    language: String,
    now: LocalDateTime,
    chosen: LocalDate? = null,
    ignored: Set<String> = emptySet(),
    earliest: LocalDate = now.toLocalDate(),
): DatePhrase? {
    val found = matches(title, language, now.toLocalDate()).filterNot { it.text(title) in ignored }
    // Of each kind the last mention counts; the others stay in the title.
    val last = found.groupBy { it.kind }.map { (_, same) -> same.last() }.sortedBy { it.range.first }
    if (last.isEmpty()) return null

    val meanings = last.map { it.meaning }
    val day = meanings.firstNotNullOfOrNull { it as? Meaning.Day }?.date
    val time = meanings.firstNotNullOfOrNull { it as? Meaning.Time }?.time
    val repeat = meanings.firstNotNullOfOrNull { it as? Meaning.Repeat }?.repeat
    val date = day ?: chosen ?: firstDate(repeat?.weekdays.orEmpty(), time, now, earliest)
    val phrase = DatePhrase(
        parts = last.map { it.range },
        date = date,
        time = time,
        repeat = repeat?.let {
            if (it.frequency == Frequency.WEEKLY && it.weekdays.isEmpty()) it.copy(weekdays = setOf(date.dayOfWeek))
            else it
        },
    )
    // A title of nothing but a date phrase is a title.
    return phrase.takeIf { saysSomething(it.titleWithout(title)) }
}

/**
 * The first day from [earliest] on that is one of [weekdays], if there are any, and on which [time]
 * is still to come.
 */
private fun firstDate(
    weekdays: Set<DayOfWeek>, time: LocalTime?, now: LocalDateTime, earliest: LocalDate,
): LocalDate {
    val from = if (time != null && earliest.atTime(time) <= now) earliest.plusDays(1) else earliest
    return if (weekdays.isEmpty()) from else firstMatchingDate(weekdays, from)
}

/** [title] without the date phrase and the spaces and separators that it leaves behind. */
fun DatePhrase.titleWithout(title: String): String = withoutParts(title, parts)

/** Whether there is more in [text] than points and spaces. */
internal fun saysSomething(text: String): Boolean = SOMETHING.containsMatchIn(text)

/** [title] without [places] and the spaces and separators that they leave behind. */
internal fun withoutParts(title: String, places: List<IntRange>): String {
    val parts = places.sortedBy { it.first }
    val rest = buildString {
        var from = 0
        for (part in parts) {
            append(title, from, part.first).append(GAP)
            from = part.last + 1
        }
        append(title, from, title.length)
    }
    var clean = rest.replace(GAP_IN_CHINESE, "")
        .replace(GAP, ' ')
        .replace(SPACES, " ")
        .replace(EMPTY_BRACKETS, "")
        .replace(DOUBLE_COMMA, ",")
        .replace(SPACE_BEFORE_POINT, "$1")
        .trim()
    // Only at an edge where the phrase was: any other separator there is the user's own.
    if (title.substring(0, parts.first().first).all(::isSeparator)) clean = clean.dropWhile(::isSeparator)
    if (title.substring(parts.last().last + 1).all(::isSeparator)) clean = clean.dropLastWhile(::isSeparator)
    return clean
}

/** The recognized parts of [title], lower case. */
fun DatePhrase.texts(title: String): Set<String> = parts.map { title.substring(it).lower() }.toSet()

/** Every text in [title] that names a day, a time or a recurrence, lower case. */
fun phraseTexts(title: String, language: String, now: LocalDateTime): Set<String> =
    matches(title, language, now.toLocalDate()).map { it.text(title) }.toSet()

/** Where a part of the phrase was; no title has this character. */
private const val GAP = '\uE000'
private const val CHINESE = "[\\u3000-\\u9fff\\uff00-\\uff0f\\uff1a-\\uff1f]"
private val GAP_IN_CHINESE = Regex("(?<=$CHINESE)$GAP+(?=$CHINESE)")
private val SOMETHING = Regex("[^\\s\\u00a0\\p{P}]")
private val SPACES = Regex("[\\s\\u00a0]+")
private val EMPTY_BRACKETS = Regex(" ?\\( ?\\)")
private val DOUBLE_COMMA = Regex(", ?,")
private val SPACE_BEFORE_POINT = Regex(" ([,.;:!?])(?= |$)")

private fun isSeparator(char: Char) = char.isWhitespace() || char in "\u00a0,;:-–—，、；：،؛"

/** A place in a title that matched a rule; without a [meaning] it only keeps others away. */
private class Match(val range: IntRange, val kind: Kind, val meaning: Meaning?) {
    val length get() = range.last - range.first + 1
    fun text(title: String) = title.substring(range).lower()
}

/** What [title] says about dates, in order and without overlaps. */
private fun matches(title: String, language: String, today: LocalDate): List<Match> {
    // Letter by letter, so that every place is the same in both.
    val spelled = rulesFor(language).map { rules -> rules to title.map(rules.spelling).joinToString("") }
    val found = spelled.flatMap { (rules, text) ->
        rules.regexes.flatMap { (rule, regex) ->
            regex.findAll(text).map { match ->
                Match(match.range, rule.kind, rule.read(match.groups.map { it?.value }, today))
            }
        }
    }
    val vetoes = spelled.flatMap { (rules, text) -> vetoes(text, rules, found) }
    val taken = mutableListOf<Match>()
    // The longer match wins; between equals the one that says it is nothing.
    for (match in (found + vetoes)
        .sortedWith(compareByDescending<Match> { it.length }.thenBy { it.meaning != null })) {
        if (taken.none { it.range.first <= match.range.last && match.range.first <= it.range.last }) taken += match
    }
    val understood = taken.filter { it.meaning != null }.sortedBy { it.range.first }
    // Without the day a time alone would mean today.
    val dayLost = understood.none { it.kind != Kind.TIME } && taken.any { it.losesADay(found, today) }
    return if (dayLost) emptyList() else understood
}

/** Whether this names a day other than [today] that is not understood. A veto on a time names none. */
private fun Match.losesADay(found: List<Match>, today: LocalDate): Boolean {
    if (meaning != null || kind == Kind.TIME) return false
    if (kind == Kind.DAY) return true
    val day = found.filter { it.namesADay && it.range within range }.minByOrNull { it.range.first }
    return day != null && day.meaning != Meaning.Day(today)
}

private val Match.namesADay get() = meaning is Meaning.Day || meaning is Meaning.Repeat

private infix fun IntRange.within(other: IntRange) = first >= other.first && last <= other.last

/** Spans of time and parts of a day around the matches in [found]: these are not understood. */
private fun vetoes(title: String, rules: PhraseRules, found: List<Match>): List<Match> {
    val space = if (rules.spaced) " " else " ?"
    val until = "(?: ?[-–—] ?|$space(?:${rules.until})$space)"
    val joined = Regex(spaced(until), RegexOption.IGNORE_CASE)
    val numberBefore = Regex("\\p{N}[\\p{N}.:]*${spaced(until)}$", RegexOption.IGNORE_CASE)
    val daytime = Regex(spaced("^$space(?:${rules.daytimes})") + if (rules.spaced) END else "", RegexOption.IGNORE_CASE)

    return buildList {
        for (match in found.filter { it.kind != Kind.NONE }) {
            val (first, last) = match.range.first to match.range.last
            val aDay = match.kind == Kind.DAY || (match.meaning as? Meaning.Repeat)?.repeat?.weekdays?.isNotEmpty() == true
            if (aDay) {
                daytime.find(title.substring(last + 1))?.let { word ->
                    val end = last + word.value.length
                    // Where it begins a time, as in "tomorrow afternoon at 6", it is understood.
                    if (found.none { it.kind == Kind.TIME && it.meaning != null && it.range.first in last + 1..end }) {
                        add(veto(first..end))
                    }
                }
            }
            // "10 to 12 pm": the first number is no time by itself.
            if (title[first].isDigit()) {
                numberBefore.find(title.substring(0, first))?.let { add(veto(it.range.first..last)) }
            }
            found.filter { it.kind == match.kind && it.range.first > last + 1 }
                .filter { joined.matches(title.substring(last + 1, it.range.first)) }
                .forEach { add(veto(first..it.range.last)) }
        }
    }
}

private fun veto(range: IntRange) = Match(range, Kind.NONE, null)
