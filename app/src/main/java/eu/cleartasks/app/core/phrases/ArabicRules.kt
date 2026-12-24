package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek
import java.time.LocalDate

// Everything here is written as [spellingOf] below leaves it: ا for أ إ آ, ه for ة, ي for ى.
private val weekdays = mapOf(
    "اثنين" to DayOfWeek.MONDAY, "ثلاثاء" to DayOfWeek.TUESDAY, "ثلاثا" to DayOfWeek.TUESDAY,
    "اربعاء" to DayOfWeek.WEDNESDAY, "اربعا" to DayOfWeek.WEDNESDAY, "خميس" to DayOfWeek.THURSDAY,
    "جمعه" to DayOfWeek.FRIDAY, "سبت" to DayOfWeek.SATURDAY, "احد" to DayOfWeek.SUNDAY,
)
private val NAME = weekdays.keys.joinToString("|", "(?:", ")")

/** With the article only: without it "احد" is "someone". */
private val WEEKDAY = "ال$NAME"
private const val NEXT = "(?:القادم|المقبل|الاتي|الجاي)ه?"
private const val NEXT_WEEK = "(?:(?:من|في) )?الاسبوع (?:القادم|المقبل)"
private const val AND = "(?: ?[,،] ?(?:و ?)?| و ?| او )"

/** The ending of an adverb, with its sign before or after the last letter or without it. */
private const val AN = "\u064b?ا\u064b?"

private val months = listOf(
    "يناير|كانون الثاني|جانفي", "فبراير|شباط|فيفري", "مارس|اذار", "ابريل|نيسان|افريل",
    "مايو|ايار|ماي", "يونيو|يونيه|حزيران|جوان", "يوليو|يوليه|يوليوز|تموز|جويليه", "اغسطس|اب|اوت|غشت",
    "سبتمبر|ايلول|شتنبر", "اكتوبر|تشرين الاول", "نوفمبر|تشرين الثاني|نونبر", "ديسمبر|كانون الاول|دجنبر",
)
private val MONTH = months.joinToString("|", "(", ")")
private val BEFORE_DATE = "(?:(?:في )?(?:يوم )?(?:($WEEKDAY) ?[,،]? ?(?:الموافق )?)?)?"

private val numbers = mapOf(
    "ثلاثه?" to 3, "اربعه?" to 4, "خمسه?" to 5, "سته?" to 6,
    "سبعه?" to 7, "ثماني?ه?" to 8, "تسعه?" to 9, "عشره?" to 10,
)
private val COUNT = numbers.keys.joinToString("|", "([0-9]+|", ")")
private const val ONE = "(يوم(?:$AN)?|اسبوع(?:$AN)?|شهر(?:$AN)?|سنه|عام(?:$AN)?)"
private const val TWO = "(يومين|اسبوعين|شهرين|سنتين|عامين)"
private const val MANY =
    "(يوم(?:$AN)?|ايام|اسبوع(?:$AN)?|اسابيع|شهر(?:$AN)?|اشهر|شهور|سنه|سنوات|سنين|عام(?:$AN)?|اعوام)"
private const val FROM_NOW = "(?: من (?:الان|اليوم))?"

private const val AT = "(?:(?:في|علي|عند) )?(?:تمام )?الساعه"
private const val HOUR = "([0-9]{1,2})(?:[:.]([0-9]{2}))?"

/** Parts of the day as they stand after an hour. */
private const val PART = "(بعد الظهر|قبل الظهر|(?:صباح|صبح|فجر|ظهر|عصر|ليل)(?:$AN)?|مساء?\u064b?ا?|" +
    "(?:في |ب)?ال(?:صباح|صبح|فجر|ظهر|عصر|مساء?|ليل))"
private const val HALF = "(ص|م)"

private fun frequencyOf(unit: String?) = when {
    unit!!.startsWith("يوم") || unit == "ايام" -> Frequency.DAILY
    "سبوع" in unit || unit == "اسابيع" -> Frequency.WEEKLY
    unit.startsWith("شه") || unit == "اشهر" -> Frequency.MONTHLY
    else -> Frequency.YEARLY
}

private fun countOf(text: String): Int =
    if (text.first().isDigit()) text.toCount()
    else numbers.entries.first { Regex(it.key).matches(text) }.value

private fun timeWith(hour: String?, minute: String?, part: String?): Meaning? = hourOf(
    hour, minute,
    when {
        part == null -> null
        part == "م" || "بعد" in part || "عصر" in part -> DayPart.AFTERNOON
        // Everything after noon: 3 o'clock is "مساءً" too.
        "مسا" in part -> if (hour!!.toInt() < 5) DayPart.AFTERNOON else DayPart.EVENING
        "قبل" in part -> DayPart.MORNING
        "ظهر" in part -> DayPart.NOON
        "ليل" in part -> DayPart.NIGHT
        else -> DayPart.MORNING
    },
)

private fun weekdayOf(name: String?) = weekdays.getValue(name!!.removePrefix("ال"))

/** A date and the weekday named before it; where they do not agree it is none. */
private fun dated(day: String?, month: Int, year: String?, today: LocalDate, named: String?): Meaning? {
    val full = year?.toInt()?.let { if (it < 100) 2000 + it else it }
    val date = dayOf(day!!.toInt(), month, full, today) as Meaning.Day?
    return date?.takeIf { named == null || weekdayOf(named) == it.date.dayOfWeek }
}

private val SOME_DAY = "(?:(?:يوم )?(?:$WEEKDAY(?: $NEXT)?|(?:ال)?غد|غد$AN|" +
    "[0-9]{1,2} (?:من )?$MONTH(?: 20[0-9]{2})?|[0-9]{1,2}[./-][0-9]{1,2}(?:[./-][0-9]{2,4})?)|اليوم)"

internal val arabicRules = PhraseRules(
    rules = listOf(
        Rule(DAY, "(?:هذا )?اليوم") { _, today -> Meaning.Day(today) },
        // "This evening at 8": the time is a match of its own.
        Rule(DAY, "هذا(?= ال(?:مساء|صباح) $AT [0-9])") { _, today -> Meaning.Day(today) },
        // "The national day", "all day", "the end of the day".
        notADate("اليوم ال(?!(?:ساعه|ظهر|عصر|مساء|صبح|صباح|ليل|فجر)(?!\\p{L}))\\p{L}+"),
        notADate(
            "(?:طوال|طول|في|خلال|مدار|نهايه|اخر|بدايه|اول|نصف|منتصف|ذلك|نفس|بقيه|باقي|كل|معظم) اليوم",
        ),
        Rule(DAY, "غد$AN|يوم (?:ال)?غد|(?<=(?:صباح|مساء|ظهر|عصر|فجر|ليل)\\s)(?:ال)?غد") { _, today ->
            Meaning.Day(today.plusDays(1))
        },
        Rule(DAY, "بعد (?:ال)?غد(?:$AN)?") { _, today -> Meaning.Day(today.plusDays(2)) },
        Rule(DAY, "(?:(?:في )?يوم |هذا |هذه )?($WEEKDAY)(?: $NEXT)?") { (_, day), today ->
            nextWeekday(weekdayOf(day), today)
        },
        Rule(DAY, "(?:يوم )?($WEEKDAY) $NEXT_WEEK") { (_, day), today ->
            val monday = today.minusDays(today.dayOfWeek.ordinal.toLong()).plusWeeks(1)
            Meaning.Day(monday.plusDays(weekdayOf(day).ordinal.toLong()))
        },
        // Before another word it may be "after the month of Ramadan" or "after a day of work".
        Rule(DAY, "بعد $ONE(?: واحد[ه]?)?$FROM_NOW(?! (?!الساعه )[\\p{L}\\p{N}])") { (_, unit), today ->
            inPeriods(1, frequencyOf(unit), today)
        },
        Rule(DAY, "بعد $TWO$FROM_NOW(?! (?:من|عمل|ونصف) )") { (_, unit), today ->
            inPeriods(2, frequencyOf(unit), today)
        },
        Rule(DAY, "بعد $COUNT $MANY$FROM_NOW(?! (?:من|عمل|ونصف))") { (_, count, unit), today ->
            inPeriods(countOf(count!!), frequencyOf(unit), today)
        },
        Rule(DAY, "$BEFORE_DATE([0-9]{1,2})([./-])([0-9]{1,2})\\3([0-9]{4}|[0-9]{2})") { it, today ->
            if (it[3] == "-" && it[5]!!.length == 2) null
            else dated(it[2], it[4]!!.toInt(), it[5], today, it[1])
        },
        // Without a year the last point is needed: 24.12 can be a version or an amount.
        Rule(DAY, "$BEFORE_DATE([0-9]{1,2})\\.([0-9]{1,2})\\.") { (_, named, day, month), today ->
            dated(day, month!!.toInt(), null, today, named)
        },
        Rule(DAY, "(?:في )?(?:يوم|بتاريخ|تاريخ)(?: ($WEEKDAY))? ([0-9]{1,2})[./-]([0-9]{1,2})") { (_, named, day, month), today ->
            dated(day, month!!.toInt(), null, today, named)
        },
        Rule(DAY, "$BEFORE_DATE([0-9]{1,2}) (?:من )?$MONTH(?: (20[0-9]{2}))?") { (_, named, day, month, year), today ->
            dated(day, months.indexOfFirst { Regex(it).matches(month!!) } + 1, year, today, named)
        },
        Rule(TIME, "$AT $HOUR(?: $PART)?(?! ?[ap]m)") { (_, hour, minute, part), _ -> timeWith(hour, minute, part) },
        Rule(TIME, "$AT $HOUR ?$HALF") { (_, hour, minute, part), _ -> timeWith(hour, minute, part) },
        Rule(TIME, "$HOUR $PART") { (_, hour, minute, part), _ -> timeWith(hour, minute, part) },
        // English knows this, but no Arabic digits.
        Rule(TIME, "([0-9]{1,2}):([0-9]{2})") { (_, hour, minute), _ -> timeOf(hour, minute) },
        // Without minutes "6 م" is six metres.
        Rule(TIME, "([0-9]{1,2}):([0-9]{2}) ?$HALF") { (_, hour, minute, part), _ -> timeWith(hour, minute, part) },
        Rule(TIME, "(?:$PART|الليله) $AT $HOUR") { (_, part, hour, minute), _ ->
            timeWith(hour, minute, part ?: "ليل")
        },
        // Half past, quarter to.
        notADate("$AT $HOUR (?:و ?(?:ال)?(?:نصف|ربع|ثلث)|و ?[0-9]+|الا (?:ال)?(?:ربع|ثلث)\\p{L}*)(?:$AN)?(?: $PART)?"),
        notADate("(?:$AT )?$HOUR(?: ?[-–—] ?| (?:الي|حتي|لغايه|او) | [ول] ?)(?:الساعه )?$HOUR(?: $PART)?"),
        // Around sunset or the evening prayer it is no morning; and lengths of time.
        notADate("(?:$AT )?(?:0?[1-9]|1[01])[:.][0-9]{2} (?:بعد )?(?:ال)?(?:مغرب|عشاء?)"),
        notADate("[0-9]{1,2}:[0-9]{2} (?:ساعه|ساعات|دقيقه|دقائق)"),
        notADate("(?:قبل|بعد|حتي|من|منذ|لغايه|الي|بين) (?:$AT $HOUR|[0-9]{1,2}:[0-9]{2})(?: $PART| ?$HALF)?"),
        Rule(REPEAT, "(?:مره (?:واحده )?)?يومي$AN") { _, _ -> repeating(Frequency.DAILY) },
        Rule(REPEAT, "اسبوعي$AN") { _, _ -> repeating(Frequency.WEEKLY) },
        Rule(REPEAT, "شهري$AN") { _, _ -> repeating(Frequency.MONTHLY) },
        Rule(REPEAT, "سنوي$AN") { _, _ -> repeating(Frequency.YEARLY) },
        Rule(REPEAT, "(?:من |مره (?:واحده )?)?كل $ONE") { (_, unit), _ -> repeating(frequencyOf(unit)) },
        Rule(REPEAT, "كل $TWO") { (_, unit), _ -> repeating(frequencyOf(unit), 2) },
        Rule(REPEAT, "كل $COUNT $MANY") { (_, count, unit), _ -> repeating(frequencyOf(unit), countOf(count!!)) },
        Rule(REPEAT, "كل (يوم )?((?:ال)?$NAME(?:$AND(?:يوم )?(?:ال)?$NAME)*)") { (_, day, days), _ ->
            // "كل أحد" is "everyone".
            if (day == null && days == "احد") null else onWeekdays(days!!, weekdays)
        },
        Rule(REPEAT, "(?:(?:في|كل) )?ايام ($WEEKDAY(?:$AND$WEEKDAY)*)") { (_, days), _ ->
            onWeekdays(days!!, weekdays)
        },
        // "Every evening at 8": the time is a match of its own.
        Rule(REPEAT, "كل(?= (?:صباح|مساء|ليله) $AT [0-9])") { _, _ -> repeating(Frequency.DAILY) },
        // "Happy new year", working days, the end of every month.
        notADate("كل (?:عام|سنه) و ?\\p{L}+"),
        notADate("(?:نهايه|اخر|بدايه|اول|منتصف) كل $ONE"),
        notADate("كل $ONE (?:عمل|رمضان)"),
        notADate("(?:مرتين|مرات) (?:يومي$AN|اسبوعي$AN|شهري$AN|سنوي$AN|كل (?:$ONE|$TWO))"),
        notADate("(?:كل يوم|يومي$AN) (?:ما ?عدا|عدا|الا|باستثناء) (?:يوم )?$WEEKDAY(?:$AND(?:يوم )?$WEEKDAY)*"),
        // Two days name none; the second may be attached to its "and".
        notADate("(?:يومي? )?$WEEKDAY(?:(?:$AND| )(?:يوم )?$WEEKDAY)+"),
        notADate("(?:يوم )?$WEEKDAY لل$NAME"),
        notADate("(?:اليوم|غد$AN) و ?(?:غد$AN|بعد غد(?:$AN)?)"),
        notADate("(?:قبل|بعد(?! (?:ال)?غد)|منذ|حتي|من|الي|لغايه) $SOME_DAY"),
        // "Tomorrow evening": the part of the day stands first.
        notADate("(?<![0-9]\\s)(?:صباح|فجر|ظهر|عصر|مساء|ليله|عشيه) $SOME_DAY(?: $AT $HOUR(?: $PART)?)?"),
        notADate("(?:سوق|صلاه|لصلاه|خطبه|سوره|دعاء) (?:يوم )?$WEEKDAY"),
        notADate(
            "(?:يوم )?$WEEKDAY (?:الماضي|الفائت|السابق|المنصرم|الاخير|الاول|التالي|الثاني|السوداء|البيضاء|العظيم)[هي]?",
        ),
        notADate("(?:يوم )?$WEEKDAY (?:(?:ما )?بعد القادمه?|اللي (?:فات|راح)ت?)"),
        // Places named after a day.
        notADate(
            "(?:مدينه|كوبري|شارع|جسر|ميدان|طريق|محور|حي|جامعه|مستشفي|نادي|ثوره|حرب) [0-9]{1,2} $MONTH",
        ),
    ),
    daytimes = "(?:(?:في|قبل|بعد) |ب)?(?:ال)?(?:صباح|صبح|فجر|ضحي|ظهر|عصر|مسا|ليل)[\\p{L}\u064b]*|" +
        "بعد (?:المغرب|العشاء)",
    until = "الي|حتي|لغايه|و|او|ل",
    spelling = spellingOf("أإآٱ" to 'ا', "ة" to 'ه', "ى" to 'ي'),
)
