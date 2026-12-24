package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek
import java.time.LocalDate

// \u093c is the dot below a letter, which many leave out.
private val weekdays = mapOf(
    "सोमवार" to DayOfWeek.MONDAY, "मंगलवार" to DayOfWeek.TUESDAY, "बुधवार" to DayOfWeek.WEDNESDAY,
    "गुरुवार" to DayOfWeek.THURSDAY, "गुरूवार" to DayOfWeek.THURSDAY, "बृहस्पतिवार" to DayOfWeek.THURSDAY,
    "वीरवार" to DayOfWeek.THURSDAY, "शुक्रवार" to DayOfWeek.FRIDAY, "शनिवार" to DayOfWeek.SATURDAY,
    "रविवार" to DayOfWeek.SUNDAY, "इतवार" to DayOfWeek.SUNDAY,
)
private val WEEKDAY = weekdays.keys.joinToString("|", "(?:", ")")
private const val NEXT = "(?:अगले|आगामी|आने वाले|इस)"
private const val WEEK = "(?:हफ\u093c?्ते|सप्ताह)"

private val months = listOf(
    "जनवरी", "फ\u093c?रवरी", "मार्च", "अप्रैल", "मई", "जून",
    "जुलाई", "अगस्त", "सित(?:ं|म्)बर", "अक्(?:टू|तू)बर", "नव(?:ं|म्)बर", "दिस(?:ं|म्)बर",
)
private val MONTH = months.joinToString("|", "(", ")")
private val BEFORE_DATE = "(?:($WEEKDAY),? )?"
private val AFTER_DATE = "(?:,? ($WEEKDAY))?(?: को)?"

private val numbers = listOf(
    "एक", "दो", "तीन", "चार", "पांच", "छह|छः|छे|छ", "सात", "आठ", "नौ", "दस",
)
private val NUMBER = numbers.joinToString("|", "(?:", ")")
private val COUNT = "([0-9]+|(?:$NUMBER ){0,2}$NUMBER)"

private const val UNIT = "(दिनों|दिन|हफ\u093c?्त(?:ा|े|ों)|सप्ताहों|सप्ताह|महीन(?:ा|े|ों)|माह|सालों|साल|वर्षों|वर्ष)"

private const val PART =
    "(?:देर )?(सुबह|सवेरे|तड\u093c?के|भोर|दोपहर बाद|दोपहर|शाम|रात)(?: (?:को|के|में))?"
private const val HOUR = "([0-9]{1,2})(?:[:.]([0-9]{2}))? ?बजे"

/** Of, until, from: what follows makes the day a part of something else. */
private const val BOUND = "(?:का|की|के|तक|से|वाला|वाली|वाले)"

private fun frequencyOf(unit: String?) = when (unit!!.first()) {
    'द' -> Frequency.DAILY
    'ह' -> Frequency.WEEKLY
    'म' -> Frequency.MONTHLY
    'व' -> Frequency.YEARLY
    else -> if (unit.startsWith("सप्ताह")) Frequency.WEEKLY else Frequency.YEARLY
}

/** Two numbers that stand for "two or three" are none. */
private fun countOf(text: String): Int? =
    if (text.first().isDigit()) text.toCount()
    else (numbers.indexOfFirst { Regex(it).matches(text) } + 1).takeIf { it > 0 }

private fun timeWith(hour: String?, minute: String?, part: String?): Meaning? = hourOf(
    hour, minute,
    when {
        part == null -> null
        part == "दोपहर" -> DayPart.NOON
        part.startsWith("दोपहर") -> DayPart.AFTERNOON
        // Four o'clock already belongs to "शाम".
        part == "शाम" -> if (hour!!.toInt() == 4) DayPart.AFTERNOON else DayPart.EVENING
        part == "रात" -> DayPart.NIGHT
        else -> DayPart.MORNING
    },
)

/** A date and the weekdays named beside it; where they do not agree it is none. */
private fun dated(day: String?, month: Int, year: String?, today: LocalDate, vararg named: String?): Meaning? {
    val full = year?.toInt()?.let { if (it < 100) 2000 + it else it }
    val date = dayOf(day!!.toInt(), month, full, today) as Meaning.Day?
    return date?.takeIf { named.all { name -> name == null || weekdays[name] == it.date.dayOfWeek } }
}

private val SOME_DAY = "(?:आज|कल|परसों|(?:$NEXT )?$WEEKDAY|[0-9]{1,2} $MONTH(?: 20[0-9]{2})?|" +
    "[0-9]{1,2}[./-][0-9]{1,2}[./-][0-9]{2,4})"
private const val EVERY_DAY = "(?:(?:हर )?रोज\u093c?|रोज\u093c?ाना|प्रतिदिन|हर दिन)"

internal val hindiRules = PhraseRules(
    rules = listOf(
        Rule(DAY, "आज(?: ही)?") { _, today -> Meaning.Day(today) },
        // Yesterday as well, but a task lies ahead.
        Rule(DAY, "कल(?: ही)?") { _, today -> Meaning.Day(today.plusDays(1)) },
        Rule(DAY, "परसों") { _, today -> Meaning.Day(today.plusDays(2)) },
        Rule(DAY, "(?:$NEXT )?($WEEKDAY)(?: को)?") { (_, day), today ->
            nextWeekday(weekdays.getValue(day!!), today)
        },
        Rule(DAY, "अगले $WEEK(?: के)? ($WEEKDAY)(?: को)?") { (_, day), today ->
            val monday = today.minusDays(today.dayOfWeek.ordinal.toLong()).plusWeeks(1)
            Meaning.Day(monday.plusDays(weekdays.getValue(day!!).ordinal.toLong()))
        },
        // Not "3 दिन में", which is "within 3 days" too.
        Rule(DAY, "$COUNT $UNIT(?: के)? बाद") { (_, count, unit), today ->
            countOf(count!!)?.let { inPeriods(it, frequencyOf(unit), today) }
        },
        // "Three days after the exam", "three and a half months".
        notADate("(?:के|से|की|साढ\u093c?े|सवा|पौने) $COUNT $UNIT(?: के)? बाद"),
        Rule(DAY, "$BEFORE_DATE([0-9]{1,2})([./-])([0-9]{1,2})\\3([0-9]{4}|[0-9]{2})$AFTER_DATE") { it, today ->
            if (it[3] == "-" && it[5]!!.length == 2) null
            else dated(it[2], it[4]!!.toInt(), it[5], today, it[1], it[6])
        },
        // Without a year the last point is needed: 24.12 can be a version or an amount.
        Rule(DAY, "$BEFORE_DATE([0-9]{1,2})\\.([0-9]{1,2})\\.$AFTER_DATE") { it, today ->
            dated(it[2], it[3]!!.toInt(), null, today, it[1], it[4])
        },
        Rule(DAY, "([0-9]{1,2})[./-]([0-9]{1,2}) को") { (_, day, month), today ->
            dated(day, month!!.toInt(), null, today)
        },
        Rule(DAY, "$BEFORE_DATE([0-9]{1,2}) $MONTH(?:,? (20[0-9]{2}))?$AFTER_DATE") { it, today ->
            val month = months.indexOfFirst { name -> Regex(name).matches(it[3]!!) } + 1
            dated(it[2], month, it[4], today, it[1], it[5])
        },
        Rule(TIME, "(?:$PART )?$HOUR(?: पर)?") { (_, part, hour, minute), _ -> timeWith(hour, minute, part) },
        Rule(TIME, "$HOUR $PART(?! [0-9])") { (_, hour, minute, part), _ -> timeWith(hour, minute, part) },
        Rule(TIME, "$PART ([0-9]{1,2}):([0-9]{2})(?: पर)?") { (_, part, hour, minute), _ ->
            timeWith(hour, minute, part)
        },
        Rule(TIME, "([0-9]{1,2}):([0-9]{2}) $PART(?! [0-9])") { (_, hour, minute, part), _ ->
            timeWith(hour, minute, part)
        },
        // English knows this without the last word, but no Hindi digits.
        Rule(TIME, "([0-9]{1,2}):([0-9]{2})(?: पर)?") { (_, hour, minute), _ -> timeOf(hour, minute) },
        // Half past, quarter past, quarter to.
        notADate("(?:$PART )?(?:साढ\u093c?े|सवा|पौने) $HOUR"),
        notADate("(?:$PART )?(?:$HOUR(?: $PART)?|[0-9]{1,2}:[0-9]{2}) $BOUND"),
        notADate("[0-9]{1,2}:[0-9]{2} (?:घंट(?:ा|े|ों)|मिनट)"),
        Rule(REPEAT, EVERY_DAY) { _, _ -> repeating(Frequency.DAILY) },
        Rule(REPEAT, "(दैनिक|साप्ताहिक|मासिक|वार्षिक) रूप से") { (_, word), _ ->
            repeating(
                when (word!!.first()) {
                    'द' -> Frequency.DAILY
                    'स' -> Frequency.WEEKLY
                    'म' -> Frequency.MONTHLY
                    else -> Frequency.YEARLY
                },
            )
        },
        Rule(REPEAT, "(?:हर|प्रत्येक) (?:$COUNT )?$UNIT(?: में(?: एक बार)?| पर| बाद)?") { (_, count, unit), _ ->
            (if (count == null) 1 else countOf(count))?.let { repeating(frequencyOf(unit), it) }
        },
        Rule(REPEAT, "(?:$COUNT )?$UNIT में एक बार") { (_, count, unit), _ ->
            (if (count == null) 1 else countOf(count))?.let { repeating(frequencyOf(unit), it) }
        },
        Rule(REPEAT, "एक दिन छोड\u093c?कर") { _, _ -> repeating(Frequency.DAILY, 2) },
        Rule(REPEAT, "(?:हर|प्रत्येक) ($WEEKDAY(?:(?: ?, ?| और )$WEEKDAY)*)(?: को)?") { (_, days), _ ->
            onWeekdays(days!!, weekdays)
        },
        // "Every evening at 6": the time is a match of its own.
        Rule(REPEAT, "हर(?= $PART [0-9]{1,2}(?::[0-9]{2}(?: ?बजे)?| ?बजे)(?! $BOUND))") { _, _ -> repeating(Frequency.DAILY) },
        notADate("(?:हर|प्रत्येक) $COUNT $UNIT छोड\u093c?कर"),
        notADate("$SOME_DAY(?: को)? (?:$BOUND|छोड\u093c?कर)(?: $EVERY_DAY)?"),
        notADate("(?:$EVERY_DAY|(?:हर|प्रत्येक) (?:(?:$COUNT )?$UNIT|$WEEKDAY(?:(?: ?, ?| और )$WEEKDAY)*)) $BOUND"),
        // Nowadays.
        notADate("आज कल(?: $BOUND)?"),
        notADate("(?:बीता|बीते|गुज\u093c?रा|गुज\u093c?रे|आने वाला|आने वाले) कल"),
        notADate("(?:पिछले(?: $WEEK)?|इस $WEEK|पहला|पहले|दूसरा|दूसरे|तीसरा|तीसरे|चौथा|चौथे|आख\u093c?िरी) $WEEKDAY(?: को)?"),
        // The weekend, "in a day or two", rose water.
        notADate("(?:(?:हर|प्रत्येक) )?$WEEKDAY(?: $WEEKDAY)+(?: को)?"),
        notADate("(?:आज|कल)(?: ?[-–—] ?| या | )(?:कल|परसों)(?: में| $BOUND)?"),
        notADate("रोज\u093c? (?:वाटर|वॉटर|डे|गार्डन|गोल्ड|मिल्क)"),
        // Quarters of Pune.
        notADate("$WEEKDAY (?:पेठ|वाड\u093c?ा|बाज\u093c?ार)"),
    ),
    daytimes = "(?:देर )?(?:सुबह|सवेरे|तड\u093c?के|भोर|दोपहर|शाम|रात)",
    until = "से|और|या|एवं|व|तथा",
    // The letters with a dot below may also be single characters.
    spelling = spellingOf("ँ" to 'ं', "\u095b" to 'ज', "\u095c" to 'ड', "\u095d" to 'ढ', "\u095e" to 'फ'),
)
