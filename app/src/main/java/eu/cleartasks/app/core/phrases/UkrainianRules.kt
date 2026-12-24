package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek
import java.time.LocalDate

/** By how they begin, which all their forms share. */
private val weekdays = mapOf(
    "понеділ" to DayOfWeek.MONDAY, "вівтор" to DayOfWeek.TUESDAY, "серед" to DayOfWeek.WEDNESDAY,
    "четвер" to DayOfWeek.THURSDAY, "ятниц" to DayOfWeek.FRIDAY, "субот" to DayOfWeek.SATURDAY,
    "неділ" to DayOfWeek.SUNDAY,
)
private const val SUBJECT = "(?:понеділок|вівторок|середа|четвер|п'?ятниця|субота|неділя)"
private const val OBJECT = "(?:понеділок|вівторок|середу|четвер|п'?ятницю|суботу|неділю)"
private const val OF = "(?:понеділка|вівторка|середи|четверга|п'?ятниці|суботи|неділі)"
private const val SEVERAL = "(?:понеділках|вівторках|середах|четвергах|п'?ятницях|суботах|неділях)"
private const val ANY_WEEKDAY = "(?:$SUBJECT|$OBJECT|$OF|$SEVERAL|понеділк\\p{L}{1,3}|вівторк\\p{L}{1,3}|" +
    "середі|середою|четверг\\p{L}{1,3}|п'?ятницею|суботі|суботою|неділею)"

private const val NEXT = "(?:(?:(?:наступн|найближч)(?:ий|а|у)|наст\\.?) )"
private const val ON = "(?:$NEXT?$SUBJECT|[ву] (?:$NEXT|цю |цей )?$OBJECT|$NEXT$OBJECT|" +
    "(?:наступної|найближчої|цієї|наступного|найближчого|цього) $OF)"

private val months = listOf(
    "січня", "лютого", "березня", "квітня", "травня", "червня",
    "липня", "серпня", "вересня", "жовтня", "листопада", "грудня",
)
private val MONTH = months.joinToString("|", "(?:", ")")
private const val YEAR = "(?: ?р\\.?| року)?"
private val ANY_DATE = "(?:\\d{1,2}[./-]\\d{1,2}(?:[./-](?:\\d{4}|\\d\\d)$YEAR|\\.)?|\\d{1,2}(?:-?го|-?е)? $MONTH(?: 20\\d\\d$YEAR)?)"

private const val UNIT = "(день|дні|днів|тиждень|тижні|тижнів|місяць|місяці|місяців|рік|роки|років)"
private fun frequencyOf(unit: String?) = when (unit!!.lower().first()) {
    'д' -> Frequency.DAILY
    'т' -> Frequency.WEEKLY
    'м' -> Frequency.MONTHLY
    else -> Frequency.YEARLY
}

private const val AT = "(?:об? )"
/** "О 18 годині", "о 18-й", "о 18-й годині". */
private const val HOURS = "(?:-?(?:ій|й)(?: годині)?| ?годині| ?год\\.?)"
private const val PART = "(?:ранку|дня|вечора|ночі)"
private const val PART_BEFORE = "(?:(?:рано |пізно )?(?:вранці|уранці|зранку|ранком|вдень|удень|ввечері|увечері|" +
    "вечором|вночі|уночі)|після обіду|по обіді)"
private fun partOf(text: String?, hour: String?) = text!!.lower().let {
    when {
        "ран" in it -> DayPart.MORNING
        "веч" in it -> DayPart.EVENING
        "ноч" in it -> DayPart.NIGHT
        // "11 дня" is before noon.
        hour!!.toInt() >= 11 -> DayPart.NOON
        else -> DayPart.AFTERNOON
    }
}

/** "О 18 кілометрах" is no time: only words that cannot be counted may follow, such as verbs. */
private const val NOTHING_COUNTED = "(?! ?[%‰€$£₴+°]| ?,? ?(?:і |й |та )?\\p{N}| " +
    "(?!(?:у|з|із|зі|на|в|до|від|по|під|для|біля|сьогодні|завтра|післязавтра|позавтра|щод\\p{L}+|щот\\p{L}+|" +
    "щоп\\p{L}+|кож\\p{L}+|$SUBJECT|\\p{L}+(?:[аяеиуії]ти|йти|зти|нести|гти)(?:ся)?)(?!\\p{L}))\\p{L})"

/** What belongs to a day that is not understood: its time means nothing without it. */
private const val ITS_TIME = "(?:,? (?:$AT|на |в |у )?\\d{1,2}(?:[:.]\\d\\d)?$HOURS?(?: $PART)?)?"
private const val NEXT_WEEK = "(?:наступного тижня|цього тижня|на (?:наступному|цьому) тижні|" +
    "(?:через|за) (?:(?:\\d+|один) )?(?:тиждень|тижні|тижнів))"

private fun weekdayIn(text: String) = weekdays.entries.first { it.key in text.lower() }.value

/** A date beside the name of another day is none. */
private fun dateOf(weekday: String?, day: String?, month: Int, year: String?, today: LocalDate): Meaning? {
    val full = year?.toInt()?.let { if (it < 100) 2000 + it else it }
    val date = dayOf(day!!.toInt(), month, full, today)
    return date.takeIf { weekday == null || (it as? Meaning.Day)?.date?.dayOfWeek == weekdayIn(weekday) }
}

internal val ukrainianRules = PhraseRules(
    rules = listOf(
        Rule(DAY, "сьогодні") { _, today -> Meaning.Day(today) },
        Rule(DAY, "завтра") { _, today -> Meaning.Day(today.plusDays(1)) },
        Rule(DAY, "післязавтра|позавтра") { _, today -> Meaning.Day(today.plusDays(2)) },
        Rule(DAY, "($ON)") { (_, day), today -> nextWeekday(weekdayIn(day!!), today) },
        // "Через день" is every other day, and "через тиждень після" counts from something else.
        // "За 3 дні" may be how long it takes.
        Rule(DAY, "через (?:(\\d+|один) )?$UNIT(?! після)") { (_, count, unit), today ->
            val frequency = frequencyOf(unit)
            if (count == null && frequency == Frequency.DAILY) null else inPeriods(count.toCount(), frequency, today)
        },
        // The last point is needed: 24.12 can be a version or an amount.
        Rule(DAY, "(?:($ON),? )?(\\d{1,2})\\.(\\d{1,2})\\.(?:(\\d{4}|\\d\\d)$YEAR)?") {
                (_, weekday, day, month, year), today ->
            dateOf(weekday, day, month!!.toInt(), year, today)
        },
        Rule(DAY, "(?:($ON),? )?(\\d{1,2})[/-](\\d{1,2})[/-](\\d{4})$YEAR") {
                (_, weekday, day, month, year), today ->
            dateOf(weekday, day, month!!.toInt(), year, today)
        },
        Rule(DAY, "($ON),? (\\d{1,2})[./-](\\d{1,2})") { (_, weekday, day, month), today ->
            dateOf(weekday, day, month!!.toInt(), null, today)
        },
        // A number behind it that is no time: a house in 1 Травня street, or a year long ago.
        Rule(DAY, "(?:($ON),? )?(\\d{1,2})(?:-?го|-?е)? ($MONTH)(?: (20\\d\\d)$YEAR)?(?! \\d+(?![\\d:.]))") {
                (_, weekday, day, month, year), today ->
            dateOf(weekday, day, months.indexOf(month!!.lower()) + 1, year, today)
        },
        // The weekday may stand behind the date too; by itself it would be another day.
        Rule(DAY, "(?<!(?:вул|пл|ім)\\.?\\s?)(?<!вулиц[яію]\\s)(\\d{1,2})(?:-?го|-?е)? ($MONTH)(?: (20\\d\\d)$YEAR)?,? \\(?($ON)\\)?") {
                (_, day, month, year, weekday), today ->
            dateOf(weekday, day, months.indexOf(month!!.lower()) + 1, year, today)
        },
        Rule(DAY, "(\\d{1,2})\\.(1[0-2]|0?[1-9])(?:\\.(?:(\\d{4}|\\d\\d)$YEAR)?)?,? \\(?($ON)\\)?") {
                (_, day, month, year, weekday), today ->
            dateOf(weekday, day, month!!.toInt(), year, today)
        },
        // A day of the month without its name.
        notADate("(?:(?:$ON),? )?\\d{1,2}(?:-?го)? числа(?:,? (?:$ON))?$ITS_TIME"),
        notADate("(?:$ON),? \\d{1,2}-?го$ITS_TIME"),
        // "15.01 9:00" is not understood, and the time alone would be one of today.
        notADate(
            "(?<!(?:сьогодні|завтра|$SUBJECT|$OBJECT|$OF)[,\\s]\\s?)(?:0?[1-9]|[12]\\d|3[01])\\.(?:1[0-2]|0?[1-9]),? " +
                "(?:$AT|на |в |у )?\\d{1,2}(?:[:.-]\\d\\d)?$HOURS?(?: $PART)?",
        ),
        notADate("(?:$AT|на |в |у )?\\d{1,2}:\\d\\d,? (?:0?[1-9]|[12]\\d|3[01])\\.(?:1[0-2]|0?[1-9])(?!\\.)"),
        notADate("(?:вул\\.?|вулиц\\p{L}{1,2}|площ\\p{L}{1,2}|пл\\.?|парк\\p{L}{0,2}|проспект\\p{L}{0,2}|імені|ім\\.) ?\\d{1,2} $MONTH(?:,? \\d+)?"),

        Rule(TIME, "(?:$AT|в |у |на )?(\\d{1,2}):(\\d\\d)") { (_, hour, minute), _ -> timeOf(hour, minute) },
        // With a hyphen only minutes that are no hours: "о 10-12" may be a span.
        Rule(TIME, "$AT(\\d{1,2})(?:\\.(\\d\\d)|-(00|[3-5]\\d))$NOTHING_COUNTED") { (_, hour, point, hyphen), _ ->
            timeOf(hour, point ?: hyphen)
        },
        Rule(TIME, "$AT(1[3-9]|2[0-3])$NOTHING_COUNTED") { (_, hour), _ -> timeOf(hour, null) },
        // Are "18 годині 30" minutes or people?
        Rule(TIME, "$AT(1[3-9]|2[0-3])$HOURS(?! \\d{1,2}(?![\\d.]| $MONTH))") { (_, hour), _ -> timeOf(hour, null) },
        Rule(TIME, "$AT(\\d{1,2})$HOURS ?(\\d\\d) ?(?:хвилини|хвилина|хвилин|хв\\.?)") { (_, hour, minute), _ ->
            timeOf(hour, minute)
        },
        // Up to 4 the word may count: "2 ночі" are two nights.
        Rule(TIME, "($AT|на |в |у )?(\\d{1,2})(?:[:.](\\d\\d))?($HOURS)? ($PART)") { groups, _ ->
            val (at, hour, minute, hours, part) = groups.drop(1)
            val clear = minute != null || hours != null || hour!!.toInt() >= 5 || at?.lower()?.startsWith("о") == true
            if (clear) hourOf(hour, minute, partOf(part, hour)) else null
        },
        Rule(TIME, "($PART_BEFORE),? (?:$AT|на )?(\\d{1,2}):(\\d\\d)") { (_, part, hour, minute), _ ->
            hourOf(hour, minute, partOf(part, hour))
        },
        Rule(TIME, "($PART_BEFORE),? $AT(\\d{1,2})(?:$HOURS|(?:\\.(\\d\\d))?$NOTHING_COUNTED)") {
                (_, part, hour, minute), _ ->
            hourOf(hour, minute, partOf(part, hour))
        },

        // "Кожен день народження" is every birthday.
        Rule(REPEAT, "щодня|щоденно|кож(?:ен|ний) день(?! народження)|кожного дня") { _, _ -> repeating(Frequency.DAILY) },
        Rule(REPEAT, "щотижня|щотижнево|кож(?:ен|ний) тиждень|кожного тижня") { _, _ -> repeating(Frequency.WEEKLY) },
        Rule(REPEAT, "щомісяця|щомісячно|кож(?:ен|ний) місяць|кожного місяця") { _, _ -> repeating(Frequency.MONTHLY) },
        Rule(REPEAT, "щороку|щорічно|кож(?:ен|ний) рік|кожного року") { _, _ -> repeating(Frequency.YEARLY) },
        Rule(REPEAT, "(?:через )?кожні (\\d+) $UNIT") { (_, count, unit), _ ->
            repeating(frequencyOf(unit), count.toCount())
        },
        Rule(
            REPEAT,
            "(?:[ву] )?кож(?:ен|ний|ну|ного|ної) ((?:$OBJECT|$OF)" +
                "(?:(?: ?, ?| і | й | та )(?:[ву] )?(?:кож(?:ен|ний|ну|ного|ної) )?(?:$OBJECT|$OF))*)",
        ) { (_, days), _ -> onWeekdays(days!!, weekdays) },
        Rule(REPEAT, "(що$OF(?:(?: ?, ?| і | й | та )(?:що)?$OF)*)") { (_, days), _ -> onWeekdays(days!!, weekdays) },
        Rule(REPEAT, "по ($SEVERAL(?:(?: ?, ?| і | й | та )(?:по )?$SEVERAL)*)") { (_, days), _ ->
            onWeekdays(days!!, weekdays)
        },

        // Several days, of which only one would be found; behind "every" they are all.
        notADate("(?<!кож(?:ен|ний|ну)\\s)$ON(?:(?: ?, ?| і | й | та | або | чи )(?:[ву] )?$ANY_WEEKDAY)+$ITS_TIME"),
        // For, until or from a day: that is not when it is due.
        notADate(
            "(?!по $SEVERAL)(?:на|до|з|із|зі|від|по|після|перед|за|через|про) (?:сьогодні|завтра|післязавтра|" +
                "(?:(?:наступн|найближч|ц)\\p{L}{1,3} )?$ANY_WEEKDAY|(?:$ANY_WEEKDAY,? )?$ANY_DATE(?:,? \\(?$ON\\)?)?)$ITS_TIME",
        ),
        notADate("(?:до|з|із|від|після|перед|близько|біля|по|за) \\d{1,2}(?:[:.]\\d\\d)?$HOURS?(?: $PART)?"),
        notADate("(?:$AT|з )?\\d{1,2}(?:[:.]\\d\\d)?(?: ?[–—] ?| - | до )\\d{1,2}(?:[:.]\\d\\d)?$HOURS?(?: $PART)?"),
        notADate("між \\d[\\d:.]* (?:і|й|та) \\d[\\d:.]*$HOURS?(?: $PART)?"),
        notADate("(?:за )?(?:пів|чверть|половин\\p{L}|на початку|\\d{1,2} хв(?:\\.|илини?)?) (?:(?:на|по|до) )?\\d{1,2}$HOURS?(?: $PART)?"),
        notADate("(?:за|без) (?:\\p{L}+|\\d+)(?: хвилин\\p{L}?)? \\d{1,2}$HOURS?(?: $PART)?"),
        // Every second, the last, Black, Good Friday.
        notADate(
            "(?:(?:[ву]|кож(?:ен|ний|ну|ного|ної)) )*(?:минул|останн|перш|друг|трет|четверт|чорн|страсн|велик|чист|" +
                "вербн|ціл)(?:ий|ій|а|я|у|ю|ої|ьої|ого|ього) (?:$SUBJECT|$OBJECT|$OF)(?: місяця)?$ITS_TIME",
        ),
        notADate("(?:[ву] )?п'?ятниц[яю],? 13(?:-?е|-?го)?(?! $MONTH)"),
        notADate("$NEXT_WEEK,? $ON$ITS_TIME"),
        notADate("$ON,? $NEXT_WEEK$ITS_TIME"),
        // "In 2 days on the third" is a recurrence.
        notADate("через (?:\\d+ )?(?:день|дні|днів) на (?:другий|третій|четвертий|п'ятий)"),
        // On a day of each month, not from today on.
        notADate("(?:щомісяця|кожного місяця|кожен місяць),? \\d{1,2}(?:-?го)?(?: числа)?"),
        notADate("\\d{1,2}(?:-?го)? числа,? (?:щомісяця|кожного місяця)"),
        notADate("(?:світле|краще) завтра"),
    ),
    daytimes = "(?:рано |пізно )?(?:$PART_BEFORE)|рано|пізно|надвечір|в обід|до обіду|опівдні|опівночі",
    until = "до|по|і|й|та|або|чи",
    // The apostrophe is typed in many ways.
    spelling = spellingOf("’ʼ‘`" to '\''),
)
