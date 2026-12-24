package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek
import java.time.LocalDate

/** "Minggu" is Sunday and a week, so it is not in [WEEKDAY]. */
private val weekdays = mapOf(
    "senin" to DayOfWeek.MONDAY, "selasa" to DayOfWeek.TUESDAY, "rabu" to DayOfWeek.WEDNESDAY,
    "kamis" to DayOfWeek.THURSDAY, "jumat" to DayOfWeek.FRIDAY, "jum'at" to DayOfWeek.FRIDAY,
    "jum’at" to DayOfWeek.FRIDAY, "sabtu" to DayOfWeek.SATURDAY, "ahad" to DayOfWeek.SUNDAY,
    "minggu" to DayOfWeek.SUNDAY,
)
private val WEEKDAY = (weekdays.keys - "minggu").joinToString("|", "(?:", ")")
private val ANY_WEEKDAY = "(?:hari )?(?:$WEEKDAY|minggu)"

/** Not a later one of the days after "setiap", which are understood; "setiap minggu" is not. */
private val FIRST_DAY = "(?:(?<!tiap[\\s\\u00a0])|(?=minggu))(?<!hari[\\s\\u00a0])" +
    "(?<!(?:$WEEKDAY|minggu)(?:[\\s\\u00a0]?,[\\s\\u00a0]?|[\\s\\u00a0])(?:(?:dan|&)[\\s\\u00a0])?)"

private val months = mapOf(
    "januari" to 1, "februari" to 2, "pebruari" to 2, "maret" to 3, "april" to 4, "mei" to 5, "juni" to 6,
    "juli" to 7, "agustus" to 8, "september" to 9, "oktober" to 10, "november" to 11, "nopember" to 11,
    "desember" to 12,
)
private val MONTH = months.keys.joinToString("|", "(", ")")
private val A_MONTH = months.keys.joinToString("|", "(?:", ")")

private const val UNIT = "(hari|minggu|bulan|tahun)"
private const val A_UNIT = "(?:hari|minggu|bulan|tahun)"
private val frequencies = mapOf(
    "hari" to Frequency.DAILY, "minggu" to Frequency.WEEKLY,
    "bulan" to Frequency.MONTHLY, "tahun" to Frequency.YEARLY,
)

private val counts =
    listOf("satu", "dua", "tiga", "empat", "lima", "enam", "tujuh", "delapan", "sembilan", "sepuluh")
private val COUNT_WORD = counts.joinToString("|", "(?:", ")")
/** "3 hari", "dua minggu" or "sebulan", in two groups; the last one has no count. */
private val PERIOD = "(?:(\\d+|$COUNT_WORD) |se)$UNIT"
private val A_PERIOD = "(?:(?:\\d+|$COUNT_WORD) |se)$A_UNIT"

private const val EACH = "(?:setiap|tiap)"
private const val PART = "(pagi|subuh|dini hari|siang|sore|petang|malam)"
private const val A_PART = "(?:pagi|subuh|dini hari|siang|sore|petang|malam)"
private const val AT = "(?:jam|pukul|pkl\\.?|pk\\.?)"
private const val ZONE = "(?:wib|wita|wit)"
private const val HOUR = "\\d{1,2}(?:[.:]\\d\\d)?(?: $A_PART)?(?: $ZONE)?"
private const val UNTIL = "sampai(?: dengan)?|hingga|s/d|s\\.d\\.?|sd|ke"
private const val ON_DATE = "(?:tanggal|tgl\\.?)"
private const val NTH = "(?:pertama|kedua|ketiga|keempat|kelima|terakhir)"

/** The part of the day may stand before the hour, but in "makan malam jam 7" it is a part of the meal. */
private val PART_BEFORE = "(?:nanti $PART |(?<!makan[\\s\\u00a0])$PART (?:ini|nanti) |" +
    "(?<=(?:besok|esok|lusa|ini|depan|minggu|[0-9]|$WEEKDAY|$A_MONTH)[\\s\\u00a0])$PART )"

private val DATE_START = "(?:pada )?(?:(?<!tiap[\\s\\u00a0])(?:hari )?($WEEKDAY|minggu)(?:, ?| ))?(?:$ON_DATE )?"
private const val NUMERIC_DATE = "\\d{1,2}/\\d{1,2}(?:/\\d{2,4})?"

private fun count(text: String?): Int =
    text?.let { counts.indexOf(it.lower()) + 1 }?.takeIf { it > 0 } ?: text.toCount()

private fun partOf(name: String): DayPart = when (name.lower()) {
    "siang" -> DayPart.NOON
    "sore" -> DayPart.AFTERNOON
    "petang", "malam" -> DayPart.EVENING
    else -> DayPart.MORNING
}

/** A date beside a weekday that it does not fall on is none. */
private fun dateOn(weekday: String?, day: String?, month: Int, year: String?, today: LocalDate): Meaning? {
    val full = year?.toInt()?.let { if (it < 100) 2000 + it else it }
    val date = dayOf(day!!.toInt(), month, full, today) as Meaning.Day?
    return date?.takeIf { weekday == null || it.date.dayOfWeek == weekdays[weekday.lower()] }
}

/** Something that is no date, and with it the time that would else be one for today. */
private fun notADay(pattern: String) = notADate("(?:$pattern)(?:,? $AT $HOUR)?")

internal val indonesianRules = PhraseRules(
    rules = listOf(
        Rule(DAY, "hari ini") { _, today -> Meaning.Day(today) },
        Rule(DAY, "(?:hari )?besok|esok") { _, today -> Meaning.Day(today.plusDays(1)) },
        Rule(DAY, "lusa") { _, today -> Meaning.Day(today.plusDays(2)) },
        Rule(
            DAY,
            "(?:pada )?(?:besok )?(?:(?:hari )?($WEEKDAY)|hari (minggu))(?: (?:depan|ini|nanti|besok|mendatang))?",
        ) { (_, day, sunday), today ->
            nextWeekday(weekdays.getValue((day ?: sunday)!!.lower()), today)
        },
        Rule(DAY, "dalam $PERIOD|(?:dalam )?$PERIOD lagi") { groups, today ->
            val (count, unit) = if (groups[2] != null) groups.drop(1) else groups.drop(3)
            inPeriods(count(count), frequencies.getValue(unit!!.lower()), today)
        },
        Rule(DAY, "$DATE_START(\\d{1,2})/(\\d{1,2})/(\\d{4}|\\d\\d)") { (_, weekday, day, month, year), today ->
            dateOn(weekday, day, month!!.toInt(), year, today)
        },
        // With a short year these are as often versions or codes.
        Rule(DAY, "$DATE_START(\\d{1,2})-(\\d{1,2})-(\\d{4})") { (_, weekday, day, month, year), today ->
            dateOn(weekday, day, month!!.toInt(), year, today)
        },
        Rule(DAY, "$DATE_START(\\d{1,2})\\.(\\d{1,2})\\.(\\d{4})") { (_, weekday, day, month, year), today ->
            dateOn(weekday, day, month!!.toInt(), year, today)
        },
        // Not with a hyphen: "tanggal 1-2" is a span of days.
        Rule(DAY, "(?:pada )?$ON_DATE (\\d{1,2})[/.](\\d{1,2})(?! $A_MONTH)") { (_, day, month), today ->
            dayOf(day!!.toInt(), month!!.toInt(), null, today)
        },
        Rule(DAY, "$DATE_START(\\d{1,2}) $MONTH(?: (20\\d\\d))?") { (_, weekday, day, month, year), today ->
            dateOn(weekday, day, months.getValue(month!!.lower()), year, today)
        },
        Rule(TIME, "(?:$PART_BEFORE|nanti )?$AT (\\d{1,2})(?:[.:](\\d\\d))?(?: $PART(?: ini| nanti)?)?(?: $ZONE)?") { groups, _ ->
            val part = (groups.subList(1, 4) + groups[6]).firstNotNullOfOrNull { it }
            hourOf(groups[4], groups[5], part?.let(::partOf))
        },
        Rule(TIME, "(\\d{1,2})[.:](\\d\\d)(?: $PART(?: $ZONE)?| $ZONE)") { (_, hour, minute, part), _ ->
            hourOf(hour, minute, part?.let(::partOf))
        },
        Rule(REPEAT, "$EACH $UNIT(?: sekali)?") { (text, unit), _ ->
            // With a capital it is Sunday.
            if ("Minggu" in text!!) null else repeating(frequencies.getValue(unit!!.lower()))
        },
        Rule(REPEAT, "$EACH (\\d+|$COUNT_WORD) $UNIT(?: sekali)?") { (_, count, unit), _ ->
            repeating(frequencies.getValue(unit!!.lower()), count(count))
        },
        Rule(REPEAT, "(?:$EACH )?$PERIOD sekali") { (_, count, unit), _ ->
            repeating(frequencies.getValue(unit!!.lower()), count(count))
        },
        Rule(REPEAT, "sekali se$UNIT") { (_, unit), _ -> repeating(frequencies.getValue(unit!!.lower())) },
        Rule(
            REPEAT,
            "$EACH ((?:hari (?:$WEEKDAY|minggu)|$WEEKDAY)(?:(?: ?, ?(?:dan )?| dan | & )$ANY_WEEKDAY| $WEEKDAY)*)",
        ) { (_, days), _ -> onWeekdays(days!!, weekdays) },

        // Some day or other, and a Sunday or a week.
        notADay("besok (?:atau )?lusa|besok minggu|hari esok|kemarin lusa"),
        notADay("(?:hari ini|besok|lusa)(?: ?/ ?| atau | dan )(?:besok|lusa|$ANY_WEEKDAY)"),
        // Sunday, or the week before it.
        notADate("(?<!hari[\\s\\u00a0])minggu(?: (?:ini|besok|nanti))?(?: $A_PART)?,? $AT $HOUR"),
        // A street.
        notADate("(?:jl\\.?|jln\\.?|jalan|gang|gg\\.?) \\d{1,2} $A_MONTH"),
        notADay("hari ini,? $ANY_WEEKDAY"),
        // No later than, or from then on.
        notADay(
            "(?:sebelum|sampai|hingga|sejak|setelah|sesudah) " +
                "(?:hari ini|besok|lusa|(?:hari )?$WEEKDAY|hari minggu|(?:$ON_DATE )?\\d{1,2} $A_MONTH(?: 20\\d\\d)?)",
        ),
        // The day comes first, so this is no English date.
        notADate("(?:april|september|november) \\d{1,2}(?= \\p{L})(?! $AT)"),
        // The evening before that day.
        notADay("malam (?:$WEEKDAY|minggu)"),
        // Several days, and "Jumat minggu depan", which is not the first one.
        notADay("$FIRST_DAY$ANY_WEEKDAY(?:(?: ?, ?| dan | atau | & | )$ANY_WEEKDAY)+"),
        notADay("(?:$EACH )?$ANY_WEEKDAY (?:$NTH|(?:yang )?lalu|kemarin|agung|abu|putih|suci|berkah)"),
        notADay("(?:$EACH )?$ANY_WEEKDAY (?:kliwon|legi|pahing|pon|wage)"),
        notADay("(?:s[ho]*[ao]lat|khotbah|khutbah) $WEEKDAY"),
        notADay("$EACH $A_UNIT (?:$NTH|genap|ganjil|ke-?\\d+)"),
        notADay("$EACH hari (?:kerja|sekolah|libur|raya|besar|pasaran|ulang tahun)"),
        notADay("$EACH bulan (?:$A_MONTH|puasa|ramadh?an|purnama)|$EACH tahun (?:baru|ajaran)"),
        notADay("$EACH bulan (?:pada )?$ON_DATE \\d{1,2}|$ON_DATE \\d{1,2} $EACH bulan"),
        notADay("$EACH (?:$ON_DATE )?\\d{1,2} $A_MONTH"),
        notADay("(?:tambah|perpanjang|selama|kali dalam|sekali dalam) $A_PERIOD(?: lagi)?"),
        notADay("dalam sehari"),
        notADay("dalam $A_PERIOD (?:kerja|ini|terakhir|pertama|ke depan|berturut-turut)"),
        // "Dua puluh tiga" and "dua tiga" are more than the last word.
        notADate("(?:puluh|ratus|seratus|$COUNT_WORD) $COUNT_WORD $A_UNIT (?:lagi|sekali)"),
        notADay("\\d{1,2}(?:(?: ?, ?| dan | & | ?/ ?)\\d{1,2})+ $A_MONTH(?: 20\\d\\d)?"),
        notADay("(?:$ON_DATE )?$NUMERIC_DATE(?: ?[-–—] ?| (?:$UNTIL|dan) )(?:$ON_DATE )?$NUMERIC_DATE"),
        notADate(
            "(?:kemarin|tadi|(?:minggu|bulan|tahun) depan|akhir (?:pekan|minggu|bulan|tahun)|$ON_DATE \\d{1,2})" +
                "(?: $A_PART)?,? $AT $HOUR",
        ),
        notADate("(?:$AT )?setengah \\d{1,2}(?: $A_PART)?"),
        notADate("$AT \\d{1,2}(?: $A_PART)? (?:kurang|lewat|lebih)(?: \\d{1,2}| seperempat)?"),
        notADate("$AT $HOUR(?: ?[-–—] ?| (?:$UNTIL|dan|atau) )(?:$AT )?$HOUR"),
        notADate("antara (?:$AT )?$HOUR dan (?:$AT )?$HOUR"),
        // After a number "jam" are hours: "2 jam 15 menit".
        notADate("\\d{1,2} ?jam \\d{1,2}(?: ?(?:menit|mnt))?"),
    ),
    daytimes = "pagi|subuh|dini hari|siang|sore|petang|malam",
    until = UNTIL,
    spelling = spellingOf(),
)
