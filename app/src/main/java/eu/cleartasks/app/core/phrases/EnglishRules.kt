package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek

private val weekdays = DayOfWeek.entries.associateBy { it.name.lower() }
private val WEEKDAY = weekdays.keys.joinToString("|", "(?:", ")")

private val months = listOf(
    "january", "february", "march", "april", "may", "june",
    "july", "august", "september", "october", "november", "december",
)
private val MONTH = months.joinToString("|", "(", ")")
private const val YEAR = "(?:,? (20\\d\\d))?"

/** The day of a month, also as "24th". */
private const val NUMBER = "(\\d{1,2})(?:st|nd|rd|th)?"
/** In "8 April 14:00" the 8 is the day. */
private const val NO_DAY_BEFORE = "(?<!(?<!\\d)\\d{1,2}(?:\\.|st|nd|rd|th)?[\\s\\u00a0]?)"

/** Only right after a day: in "Quiet evening 7 pm" it belongs to the title. */
private val DAYTIME = "(?<=(?:today|tomorrow|$WEEKDAY)[\\s\\u00a0])(morning|noon|afternoon|evening|night)"
private val dayParts = mapOf(
    "morning" to DayPart.MORNING, "noon" to DayPart.NOON, "afternoon" to DayPart.AFTERNOON,
    "evening" to DayPart.EVENING, "night" to DayPart.NIGHT,
)

private fun hourOfHalf(hour: String?, half: String?): Int? =
    hour!!.toInt().takeIf { it in 1..12 }?.let { it % 12 + if (half!!.lower() == "pm") 12 else 0 }

private fun timeIn(daytime: String?, hour: Int?, minute: String?): Meaning? {
    val part = dayParts.getValue(daytime!!.lower())
    // After midnight the night may belong to the day before.
    return if (hour == null || part == DayPart.NIGHT && hour < 5) null else hourOf("$hour", minute, part)
}

private val frequencies = mapOf(
    "day" to Frequency.DAILY, "week" to Frequency.WEEKLY,
    "month" to Frequency.MONTHLY, "year" to Frequency.YEARLY,
)

private fun monthNumber(name: String?) = months.indexOf(name!!.lower()) + 1

internal val englishRules = PhraseRules(
    rules = listOf(
        Rule(DAY, "today") { _, today -> Meaning.Day(today) },
        Rule(DAY, "tomorrow") { _, today -> Meaning.Day(today.plusDays(1)) },
        Rule(DAY, "(?:the )?day after tomorrow") { _, today -> Meaning.Day(today.plusDays(2)) },
        Rule(DAY, "(?:on )?(?:next )?($WEEKDAY)") { (_, day), today ->
            nextWeekday(weekdays.getValue(day!!.lower()), today)
        },
        Rule(DAY, "in (\\d+|an?|one) (day|week|month|year)s?") { (_, count, unit), today ->
            inPeriods(count!!.toCount(), frequencies.getValue(unit!!.lower()), today)
        },
        Rule(DAY, "$NO_DAY_BEFORE(?:on )?$MONTH $NUMBER$YEAR") { (_, month, day, year), today ->
            dayOf(day!!.toInt(), monthNumber(month), year?.toInt(), today)
        },
        Rule(DAY, "(?:on )?(?:the )?$NUMBER (?:of )?$MONTH$YEAR") { (_, day, month, year), today ->
            dayOf(day!!.toInt(), monthNumber(month), year?.toInt(), today)
        },
        Rule(DAY, "(?:on )?(\\d{4})-(\\d\\d)-(\\d\\d)") { (_, year, month, day), today ->
            dayOf(day!!.toInt(), month!!.toInt(), year!!.toInt(), today)
        },
        // Of which month?
        Rule(DAY, "on the \\d{1,2}(?:st|nd|rd|th)") { _, _ -> null },
        Rule(TIME, "$DAYTIME (?:at )?(\\d{1,2}):(\\d\\d)") { (_, daytime, hour, minute), _ ->
            timeIn(daytime, hour!!.toInt(), minute)
        },
        Rule(TIME, "$DAYTIME (?:at )?(\\d{1,2})(?::(\\d\\d))? ?(am|pm)") { (_, daytime, hour, minute, half), _ ->
            timeIn(daytime, hourOfHalf(hour, half), minute)
        },
        Rule(TIME, "(?:at )?(\\d{1,2}):(\\d\\d)") { (_, hour, minute), _ -> timeOf(hour, minute) },
        Rule(TIME, "(?:at )?(\\d{1,2})(?::(\\d\\d))? ?(am|pm)") { (_, hour, minute, half), _ ->
            hourOfHalf(hour, half)?.let { timeOf("$it", minute) }
        },
        Rule(REPEAT, "daily") { _, _ -> repeating(Frequency.DAILY) },
        Rule(REPEAT, "weekly") { _, _ -> repeating(Frequency.WEEKLY) },
        Rule(REPEAT, "monthly") { _, _ -> repeating(Frequency.MONTHLY) },
        Rule(REPEAT, "yearly") { _, _ -> repeating(Frequency.YEARLY) },
        Rule(REPEAT, "every (?:(\\d+) )?(day|week|month|year)s?") { (_, count, unit), _ ->
            repeating(frequencies.getValue(unit!!.lower()), count.toCount())
        },
        Rule(REPEAT, "every ($WEEKDAY(?:(?: ?, ?| and )$WEEKDAY)*)") { (_, days), _ ->
            onWeekdays(days!!, weekdays)
        },
        notADate("between \\d[\\d:.]*(?: ?[ap]m)? and \\d[\\d:.]*(?: ?[ap]m)?"),
    ),
    daytimes = "morning|noon|afternoon|evening|night",
    until = "to|until|till|through",
)
