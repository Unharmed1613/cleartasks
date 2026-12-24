package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek
import java.time.LocalDate

/** By how they begin, which all their forms share. */
private val weekdays = mapOf(
    "poniedzial" to DayOfWeek.MONDAY, "wtor" to DayOfWeek.TUESDAY, "srod" to DayOfWeek.WEDNESDAY,
    "czwart" to DayOfWeek.THURSDAY, "piat" to DayOfWeek.FRIDAY, "sobot" to DayOfWeek.SATURDAY,
    "niedziel" to DayOfWeek.SUNDAY,
)
private const val SUBJECT = "(?:poniedzialek|wtorek|sroda|czwartek|piatek|sobota|niedziela)"
private const val OBJECT = "(?:poniedzialek|wtorek|srode|czwartek|piatek|sobote|niedziele)"
private const val SEVERAL = "(?:poniedzialki|wtorki|srody|czwartki|piatki|soboty|niedziele)"
// Not "srod" with any ending: "do środka" is "inside".
private const val ANY_WEEKDAY =
    "(?:(?:poniedzial|wtor|czwart|piat)(?:ek|k\\p{L}{1,3})|srod(?:a|e|y|zie|ami|ach|om)|(?:sobo[tc]|niedziel)\\p{L}{1,3})"

private const val NEXT = "(?:(?:(?:przyszl|nastepn|najblizsz|nadchodzac)[ya]|nast\\.?) )"
private const val ON = "(?:$NEXT?$SUBJECT|(?:we? )(?:$NEXT|ten |t[ea] )?$OBJECT|$NEXT$OBJECT)"

private val months = listOf(
    "stycznia", "lutego", "marca", "kwietnia", "maja", "czerwca",
    "lipca", "sierpnia", "wrzesnia", "pazdziernika", "listopada", "grudnia",
)
private val MONTH = months.joinToString("|", "(?:", ")")
private const val YEAR = "(?: r\\.?| roku)?"
private val ANY_DATE = "(?:\\d{1,2}[./-]\\d{1,2}(?:[./-](?:\\d{4}|\\d\\d)$YEAR|\\.)?|\\d{1,2}(?:-?go)? $MONTH(?: 20\\d\\d$YEAR)?)"

private const val ON_DAY = "(?:dnia|w dniu)"

private const val UNIT = "(dzien|dni|tydzien|tygodnie|tygodni|miesiac|miesiace|miesiecy|rok|lata|lat)"
private fun frequencyOf(unit: String?) = when (unit!!.lower().first()) {
    'd' -> Frequency.DAILY
    't' -> Frequency.WEEKLY
    'm' -> Frequency.MONTHLY
    else -> Frequency.YEARLY
}

private const val PART = "(?:rano|nad ranem|przed poludniem|w poludnie|po poludniu|popoludniu|wieczorem|w nocy|noca)"
private fun partOf(text: String?) = text!!.lower().let {
    when {
        it.startsWith("po") -> DayPart.AFTERNOON
        it.endsWith("poludnie") -> DayPart.NOON
        "wiecz" in it -> DayPart.EVENING
        "noc" in it -> DayPart.NIGHT
        else -> DayPart.MORNING
    }
}

private const val AT = "(?:(?:o |na )?godz(?:\\.|inie|ine|ina)? ?|o )"

/** "O 18 osobach" is about 18 people: only words that cannot be counted may follow, such as verbs. */
private const val NOTHING_COUNTED = "(?! ?[%‰€$£+°]| ?,? ?(?:i )?\\p{N}| " +
    "(?!(?:z|ze|w|we|u|na|przy|pod|dla|do|co|dzis|dzisiaj|jutro|pojutrze|codziennie|$SUBJECT|\\p{L}+c)(?!\\p{L}))\\p{L})"

/** What belongs to a day that is not understood: its time means nothing without it. */
private const val ITS_TIME = "(?:,? (?:$AT|na )?\\d{1,2}(?:[:.]\\d\\d)?(?: $PART)?)?"
private const val NEXT_WEEK = "(?:w (?:przyszlym|nastepnym) tygodniu|za (?:\\d+ )?(?:tydzien|tygodnie|tygodni))"

private fun weekdayIn(text: String) = weekdays.entries.first { it.key in text.lower() }.value

/** A date beside the name of another day is none. */
private fun dateOf(weekday: String?, day: String?, month: Int, year: String?, today: LocalDate): Meaning? {
    val full = year?.toInt()?.let { if (it < 100) 2000 + it else it }
    val date = dayOf(day!!.toInt(), month, full, today)
    return date.takeIf { weekday == null || (it as? Meaning.Day)?.date?.dayOfWeek == weekdayIn(weekday) }
}

internal val polishRules = PhraseRules(
    rules = listOf(
        Rule(DAY, "dzis(?:iaj)?") { _, today -> Meaning.Day(today) },
        Rule(DAY, "jutro") { _, today -> Meaning.Day(today.plusDays(1)) },
        Rule(DAY, "pojutrze") { _, today -> Meaning.Day(today.plusDays(2)) },
        Rule(DAY, "($ON)") { (_, day), today -> nextWeekday(weekdayIn(day!!), today) },
        // "Za rok 2026" and "za miesiąc maj" are what is paid for; working days are not counted.
        Rule(
            DAY,
            "za (?:(\\d+|jeden) )?$UNIT(?! \\d| (?:robocz|styczen|luty|marzec|kwiecien|maj|czerwiec|lipiec|sierpien|" +
                "wrzesien|pazdziernik|listopad|grudzien))",
        ) { (_, count, unit), today -> inPeriods(count.toCount(), frequencyOf(unit), today) },
        notADate(
            "(?:za|o|wy|roz|na)?(?:plac|plat|rachun|faktur|czynsz|liczen|zwrot|premi|skladk|abonament|nalezn)\\p{L}*" +
                "(?: \\p{L}+){0,3} za (?:(?:\\d+|jeden) )?$UNIT",
        ),
        // The last point is needed: 24.12 can be a version or an amount.
        Rule(DAY, "(?:($ON),? )?(?:$ON_DAY )?(\\d{1,2})\\.(\\d{1,2})\\.(?:(\\d{4}|\\d\\d)$YEAR)?") {
                (_, weekday, day, month, year), today ->
            dateOf(weekday, day, month!!.toInt(), year, today)
        },
        Rule(DAY, "(?:($ON),? )?(?:$ON_DAY )?(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4})$YEAR") {
                (_, weekday, day, month, year), today ->
            dateOf(weekday, day, month!!.toInt(), year, today)
        },
        Rule(DAY, "(?:($ON),? (?:$ON_DAY )?|$ON_DAY )(\\d{1,2})[./-](\\d{1,2})") { (_, weekday, day, month), today ->
            dateOf(weekday, day, month!!.toInt(), null, today)
        },
        // A number behind it that is no time: a house in 3 Maja street, or a year long ago.
        Rule(DAY, "(?:($ON),? )?(?:$ON_DAY )?(\\d{1,2})(?:-?go)? ($MONTH)(?: (20\\d\\d)$YEAR)?(?! \\d+(?![\\d:.]))") {
                (_, weekday, day, month, year), today ->
            dateOf(weekday, day, months.indexOf(month!!.lower()) + 1, year, today)
        },
        // The weekday may stand behind the date too; by itself it would be another day.
        Rule(DAY, "(?<!(?:ul|pl|al)\\.?\\s?)(?<!ulic[aye]\\s)(\\d{1,2})(?:-?go)? ($MONTH)(?: (20\\d\\d)$YEAR)?,? \\(?($ON)\\)?") {
                (_, day, month, year, weekday), today ->
            dateOf(weekday, day, months.indexOf(month!!.lower()) + 1, year, today)
        },
        Rule(DAY, "(\\d{1,2})\\.(1[0-2]|0?[1-9])(?:\\.(?:(\\d{4}|\\d\\d)$YEAR)?)?,? \\(?($ON)\\)?") {
                (_, day, month, year, weekday), today ->
            dateOf(weekday, day, month!!.toInt(), year, today)
        },
        notADate("$ON,? \\d{1,2}-?go$ITS_TIME"),
        // "15.01 9:00" is not understood, and the time alone would be one of today.
        notADate(
            "(?<!(?:dnia|dniu|dzis|dzisiaj|jutro|pojutrze|$SUBJECT|$OBJECT)[,\\s]\\s?)(?:0?[1-9]|[12]\\d|3[01])\\.(?:1[0-2]|0?[1-9]),? " +
                "(?:$AT|na )?\\d{1,2}(?:[:.]\\d\\d)?(?: $PART)?",
        ),
        notADate("(?:$AT|na )?\\d{1,2}:\\d\\d,? (?:0?[1-9]|[12]\\d|3[01])\\.(?:1[0-2]|0?[1-9])(?!\\.)"),
        notADate("(?:ul\\.?|ulic\\p{L}|plac\\p{L}?|pl\\.?|alej\\p{L}|al\\.?|rond\\p{L}{1,2}|park\\p{L}{0,2}|osiedl\\p{L}|os\\.) ?\\d{1,2} $MONTH(?: \\d+)?"),

        Rule(TIME, "(?:$AT|na )?(\\d{1,2}):(\\d\\d)") { (_, hour, minute), _ -> timeOf(hour, minute) },
        Rule(TIME, "$AT(\\d{1,2})\\.(\\d\\d)$NOTHING_COUNTED") { (_, hour, minute), _ -> timeOf(hour, minute) },
        Rule(TIME, "$AT(1[3-9]|2[0-3])$NOTHING_COUNTED") { (_, hour), _ -> timeOf(hour, null) },
        // Without "o" two pills may be meant: "2 rano, 1 wieczorem".
        Rule(TIME, "$AT(\\d{1,2})(?:[:.](\\d\\d))? ($PART)") { (_, hour, minute, part), _ ->
            hourOf(hour, minute, partOf(part))
        },
        Rule(TIME, "(\\d{1,2}):(\\d\\d) ($PART)") { (_, hour, minute, part), _ -> hourOf(hour, minute, partOf(part)) },
        Rule(TIME, "($PART),? (?:$AT)?(\\d{1,2}):(\\d\\d)") { (_, part, hour, minute), _ ->
            hourOf(hour, minute, partOf(part))
        },
        Rule(TIME, "($PART),? $AT(\\d{1,2})(?:\\.(\\d\\d))?$NOTHING_COUNTED") { (_, part, hour, minute), _ ->
            hourOf(hour, minute, partOf(part))
        },

        Rule(REPEAT, "codziennie|co dzien|kazdego dnia") { _, _ -> repeating(Frequency.DAILY) },
        Rule(REPEAT, "cotygodniowo|co tydzien|kazdego tygodnia") { _, _ -> repeating(Frequency.WEEKLY) },
        Rule(REPEAT, "comiesiecznie|co miesiac|kazdego miesiaca") { _, _ -> repeating(Frequency.MONTHLY) },
        Rule(REPEAT, "corocznie|co roku?|kazdego roku") { _, _ -> repeating(Frequency.YEARLY) },
        Rule(REPEAT, "co (\\d+) $UNIT") { (_, count, unit), _ -> repeating(frequencyOf(unit), count.toCount()) },
        Rule(
            REPEAT,
            "(?:co|(?:we? )?kazd[ya]) ((?:$SUBJECT|$OBJECT)(?:(?: ?, ?| i | oraz )(?:we? )?(?:co |kazd[ya] )?(?:$SUBJECT|$OBJECT))*)",
        ) { (_, days), _ -> onWeekdays(days!!, weekdays) },
        // One "w niedziele" is rather "w niedzielę" without its accent, and that rule comes first.
        Rule(REPEAT, "we? ($SEVERAL(?:(?: ?, ?| i | oraz )(?:we? )?$SEVERAL)*)") { (_, days), _ ->
            onWeekdays(days!!, weekdays)
        },

        // Several days, of which only one would be found; behind "every" they are all.
        notADate("(?<!(?:co|kazd[ya])\\s)(?!we? $SEVERAL(?: ?, ?| i | oraz )(?:we? )?$SEVERAL)$ON(?:(?: ?, ?| i | oraz | lub | albo )(?:we? )?$ANY_WEEKDAY)+$ITS_TIME"),
        // For, until or from a day: that is not when it is due.
        notADate("(?:na|do|od|po|przed|przez|za|ze?|o(?! \\d)) (?:dnia )?(?:dzis(?:iaj)?|jutr[oa]|pojutrze|$NEXT?$ANY_WEEKDAY|(?:$ANY_WEEKDAY,? )?$ANY_DATE(?:,? \\(?$ON\\)?)?)$ITS_TIME"),
        notADate("(?:od|do|po|przed|okolo|ok\\.?|za) (?:godz(?:\\.|in\\p{L})? ?)?\\d{1,2}(?:[:.]\\d\\d)?(?: $PART)?"),
        notADate("$AT?\\d{1,2}(?:[:.]\\d\\d)?(?: ?[–—] ?| - | do )\\d{1,2}(?:[:.]\\d\\d)?(?: $PART)?"),
        notADate("(?:po)?miedzy (?:godz(?:\\.|in\\p{L})? ?)?\\d[\\d:.]* (?:a|i) \\d[\\d:.]*(?: $PART)?"),
        // Every second, the last, Black, Good Friday.
        notADate(
            "(?:(?:co|we?|kazd[ya]) )*(?:zeszl|ubiegl|minion|ostatn|pierwsz|drug|trzec|czwart|czarn|wielk|tlust|lan|cal)" +
                "(?:y|i|a|ia) (?:$SUBJECT|$OBJECT)(?: miesiaca)?$ITS_TIME",
        ),
        notADate("(?:we? )?(?:niedziel[ae] (?:palmow|handlow|wielkanocn)\\p{L}+|srod[ae] (?:popielcowa|wielkopolska|slaska))"),
        notADate("(?:we? )?piatek,? (?:trzynastego|13(?:-?go)?)(?! $MONTH)"),
        notADate("(?:pan|pani|panstwo|dr) $SUBJECT"),
        notADate("$NEXT_WEEK,? $ON$ITS_TIME"),
        notADate("$ON,? $NEXT_WEEK$ITS_TIME"),
        // On a day of each month, not from today on.
        notADate("(?:\\d{1,2}(?:\\.|-?go)? (?:dnia )?(?:kazdego miesiaca|co miesiac)|co miesiac \\d{1,2}(?:\\.|-?go)?(?: dnia)?)"),
        notADate("lepsze jutro"),
    ),
    daytimes = "(?:wczesnie |poznym )?(?:$PART|wieczor|z rana|pod wieczor|o swicie|o polnocy)|wczesnie|pozno",
    until = "do|a|i|lub|albo|oraz",
    spelling = spellingOf(
        "ą" to 'a', "ć" to 'c', "ę" to 'e', "ł" to 'l', "ń" to 'n', "ó" to 'o', "ś" to 's', "źż" to 'z',
    ),
)
