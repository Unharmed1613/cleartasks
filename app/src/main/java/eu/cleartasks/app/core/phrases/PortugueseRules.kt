package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek
import java.time.LocalDate

private val weekdays = mapOf(
    "segunda" to DayOfWeek.MONDAY, "terca" to DayOfWeek.TUESDAY, "quarta" to DayOfWeek.WEDNESDAY,
    "quinta" to DayOfWeek.THURSDAY, "sexta" to DayOfWeek.FRIDAY, "sabado" to DayOfWeek.SATURDAY,
    "domingo" to DayOfWeek.SUNDAY,
)

/** Without "feira" these are also "second", "third" ... */
private const val ORDINAL = "(?:segunda|terca|quarta|quinta|sexta)"
private const val FEIRA = "(?:-| )feira"
private const val WEEKDAY = "(?:$ORDINAL$FEIRA|sabado|domingo)"
private const val ANY_WEEKDAY = "(?:$ORDINAL(?:$FEIRA)?|sabado|domingo)"
private const val WEEKDAYS = "(?:${ORDINAL}s?(?:${FEIRA}s?)?|sabados?|domingos?)"

/** Not before a noun, as in "na segunda loja". */
private const val NO_NOUN =
    "(?! (?!(?:às|as|ao|com|no|na|em|para|pra|por|" +
        "(?:de|pela) (?:manha|tarde|madrugada)|[aà] (?:tarde|noite))(?!\\p{L})|(?!mulher|colher)\\p{L}+[aei]r(?!\\p{L}))\\p{L})"

private val months = listOf(
    "janeiro", "fevereiro", "marco", "abril", "maio", "junho",
    "julho", "agosto", "setembro", "outubro", "novembro", "dezembro",
)
private val MONTH = months.joinToString("|", "(", ")")

private const val UNIT = "(dia|semana|mes|ano)(?:es|s)?"
private val frequencies = mapOf(
    "dia" to Frequency.DAILY, "semana" to Frequency.WEEKLY, "mes" to Frequency.MONTHLY, "ano" to Frequency.YEARLY,
)

private val dayParts = mapOf(
    "manha" to DayPart.MORNING, "madrugada" to DayPart.MORNING, "tarde" to DayPart.AFTERNOON, "noite" to DayPart.NIGHT,
)
private const val PART = "d[ae] (manha|madrugada|tarde|noite)"
/** Beside these an hour is not understood. */
private const val VAGUE = "logo de manha|(?:de|pela) manhazinha|[aà] (?:tardinha|noitinha)|(?:ao )?(?:meio-dia|meio dia)|" +
    "ao (?:anoitecer|amanhecer|almoco)|no (?:inicio|comeco|fim|final) d[ao]|cedo|cedinho|manha|tarde|noite"
private const val DAYTIMES = "(?:de|pela|na) (?:manha|tarde|noite|madrugada)|[aà] (?:tarde|noite)|$VAGUE"

private const val FOR = "(?:para|pra)"
// Each may begin with a weekday, which then has to be that of the date.
private const val WITH_WEEKDAY =
    "(?:$FOR )?(?:n?[ao] |nest[ae] )?(?:(?:proxim[ao] )?($ANY_WEEKDAY),? )?(?:$FOR )?(?:n?o )?(?:dia |em )?"
private val WRITTEN = "$WITH_WEEKDAY(\\d{1,2})(?:º|°|o)? (?:de )?$MONTH(?: de (\\d{4})|,? (20\\d\\d))?"
private const val NUMBERS = "$WITH_WEEKDAY(\\d{1,2})[/.-](\\d{1,2})(?:[/.-](\\d{4})|[/-](\\d\\d))"
private const val SHORT = "(?:$FOR )?(?:n?o )?dia (\\d{1,2})[/.-](\\d{1,2})(?! de )"
private const val WEEKDAY_SHORT = "(?:$FOR )?(?:n?[ao] )?($ANY_WEEKDAY),? (?:dia )?(\\d{1,2})/(\\d{1,2})"
private const val NEXT =
    "(?:$FOR (?:[ao] )?|n[ao] |nest[ae] |est[ae] )?(?:proxim[ao] )?($WEEKDAY)(?: que vem| proxim[ao])?"
private const val NEXT_ORDINAL =
    "(?:(?:$FOR (?:a )?|na |nesta |esta )(?:proxima )?|proxima )($ORDINAL)(?: que vem|$NO_NOUN)"
private const val ORDINAL_ALONE =
    "($ORDINAL)(?: que vem|(?=(?: (?:$DAYTIMES))?,? (?:[àa]s [0-9]|[0-9]{1,2} ?h(?!\\p{L})|[0-9]{1,2}[:h][0-9])))"
private val DATE = "(?:$WRITTEN|$NUMBERS|$SHORT|$WEEKDAY_SHORT|$NEXT|$NEXT_ORDINAL|$ORDINAL_ALONE|" +
    "(?:$FOR )?(?:hoje|depois de amanha|amanha)(?: mesmo)?)"

private const val HOUR24 = "(1[3-9]|2[0-3])"
private const val H = "h(?:rs|s)?"
private const val AT = "(?:$FOR )?[àa]s? "
private const val CLOCK = "\\d{1,2}(?:[:.]\\d\\d)?(?: ?(?:horas|h\\d\\d ?(?:min)?|$H|[ap]m))?(?: $PART)?"
private const val ANY_TIME = "(?:$AT)?$CLOCK"
/** The time after a date that does not count, which must not count for today then. */
private const val ITS_TIME = "(?:,?(?: (?:$DAYTIMES))? $ANY_TIME)?"
private const val MINUTES = "\\d{1,2}(?::\\d\\d| ?h(?:\\d\\d)?)"
/** Bare, "segunda" may be Monday. */
private const val BARE = "(?<!,\\s)(?<!(?:^|\\s)(?:n?a|pra|para|n?esta|proxima|toda|cada|e|da|de)\\s)$ORDINAL(?!$FEIRA| que vem)"
private const val NEXT_WEEK = "(?:n?a )?(?:semana que vem|proxima semana|semana proxima)"
private const val PEOPLE = "(?:pessoas|familias|empresas|mulheres|meninas|amigas|convidadas|alunas|candidatas|criancas|lojas)"

private fun onDate(weekday: String?, day: String?, month: Int, year: String?, today: LocalDate): Meaning? {
    val full = year?.toInt()?.let { if (it < 100) 2000 + it else it }
    val date = (dayOf(day!!.toInt(), month, full, today) as Meaning.Day?)?.date ?: return null
    return if (weekday == null || weekdayOf(weekday) == date.dayOfWeek) Meaning.Day(date) else null
}

private fun weekdayOf(text: String?) = weekdays.entries.first { text!!.lower().startsWith(it.key) }.value

internal val portugueseRules = PhraseRules(
    rules = listOf(
        Rule(DAY, "(?:$FOR )?hoje(?: mesmo)?") { _, today -> Meaning.Day(today) },
        Rule(DAY, "(?:$FOR )?amanha(?: mesmo)?") { _, today -> Meaning.Day(today.plusDays(1)) },
        Rule(DAY, "(?:$FOR )?depois de amanha") { _, today -> Meaning.Day(today.plusDays(2)) },
        Rule(DAY, NEXT) { (_, day), today -> nextWeekday(weekdayOf(day), today) },
        Rule(DAY, NEXT_ORDINAL) { (_, day), today -> nextWeekday(weekdayOf(day), today) },
        Rule(DAY, ORDINAL_ALONE) { (_, day), today -> nextWeekday(weekdayOf(day), today) },
        Rule(DAY, "(?:em|daqui a|daqui|dentro de) (\\d+|uma?) $UNIT") { (_, count, unit), today ->
            inPeriods(count!!.toCount(), frequencies.getValue(unit!!.lower()), today)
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

        Rule(TIME, "(?:$AT)?(\\d{1,2}):(\\d\\d)(?: ?(?:$H|horas))?") { (_, hour, minute), _ -> timeOf(hour, minute) },
        Rule(TIME, "(?:$FOR )?às (\\d{1,2})\\.(\\d\\d)(?: ?$H)?") { (_, hour, minute), _ -> timeOf(hour, minute) },
        Rule(TIME, "$AT(\\d{1,2}) ?(?:h(\\d\\d) ?(?:min)?|$H)") { (_, hour, minute), _ -> timeOf(hour, minute) },
        // "Estudar 2h" is how long.
        Rule(TIME, "(\\d{1,2}) ?(?:h(\\d\\d) ?(?:min)?|$H)") { (_, hour, minute), _ ->
            if (hour!!.toInt() in 1..5) null else timeOf(hour, minute)
        },
        // Without its accent "as 18" is "the 18".
        Rule(TIME, "(?:$FOR )?(?:às $HOUR24(?: horas)?|as $HOUR24 horas)") { (_, hour, other), _ ->
            timeOf(hour ?: other, null)
        },
        Rule(TIME, "(?:$AT)?(\\d{1,2})(?:(?:[:.]|h)(\\d\\d))?(?: ?(?:$H|horas))? $PART") { (_, hour, minute, part), _ ->
            hourOf(hour, minute, dayParts.getValue(part!!.lower()))
        },
        // "Amanhã à noite às 8", "amanhã à noite 20h".
        Rule(
            TIME,
            "(?:de|pela|na|[aà]|n?esta) (manha|madrugada|tarde|noite),? " +
                "(?:[àa]s? (\\d{1,2})(?:[:.h](\\d\\d))?|(\\d{1,2})(?:[:h](\\d\\d)|(?= ?(?:$H|horas)(?!\\p{L}))))(?: ?(?:$H|horas))?",
        ) { groups, _ ->
            hourOf(groups[2] ?: groups[4], groups[3] ?: groups[5], dayParts.getValue(groups[1]!!.lower()))
        },
        Rule(TIME, "$AT(\\d{1,2})(?::(\\d\\d))? ?([ap])m") { (_, hour, minute, half), _ ->
            hour!!.toInt().takeIf { it in 1..12 }?.let {
                timeOf("${it % 12 + if (half!!.lower() == "p") 12 else 0}", minute)
            }
        },

        Rule(REPEAT, "diariamente") { _, _ -> repeating(Frequency.DAILY) },
        Rule(REPEAT, "semanalmente") { _, _ -> repeating(Frequency.WEEKLY) },
        Rule(REPEAT, "mensalmente") { _, _ -> repeating(Frequency.MONTHLY) },
        Rule(REPEAT, "anualmente") { _, _ -> repeating(Frequency.YEARLY) },
        Rule(REPEAT, "(?:tod[ao]|todos os|todas as) $UNIT") { (_, unit), _ ->
            repeating(frequencies.getValue(unit!!.lower()))
        },
        Rule(REPEAT, "(?:a )?cada (?:(\\d+) )?$UNIT") { (_, count, unit), _ ->
            repeating(frequencies.getValue(unit!!.lower()), count.toCount())
        },
        Rule(
            REPEAT,
            "(?:tod[ao]|(?:a )?cada|todas as|todos os|às(?= \\p{L}+s)|aos(?= \\p{L}+s)) " +
                "($WEEKDAYS(?:(?: ?, ?| e )(?:tod[ao] |[ao]s |às )?$WEEKDAYS)*)" +
                "(?:(?<=feira|feiras|sabado|sabados|domingo|domingos)|$NO_NOUN)(?!(?: ?, ?| e )$WEEKDAYS)",
        ) { (_, days), _ -> onWeekdays(days!!, weekdays) },

        notADate("hoje em dia"),
        // "A reunião de segunda-feira" is not on the day of the task, nor is its time.
        notADate(
            "(?:(?<!depois\\s)d[aeo]|desde(?: [ao])?|at[eé](?: [ao])?|[aoà]|com|entre(?: [ao])?|apos(?: [ao])?|sobre [ao]) $DATE$ITS_TIME",
        ),
        notADate("$ANY_TIME d[aeo] $DATE"),
        // "Às 20h sexta" may be Friday, so it is not today.
        notADate("$ANY_TIME,? $ORDINAL$NO_NOUN"),
        notADate("(?:d[aeo]s|com [ao]s|sobre [ao]s|exceto [aà]?o?s) $WEEKDAYS(?:(?: ?, ?| e )(?:[ao]s )?$WEEKDAYS)*$ITS_TIME"),
        notADate(
            "(?:$FOR )?(?:[ao] |n[ao] |nest[ae] |est[ae] )?(?:proxim[ao] )?$WEEKDAY " +
                "(?:passad[ao]|anterior|seguinte|sant[ao]|gorda|d[aeo](?= \\p{L}))",
        ),
        notADate("(?:(?:n?[ao] )?(?:primeir[ao]|segund[ao]|terceir[ao]|quart[ao]|ultim[ao]|passad[ao])|uma?|outr[ao]|bom|boa|feliz|santo|dois|duas) $WEEKDAY$ITS_TIME"),
        notADate("$ANY_WEEKDAY(?:(?: ?[-–—,/] ?| (?:e|ou|a|à|at[eé])(?: n?[ao])? )$ANY_WEEKDAY)+$ITS_TIME"),
        // The day of a month that is not named.
        notADate("(?:dia |$ANY_WEEKDAY,? (?:dia )?)\\d{1,2}(?! ?(?:h|horas)(?!\\p{L})| ?h[0-9]| $PART)$ITS_TIME"),
        // Only a plural is counted: "todo dia 10 minutos", but "todo dia 10 pagar a luz".
        notADate("(?:todo dia|cada dia|todos os dias) \\d{1,2}(?! ?h| $PART| (?![àa]s )" +
                "(?:\\p{L}+s|km|kg|min|ml)(?!\\p{L}))(?: $AT$CLOCK)?"),
        notADate("todo dia primeiro"),
        // The street.
        notADate("(?:n?a|pela) \\d{1,2} de $MONTH"),
        notADate("de (?:cada|tod[ao]) $UNIT"),
        notADate("(?:(?:a )?cada|todo) mes,? (?:n?o )?dia \\d{1,2}$ITS_TIME"),
        notADate("(?:cada|todo) $WRITTEN$ITS_TIME"),
        notADate("(?:a )?cada \\d+ $WEEKDAYS$ITS_TIME"),
        notADate("(?:cada|tod[ao]|todos os|todas as) \\p{L}+(?:$FEIRA)?(?=,? (?:menos|exceto|salvo) )"),
        notADate("(?:menos|exceto|salvo) (?:[ao] )?(?:$ANY_WEEKDAY|$DATE)$ITS_TIME"),
        notADate("$NEXT_WEEK,? (?:(?:$ANY_WEEKDAY|$DATE)$ITS_TIME|$ANY_TIME)"),
        notADate("$DATE,? $NEXT_WEEK$ITS_TIME"),
        // "Mudar a consulta de terça para quinta".
        notADate("d[aeo] (?:$ANY_WEEKDAY|$DATE)$ITS_TIME " +
                "$FOR (?:[ao] )?(?:$ANY_WEEKDAY|$DATE)$ITS_TIME"),
        notADate("d[ae]s $CLOCK $FOR (?:[aà]s )?$CLOCK"),
        notADate("(?:$DATE|$WEEKDAYS),? (?:$VAGUE),? $ANY_TIME"),
        // "Amanhã à tarde dentista às 18h": with the day unread, the time would count for today.
        notADate("(?:$DATE|$WEEKDAYS),? (?:$DAYTIMES)(?!\\p{L})(?!,? $ANY_TIME)[^0-9]{1,60} $ANY_TIME"),
        notADate("$BARE(?!,? $ANY_TIME)(?! (?:$DAYTIMES),? $ANY_TIME)[^0-9]{1,60} $ANY_TIME"),
        notADate("$ANY_TIME[^0-9]{1,60} $BARE$NO_NOUN"),
        // A date that does not count takes its time along: "24/12 às 18h", "sex 18:30", "24 dez 18:30".
        // Android wants a look-behind of limited length, so without a space, which stands for any number.
        notADate("(?<!(?:^|\\s)(?:dia|$ORDINAL(?:[-\\s]feira)?|sabado|domingo),?\\s)\\d{1,2}[/.-]\\d{1,2},? $ANY_TIME"),
        notADate("(?:seg|ter|qua|qui|sex|sab|dom)\\.?,? $ANY_TIME"),
        notADate("\\d{1,2} (?:de )?(?:jan|fev|mar|abr|mai|jun|jul|ago|set|out|nov|dez)\\.?,? $ANY_TIME"),
        notADate("(?:$AT)?$MINUTES(?:(?: ?, ?| e )(?:$AT)?$MINUTES)+"),
        notADate("\\d{1,2}(?:(?: ?, ?| e | ou | a | ao | at[eé](?: o)? )(?:dia )?\\d{1,2})+ (?:de )?$MONTH"),
        notADate("(?:rua|r\\.|travessa|alameda|avenida|av\\.?|praca|largo|parque|bairro|escola|metro|estacao|ponte) (?:d[aeo] )?$WRITTEN"),
        notADate("(?:em|daqui a|dentro de|(?:a )?cada) \\d+ dias uteis"),
        notADate("(?:todo dia util|todos os dias uteis|cada dia util)"),
        notADate("vezes (?:a )?cada $UNIT"),

        // "Até as 18h", "depois das 18h".
        notADate("(?:at[eé]|desde|entre|apos|d[ae]s?|umas|pel[ao]s) (?:[àa]s? )?$CLOCK"),
        notADate("(?:quinze|cinco|dez|vinte|minutos|min) $FOR [aà]s? $CLOCK"),
        notADate("(?:$AT)?\\d{1,2}(?: ?h| horas)? e (?:meia|quinze|\\d{1,2})(?: minutos| min)?(?: $PART)?"),
        notADate("(?:$AT)?\\d{1,2} ?h \\d\\d"),
        notADate("[àa]s \\d{1,2} $PEOPLE"),
        notADate(
            "(?:d[ae]s?|desde(?: as)?|entre(?: as)?|[àa]s) $CLOCK" +
                "(?: a | [àa]s | e (?:às? |as )?| ou (?:às? |as )?| at[eé] (?:[àa]s )?| ?[-–—] ?)$CLOCK(?! $PEOPLE)",
        ),
        notADate("\\d{1,2}(?:[:.]\\d\\d| ?h\\d\\d| ?$H) (?:[àa]s|e as|e às|ou às|at[eé] [àa]s) $CLOCK"),
        // A number of hours.
        notADate("(?:(?:a )?cada|em|durante|por|umas|ha|mais de|menos de|dentro de|daqui a) \\d{1,2} ?(?:h\\d\\d|$H)"),
        notADate("\\d{1,2} ?(?:h\\d\\d|$H) (?:de(?= \\p{L})|por (?:dia|semana|noite|mes)|diarias|semanais|seguidas)"),
    ),
    daytimes = DAYTIMES,
    // "Hoje e amanhã" is two days, of which neither counts.
    until = "a|à|ao|at[eé]|at[eé] [ao]|e|ou|e [ao]|e n[ao]",
    // Not "à" and "é", which are other words than "a" and "e".
    spelling = spellingOf("áâã" to 'a', "ê" to 'e', "í" to 'i', "óôõ" to 'o', "úü" to 'u', "ç" to 'c'),
)
