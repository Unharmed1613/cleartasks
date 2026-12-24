package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek

private val weekdays = mapOf(
    "lundi" to DayOfWeek.MONDAY, "mardi" to DayOfWeek.TUESDAY, "mercredi" to DayOfWeek.WEDNESDAY,
    "jeudi" to DayOfWeek.THURSDAY, "vendredi" to DayOfWeek.FRIDAY, "samedi" to DayOfWeek.SATURDAY,
    "dimanche" to DayOfWeek.SUNDAY,
)
private val WEEKDAY = weekdays.keys.joinToString("|", "(?:", ")")

private val months = listOf(
    "janvier", "fevrier", "mars", "avril", "mai", "juin",
    "juillet", "aout", "septembre", "octobre", "novembre", "decembre",
)
private val MONTH = months.joinToString("|", "(?:", ")")

/** Units by their first letter. */
private const val UNIT = "(jours?|semaines?|mois|ans?|annees?)"
private val frequencies = mapOf(
    'j' to Frequency.DAILY, 's' to Frequency.WEEKLY, 'm' to Frequency.MONTHLY, 'a' to Frequency.YEARLY,
)

private fun frequencyOf(unit: String?) = frequencies.getValue(unit!!.lower().first())

private const val TODAY = "aujourd'?hui"
private const val DAYTIME = "(?:matin|apres(?:-| )midi|soir)"

/** Any time, any date and any day, for what is not understood. */
private const val CLOCK = "\\d{1,2}(?: ?h(?:eures?)?(?: ?\\d\\d)?|:\\d\\d)(?: du matin| du soir| de l'apres(?:-| )midi)?"
private val DATE = "(?:\\d{1,2}(?:er)? $MONTH(?: \\d{4})?|\\d{1,2}[/.-]\\d{1,2}(?:[/.-]\\d{2,4})?)"
private val NAMED_DAY = "(?:demain|$TODAY|${WEEKDAY}s?)"
private val ANY_DAY = "(?:(?:le )?(?:$WEEKDAY,? )?(?:le )?$DATE|$NAMED_DAY)"

/** A time that belongs to a day that is not understood is not one of today. */
private const val WITH_TIME = "(?:[^0-9]{1,30}$CLOCK)?"

/** "Soir" after a day, or tonight. Not a space in the lookbehind: it would stand for any number. */
private val BEFORE = "(?:((?<=(?:demain|$TODAY|$WEEKDAY|${WEEKDAY}s|$MONTH)\\x20)$DAYTIME|ce soir|cet apres(?:-| )midi),? )?"
private const val AFTER = "(?: (du matin|du soir|de l'apres(?:-| )midi|de la nuit))?"

private fun partOf(text: String?): DayPart? = when {
    text == null -> null
    "matin" in text.lower() -> DayPart.MORNING
    "soir" in text.lower() -> DayPart.EVENING
    "midi" in text.lower() -> DayPart.AFTERNOON
    else -> DayPart.NIGHT
}

/** The date unless a weekday beside it says another day. */
private fun Meaning?.on(weekday: String?) = this?.takeIf {
    weekday == null || (it as Meaning.Day).date.dayOfWeek == weekdays[weekday.lower()]
}

private fun yearOf(text: String?) = text?.toInt()?.let { if (it < 100) 2000 + it else it }

internal val frenchRules = PhraseRules(
    rules = listOf(
        Rule(DAY, TODAY) { _, today -> Meaning.Day(today) },
        Rule(DAY, "demain") { _, today -> Meaning.Day(today.plusDays(1)) },
        Rule(DAY, "apres(?:-| )demain") { _, today -> Meaning.Day(today.plusDays(2)) },
        Rule(DAY, "(?:ce )?($WEEKDAY)(?: prochain)?") { (_, day), today ->
            nextWeekday(weekdays.getValue(day!!.lower()), today)
        },
        Rule(DAY, "dans (\\d+|une?) $UNIT") { (_, count, unit), today ->
            inPeriods(count!!.toCount(), frequencyOf(unit), today)
        },
        Rule(DAY, "(?:le )?(?:($WEEKDAY),? )?(?:le )?(\\d{1,2}|1er) ($MONTH)(?: (20\\d\\d))?") { groups, today ->
            val (_, weekday, day, month, year) = groups
            dayOf(day!!.take(2).trimEnd('e', 'E').toInt(), months.indexOf(month!!.lower()) + 1, year?.toInt(), today)
                .on(weekday)
        },
        Rule(DAY, "(?:le )?(?:($WEEKDAY),? )?(?:le )?(\\d{1,2})[/.-](\\d{1,2})[/.-](\\d{4}|\\d\\d)") { groups, today ->
            val (_, weekday, day, month, year) = groups
            dayOf(day!!.toInt(), month!!.toInt(), yearOf(year), today).on(weekday)
        },
        // Without such a word 1/2 is a half.
        Rule(DAY, "(?:le (?:($WEEKDAY),? )?|($WEEKDAY),? (?:le )?)(\\d{1,2})[/.-](\\d{1,2})") { groups, today ->
            dayOf(groups[3]!!.toInt(), groups[4]!!.toInt(), null, today).on(groups[1] ?: groups[2])
        },
        Rule(TIME, "$BEFORE(a |vers )?(\\d{1,2})(?:( ?h ?| heures? )|:)(\\d\\d)(?! \\d\\d \\d\\d)$AFTER") { groups, _ ->
            val part = partOf(groups[1] ?: groups[6])
            // "1h30" alone is how long something takes.
            val length = groups[4] != null && groups[2] == null && part == null && groups[3]!! in "0".."4" &&
                groups[3]!!.length == 1
            if (length) null else hourOf(groups[3], groups[5], part)
        },
        Rule(TIME, "$BEFORE(a |vers )?(\\d{1,2})(?: ?h| (heures?))$AFTER") { groups, _ ->
            val part = partOf(groups[1] ?: groups[5])
            val hour = groups[3]!!
            when {
                part != null || groups[4] != null -> hourOf(hour, null, part)
                groups[2] == null && hour.length == 1 && hour <= "4" -> null
                else -> timeOf(hour, null)
            }
        },
        Rule(REPEAT, "quotidiennement") { _, _ -> repeating(Frequency.DAILY) },
        Rule(REPEAT, "hebdomadairement") { _, _ -> repeating(Frequency.WEEKLY) },
        Rule(REPEAT, "mensuellement") { _, _ -> repeating(Frequency.MONTHLY) },
        Rule(REPEAT, "annuellement") { _, _ -> repeating(Frequency.YEARLY) },
        Rule(REPEAT, "(?:chaque|tous les|toutes les) $UNIT") { (_, unit), _ -> repeating(frequencyOf(unit)) },
        Rule(REPEAT, "(?:tous|toutes) les (\\d+) $UNIT") { (_, count, unit), _ ->
            repeating(frequencyOf(unit), count.toCount())
        },
        Rule(REPEAT, "(?:chaque|tous les) (${WEEKDAY}s?(?:(?: ?, ?| et )(?:les )?${WEEKDAY}s?)*)") { (_, days), _ ->
            onWeekdays(days!!, weekdays)
        },
        // Before a word the second number may count something: "18 h 30 personnes".
        notADate("(?:a |vers )?\\d{1,2} ?h(?:eures?)? \\d\\d(?= \\p{L})(?! du (?:matin|soir))"),
        notADate("(?:a |vers )?$CLOCK (?:et (?:quart|demie?)|moins (?:le |un )?[\\p{L}0-9]+)"),
        // How long, not when.
        notADate("(?:a |vers )?$CLOCK (?:de|d'\\p{L}+|par|maxi?|maximum|minimum)"),
        notADate(
            "(?:avant|apres|depuis|des|du|de|d'|d'ici|jusqu'a|pour|le|les|un|une|dans|en|sous|pendant|durant|" +
                "environ|toutes les|chaque) ?$CLOCK",
        ),
        notADate("(?:de |entre )?$CLOCK (?:a|et) $CLOCK"),
        // "10 à 12h" is a span, "pour 4 à 20h" is not.
        notADate("(?<!(?:pour|table|salle|chambre|quai|porte)\\x20)(?:1er|[01]?\\d|2[0-4]) (?:a|et) $CLOCK"),
        // Tonight is understood with a time, the other parts of a day may have passed.
        notADate("(?:ce (?:matin|midi)|cette nuit)$WITH_TIME"),
        notADate("(?:chaque|tous les|toutes les|le|les|au|du|la) (?:matin|midi|soir|nuit)(?:ee)?s?$WITH_TIME"),
        // "Le lundi" is every Monday or a noun, "la réunion de lundi" is the name of a meeting.
        notADate(
            "(?:avant|depuis|des|de|d'|du|au|a|jusqu'a|jusqu'au|d'ici|d'ici a|pour|sauf|le|(?<!tous\\x20)les|un) ?$NAMED_DAY$WITH_TIME",
        ),
        notADate(
            "(?:avant|apres(?! demain)|depuis|des|de|du|au|jusqu'au|d'ici|d'ici au|pour|sauf) (?:le )?$ANY_DAY$WITH_TIME",
        ),
        notADate("(?:premier|1er|second|deuxieme|troisieme|quatrieme|dernier|\\d+e|\\d+eme)s? ${WEEKDAY}s?$WITH_TIME"),
        notADate(
            "(?:(?:chaque|tous les) )?${WEEKDAY}s? (?:gras|saint|noir|derniers?|passe|de|des|du|sur|en (?:huit|quinze|8|15)|" +
                "dans|(?:la )?semaine prochaine)$WITH_TIME",
        ),
        notADate("semaine prochaine,? $WEEKDAY$WITH_TIME"),
        notADate("(?:chaque semaine|toutes les (?:\\d+ )?semaines),? les? ${WEEKDAY}s?$WITH_TIME"),
        notADate("(?:demain|$TODAY) (?:en (?:huit|quinze|8|15)|dans)$WITH_TIME"),
        notADate("(?:de )?${WEEKDAY}s? a ${WEEKDAY}s?$WITH_TIME"),
        // Several days without a word for "every".
        notADate("(?<!(?:chaque|les|,)\\x20)${WEEKDAY}s?(?:(?: ?, ?| et | ou | au )${WEEKDAY}s?)+$WITH_TIME"),
        // Without a word before it 24/12 is no date, but its time is not one of today either.
        notADate("(?<!(?:le|$WEEKDAY),?\\x20)\\d{1,2}[/.-]\\d{1,2},? (?:a |vers )?$CLOCK"),
        // A day without its month.
        notADate("(?:le )?$WEEKDAY,? (?:le )?\\d{1,2}(?! ?h|(?:er)? $MONTH)(?:er)?$WITH_TIME"),
        notADate("\\d{1,2}(?:er)? $MONTH 1\\d{3}"),
        notADate("dans (?:\\d+|une?) $UNIT (?:et|ou|ouvr\\p{L}+)"),
        notADate("(?:chaque|tous les) jours? (?:ouvr\\p{L}+|feries?|de|sauf(?: (?:le |les )?$NAMED_DAY)?)"),
        notADate("(?:de|du) (?:chaque|tous les|toutes les) $UNIT"),
        notADate("fois (?:chaque|tous les|toutes les) (?:\\d+ )?$UNIT"),
        // A part of the day goes with a time beside it, but not with one farther away.
        notADate("$NAMED_DAY $DAYTIME(?!,? (?:a |vers )?[0-9])[^0-9]{1,60}$CLOCK"),
        notADate(
            "$NAMED_DAY,? (?:(?:a |vers )?midi|en (?:(?:fin|debut|milieu) (?:de |d')\\p{L}+|matinee|soiree)|au petit matin|" +
                "dans (?:la |l')(?:matinee|journee|soiree|nuit|apres(?:-| )midi))$WITH_TIME",
        ),
        notADate("(?:a |vers )?$CLOCK,? $NAMED_DAY $DAYTIME"),
    ),
    daytimes = "(?:(?:en|au|a|vers|dans la) )?(?:matin|matinee|midi|apres-midi|apres midi|soir|soiree|nuit|minuit)|" +
        "au petit matin|dans l'apres-midi|dans la journee|en (?:fin|debut|milieu) (?:de |d')\\p{L}+",
    until = "au|et|ou|jusqu'au|jusqu'a",
    spelling = spellingOf("éèêë" to 'e', "àâ" to 'a', "ûùü" to 'u', "ôö" to 'o', "îï" to 'i', "ç" to 'c', "’‘" to '\''),
)
