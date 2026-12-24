package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek
import java.time.LocalDate

/** By how they begin, which all their forms share. */
private val weekdays = mapOf(
    "понедельник" to DayOfWeek.MONDAY, "вторник" to DayOfWeek.TUESDAY, "сред" to DayOfWeek.WEDNESDAY,
    "четверг" to DayOfWeek.THURSDAY, "пятниц" to DayOfWeek.FRIDAY, "суббот" to DayOfWeek.SATURDAY,
    "воскресен" to DayOfWeek.SUNDAY,
)
// Alone "среда" may be an environment.
private const val SUBJECT = "(?:понедельник|вторник|четверг|пятница|суббота|воскресенье)"
private const val OBJECT = "(?:понедельник|вторник|среду|четверг|пятницу|субботу|воскресенье)"
private const val SEVERAL = "(?:понедельникам|вторникам|средам|четвергам|пятницам|субботам|воскресеньям)"
private const val ANY_WEEKDAY =
    "(?:(?:понедельник|вторник|четверг)\\p{L}{0,3}|сред(?:а|у|ы|е|ой|ам|ами|ах)|(?:пятниц|суббот|воскресен)\\p{L}{1,3})"

private const val NEXT = "(?:(?:(?:следующ|ближайш)(?:ий|ая|ее|ую)|след\\.?) )"
private const val ON = "(?:$NEXT?$SUBJECT|${NEXT}среда|во? (?:$NEXT|эту |этот |это )?$OBJECT|$NEXT$OBJECT)"

private val months = listOf(
    "января", "февраля", "марта", "апреля", "мая", "июня",
    "июля", "августа", "сентября", "октября", "ноября", "декабря",
)
private val MONTH = months.joinToString("|", "(?:", ")")
private const val YEAR = "(?: ?г\\.?| года)?"
private val ANY_DATE = "(?:\\d{1,2}[./-]\\d{1,2}(?:[./-](?:\\d{4}|\\d\\d)$YEAR|\\.)?|\\d{1,2}(?:-?го|-?е)? $MONTH(?: 20\\d\\d$YEAR)?)"

private const val UNIT = "(день|дня|дней|неделю|недели|недель|месяц|месяца|месяцев|год|года|лет)"
private fun frequencyOf(unit: String?) = when (unit!!.lower().first()) {
    'д' -> Frequency.DAILY
    'н' -> Frequency.WEEKLY
    'м' -> Frequency.MONTHLY
    else -> Frequency.YEARLY
}

private const val HOURS = "(?: ?(?:часов|часа|час|ч\\.?))"
private const val PART = "(?:утра|дня|вечера|ночи)"
private const val PART_BEFORE = "(?:(?:рано |поздно )?(?:утром|днем|вечером|ночью)|с утра|после обеда)"
private fun partOf(text: String?, hour: String?) = text!!.lower().let {
    when {
        "утр" in it -> DayPart.MORNING
        "вечер" in it -> DayPart.EVENING
        "ноч" in it -> DayPart.NIGHT
        // "11 дня" is before noon.
        hour!!.toInt() >= 11 -> DayPart.NOON
        else -> DayPart.AFTERNOON
    }
}

/** "В 18 домах" is no time: only words that cannot be counted may follow, such as verbs. */
private const val NOTHING_COUNTED = "(?! ?[%‰€$£₽+°]| ?,? ?(?:и )?\\p{N}| " +
    "(?!(?:у|с|со|на|в|во|к|ко|по|под|для|до|от|сегодня|завтра|послезавтра|ежедневно|кажд\\p{L}+|$SUBJECT|" +
    "\\p{L}+(?:[аяеиуыо]ть|йти|зти|нести|чь)(?:ся)?)(?!\\p{L}))\\p{L})"

/** What belongs to a day that is not understood: its time means nothing without it. */
private const val ITS_TIME = "(?:,? (?:в |на |к )?\\d{1,2}(?:[:.]\\d\\d)?$HOURS?(?: $PART)?)?"
private const val NEXT_WEEK =
    "(?:на (?:следующей|той|будущей|этой) неделе|через (?:(?:\\d+|одну) )?(?:неделю|недели|недель))"

private fun weekdayIn(text: String) = weekdays.entries.first { it.key in text.lower() }.value

/** A date beside the name of another day is none. */
private fun dateOf(weekday: String?, day: String?, month: Int, year: String?, today: LocalDate): Meaning? {
    val full = year?.toInt()?.let { if (it < 100) 2000 + it else it }
    val date = dayOf(day!!.toInt(), month, full, today)
    return date.takeIf { weekday == null || (it as? Meaning.Day)?.date?.dayOfWeek == weekdayIn(weekday) }
}

internal val russianRules = PhraseRules(
    rules = listOf(
        Rule(DAY, "сегодня") { _, today -> Meaning.Day(today) },
        Rule(DAY, "завтра") { _, today -> Meaning.Day(today.plusDays(1)) },
        Rule(DAY, "послезавтра") { _, today -> Meaning.Day(today.plusDays(2)) },
        Rule(DAY, "($ON)") { (_, day), today -> nextWeekday(weekdayIn(day!!), today) },
        // "Через день" is every other day, and "через неделю после" counts from something else.
        Rule(DAY, "через (?:(\\d+|один|одну) )?$UNIT(?! после)") { (_, count, unit), today ->
            val frequency = frequencyOf(unit)
            if (count == null && frequency == Frequency.DAILY) null else inPeriods(count.toCount(), frequency, today)
        },
        // The last point is needed: 24.12 can be a version or an amount.
        Rule(DAY, "(?:($ON|среда),? )?(\\d{1,2})\\.(\\d{1,2})\\.(?:(\\d{4}|\\d\\d)$YEAR)?") {
                (_, weekday, day, month, year), today ->
            dateOf(weekday, day, month!!.toInt(), year, today)
        },
        Rule(DAY, "(?:($ON|среда),? )?(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4})$YEAR") {
                (_, weekday, day, month, year), today ->
            dateOf(weekday, day, month!!.toInt(), year, today)
        },
        Rule(DAY, "($ON|среда),? (\\d{1,2})[./-](\\d{1,2})") { (_, weekday, day, month), today ->
            dateOf(weekday, day, month!!.toInt(), null, today)
        },
        // A number behind it that is no time: a house in 8 Марта street, or a year long ago.
        Rule(DAY, "(?:($ON|среда),? )?(\\d{1,2})(?:-?го|-?е)? ($MONTH)(?: (20\\d\\d)$YEAR)?(?! \\d+(?![\\d:.]))") {
                (_, weekday, day, month, year), today ->
            dateOf(weekday, day, months.indexOf(month!!.lower()) + 1, year, today)
        },
        // The weekday may stand behind the date too; by itself it would be another day.
        Rule(DAY, "(?<!(?:ул|пл|им)\\.?\\s?)(?<!улиц[аеу]\\s)(\\d{1,2})(?:-?го|-?е)? ($MONTH)(?: (20\\d\\d)$YEAR)?,? \\(?($ON|среда)\\)?") {
                (_, day, month, year, weekday), today ->
            dateOf(weekday, day, months.indexOf(month!!.lower()) + 1, year, today)
        },
        Rule(DAY, "(\\d{1,2})\\.(1[0-2]|0?[1-9])(?:\\.(?:(\\d{4}|\\d\\d)$YEAR)?)?,? \\(?($ON|среда)\\)?") {
                (_, day, month, year, weekday), today ->
            dateOf(weekday, day, month!!.toInt(), year, today)
        },
        // A day of the month without its name.
        notADate("(?:(?:$ON|среда),? )?\\d{1,2}(?:-?го)? числа(?:,? (?:$ON|среда))?$ITS_TIME"),
        notADate("(?:$ON|среда),? \\d{1,2}-?го$ITS_TIME"),
        // "15.01 9:00" is not understood, and the time alone would be one of today.
        notADate(
            "(?<!(?:сегодня|завтра|среда|$SUBJECT|$OBJECT)[,\\s]\\s?)(?:0?[1-9]|[12]\\d|3[01])\\.(?:1[0-2]|0?[1-9]),? " +
                "(?:в |на |к )?\\d{1,2}(?:[:.-]\\d\\d)?$HOURS?(?: $PART)?",
        ),
        notADate("(?:в |на |к )?\\d{1,2}:\\d\\d,? (?:0?[1-9]|[12]\\d|3[01])\\.(?:1[0-2]|0?[1-9])(?!\\.)"),
        notADate("(?:ул\\.?|улиц\\p{L}{1,2}|площад\\p{L}{1,2}|пл\\.?|парк\\p{L}{0,2}|проспект\\p{L}{0,2}|имени|им\\.) ?\\d{1,2} $MONTH(?:,? \\d+)?"),

        Rule(TIME, "(?:в |на |к )?(\\d{1,2}):(\\d\\d)") { (_, hour, minute), _ -> timeOf(hour, minute) },
        // With a hyphen only minutes that are no hours: "в 10-12" may be a span.
        Rule(TIME, "в (\\d{1,2})(?:\\.(\\d\\d)|-(00|[3-5]\\d))$NOTHING_COUNTED") { (_, hour, point, hyphen), _ ->
            timeOf(hour, point ?: hyphen)
        },
        Rule(TIME, "в (1[3-9]|2[0-3])$NOTHING_COUNTED") { (_, hour), _ -> timeOf(hour, null) },
        // "18 часов" without "в" is how long; and are "18 часов 30" minutes or people?
        Rule(TIME, "в (1[3-9]|2[0-3])$HOURS(?! \\d{1,2}(?![\\d.]| $MONTH))") { (_, hour), _ -> timeOf(hour, null) },
        Rule(TIME, "в (\\d{1,2})$HOURS ?(\\d\\d) ?(?:минуты|минута|минут|мин\\.?|м\\.?)") { (_, hour, minute), _ ->
            timeOf(hour, minute)
        },
        // Up to 4 the word may count: "2 ночи" are two nights, "в 3 дня" within three days.
        Rule(TIME, "(в |на |к )?(\\d{1,2})(?:[:.](\\d\\d))?($HOURS)? ($PART)") { groups, _ ->
            val (at, hour, minute, hours, part) = groups.drop(1)
            val clear = minute != null || hours != null || hour!!.toInt() >= 5 ||
                at?.lower()?.startsWith("в") == true && part!!.lower() != "дня"
            if (clear) hourOf(hour, minute, partOf(part, hour)) else null
        },
        Rule(TIME, "в час (дня|ночи)") { (_, part), _ -> hourOf("1", null, partOf(part, "1")) },
        Rule(TIME, "($PART_BEFORE),? (?:в |к )?(\\d{1,2}):(\\d\\d)") { (_, part, hour, minute), _ ->
            hourOf(hour, minute, partOf(part, hour))
        },
        Rule(TIME, "($PART_BEFORE),? в (\\d{1,2})(?:$HOURS|(?:\\.(\\d\\d))?$NOTHING_COUNTED)") {
                (_, part, hour, minute), _ ->
            hourOf(hour, minute, partOf(part, hour))
        },

        // "Каждый день рождения" is every birthday.
        Rule(REPEAT, "ежедневно|каждый день(?! рождения)") { _, _ -> repeating(Frequency.DAILY) },
        Rule(REPEAT, "еженедельно|каждую неделю") { _, _ -> repeating(Frequency.WEEKLY) },
        Rule(REPEAT, "ежемесячно|каждый месяц") { _, _ -> repeating(Frequency.MONTHLY) },
        Rule(REPEAT, "ежегодно|каждый год") { _, _ -> repeating(Frequency.YEARLY) },
        Rule(REPEAT, "(?:через )?каждые (\\d+) $UNIT") { (_, count, unit), _ ->
            repeating(frequencyOf(unit), count.toCount())
        },
        Rule(REPEAT, "(?:в )?кажд(?:ый|ую|ое) ($OBJECT(?:(?: ?, ?| и )(?:во? )?(?:кажд(?:ый|ую|ое) )?$OBJECT)*)") {
                (_, days), _ ->
            onWeekdays(days!!, weekdays)
        },
        Rule(REPEAT, "по ($SEVERAL(?:(?: ?, ?| и )(?:по )?$SEVERAL)*)") { (_, days), _ -> onWeekdays(days!!, weekdays) },

        // Several days, of which only one would be found; behind "every" they are all.
        notADate("(?<!кажд(?:ый|ую|ое)\\s)$ON(?:(?: ?, ?| и | или | либо )(?:во? )?$ANY_WEEKDAY)+$ITS_TIME"),
        // For, until or from a day: that is not when it is due.
        notADate(
            "(?!по $SEVERAL)(?:на|до|с|со|к|ко|по|после|перед|от|за|через|про) (?:сегодня|завтра|послезавтра|" +
                "(?:\\p{L}+(?:ий|ый|ую|юю|ее|ое|ей|ой|его|ого|ему|ому) )?$ANY_WEEKDAY|(?:$ANY_WEEKDAY,? )?$ANY_DATE(?:,? \\(?(?:$ON|среда)\\)?)?)$ITS_TIME",
        ),
        notADate("(?:до|с|со|от|после|перед|около|по|за) \\d{1,2}(?:[:.]\\d\\d)?$HOURS?(?: $PART)?"),
        notADate("(?:в |с )?\\d{1,2}(?:[:.]\\d\\d)?(?: ?[–—] ?| - | до )\\d{1,2}(?:[:.]\\d\\d)?$HOURS?(?: $PART)?"),
        notADate("между \\d[\\d:.]* и \\d[\\d:.]*$HOURS?(?: $PART)?"),
        notADate("(?:без (?:\\p{L}+|\\d+)(?: минут\\p{L}?)?|пол|половин\\p{L}|четверть|в начале) \\d{1,2}$HOURS?(?: $PART)?"),
        // Every second, the last, Black, Good Friday.
        notADate(
            "(?:(?:во?|кажд(?:ый|ую|ое)) )*(?:прошл|минувш|последн|перв|втор|трет|четверт|черн|страстн|велик|чист|" +
                "вербн|прощен|цел)(?:ый|ий|ой|ая|яя|ое|ее|ую|юю|ья|ье|ью) (?:$SUBJECT|$OBJECT)(?: месяца)?$ITS_TIME",
        ),
        notADate("в среду (?:обитания|разработки|программирования|выполнения|исполнения)"),
        notADate("(?:в )?пятниц[ау],? 13(?:-?е|-?го)?(?! $MONTH)"),
        notADate("$NEXT_WEEK,? $ON$ITS_TIME"),
        notADate("$ON,? $NEXT_WEEK$ITS_TIME"),
        // "In 2 days on the third" is a recurrence.
        notADate("через (?:\\d+ )?(?:день|дня|дней) на (?:второй|третий|четвертый|пятый)"),
        // On a day of each month, not from today on.
        notADate("(?:ежемесячно|каждый месяц),? \\d{1,2}(?:-?го)?(?: числа)?"),
        notADate("\\d{1,2}(?:-?го)? числа,? (?:ежемесячно|каждый месяц)"),
        notADate("(?:светлое|лучшее) завтра"),
    ),
    daytimes = "(?:рано |поздно )?(?:утром|днем|вечером|ночью)|рано|поздно|с утра|под утро|под вечер|к вечеру|" +
        "в обед|в полдень|в полночь|до обеда|после обеда",
    until = "до|по|и|или|либо",
    spelling = spellingOf("ё" to 'е'),
)
