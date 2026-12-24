package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek
import java.time.LocalDate

private val weekdays = mapOf(
    "lunes" to DayOfWeek.MONDAY, "martes" to DayOfWeek.TUESDAY, "miercoles" to DayOfWeek.WEDNESDAY,
    "jueves" to DayOfWeek.THURSDAY, "viernes" to DayOfWeek.FRIDAY, "sabado" to DayOfWeek.SATURDAY,
    "domingo" to DayOfWeek.SUNDAY,
)
private val WEEKDAY = weekdays.keys.joinToString("|", "(?:", ")")
private const val WEEKDAYS = "(?:lunes|martes|miercoles|jueves|viernes|sabados?|domingos?)"

private val months = mapOf(
    "enero" to 1, "febrero" to 2, "marzo" to 3, "abril" to 4, "mayo" to 5, "junio" to 6, "julio" to 7,
    "agosto" to 8, "septiembre" to 9, "setiembre" to 9, "octubre" to 10, "noviembre" to 11, "diciembre" to 12,
)
private val MONTH = months.keys.joinToString("|", "(", ")")

private const val UNIT = "(dia|semana|mes|ano)(?:es|s)?"
private val frequencies = mapOf(
    "dia" to Frequency.DAILY, "semana" to Frequency.WEEKLY, "mes" to Frequency.MONTHLY, "ano" to Frequency.YEARLY,
)

private val dayParts = mapOf(
    "manana" to DayPart.MORNING, "madrugada" to DayPart.MORNING, "mediodia" to DayPart.NOON,
    "tarde" to DayPart.AFTERNOON, "noche" to DayPart.NIGHT,
)
private const val PART = "(?:de la (manana|madrugada|tarde|noche)|del? (mediodia))"
/** Beside these an hour is not understood. */
private const val VAGUE = "al? mediodia|a medianoche|al (?:amanecer|anochecer)|" +
    "a (?:primera|ultima|media) (?:hora|manana|tarde)|de (?:madrugada|noche)|temprano|manana"
private const val DAYTIMES = "(?:por|en|a) la (?:manana|tarde|noche)|$VAGUE|tarde|noche"

// Each may begin with a weekday, which then has to be that of the date.
private val WITH_WEEKDAY = "(?:para )?(?:el |este )?(?:(?:proximo )?($WEEKDAY),? )?(?:el )?(?:dia )?"
private val WRITTEN = "$WITH_WEEKDAY(\\d{1,2})(?:º|°|ro)? (?:de )?$MONTH(?: del? (\\d{4})|,? (20\\d\\d))?"
private val NUMBERS = "$WITH_WEEKDAY(\\d{1,2})[/.-](\\d{1,2})(?:[/.-](\\d{4})|[/-](\\d\\d))"
// Not "el 1/2 kilo" nor "el 5-6 de enero".
private const val SHORT = "(?:para )?(?:el (?:dia )?|dia )(?![123]/[2-5] \\p{L})(\\d{1,2})[/.-](\\d{1,2})(?! de )"
private val WEEKDAY_SHORT = "(?:para )?(?:el )?($WEEKDAY),? (?:el )?(?:dia )?(\\d{1,2})/(\\d{1,2})"
private val NEXT = "(?:para )?(?:el |este )?(?:proximo )?($WEEKDAY)(?: que viene| proximo)?"
private val DATE = "(?:$WRITTEN|$NUMBERS|$SHORT|$WEEKDAY_SHORT|$NEXT|(?:para )?(?:hoy|pasado manana|manana)(?: mismo)?)"

private const val HOUR24 = "(1[3-9]|2[0-3])"
private const val H = "h(?:rs|s)?"
private const val AT = "(?:a|para) las? "
private const val CLOCK = "\\d{1,2}(?:[:.h]\\d\\d)?(?: ?(?:horas|$H|[ap]m|[ap]\\. ?m\\.?))?(?: $PART)?"
private const val ANY_TIME = "(?:$AT)?$CLOCK"
/** The time after a date that does not count, which must not count for today then. */
private const val ITS_TIME = "(?:,?(?: (?:$DAYTIMES))? $ANY_TIME)?"

private const val MINUTES = "\\d{1,2}(?:[:.h]\\d\\d| ?h)"
private const val NEXT_WEEK = "(?:la )?(?:semana que viene|proxima semana|semana proxima)"
private const val PEOPLE = "(?:personas|familias|empresas|mujeres|chicas|ninas|amigas|invitadas|alumnas|candidatas|entradas|tiendas)"

private fun onDate(weekday: String?, day: String?, month: Int, year: String?, today: LocalDate): Meaning? {
    val full = year?.toInt()?.let { if (it < 100) 2000 + it else it }
    val date = (dayOf(day!!.toInt(), month, full, today) as Meaning.Day?)?.date ?: return null
    return if (weekday == null || weekdays[weekday.lower()] == date.dayOfWeek) Meaning.Day(date) else null
}

internal val spanishRules = PhraseRules(
    rules = listOf(
        Rule(DAY, "(?:para )?hoy(?: mismo)?") { _, today -> Meaning.Day(today) },
        Rule(DAY, "(?:para )?manana(?: mismo)?") { _, today -> Meaning.Day(today.plusDays(1)) },
        Rule(DAY, "(?:para )?pasado manana") { _, today -> Meaning.Day(today.plusDays(2)) },
        Rule(DAY, NEXT) { (_, day), today -> nextWeekday(weekdays.getValue(day!!.lower()), today) },
        Rule(DAY, "(?:en|dentro de) (\\d+|una?) $UNIT") { (_, count, unit), today ->
            inPeriods(count!!.toCount(), frequencies.getValue(unit!!.lower()), today)
        },
        Rule(DAY, WRITTEN) { groups, today ->
            onDate(groups[1], groups[2], months.getValue(groups[3]!!.lower()), groups[4] ?: groups[5], today)
        },
        Rule(DAY, NUMBERS) { groups, today ->
            onDate(groups[1], groups[2], groups[3]!!.toInt(), groups[4] ?: groups[5], today)
        },
        Rule(DAY, SHORT) { (_, day, month), today -> onDate(null, day, month!!.toInt(), null, today) },
        Rule(DAY, WEEKDAY_SHORT) { (_, weekday, day, month), today ->
            onDate(weekday, day, month!!.toInt(), null, today)
        },

        Rule(TIME, "$AT(\\d{1,2})[:.h](\\d\\d)(?: ?(?:$H|horas))?") { (_, hour, minute), _ -> timeOf(hour, minute) },
        Rule(TIME, "(\\d{1,2}):(\\d\\d) ?(?:$H|horas)") { (_, hour, minute), _ -> timeOf(hour, minute) },
        // "7.50 h" may be a number of hours.
        Rule(TIME, "$HOUR24(?:h(\\d\\d)|\\.(\\d\\d) ?$H| ?$H)") { (_, hour, minute, other), _ ->
            timeOf(hour, minute ?: other)
        },
        Rule(TIME, "$AT$HOUR24(?: ?(?:$H|horas))?") { (_, hour), _ -> timeOf(hour, null) },
        Rule(TIME, "(?:$AT)?(\\d{1,2})(?:[:.](\\d\\d))?(?: ?$H)? $PART") { (_, hour, minute, part, noon), _ ->
            hourOf(hour, minute, dayParts.getValue((part ?: noon)!!.lower()))
        },
        // "Mañana por la tarde a las 6", "viernes noche 21:30".
        Rule(
            TIME,
            "(?:(?:por|en|a) la (manana|tarde|noche)|(?:esta |(?<=(?:manana|hoy|$WEEKDAY)\\s))(tarde|noche)),? " +
                "(?:a las? (\\d{1,2})(?:[:.h](\\d\\d))?|(\\d{1,2})(?:[:.h](\\d\\d)|(?= ?$H(?!\\p{L}))))(?: ?$H)?",
        ) { groups, _ ->
            hourOf(groups[3] ?: groups[5], groups[4] ?: groups[6], dayParts.getValue((groups[1] ?: groups[2])!!.lower()))
        },
        Rule(TIME, "(?:$AT)?(\\d{1,2})(?:[:.](\\d\\d))? ?([ap])(?:m|\\. ?m\\.?)") { (_, hour, minute, half), _ ->
            hour!!.toInt().takeIf { it in 1..12 }?.let {
                timeOf("${it % 12 + if (half!!.lower() == "p") 12 else 0}", minute)
            }
        },

        Rule(REPEAT, "diariamente|a diario") { _, _ -> repeating(Frequency.DAILY) },
        Rule(REPEAT, "semanalmente") { _, _ -> repeating(Frequency.WEEKLY) },
        Rule(REPEAT, "mensualmente") { _, _ -> repeating(Frequency.MONTHLY) },
        Rule(REPEAT, "anualmente") { _, _ -> repeating(Frequency.YEARLY) },
        Rule(REPEAT, "(?:todos los|todas las) (dia|semana|mes|ano)(?:es|s)") { (_, unit), _ ->
            repeating(frequencies.getValue(unit!!.lower()))
        },
        Rule(REPEAT, "cada (?:(\\d+) )?$UNIT") { (_, count, unit), _ ->
            repeating(frequencies.getValue(unit!!.lower()), count.toCount())
        },
        Rule(REPEAT, "(?:cada|(?:todos )?los) ($WEEKDAYS(?:(?: ?, ?| y )(?:los )?$WEEKDAYS)*)") { (_, days), _ ->
            onWeekdays(days!!, weekdays)
        },

        // Here "mañana" is the morning.
        notADate("(?:la|las|el|esta|cada|una|media|buena|misma|otra|toda|primera) manana"),
        notADate("manana de(?= \\p{L})"),
        notADate("manana(?: ?, ?| y | o )(?:por la |mediodia|tarde|noche)(?:tarde|noche)?"),
        notADate("(?:mediodia|tarde|noche)(?: ?, ?| y | o )manana"),
        notADate("hoy (?:en dia|por hoy)"),
        // "La reunión del lunes" is not on the day of the task, nor is its time.
        notADate("(?:del?|al?|con|desde(?: el)?|hasta(?: el)?|sobre el|tras el|entre(?: el)?) $DATE$ITS_TIME"),
        notADate("$ANY_TIME del? $DATE"),
        notADate("(?:de|a|con|sobre|entre|menos|salvo|excepto) los $WEEKDAYS(?:(?: ?, ?| y )(?:los )?$WEEKDAYS)*$ITS_TIME"),
        notADate("(?:el )?pasado $WEEKDAY"),
        notADate(
            "(?:para )?(?:el |este )?(?:proximo )?$WEEKDAY " +
                "(?:pasado|anterior|siguiente|santo|negro|del?(?= \\p{L}))",
        ),
        notADate(
            "(?:un|primer(?:os)?|segundo|tercer|cuarto|ultimo|ultimos|otro|aquel|ese|buen|feliz|dos|tres|santo) $WEEKDAY$ITS_TIME",
        ),
        notADate("$WEEKDAY(?:(?: ?, ?| y | o | al? | hasta )(?:el )?$WEEKDAY)+$ITS_TIME"),
        // The day of a month that is not named.
        notADate("(?:el |dia |$WEEKDAY,? (?:el )?)(?:dia )?\\d{1,2}(?! ?(?:$H|horas|[ap]m|[ap]\\.)(?!\\p{L})| $PART)$ITS_TIME"),
        // Only a plural is counted: "cada día 10 minutos", but "cada día 5 pagar la luz".
        notADate("(?:cada dia|todos los dias) \\d{1,2}(?! ?$H(?!\\p{L})| $PART| ?[ap](?:m|\\. ?m)| " +
                "(?:\\p{L}+s|km|kg|min|ml)(?!\\p{L}))(?: $AT$CLOCK)?"),
        notADate("de cada $UNIT"),
        notADate("(?:cada mes|todos los meses),? (?:el (?:dia )?|dia )\\d{1,2}$ITS_TIME"),
        notADate("(?:cada|todos los) $WRITTEN$ITS_TIME"),
        notADate("cada \\d+ $WEEKDAYS$ITS_TIME"),
        notADate("(?:cada|(?:todos )?los|todas las) \\p{L}+(?=,? (?:menos|salvo|excepto) )"),
        notADate("(?:menos|salvo|excepto) $DATE$ITS_TIME"),
        notADate("$NEXT_WEEK,? (?:$DATE$ITS_TIME|$ANY_TIME)"),
        notADate("$DATE,? $NEXT_WEEK$ITS_TIME"),
        // "Cambiar la cita del lunes para el jueves".
        notADate("del? $DATE$ITS_TIME $DATE$ITS_TIME"),
        notADate("(?:$DATE|$WEEKDAYS),? (?:$VAGUE),? $ANY_TIME"),
        // "Mañana por la tarde dentista a las 18:00": with the day unread, the time would count for today.
        notADate("(?:$DATE|$WEEKDAYS),? (?:$DAYTIMES)(?!\\p{L})(?!,? $ANY_TIME)[^0-9]{1,60} $ANY_TIME"),
        // A date that does not count takes its time along: "24/12 a las 18", "vie 18:30", "24 dic 18:30".
        notADate("(?<!(?:^|\\s)(?:el|dia|$WEEKDAY),?\\s)\\d{1,2}[/.-]\\d{1,2},? $ANY_TIME"),
        notADate("(?:lun|mar|mie|jue|vie|sab|dom)\\.?,? $ANY_TIME"),
        notADate("\\d{1,2} (?:de )?(?:ene|feb|mar|abr|may|jun|jul|ago|sept?|oct|nov|dic)\\.?,? $ANY_TIME"),
        notADate("(?:$AT)?$MINUTES(?:(?: ?, ?| y )(?:$AT)?$MINUTES)+"),
        notADate("\\d{1,2}(?:(?: ?, ?| y | o | al? | hasta )(?:el )?\\d{1,2})+ (?:de )?$MONTH"),
        notADate("(?:calle|c/|c\\.|avenida|avda\\.?|av\\.|plaza|pza\\.?|paseo|parque|barrio|colegio|metro|estacion) (?:del? )?$WRITTEN"),
        notADate("(?:en|dentro de|cada) \\d+ dias (?:habiles|laborables)"),
        notADate("(?:cada dia|todos los dias) (?:habil|laborable|festivo)(?:es|s)?"),
        notADate("veces cada $UNIT"),

        // "Hasta las 18:00", "sobre las 18:00".
        notADate("las? $CLOCK"),
        notADate("(?:cuarto|cinco|diez|veinte|minutos) para las? $CLOCK"),
        notADate("(?:$AT)?\\d{1,2} (?:y|menos) (?:media|cuarto|\\d{1,2})(?: $PART)?"),
        notADate("(?:$AT)?\\d{1,2} ?h \\d\\d"),
        notADate("a las? \\d{1,2} $PEOPLE"),
        notADate("las? $CLOCK(?: a | y | o | hasta | ?[-–—] ?)(?:a )?(?:las? )?$CLOCK(?! $PEOPLE)"),
        notADate("\\d{1,2}(?:[:.]\\d\\d| ?$H)(?: ?$H)? (?:a|y|o|hasta) las? $CLOCK"),
        notADate("(?:de|desde|entre) \\d{1,2} (?:a|y|hasta) las? $CLOCK"),
        // A number of hours.
        notADate("(?:cada|en|de|durante|por|unas|hace|tras|mas de|menos de|dentro de) \\d{1,2}(?:[.h]\\d\\d)? ?$H"),
        notADate("\\d{1,2} ?$H (?:de(?= (?!la )\\p{L})|al dia|por dia|a la semana|por semana|diarias|seguidas)"),
    ),
    daytimes = DAYTIMES,
    // "Hoy y mañana" is two days, of which neither counts.
    until = "al?|hasta|hasta el|y|o|y el|o el",
    spelling = spellingOf("á" to 'a', "é" to 'e', "í" to 'i', "ó" to 'o', "úü" to 'u', "ñ" to 'n'),
)
