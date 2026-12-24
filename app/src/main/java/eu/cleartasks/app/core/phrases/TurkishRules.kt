package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek
import java.time.LocalDate

// Everything here is written as [spellingOf] below leaves it. The cedilla of "ş" stays, since "şalı"
// is a shawl and "salı" Tuesday; the names that have one stand here twice.
private val weekdays = mapOf(
    "pazartesi" to DayOfWeek.MONDAY, "sali" to DayOfWeek.TUESDAY,
    "carşamba" to DayOfWeek.WEDNESDAY, "carsamba" to DayOfWeek.WEDNESDAY,
    "perşembe" to DayOfWeek.THURSDAY, "persembe" to DayOfWeek.THURSDAY,
    "cuma" to DayOfWeek.FRIDAY, "cumartesi" to DayOfWeek.SATURDAY, "pazar" to DayOfWeek.SUNDAY,
)
private val WEEKDAY = weekdays.keys.joinToString("|", "(?:", ")")

/** "Pazar" alone may be the market. */
private val CLEAR_WEEKDAY = (weekdays.keys - "pazar").joinToString("|", "(?:", ")")
private const val NEXT = "(?:gelecek|onumuzdeki|bu)"
private const val NEXT_WEEK = "(?:haftaya|(?:gelecek|onumuzdeki) hafta)"

private val months = listOf(
    "ocak", "subat", "mart", "nisan", "mayis", "haziran",
    "temmuz", "agustos", "eylul", "ekim", "kasim", "aralik",
)
private val MONTH = months.joinToString("|", "(", ")").replace("subat", "[sş]ubat")

/** "In" or "at", with an apostrophe, a space or neither: 18:00'de, 18:00 de, Aralık'ta. */
private const val AT = " ?['’]?[dt][ae]"

/** From, until, after: written apart from the day or time, which then is none. */
private const val BOUND = " ?['’]?(?:[dt][ae]n|y?[ae]) (?:kadar|sonra|once|beri|itibaren|dogru)"
private val BEFORE_DATE = "(?:($WEEKDAY),? )?"
private val AFTER_DATE = "(?:$AT| tarihinde| gunu)?(?:,? ($WEEKDAY)(?: gunu)?)?"

private const val HOUR = "([0-9]{1,2})(?:[:.]([0-9]{2}))?"
private const val PART =
    "(sabahi?|ogleden once|ogleden sonra|ogle(?:n|yin)?|ikindi|ak[sş]am(?:i|ustu)?|gece(?:si)?)"
/** An hour that the rules below read as a time, not "every evening 10 pages". */
private const val PART_TIME = "$PART (?:saat )?[0-9]{1,2}(?:[:.][0-9]{2}|(?![0-9:.])(?! ?[-–—])" +
    "(?!['’]?(?:[dt][ae]n|y?[ae]))(?! (?![dt][ae](?!\\p{L}))\\p{L}))"
private const val ABOUT = "(?: gibi| civari(?:nda)?| sularinda)?"

/** A number that counts something else than minutes or hours comes with a word right after it. */
private const val NO_WORD = "(?! \\p{L})"

private val numbers = listOf(
    "bir", "iki", "uc", "dort", "be[sş]", "alti", "yedi", "sekiz", "dokuz", "on", "on bir", "on iki",
)
private const val DIGIT = "(?:bir|iki|uc|dort|be[sş]|alti|yedi|sekiz|dokuz|on|yirmi|otuz|kirk|elli|yuz)"
private const val COUNT = "([0-9]+|(?:$DIGIT ){0,2}$DIGIT)"
private const val UNIT = "(gun|hafta|ay|yil)"
private val frequencies = mapOf(
    "gun" to Frequency.DAILY, "hafta" to Frequency.WEEKLY,
    "ay" to Frequency.MONTHLY, "yil" to Frequency.YEARLY,
)

/** Numbers beyond [numbers], and two that stand for "two or three", are none. */
private fun countOf(text: String): Int? =
    if (text.first().isDigit()) text.toCount()
    else (numbers.indexOfFirst { Regex(it).matches(text.lower().replace(Regex("[\\s\\u00a0]+"), " ")) } + 1)
        .takeIf { it > 0 }

private fun partOf(text: String?): DayPart? = text?.lower()?.let {
    when {
        it.startsWith("sabah") || it.endsWith("once") -> DayPart.MORNING
        it.endsWith("sonra") || it == "ikindi" -> DayPart.AFTERNOON
        it.startsWith("ogle") -> DayPart.NOON
        it.startsWith("ak") -> DayPart.EVENING
        else -> DayPart.NIGHT
    }
}

private fun monthNumber(name: String?) = months.indexOf(name!!.lower().replace('ş', 's')) + 1

/** A date and the weekdays named beside it; where they do not agree it is none. */
private fun dated(day: String?, month: Int, year: String?, today: LocalDate, vararg named: String?): Meaning? {
    val full = year?.toInt()?.let { if (it < 100) 2000 + it else it }
    val date = dayOf(day!!.toInt(), month, full, today) as Meaning.Day?
    return date?.takeIf { named.all { name -> name == null || weekdays[name.lower()] == it.date.dayOfWeek } }
}

private val SOME_DAY = "(?:bu ?gun|yarin|obur ?gun|(?:$NEXT )?$WEEKDAY(?: gunu| gunleri)?|" +
    "[0-9]{1,2} $MONTH(?: 20[0-9]{2})?|[0-9]{1,2}[./-][0-9]{1,2}[./-][0-9]{2,4})"

internal val turkishRules = PhraseRules(
    rules = listOf(
        Rule(DAY, "bu ?gun") { _, today -> Meaning.Day(today) },
        // "Tonight at 8": the time is a match of its own.
        Rule(DAY, "bu(?= $PART )") { _, today -> Meaning.Day(today) },
        Rule(DAY, "yarin") { _, today -> Meaning.Day(today.plusDays(1)) },
        Rule(DAY, "(?:yarin degil )?(?:obur|obursu) ?gun|yarindan sonraki gun") { _, today ->
            Meaning.Day(today.plusDays(2))
        },
        Rule(DAY, "(?:$NEXT )?($CLEAR_WEEKDAY)(?: gunu)?") { (_, day), today ->
            nextWeekday(weekdays.getValue(day!!.lower()), today)
        },
        Rule(DAY, "$NEXT pazar(?: gunu)?|pazar gunu|pazar(?= (?:saat [0-9]|[0-9]{1,2}:[0-9]{2}|$PART ))") { _, today ->
            nextWeekday(DayOfWeek.SUNDAY, today)
        },
        Rule(DAY, "$NEXT_WEEK ($WEEKDAY)(?: gunu)?") { (_, day), today ->
            val monday = today.minusDays(today.dayOfWeek.ordinal.toLong()).plusWeeks(1)
            Meaning.Day(monday.plusDays(weekdays.getValue(day!!.lower()).ordinal.toLong()))
        },
        Rule(DAY, "haftaya bu ?gun") { _, today -> Meaning.Day(today.plusWeeks(1)) },
        Rule(DAY, "$COUNT $UNIT sonra") { (_, count, unit), today ->
            countOf(count!!)?.let { inPeriods(it, frequencies.getValue(unit!!.lower()), today) }
        },
        // "Three days after the exam."
        notADate("\\p{L}*[dt][ae]n $COUNT $UNIT sonra"),
        Rule(DAY, "$BEFORE_DATE([0-9]{1,2})([./-])([0-9]{1,2})\\3([0-9]{4}|[0-9]{2})$AFTER_DATE") { it, today ->
            if (it[3] == "-" && it[5]!!.length == 2) null
            else dated(it[2], it[4]!!.toInt(), it[5], today, it[1], it[6])
        },
        // Without a year the last point is needed: 24.12 can be a version or an amount.
        Rule(DAY, "$BEFORE_DATE([0-9]{1,2})\\.([0-9]{1,2})\\.$AFTER_DATE") { it, today ->
            dated(it[2], it[3]!!.toInt(), null, today, it[1], it[4])
        },
        Rule(DAY, "([0-9]{1,2})[./-]([0-9]{1,2}) (?:tarihinde|gunu)") { (_, day, month), today ->
            dated(day, month!!.toInt(), null, today)
        },
        Rule(DAY, "$BEFORE_DATE([0-9]{1,2}) $MONTH(?: (20[0-9]{2}))?$AFTER_DATE") { it, today ->
            dated(it[2], monthNumber(it[3]), it[4], today, it[1], it[5])
        },
        Rule(TIME, "saat $HOUR(?:$AT)?$ABOUT(?! ?[ap]m)") { (_, hour, minute), _ -> hourOf(hour, minute, null) },
        Rule(TIME, "([0-9]{1,2}):([0-9]{2})(?:$AT)?$ABOUT") { (_, hour, minute), _ -> timeOf(hour, minute) },
        Rule(TIME, "(?:saat )?$PART (?:saat )?$HOUR$AT$ABOUT") { (_, part, hour, minute), _ ->
            hourOf(hour, minute, partOf(part))
        },
        Rule(TIME, "$PART saat $HOUR$ABOUT") { (_, part, hour, minute), _ -> hourOf(hour, minute, partOf(part)) },
        Rule(TIME, "$PART ([0-9]{1,2})[:.]([0-9]{2})$ABOUT") { (_, part, hour, minute), _ ->
            hourOf(hour, minute, partOf(part))
        },
        Rule(TIME, "$PART ([0-9]{1,2})$NO_WORD") { (_, part, hour), _ -> hourOf(hour, null, partOf(part)) },
        // Half past, durations and amounts.
        notADate("(?:$PART )?(?:saat )?[0-9]{1,2} bucu(?:k|g)\\p{L}*"),
        notADate("(?:[0-9]+|$DIGIT|yarim|kac) saat [0-9]+"),
        notADate("saat [0-9]{1,2} (?:dakika|dk|ki[sş]i)\\p{L}*"),
        notADate("[0-9]{1,2}:[0-9]{2} (?:saat|dakika|dk)\\p{L}*"),
        notADate("(?:$PART )?(?:saat )?$HOUR ?(?:tl|lira|kurus|euro|dolar|kg|kilo|km|litre|lt)\\p{L}*"),
        // "8:30 akşam" is rather 20:30.
        notADate("(?:saat )?(?:0?[1-9]|1[01])[:.][0-9]{2} (?:ogleden sonra|ikindi|ak[sş]am|gece)\\p{L}*"),
        notADate("(?:saat )?$HOUR$BOUND"),
        notADate("$PART (?:saat )?[0-9]{1,2}[:.][0-9]{2}$BOUND"),
        notADate("$SOME_DAY$BOUND"),
        // "Until Friday": the ending is at the word for day.
        notADate("(?:$NEXT )?(?:$WEEKDAY|[0-9]{1,2} $MONTH) gun(?:un|leri)\\p{L}+"),
        notADate("[0-9]+ $COUNT $UNIT sonra"),
        // The weekend; and Cuma is a name too.
        notADate("(?:her )?$WEEKDAY(?: $WEEKDAY)+(?: gunu| gunleri)?"),
        notADate("cuma (?:abi|bey|usta|hoca|amca|dayi|dede)\\p{L}*"),
        notADate("(?:saat )?$HOUR ?(?:[-–—]|ile|ila|ve|veya|ya da) ?(?:saat )?$HOUR(?:$AT| arasi\\p{L}*)?"),
        // "Çöpü at 18:00": here "at" is no English word but "throw".
        notADate("at [0-9]{1,2}(?::[0-9]{2}(?: ?[ap]m)?| ?[ap]m)"),
        Rule(REPEAT, "her ?gun|gunluk olarak") { _, _ -> repeating(Frequency.DAILY) },
        Rule(REPEAT, "her hafta|haftalik olarak") { _, _ -> repeating(Frequency.WEEKLY) },
        Rule(REPEAT, "her ay|aylik olarak") { _, _ -> repeating(Frequency.MONTHLY) },
        Rule(REPEAT, "her yil|her sene|yillik olarak") { _, _ -> repeating(Frequency.YEARLY) },
        Rule(REPEAT, "gun a[sş]iri") { _, _ -> repeating(Frequency.DAILY, 2) },
        // "Her iki gün" is "both days".
        Rule(REPEAT, "her ([0-9]+) $UNIT") { (_, count, unit), _ ->
            repeating(frequencies.getValue(unit!!.lower()), count.toCount())
        },
        Rule(REPEAT, "(?:her )?$COUNT ${UNIT}[dt]a bir(?: (?:kez|kere|defa))?|(?:her )?$COUNT gunde bir(?: (?:kez|kere|defa))?") { it, _ ->
            countOf(it[1] ?: it[3]!!)?.let { count ->
                repeating(frequencies.getValue(it[2]?.lower() ?: "gun"), count)
            }
        },
        // Not "günde bir": that is how many a day.
        Rule(REPEAT, "(hafta|ay|yil)da bir(?: (?:kez|kere|defa))?(?! (?:gun|saat|$DIGIT)(?!\\p{L}))") { (_, unit), _ ->
            repeating(frequencies.getValue(unit!!.lower()))
        },
        Rule(REPEAT, "her ($WEEKDAY(?:(?: ?, ?| ve )$WEEKDAY)*)(?: gunu)?") { (_, days), _ ->
            onWeekdays(days!!, weekdays)
        },
        Rule(REPEAT, "(?:her )?($WEEKDAY(?:(?: ?, ?| ve )$WEEKDAY)*) gunleri") { (_, days), _ ->
            onWeekdays(days!!, weekdays)
        },
        // "Every evening at 8": the time is a match of its own.
        Rule(REPEAT, "her(?= $PART_TIME)") { _, _ -> repeating(Frequency.DAILY) },
        notADate("her $UNIT (?:sonu|ici|ba[sş]i|ortasi)\\p{L}*"),
        notADate("hafta (?:ici|sonu) her ?gun"),
        notADate("bu ?gun yarin"),
        notADate(
            "$SOME_DAY (?:icin|oncesi\\p{L}*|sonrasi\\p{L}*|itibar\\p{L}*|gunku|tarih(?:li|i|ine|inden|ini|inin)|" +
                "haric|di[sş]inda)(?: her ?gun)?",
        ),
        notADate(
            "(?:gecen(?: hafta)?|onceki|sonraki|ertesi|ilk|ikinci|ucuncu|dorduncu|son|bu hafta|kara|efsane|muhte[sş]em) " +
                "$WEEKDAY(?: gunu)?",
        ),
        // Friday prayers and weekday markets.
        notADate("cuma (?:namaz|hutbe|sela)\\p{L}*"),
        notADate("$WEEKDAY pazari\\p{L}*"),
        notADate("(?:her |bu )?pazar (?:yeri|arabasi|cantasi|ali[sş]veri[sş]i|tezgahi)\\p{L}*"),
        // Places named after a day.
        notADate(
            "[0-9]{1,2} $MONTH (?:(?:mahalle|cadde|sokak|sokag|bulvar|kopru|stad|universite|meydan|[sş]ehitler|lises|" +
                "okulu|ilkokul|ortaokul|hastanes|parki)\\p{L}*|mah|cad|cd|sok|sk)",
        ),
    ),
    daytimes = "(?:sabah|ogle|ikindi|ak[sş]am|gece)\\p{L}*",
    until = "ile|ila|ve|veya|ya da",
    spelling = spellingOf("ıİIî" to 'i', "ğ" to 'g', "üû" to 'u', "ö" to 'o', "ç" to 'c', "â" to 'a'),
)
