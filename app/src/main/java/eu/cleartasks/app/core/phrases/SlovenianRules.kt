package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek

/** As the subject and after "v" and "vsak"; in other cases the day is only spoken about. */
private val weekdays = mapOf(
    "ponedeljek" to DayOfWeek.MONDAY, "torek" to DayOfWeek.TUESDAY,
    "sreda" to DayOfWeek.WEDNESDAY, "sredo" to DayOfWeek.WEDNESDAY,
    "cetrtek" to DayOfWeek.THURSDAY, "petek" to DayOfWeek.FRIDAY,
    "sobota" to DayOfWeek.SATURDAY, "soboto" to DayOfWeek.SATURDAY,
    "nedelja" to DayOfWeek.SUNDAY, "nedeljo" to DayOfWeek.SUNDAY,
)
private val WEEKDAY = weekdays.keys.joinToString("|", "(?:", ")")

/** "Ob petkih": on Fridays. */
private val everyWeekday = mapOf(
    "ponedeljkih" to DayOfWeek.MONDAY, "torkih" to DayOfWeek.TUESDAY, "sredah" to DayOfWeek.WEDNESDAY,
    "cetrtkih" to DayOfWeek.THURSDAY, "petkih" to DayOfWeek.FRIDAY, "sobotah" to DayOfWeek.SATURDAY,
    "nedeljah" to DayOfWeek.SUNDAY,
)
private val WEEKDAYS = everyWeekday.keys.joinToString("|", "(?:", ")")

/** By their first three letters, which no two share. */
private val months = listOf("jan", "feb", "mar", "apr", "maj", "jun", "jul", "avg", "sep", "okt", "nov", "dec")
private const val MONTH = "(?:januar(?:ja)?|februar(?:ja)?|marec|marca|aprila?|maja?|junija?|julija?|avgusta?|" +
    "september|septembra|oktober|oktobra|november|novembra|december|decembra)"

/** Units by their first letter. */
private const val UNIT = "(dan|dni|dneva|dneve|teden|tedna|tedne|tednov|mesec|meseca|mesece|mesecev|leto|leti|leta|let)"
private val frequencies = mapOf(
    'd' to Frequency.DAILY, 't' to Frequency.WEEKLY, 'm' to Frequency.MONTHLY, 'l' to Frequency.YEARLY,
)

private fun frequencyOf(unit: String?) = frequencies.getValue(unit!!.lower().first())

private val parts = mapOf(
    "zjutraj" to DayPart.MORNING, "dopoldne" to DayPart.MORNING, "dopoldan" to DayPart.MORNING,
    "opoldne" to DayPart.NOON, "popoldne" to DayPart.AFTERNOON, "popoldan" to DayPart.AFTERNOON,
    "zvecer" to DayPart.EVENING, "ponoci" to DayPart.NIGHT,
)
private val PART = parts.keys.joinToString("|", "(?:", ")")

/** Any time, any date and any day, for what is not understood. */
private val CLOCK = "\\d{1,2}(?:[.:]\\d\\d(?: ?h| uri)?| ?h|\\.? ur[aeio])(?: $PART)?"
private const val DATE = "(?:\\d{1,2}\\. ?$MONTH(?: \\d{4})?|\\d{1,2}\\. ?\\d{1,2}\\.(?: ?\\d{4}|\\d\\d)?|" +
    "\\d{1,2}[/.-]\\d{1,2}(?:[/-]\\d{2,4})?)"
private val NAMED_DAY = "(?:danes|jutri|pojutrisnjem|(?:v )?$WEEKDAY)"

/** A time that belongs to a day that is not understood is not one of today. */
private val WITH_TIME = "(?:[^0-9]{1,30}$CLOCK)?"

/** The date unless a weekday beside it says another day. */
private fun Meaning?.on(weekday: String?) = this?.takeIf {
    weekday == null || (it as Meaning.Day).date.dayOfWeek == weekdays[weekday.lower()]
}

private fun yearOf(text: String?) = text?.trim()?.toInt()?.let { if (it < 100) 2000 + it else it }

internal val slovenianRules = PhraseRules(
    rules = listOf(
        Rule(DAY, "danes") { _, today -> Meaning.Day(today) },
        Rule(DAY, "jutri") { _, today -> Meaning.Day(today.plusDays(1)) },
        Rule(DAY, "pojutrisnjem") { _, today -> Meaning.Day(today.plusDays(2)) },
        Rule(DAY, "(?:v )?(?:(?:ta|to|naslednj[aio]|prihodnj[aio]) )?($WEEKDAY)") { (_, day), today ->
            nextWeekday(weekdays.getValue(day!!.lower()), today)
        },
        // Without a number "čez teden" is during the week.
        Rule(DAY, "cez (\\d+|en|eno) $UNIT") { (_, count, unit), today ->
            inPeriods(count!!.toCount(), frequencyOf(unit), today)
        },
        Rule(DAY, "cez (teden|mesec|leto) dni") { (_, unit), today -> inPeriods(1, frequencyOf(unit), today) },
        // The last point is needed: 24.12 can be a version or an amount.
        Rule(DAY, "(?:dne )?(?:(?:v )?($WEEKDAY),? )?(?:dne )?(\\d{1,2})\\. ?(\\d{1,2})\\.( ?\\d{4}|\\d\\d)?") {
                groups, today ->
            val (_, weekday, day, month, year) = groups
            dayOf(day!!.toInt(), month!!.toInt(), yearOf(year), today).on(weekday)
        },
        Rule(DAY, "(?:dne )?(?:(?:v )?($WEEKDAY),? )?(?:dne )?(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4}|\\d\\d)") {
                groups, today ->
            val (_, weekday, day, month, year) = groups
            dayOf(day!!.toInt(), month!!.toInt(), yearOf(year), today).on(weekday)
        },
        Rule(DAY, "(?:dne (?:(?:v )?($WEEKDAY),? )?|(?:v )?($WEEKDAY),? (?:dne )?)(\\d{1,2})(?:[/-]|\\. ?)(\\d{1,2})(?! ?(?:h|uri))") {
                groups, today ->
            dayOf(groups[3]!!.toInt(), groups[4]!!.toInt(), null, today).on(groups[1] ?: groups[2])
        },
        Rule(DAY, "(?:dne )?(?:(?:v )?($WEEKDAY),? )?(?:dne )?(\\d{1,2})\\. ?($MONTH)(?: (20\\d\\d))?") { groups, today ->
            val (_, weekday, day, month, year) = groups
            dayOf(day!!.toInt(), months.indexOf(month!!.lower().take(3)) + 1, year?.toInt(), today).on(weekday)
        },
        // Not a space in the lookbehind: it would stand for any number.
        Rule(
            TIME,
            "(?:((?<=(?:danes|jutri|pojutrisnjem|$WEEKDAY)\\x20)$PART),? )?(ob )?(\\d{1,2})" +
                "(?:([.:])(\\d\\d)( ?h| uri)?|( ?h|\\.? uri))(?: ($PART))?",
        ) { groups, _ ->
            val part = parts[(groups[1] ?: groups[8])?.lower()]
            val at = groups[2] != null
            when {
                // An amount or a version.
                groups[4] == "." && !at && groups[6] == null -> null
                // "8 h" alone is how long something takes, "8. uri" alone is no time.
                groups[4] == null && !at && (part == null && groups[3]!!.toInt() < 13 || "uri" in groups[7]!!.lower()) -> null
                groups[7]?.trim()?.lower() == "h" && part == null -> timeOf(groups[3], null)
                else -> hourOf(groups[3], groups[5], part)
            }
        },
        Rule(TIME, "ob (\\d{1,2})\\.? ($PART)") { (_, hour, part), _ -> hourOf(hour, null, parts[part!!.lower()]) },
        // "Ob 18. obletnici" is an anniversary.
        Rule(
            TIME,
            "(?:(?<=(?:danes|jutri|pojutrisnjem|$WEEKDAY)\\x20)($PART),? )?ob (1[3-9]|2[0-3])(?!\\.? ?(?:\\p{L}|[0-9%€]))",
        ) { (_, part, hour), _ -> hourOf(hour, null, parts[part?.lower()]) },
        Rule(REPEAT, "dnevno(?! \\p{L})") { _, _ -> repeating(Frequency.DAILY) },
        // Before a noun it says what kind: "letno poročilo", "letno kopališče".
        Rule(REPEAT, "tedensko(?! \\p{L})") { _, _ -> repeating(Frequency.WEEKLY) },
        Rule(REPEAT, "mesecno(?! \\p{L})") { _, _ -> repeating(Frequency.MONTHLY) },
        Rule(REPEAT, "letno(?! \\p{L})") { _, _ -> repeating(Frequency.YEARLY) },
        Rule(REPEAT, "(?:vsak (dan|teden|mesec)|vsako (leto))") { (_, unit, year), _ ->
            repeating(frequencyOf(unit ?: year))
        },
        Rule(REPEAT, "(?:vsak|vsaka|vsake|vsaki|vsako|vsakih) (\\d+) $UNIT") { (_, count, unit), _ ->
            repeating(frequencyOf(unit), count.toCount())
        },
        Rule(REPEAT, "vsak[oa]? ($WEEKDAY(?:(?: ?, ?| in )(?:vsak[oa]? )?$WEEKDAY)*)") { (_, days), _ ->
            onWeekdays(days!!, weekdays)
        },
        Rule(REPEAT, "(?:vsak dan )?ob ($WEEKDAYS(?:(?: ?, ?| in )(?:ob )?$WEEKDAYS)*)") { (_, days), _ ->
            onWeekdays(days!!, everyWeekday)
        },
        notADate("(?:ob )?(?:pol|(?:tri ?)?cetrt (?:na|cez)|\\d+ (?:minut )?(?:do|cez|na)) \\d{1,2}\\.?(?: ?h| ur[aeio])?(?: $PART)?"),
        // How long, or a time that something only comes before or after.
        notADate("(?:ob )?$CLOCK (?:na|dela|dolgo)"),
        notADate("(?:do|od|pred|po|okoli|okrog|proti|cez|v|za|vsakih|vsake|vsaka|na|najvec|vsaj) $CLOCK"),
        notADate("(?:med|od) \\d{1,2}(?:[.:]\\d\\d)?\\.?(?: ?h)? (?:in|do) $CLOCK"),
        // Several days without a word for "every".
        notADate("(?<!(?:vsak|vsako|vsaka|,)\\x20)(?:v )?$WEEKDAY(?:(?: ?, ?| in | ali | do )(?:v )?$WEEKDAY)+$WITH_TIME"),
        // Without a word before it 24.12 is no date, but its time is not one of today either.
        notADate("(?<!(?:dne|$WEEKDAY),?\\x20)\\d{1,2}[/.-]\\d{1,2},? (?:ob )?$CLOCK"),
        // In English "december 17" is a date, here the hour may follow: "25. december 17 h".
        notADate("(?<=\\d\\.\\x20)(?:april|september|november|december) \\d{1,2}"),
        // "3. 4. in 5." are ordinals.
        notADate("\\d{1,2}\\. \\d{1,2}\\. (?:in|ali) \\d{1,2}\\."),
        // A day without its month.
        notADate("(?<!\\.\\x20)\\d{1,2}\\. ob (?:$CLOCK|\\d{1,2})"),
        notADate("(?:v )?$WEEKDAY,? \\d{1,2}(?!\\.? ?(?:h|uri|[0-9]|$MONTH)|:[0-9])\\.?$WITH_TIME"),
        notADate("(?:do|od|za|na|pred|po|razen|z dne|od dne|do dne) $NAMED_DAY$WITH_TIME"),
        notADate(
            "(?:do|od|za|na|pred|po|razen|okoli|z dne|od dne|do dne|ulic[aeio]|trg|trgu|cest[aeio]) " +
                "(?:(?:v )?$WEEKDAY,? )?$DATE$WITH_TIME",
        ),
        notADate("razen ob $WEEKDAYS$WITH_TIME"),
        // Holidays, and the town of Murska Sobota.
        notADate(
            "(?:v |na )?(?:velik|velikonocn|binkostn|crn|bel|cvetn|debel|pustn|pepelnicn|mursk|prejsnj|pretekl|minul|zadnj|" +
                "prv|drug|tretj|cetrt)[aieo] $WEEKDAY$WITH_TIME",
        ),
        notADate("\\d+\\. $WEEKDAY$WITH_TIME"),
        // The Friday of next week is not the next one.
        notADate("(?:naslednji|prihodnji|drugi|cez en|cez \\d+) (?:teden|tedna|tedne|tednov),? (?:v )?$WEEKDAY$WITH_TIME"),
        notADate(
            "(?:danes|jutri|(?:v )?$WEEKDAY),? (?:(?:naslednji|prihodnji|drugi) teden|teden|cez (?:(?:\\d+|en|eno) $UNIT|(?:teden|mesec|leto) dni)|" +
                "v mesecu)$WITH_TIME",
        ),
        notADate("cez (?:\\d+|en|eno) $UNIT (?:in|ali)"),
        notADate("vsak dan (?:razen|v|med)"),
        notADate("(?:vsako jutro|vsak vecer|vsako noc|vsako popoldne|vsako dopoldne|dobro jutro)$WITH_TIME"),
        notADate("(?:\\p{L}*krat|\\d+ ?x|\\d+(?:-| )krat|x) (?:dnevno|tedensko|mesecno|letno|vsak $UNIT|vsako leto)"),
        // A part of the day goes with a time beside it, but not with one farther away.
        notADate("(?:danes|jutri|pojutrisnjem|$WEEKDAY) $PART(?!,? (?:ob )?[0-9])[^0-9]{1,60}$CLOCK"),
        notADate("(?:v )?(?:danes|jutri|pojutrisnjem|$WEEKDAY) (?:zgodaj|navsezgodaj|pozno)$WITH_TIME"),
        notADate("(?:ob )?$CLOCK,? $NAMED_DAY $PART"),
    ),
    daytimes = "zjutraj|dopoldne|dopoldan|opoldne|popoldne|popoldan|zvecer|ponoci|opolnoci|zgodaj|navsezgodaj|pozno",
    until = "do|in|ali",
    spelling = spellingOf("čć" to 'c', "š" to 's', "ž" to 'z'),
)
