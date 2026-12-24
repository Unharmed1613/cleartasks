package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek
import java.time.LocalDate

private val weekdays = mapOf(
    "lunedi" to DayOfWeek.MONDAY, "martedi" to DayOfWeek.TUESDAY, "mercoledi" to DayOfWeek.WEDNESDAY,
    "giovedi" to DayOfWeek.THURSDAY, "venerdi" to DayOfWeek.FRIDAY, "sabato" to DayOfWeek.SATURDAY,
    "domenica" to DayOfWeek.SUNDAY,
)
private val allWeekdays = weekdays + mapOf("sabati" to DayOfWeek.SATURDAY, "domeniche" to DayOfWeek.SUNDAY)
private val WEEKDAY = weekdays.keys.joinToString("|", "(?:", ")")
private val WEEKDAYS = allWeekdays.keys.joinToString("|", "(?:", ")")

private val months = listOf(
    "gennaio", "febbraio", "marzo", "aprile", "maggio", "giugno",
    "luglio", "agosto", "settembre", "ottobre", "novembre", "dicembre",
)
private val MONTH = months.joinToString("|", "(", ")")

private const val UNIT = "(giorn|settiman|mes|ann)[oaei]"
private val frequencies = mapOf(
    "giorn" to Frequency.DAILY, "settiman" to Frequency.WEEKLY, "mes" to Frequency.MONTHLY, "ann" to Frequency.YEARLY,
)

private val dayParts = mapOf(
    "mattina" to DayPart.MORNING, "mattino" to DayPart.MORNING, "pomeriggio" to DayPart.AFTERNOON,
    "sera" to DayPart.EVENING, "notte" to DayPart.NIGHT,
)
private const val PART = "(?:di|del|della) (mattina|mattino|pomeriggio|sera|notte)"
/** Beside these an hour is not understood. */
private const val VAGUE = "(?:a )?(?:mezzogiorno|mezzanotte)|(?:a|per|dopo) (?:pranzo|cena|colazione)|presto|all['’]alba"
private const val DAYTIMES = "(?:di |in |nel |al |alla |la |a )?" +
    "(?:(?:prima |tarda |primo |tardo )?(?:mattina|mattino|mattinata|pomeriggio|sera|serata|notte)|" +
    "mezzogiorno|mezzanotte)|$VAGUE"

private const val BY = "(?:per |entro )?"
private const val THE = "(?:il (?:giorno )?|l['’]|giorno )"
// Each may begin with a weekday, which then has to be that of the date.
private val WITH_WEEKDAY = "$BY(?:(?:il |la |quest[oa] )?(?:prossim[oa] )?($WEEKDAY),? )?$THE?"
private val WRITTEN = "$WITH_WEEKDAY(\\d{1,2})(?:º|°)? ?$MONTH(?: del (\\d{4})|,? (20\\d\\d))?"
private val NUMBERS = "$WITH_WEEKDAY(\\d{1,2})[/.-](\\d{1,2})(?:[/.-](\\d{4})|[/-](\\d\\d))"
// Not "il 1/2 litro" nor "il 5-6 gennaio".
private val SHORT = "$BY$THE(?![123]/[2-5] \\p{L})(\\d{1,2})[/.-](\\d{1,2})(?! $MONTH)"
private val WEEKDAY_SHORT = "$BY($WEEKDAY),? $THE?(\\d{1,2})/(\\d{1,2})"
// Before a bare weekday the article makes it every week.
private val NEXT = "$BY(?:(?:il |la )?($WEEKDAY) prossim[oa]|(?:(?:il |la |quest[oa] )?prossim[oa] |quest[oa] )?($WEEKDAY)['’]?)"
private val DATE = "(?:$WRITTEN|$NUMBERS|$SHORT|$WEEKDAY_SHORT|$NEXT|" +
    "$BY(?:oggi|domani)(?: stesso)?|${BY}dopodomani)"

private const val HOUR24 = "(1[3-9]|2[0-3])"
private const val AT = "(?:(?:(?:per|entro) le|alle)(?: ore)? |ore |h\\.? ?)"
private const val CLOCK = "\\d{1,2}(?:[:.]\\d\\d)?(?: ?[ap]m)?(?: $PART)?"
private const val ANY_TIME = "(?:$AT)?$CLOCK"
/** The time after a date that does not count, which must not count for today then. */
private const val ITS_TIME = "(?:,?(?: (?:$DAYTIMES))? $ANY_TIME)?"
private const val MINUTES = "\\d{1,2}[:.]\\d\\d"
private const val NEXT_WEEK = "(?:la )?(?:settimana prossima|prossima settimana)"
private const val PEOPLE = "(?:persone|famiglie|aziende|donne|ragazze|bambine|amiche|invitate|classi|candidate)"

private fun onDate(weekday: String?, day: String?, month: Int, year: String?, today: LocalDate): Meaning? {
    val full = year?.toInt()?.let { if (it < 100) 2000 + it else it }
    val date = (dayOf(day!!.toInt(), month, full, today) as Meaning.Day?)?.date ?: return null
    return if (weekday == null || weekdays[weekday.lower()] == date.dayOfWeek) Meaning.Day(date) else null
}

internal val italianRules = PhraseRules(
    rules = listOf(
        Rule(DAY, "${BY}oggi(?: stesso)?") { _, today -> Meaning.Day(today) },
        Rule(DAY, "${BY}domani(?: stesso)?") { _, today -> Meaning.Day(today.plusDays(1)) },
        Rule(DAY, "${BY}dopodomani") { _, today -> Meaning.Day(today.plusDays(2)) },
        Rule(DAY, NEXT) { (_, day, other), today -> nextWeekday(weekdays.getValue((day ?: other)!!.lower()), today) },
        // Not "in 3 giorni", which is how long something takes.
        Rule(DAY, "(?:tra|fra) (?:(\\d+|una?) |un['’])$UNIT") { (_, count, unit), today ->
            inPeriods(count.toCount(), frequencies.getValue(unit!!.lower()), today)
        },
        Rule(DAY, WRITTEN) { groups, today ->
            onDate(groups[1], groups[2], months.indexOf(groups[3]!!.lower()) + 1, groups[4] ?: groups[5], today)
        },
        Rule(DAY, NUMBERS) { groups, today ->
            onDate(groups[1], groups[2], groups[3]!!.toInt(), groups[4] ?: groups[5], today)
        },
        Rule(DAY, SHORT) { (_, day, month), today -> onDate(null, day, month!!.toInt(), null, today) },
        Rule(DAY, WEEKDAY_SHORT) { (_, weekday, day, month), today ->
            onDate(weekday, day, month!!.toInt(), null, today)
        },

        Rule(TIME, "$AT(\\d{1,2})[:.](\\d\\d)") { (_, hour, minute), _ -> timeOf(hour, minute) },
        Rule(TIME, "$AT$HOUR24") { (_, hour), _ -> timeOf(hour, null) },
        Rule(TIME, "(?:$AT)?(\\d{1,2})(?:[:.](\\d\\d))? $PART") { (_, hour, minute, part), _ ->
            hourOf(hour, minute, dayParts.getValue(part!!.lower()))
        },
        // "Domani sera alle 8", "stasera 20:30".
        Rule(
            TIME,
            "(?:(?:di |nel |al |la |in |quest[oa] )?(mattina|mattino|pomeriggio|sera|notte)|sta(sera|notte)),? " +
                "(?:(?:alle(?: ore)?|ore|h) (\\d{1,2})(?:[:.](\\d\\d))?|(\\d{1,2})[:.](\\d\\d))",
        ) { groups, _ ->
            hourOf(groups[3] ?: groups[5], groups[4] ?: groups[6], dayParts.getValue((groups[1] ?: groups[2])!!.lower()))
        },
        Rule(TIME, "$AT(\\d{1,2})(?:[:.](\\d\\d))? ?([ap])m") { (_, hour, minute, half), _ ->
            hour!!.toInt().takeIf { it in 1..12 }?.let {
                timeOf("${it % 12 + if (half!!.lower() == "p") 12 else 0}", minute)
            }
        },

        Rule(REPEAT, "giornalmente|quotidianamente") { _, _ -> repeating(Frequency.DAILY) },
        Rule(REPEAT, "settimanalmente") { _, _ -> repeating(Frequency.WEEKLY) },
        Rule(REPEAT, "mensilmente") { _, _ -> repeating(Frequency.MONTHLY) },
        Rule(REPEAT, "annualmente") { _, _ -> repeating(Frequency.YEARLY) },
        Rule(REPEAT, "(?:tutti (?:i|gli)|tutte le) $UNIT") { (_, unit), _ ->
            repeating(frequencies.getValue(unit!!.lower()))
        },
        Rule(REPEAT, "ogni (?:(\\d+) )?$UNIT") { (_, count, unit), _ ->
            repeating(frequencies.getValue(unit!!.lower()), count.toCount())
        },
        Rule(
            REPEAT,
            "(?:ogni|tutti i|tutte le) ($WEEKDAYS(?:(?: ?, ?| e | ed )(?:ogni |i |le |tutti i |tutte le )?$WEEKDAYS)*)",
        ) { (_, days), _ -> onWeekdays(days!!, allWeekdays) },

        notADate("(?:(?:al giorno )?d|dall)['’]oggi(?: al domani)?"),
        notADate("oggi come oggi"),
        // "La riunione di lunedì" is not on the day of the task, nor is its time.
        notADate(
            "(?:di|del|della|dal|dalla|da|al|alla|ad?|fino ad?|dopo|dopo il|dopo la|prima di|tra|fra|con|sul|nel) $DATE$ITS_TIME",
        ),
        notADate("(?:dell|dall|all|sull|nell|dopo l|tra l|fra l)['’]$WRITTEN$ITS_TIME"),
        notADate("$ANY_TIME (?:di |del |della |dell['’])$DATE"),
        // "Il lunedì" is every Monday or a certain one.
        notADate("(?:il|la|un|una|ogni due|quel|quella|prim[oa]|second[oa]|terz[oa]|quart[oa]|ultim[oa]|scors[oa]|buona?|due) $WEEKDAY$ITS_TIME"),
        notADate("il domani"),
        notADate(
            "$BY(?:quest[oa] )?(?:prossim[oa] )?$WEEKDAY " +
                "(?:scors[oa]|passat[oa]|sant[oa]|grasso|nero|successiv[oa]|(?:di|del|della|delle|dei)(?= \\p{L})|dell['’])",
        ),
        notADate("$WEEKDAY(?:(?: ?, ?| e | ed | o | al? | alla | fino ad? )(?:il |la )?$WEEKDAY)+$ITS_TIME"),
        // The day of a month that is not named.
        notADate("(?:$THE|$WEEKDAY,? $THE?)\\d{1,2}(?! ?[ap]m(?!\\p{L})| $PART)$ITS_TIME"),
        notADate("\\d{1,2}(?:(?: ?, ?| e | o | al? | fino al )(?:il |l['’])?\\d{1,2})+ $MONTH"),
        notADate("(?:via|v\\.|viale|v\\.le|vicolo|piazza|p\\.zz?a|piazzale|corso|largo|ponte|parco|scuola|stazione|metro|quartiere) (?:del |dell['’])?$WRITTEN"),
        notADate("(?:tra|fra|ogni) \\d+ giorni (?:lavorativi|feriali)"),
        notADate("(?:ogni giorno|tutti i giorni) (?:lavorativ|ferial|festiv)[oei]"),
        notADate("volte ogni $UNIT"),
        notADate("di ogni $UNIT"),
        notADate("(?:il )?(?:giorno )?\\d{1,2} ogni mese"),
        notADate("(?:ogni mese|tutti i mesi),? $THE\\d{1,2}$ITS_TIME"),
        notADate("ogni $WRITTEN$ITS_TIME"),
        notADate("ogni \\d+ $WEEKDAYS$ITS_TIME"),
        notADate("(?:ogni|tutti (?:i|gli)|tutte le) \\p{L}+(?=,? (?:tranne|eccetto|escluso|esclusa|salvo|meno) )"),
        notADate("(?:tranne|eccetto|escluso|esclusa|salvo|meno) $DATE$ITS_TIME"),
        notADate("$NEXT_WEEK,? (?:$DATE$ITS_TIME|$ANY_TIME)"),
        notADate("$DATE,? $NEXT_WEEK$ITS_TIME"),
        // Tomorrow morning, so not today at that time.
        notADate("domattina,? $ANY_TIME"),
        notADate("(?:$DATE|$WEEKDAYS),? (?:$VAGUE),? $ANY_TIME"),
        // "Domani sera dentista alle 18:00": with the day unread, the time would count for today.
        notADate("(?:$DATE|$WEEKDAYS),? (?:$DAYTIMES)(?!\\p{L})(?!,? $ANY_TIME)[^0-9]{1,60} $ANY_TIME"),
        notADate("(?:il|la) $WEEKDAY(?! prossim[oa])[^0-9]{1,60} $ANY_TIME"),
        // A date that does not count takes its time along: "24/12 alle 18", "ven 18:30", "24 dic 18:30".
        notADate("(?<!(?:^|\\s)(?:il|giorno|$WEEKDAY),?\\s)(?<!l['’])\\d{1,2}[/.-]\\d{1,2},? $ANY_TIME"),
        notADate("(?:lun|mar|mer|gio|ven|sab|dom)\\.?,? $ANY_TIME"),
        notADate("\\d{1,2} (?:gen|feb|mar|apr|mag|giu|lug|ago|sett?|ott|nov|dic)\\.?,? $ANY_TIME"),
        notADate("(?:$AT)?$MINUTES(?:(?: ?, ?| e )(?:$AT)?$MINUTES)+"),

        // "Dalle 18:00", "dopo le 18:00".
        notADate("(?:dalle|delle|le|sulle|nelle|fino alle|all['’])(?: ore)? ?$CLOCK"),
        notADate("(?:$AT)?\\d{1,2} (?:e|meno) (?:mezz[ao]|un quarto|tre quarti|\\d{1,2})(?: $PART)?"),
        notADate("alle \\d{1,2} $PEOPLE"),
        notADate(
            "(?:$AT|dalle(?: ore)? |le )$CLOCK(?: alle | e (?:le |alle |ore |alle ore )?| o (?:le |alle |ore |alle ore )?| a | fino alle | ?[-–—] ?)$CLOCK(?! $PEOPLE)",
        ),
        notADate("\\d{1,2}[:.]\\d\\d (?:alle|fino alle|e alle|e le|o alle) $CLOCK"),
        notADate("da \\d{1,2} alle $CLOCK"),
        // "Ogni 8 ore 15 gocce".
        notADate("\\d+ (?:ore|h) \\d+"),
    ),
    daytimes = DAYTIMES,
    // "Oggi e domani" is two days, of which neither counts.
    until = "ad?|al|alla|fino ad?|fino al|e|ed|o|e il|o il",
    spelling = spellingOf("ìí" to 'i'),
)
