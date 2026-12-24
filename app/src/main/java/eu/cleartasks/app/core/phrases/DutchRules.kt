package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek

private val weekdays = mapOf(
    "maandag" to DayOfWeek.MONDAY, "dinsdag" to DayOfWeek.TUESDAY, "woensdag" to DayOfWeek.WEDNESDAY,
    "donderdag" to DayOfWeek.THURSDAY, "vrijdag" to DayOfWeek.FRIDAY, "zaterdag" to DayOfWeek.SATURDAY,
    "zondag" to DayOfWeek.SUNDAY,
)
private val WEEKDAY = weekdays.keys.joinToString("|", "(?:", ")")

private val months = listOf(
    "januari", "februari", "maart", "april", "mei", "juni",
    "juli", "augustus", "september", "oktober", "november", "december",
)
private val MONTH = months.joinToString("|", "(?:", ")")

/** Units by their first letter. */
private const val UNIT = "(dag|dagen|week|weken|maand|maanden|jaar|jaren)"
private val frequencies = mapOf(
    'd' to Frequency.DAILY, 'w' to Frequency.WEEKLY, 'm' to Frequency.MONTHLY, 'j' to Frequency.YEARLY,
)

private fun frequencyOf(unit: String?) = frequencies.getValue(unit!!.lower().first())

private val parts = mapOf(
    "ochtend" to DayPart.MORNING, "morgen" to DayPart.MORNING, "voormiddag" to DayPart.MORNING,
    "middag" to DayPart.AFTERNOON, "namiddag" to DayPart.AFTERNOON, "avond" to DayPart.EVENING,
    "nacht" to DayPart.NIGHT,
)
private val PART = parts.keys.joinToString("|", "(?:", ")")
private const val NEXT = "(?:(?:deze|volgende|komende|aankomende|aanstaande) )?"
private const val EVERY = "(?:elke|iedere)"

/** Any time, any date and any day, for what is not understood. */
private val CLOCK = "\\d{1,2}(?:[.:]\\d\\d(?: ?u(?:ur)?)?| ?u(?:ur)?(?: ?\\d\\d)?)(?: 's ${PART}s)?"
private val DATE = "(?:\\d{1,2} $MONTH(?: \\d{4})?|\\d{1,2}[/.-]\\d{1,2}(?:[/.-]\\d{2,4})?)"
private val NAMED_DAY = "(?:vandaag|(?:over)?morgen|$WEEKDAY)"

/** A time that belongs to a day that is not understood is not one of today. */
private val WITH_TIME = "(?:[^0-9]{1,30}$CLOCK)?"

private const val HOUR = "(\\d{1,2})(?:([.:])(\\d\\d)( ?u(?:ur)?)?| ?u(?:ur)?(?: ?(\\d\\d)(?! \\d{2,}))?)"

/** [groups] are those of [HOUR] from [first] on. With a point alone it may be an amount. */
private fun clockOf(groups: List<String?>, first: Int, sure: Boolean, part: DayPart?): Meaning? {
    val onlyPoint = groups[first + 1] == "." && groups[first + 3] == null
    if (onlyPoint && !sure) return null
    return hourOf(groups[first], groups[first + 2] ?: groups[first + 4], part)
}

/** The date unless a weekday beside it says another day. */
private fun Meaning?.on(weekday: String?) = this?.takeIf {
    weekday == null || (it as Meaning.Day).date.dayOfWeek == weekdays[weekday.lower()]
}

private fun yearOf(text: String?) = text?.toInt()?.let { if (it < 100) 2000 + it else it }

/** "Morgen avond om 8 uur", "morgenavond om 8 uur", "'s avonds om 8 uur", "vanavond om 8 uur". */
private val timesAfterPart = parts.map { (word, part) ->
    // Not a space in the lookbehind: it would stand for any number.
    val today = if (part == DayPart.EVENING || part == DayPart.AFTERNOON) "|van$word " else ""
    val before = "(?:(?<=$NAMED_DAY\\x20)$word |(?<=(?:morgen|$WEEKDAY)$word\\x20)|'s ${word}s $today)"
    Rule(TIME, "$before(?:om )?$HOUR") { groups, _ -> clockOf(groups, 1, sure = true, part) }
}

internal val dutchRules = PhraseRules(
    rules = timesAfterPart + listOf(
        Rule(DAY, "vandaag") { _, today -> Meaning.Day(today) },
        Rule(DAY, "morgen") { _, today -> Meaning.Day(today.plusDays(1)) },
        Rule(DAY, "overmorgen") { _, today -> Meaning.Day(today.plusDays(2)) },
        Rule(DAY, "(?:op )?$NEXT($WEEKDAY)") { (_, day), today ->
            nextWeekday(weekdays.getValue(day!!.lower()), today)
        },
        // "Morgenavond" is one word; without a time it stays in the title.
        Rule(DAY, "morgen(?:ochtend|voormiddag|middag|namiddag|avond)(?= (?:om )?$CLOCK)") { _, today ->
            Meaning.Day(today.plusDays(1))
        },
        Rule(DAY, "(?:op )?$NEXT($WEEKDAY)(?:ochtend|morgen|voormiddag|middag|namiddag|avond)(?= (?:om )?$CLOCK)") {
                (_, day), today ->
            nextWeekday(weekdays.getValue(day!!.lower()), today)
        },
        Rule(REPEAT, "$EVERY ($WEEKDAY)(?:ochtend|morgen|voormiddag|middag|namiddag|avond)(?= (?:om )?$CLOCK)") {
                (_, day), _ ->
            onWeekdays(day!!, weekdays)
        },
        Rule(DAY, "over (\\d+|een) $UNIT") { (_, count, unit), today ->
            inPeriods(count!!.toCount(), frequencyOf(unit), today)
        },
        Rule(DAY, "(?:op )?(?:($WEEKDAY),? )?(\\d{1,2}) ($MONTH)(?: (20\\d\\d))?") { groups, today ->
            val (_, weekday, day, month, year) = groups
            dayOf(day!!.toInt(), months.indexOf(month!!.lower()) + 1, year?.toInt(), today).on(weekday)
        },
        Rule(DAY, "(?:op )?(?:($WEEKDAY),? )?(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4}|\\d\\d)") { groups, today ->
            val (_, weekday, day, month, year) = groups
            dayOf(day!!.toInt(), month!!.toInt(), yearOf(year), today).on(weekday)
        },
        // Without such a word 1/2 is a half and 3-2 a score.
        Rule(DAY, "(?:op (?:($WEEKDAY),? )?|($WEEKDAY),? )(\\d{1,2})[/.-](\\d{1,2})(?! ?u)") { groups, today ->
            dayOf(groups[3]!!.toInt(), groups[4]!!.toInt(), null, today).on(groups[1] ?: groups[2])
        },
        Rule(TIME, "(?<!(?:morgen|$WEEKDAY)$PART\\x20)(om |rond |tegen )?$HOUR(?: (?:'s ($PART)s|in de ($PART)))?") { groups, _ ->
            clockOf(groups, 2, sure = groups[1] != null, parts[(groups[7] ?: groups[8])?.lower()])
        },
        Rule(REPEAT, "dagelijks") { _, _ -> repeating(Frequency.DAILY) },
        Rule(REPEAT, "wekelijks") { _, _ -> repeating(Frequency.WEEKLY) },
        Rule(REPEAT, "maandelijks") { _, _ -> repeating(Frequency.MONTHLY) },
        Rule(REPEAT, "jaarlijks") { _, _ -> repeating(Frequency.YEARLY) },
        Rule(REPEAT, "(?:$EVERY (dag|week|maand)|(?:elk|ieder) (jaar))") { (_, unit, year), _ ->
            repeating(frequencyOf(unit ?: year))
        },
        Rule(REPEAT, "(?:$EVERY|om de) (\\d+) $UNIT") { (_, count, unit), _ ->
            repeating(frequencyOf(unit), count.toCount())
        },
        // Every other one.
        Rule(REPEAT, "om de (dag|week|maand)") { (_, unit), _ -> repeating(frequencyOf(unit), 2) },
        Rule(REPEAT, "$EVERY ($WEEKDAY(?:(?: ?, ?| en )$WEEKDAY)*)") { (_, days), _ -> onWeekdays(days!!, weekdays) },
        // Before a word the second number may count something: "18 uur 30 personen".
        notADate("(?:om )?\\d{1,2} ?u(?:ur)? \\d\\d(?= \\p{L})"),
        notADate(
            "(?:om )?(?:(?:\\d+|vijf|tien) )?(?:minuten )?(?:half|kwart voor|kwart over|voor|over)(?: half)? " +
                "\\d{1,2}(?: ?u(?:ur)?)?(?: 's ${PART}s)?",
        ),
        // How long, or a time that something only comes before or after.
        notADate("(?:om )?$CLOCK (?:per|lang|durend)"),
        notADate(
            "(?:voor|na|sinds|vanaf|tot|van|binnen|in|per|elke|iedere|om de|de|het|een|maximaal|minimaal|ongeveer|" +
                "uiterlijk) $CLOCK",
        ),
        // In English "december 17" is a date, here the hour may follow: "25 december 17 uur".
        notADate("(?<=\\d\\x20)(?:april|september|november|december) \\d{1,2}"),
        notADate("tussen $CLOCK en $CLOCK"),
        notADate("tussen \\d{1,2} en $CLOCK"),
        // Several days without a word for "every".
        notADate("(?<!(?:elke|iedere|,)\\x20)$WEEKDAY(?:(?: ?, ?| en | of | tot | tot en met | t/m )$WEEKDAY)+$WITH_TIME"),
        // Without a word before it 24-12 is no date, but its time is not one of today either.
        notADate("(?<!(?:op|$WEEKDAY),?\\x20)\\d{1,2}[/.-]\\d{1,2},? (?:om )?$CLOCK"),
        // A day without its month.
        notADate("(?:op )?(?:de )?\\d{1,2}(?:e|ste|de) (?:om )?$CLOCK"),
        notADate("op \\d{1,2} om $CLOCK"),
        notADate("(?:op )?$WEEKDAY,? (?:de )?\\d{1,2}(?! ?u(?:ur)?(?!\\p{L})| $MONTH|[.:][0-9])(?:e|ste|de)?$WITH_TIME"),
        // Here "morgen" is the morning.
        notADate(
            "(?:goede|goeie|elke|iedere|deze|de|een) (?:ochtend|morgen|middag|avond|nacht)$WITH_TIME",
        ),
        notADate("(?:vanochtend|vanmorgen|vannacht)$WITH_TIME"),
        notADate(
            "(?:voor|na|sinds|vanaf|tot|t/m|tot en met|van|over|per|behalve|rond|uiterlijk|de|het|een|afgelopen|vorige|" +
                "goede|witte|blauwe|zwarte) $NAMED_DAY(?:$PART)?$WITH_TIME",
        ),
        notADate(
            "(?:voor|na|sinds|vanaf|tot|t/m|tot en met|van|per|behalve|rond|uiterlijk) (?:op )?(?:$WEEKDAY,? )?" +
                "$DATE$WITH_TIME",
        ),
        notADate("(?:eerste|tweede|derde|vierde|laatste|\\d+e|\\d+de|\\d+ste|andere|om de) $WEEKDAY(?:$PART)?$WITH_TIME"),
        // The Friday of next week is not the next one.
        notADate("(?:volgende week|over (?:een week|\\d+ weken)),? (?:op )?$WEEKDAY(?:$PART)?$WITH_TIME"),
        notADate("(?:op )?(?:vandaag|morgen|$WEEKDAY)(?:$PART)? (?:volgende week|over (?:een|\\d+) $UNIT)$WITH_TIME"),
        notADate("$EVERY $WEEKDAY om de $UNIT"),
        notADate("over (?:\\d+|een) $UNIT (?:of|en)"),
        notADate("van $EVERY (?:dag|week|maand)"),
        notADate("$EVERY dag (?:van|behalve(?: (?:op )?$NAMED_DAY)?)"),
        notADate("(?:x|keer|maal|\\d+x) (?:dagelijks|wekelijks|maandelijks|jaarlijks|$EVERY $UNIT)"),
        notADate("dagelijks (?:bestuur|leven|brood)"),
        // A part of the day goes with a time beside it, but not with one farther away.
        notADate("(?:vandaag|morgen|$WEEKDAY) ?$PART(?! (?:om )?[0-9])[^0-9]{1,60}$CLOCK"),
        notADate("(?:op )?(?:vandaag|morgen|$WEEKDAY) (?:vroeg|laat)$WITH_TIME"),
        notADate("(?:$WEEKDAY|morgen)nacht (?:om )?$CLOCK"),
        notADate("(?:om )?$CLOCK,? (?:op )?(?:vandaag|morgen|$WEEKDAY) ?$PART"),
    ),
    daytimes = "(?:in de |tegen de )?(?:ochtend|morgen|voormiddag|middag|namiddag|avond|nacht)|vroeg|laat|" +
        "'s (?:ochtends|morgens|middags|avonds|nachts)",
    until = "tot|tot en met|t/m|tm|en|of",
    spelling = spellingOf("éèêë" to 'e', "óòôö" to 'o', "’‘`" to '\''),
)
