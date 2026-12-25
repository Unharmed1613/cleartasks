package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek

private val weekdays = mapOf(
    "montag" to DayOfWeek.MONDAY, "dienstag" to DayOfWeek.TUESDAY, "mittwoch" to DayOfWeek.WEDNESDAY,
    "donnerstag" to DayOfWeek.THURSDAY, "freitag" to DayOfWeek.FRIDAY, "samstag" to DayOfWeek.SATURDAY,
    "sonnabend" to DayOfWeek.SATURDAY, "sonntag" to DayOfWeek.SUNDAY,
)
private val WEEKDAY = weekdays.keys.joinToString("|", "(?:", ")")

private val months = listOf(
    "januar", "februar", "märz", "april", "mai", "juni",
    "juli", "august", "september", "oktober", "november", "dezember",
)
private val MONTH = months.joinToString("|", "(", ")")

/** Units by how they begin, which all their forms share. */
private const val UNIT = "(tag|woche|monat|jahr)(?:en|e|n)?"
private val frequencies = mapOf(
    "tag" to Frequency.DAILY, "woche" to Frequency.WEEKLY,
    "monat" to Frequency.MONTHLY, "jahr" to Frequency.YEARLY,
)

/** Only right after a day: in "Schöner Abend 19 Uhr" it belongs to the title. */
private val DAYTIME = "(?<=(?:heute|morgen|$WEEKDAY)[\\s\\u00a0])" +
    "(früh|morgen|vormittag|mittag|nachmittag|abend|nacht)"
private val dayParts = mapOf(
    "früh" to DayPart.MORNING, "morgen" to DayPart.MORNING, "vormittag" to DayPart.MORNING,
    "mittag" to DayPart.NOON, "nachmittag" to DayPart.AFTERNOON,
    "abend" to DayPart.EVENING, "nacht" to DayPart.NIGHT,
)

private fun timeIn(daytime: String?, hour: String?, minute: String?): Meaning? {
    val part = dayParts.getValue(daytime!!.lower())
    // After midnight the night may belong to the day before.
    return if (part == DayPart.NIGHT && hour!!.toInt() < 5) null else hourOf(hour, minute, part)
}

internal val germanRules = PhraseRules(
    rules = listOf(
        Rule(DAY, "heute") { _, today -> Meaning.Day(today) },
        Rule(DAY, "morgen") { _, today -> Meaning.Day(today.plusDays(1)) },
        Rule(DAY, "übermorgen") { _, today -> Meaning.Day(today.plusDays(2)) },
        Rule(DAY, "(?:am )?(?:(?:nächste|kommende)[nr]? )?($WEEKDAY)") { (_, day), today ->
            nextWeekday(weekdays.getValue(day!!.lower()), today)
        },
        Rule(DAY, "in (\\d+|eine[mr]) $UNIT") { (_, count, unit), today ->
            inPeriods(count!!.toCount(), frequencies.getValue(unit!!.lower()), today)
        },
        // The last point is needed: 24.12 can be a version or an amount.
        Rule(DAY, "(?:am )?(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4}|\\d\\d)?") { (_, day, month, year), today ->
            val full = year?.toInt()?.let { if (it < 100) 2000 + it else it }
            dayOf(day!!.toInt(), month!!.toInt(), full, today)
        },
        Rule(DAY, "(?:am )?(\\d{1,2})\\. ?$MONTH(?: (20\\d\\d))?") { (_, day, month, year), today ->
            dayOf(day!!.toInt(), months.indexOf(month!!.lower()) + 1, year?.toInt(), today)
        },
        // "Am 24. um 18 Uhr", "am 24.12", "am 1. Advent": a day, but which?
        Rule(DAY, "am \\d{1,2}\\.(?:\\d{1,2})?") { _, _ -> null },
        Rule(TIME, "$DAYTIME (?:um )?(\\d{1,2})(?:[:.](\\d\\d))? ?uhr(?! \\d)") { (_, daytime, hour, minute), _ ->
            timeIn(daytime, hour, minute)
        },
        Rule(TIME, "$DAYTIME (?:um )?(\\d{1,2}) ?uhr (\\d\\d)(?! \\p{L})") { (_, daytime, hour, minute), _ ->
            timeIn(daytime, hour, minute)
        },
        Rule(TIME, "$DAYTIME (?:um )?(\\d{1,2}):(\\d\\d)") { (_, daytime, hour, minute), _ ->
            timeIn(daytime, hour, minute)
        },
        Rule(TIME, "(?:um )?(\\d{1,2})(?:[:.](\\d\\d))? ?uhr") { (_, hour, minute), _ -> timeOf(hour, minute) },
        // Before a word the second number may count something: "18 Uhr 30 Personen".
        Rule(TIME, "(?:um )?(\\d{1,2}) ?uhr (\\d\\d)(?! \\p{L})") { (_, hour, minute), _ -> timeOf(hour, minute) },
        notADate("(?:um )?\\d{1,2} ?uhr \\d\\d(?= \\p{L})"),
        notADate("(?:um )?(?:halb|dreiviertel|viertel(?: vor| nach)?) \\d{1,2} ?uhr"),
        Rule(TIME, "um (\\d{1,2}):(\\d\\d)") { (_, hour, minute), _ -> timeOf(hour, minute) },
        Rule(REPEAT, "täglich") { _, _ -> repeating(Frequency.DAILY) },
        Rule(REPEAT, "wöchentlich") { _, _ -> repeating(Frequency.WEEKLY) },
        Rule(REPEAT, "monatlich") { _, _ -> repeating(Frequency.MONTHLY) },
        Rule(REPEAT, "jährlich") { _, _ -> repeating(Frequency.YEARLY) },
        Rule(REPEAT, "jede[ns]? (tag|woche|monat|jahr)") { (_, unit), _ ->
            repeating(frequencies.getValue(unit!!.lower()))
        },
        Rule(REPEAT, "alle (\\d+) $UNIT") { (_, count, unit), _ ->
            repeating(frequencies.getValue(unit!!.lower()), count.toCount())
        },
        Rule(REPEAT, "jeden ($WEEKDAY(?:(?: ?, ?| und )$WEEKDAY)*)") { (_, days), _ ->
            onWeekdays(days!!, weekdays)
        },
        // Here "morgen" is the morning.
        Rule(TIME, "(?:guten|jeden|am) morgen") { _, _ -> null },
        notADate("zwischen \\d[\\d:.]*(?: uhr)? und \\d[\\d:.]*(?: uhr)?"),
        // "8 am Bahnhof" and "3 am 24.12" are no times in English.
        notADate("\\d{1,2}(?::\\d\\d)? am(?= [\\p{L}\\p{N}])"),
    ),
    daytimes = "früh|morgen|vormittag|mittag|nachmittag|abend|nacht",
    until = "bis",
)
