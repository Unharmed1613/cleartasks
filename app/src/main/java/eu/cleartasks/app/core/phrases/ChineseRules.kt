package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.phrases.Kind.DAY
import eu.cleartasks.app.core.phrases.Kind.REPEAT
import eu.cleartasks.app.core.phrases.Kind.TIME
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Traditional characters, in the same order as the simplified ones that the patterns are written in. */
private const val TRADITIONAL =
    "週後兩禮個號點時鐘鍾過農曆歷陰舊與於這飛訴條張題頁項塊場節種頓說證發聲聰聖報記數萬氣賦頭裡裏樣書語" +
        "雙單慶誌幾續備宮臺闡註圓樓當現隨區積議體經傷評贊讚間裝開課會國誕飯線還盡門診試談簽畢來"
private const val SIMPLIFIED =
    "周后两礼个号点时钟钟过农历历阴旧与于这飞诉条张题页项块场节种顿说证发声聪圣报记数万气赋头里里样书语" +
        "双单庆志几续备宫台阐注圆楼当现随区积议体经伤评赞赞间装开课会国诞饭线还尽门诊试谈签毕来"
private val signs = arrayOf("：" to ':', "（" to '(', "）" to ')', "／" to '/', "．" to '.', "～" to '~', "－" to '-')

private const val DIGITS = "一二两三四五六七八九"
private const val NUMERALS = "零〇${DIGITS}十"

/** A Chinese number up to 99 that is not cut out of a longer one, nor out of "周三". */
private const val HAN_NUMBER =
    "(?:(?<![${NUMERALS}百千万第几数周期拜0-9.])|(?<=[周期拜][一二三四五六]))(?:[二三四五六七八九]?十[$DIGITS]?|[$DIGITS])"
private const val NUMBER = "(?:(?<!第)[0-9]{1,3}|$HAN_NUMBER)"

private fun number(text: String): Int {
    if (text[0].isDigit()) return text.toInt()
    fun digit(char: Char) = if (char == '两') 2 else "零一二三四五六七八九".indexOf(char).coerceAtLeast(0)
    val ten = text.indexOf('十')
    if (ten < 0) return digit(text.last())
    return (if (ten == 0) 1 else digit(text[0])) * 10 + if (ten < text.lastIndex) digit(text.last()) else 0
}

/** [pattern] without its groups, as a part of another. */
private fun plain(pattern: String) = "(?:" + pattern.replace(Regex("(?<!\\\\)\\((?!\\?)"), "(?:") + ")"

private const val PART = "(凌晨|清晨|早晨|早上|一大?早|上午|中午|午后|下午|傍晚|晚上|晚间|夜里|夜晚|深夜|半夜|" +
    "(?<![提最尽趁迟])[早晚])"
private const val MINUTES = "[0-5][0-9]|零[$DIGITS]|[二三四五]?十[$DIGITS]?"
/** What follows a number that is no minutes, as in "18点30人". */
private const val COUNTED = "[人位个名元块份只张件度%十]"
private const val CLOCK = "(?:$PART ?)?((?<!第)[0-9]{1,2}|$HAN_NUMBER|(?<![${NUMERALS}0-9])零) ?(?:点|时(?![代间候段期装差区]))" +
    "(?:(半(?!小时|[个价斤糖])|[一三]刻)|($MINUTES)(?![分$NUMERALS]|$COUNTED)|([0-5]?[0-9]|$MINUTES|[$DIGITS])分(?!钟)|[钟整]|" +
    "(?![${NUMERALS}0-9几多半过差积意建体经伤评赞]))"
private const val DIGITAL = "(?:$PART ?)?([0-9]{1,2}):([0-5][0-9])"
private const val ANY_HOUR = "(?:[0-9]{1,2}|[${DIGITS}十]{1,3}) ?[点时:]"
private val ANY_TIME = "(?:${plain(CLOCK)}|${plain(DIGITAL)})"

private fun timeWith(part: String?, hour: Int, minute: String?): Meaning? = when (part) {
    null -> hourOf("$hour", minute, null)
    "凌晨" -> if (hour in 0..5) timeOf("$hour", minute) else null
    // "早一点" is a little earlier.
    "清晨", "早晨", "早上", "一早", "一大早", "早" ->
        if (hour in 4..11) timeOf("$hour", minute) else null
    "上午" -> hourOf("$hour", minute, DayPart.MORNING)
    "中午" -> hourOf("$hour", minute, DayPart.NOON)
    "午后", "下午" -> hourOf("$hour", minute, DayPart.AFTERNOON)
    else -> hourOf("$hour", minute, DayPart.EVENING)
}

private val weekdays = "一二三四五六日".toList().zip(DayOfWeek.entries) { char, day -> "$char" to day }.toMap() +
    ("天" to DayOfWeek.SUNDAY)
private const val WEEK = "(?:周|星期|礼拜)"

/**
 * What must not follow the number of a weekday: "每周三次", "两周一起" and "下周一定" are weeks, "下周三点"
 * is open. Another number may only be the hour.
 */
private const val AFTER_NUMBER = "(?![次个节回场遍篇本顿斤趟题页项份块元杯瓶包人种些集件位点时分天样般切旦福]|小时|" +
    "日(?![语文本])|部(?![门长队])|门(?![诊店口票禁])|(?<=一)(?:定(?![期时])|[共律]|家人|同(?![学事]))|" +
    "起(?![床飞])|直(?!播)|(?!一[起直定样同块家下])[$NUMERALS]+(?![${NUMERALS}点时]))"
private const val AFTER_SUNDAY = "(?:(?<=日)(?![记报程常期用志历本语文]|天(?!气))|" +
    "(?<=天)(?![气数子津]|天(?!气)))"
private const val WEEKDAY = "(?:[一二三四五六]$AFTER_NUMBER|[日天]$AFTER_SUNDAY)"
private const val ANY_DAY = "[一二三四五六日天]"

private const val TODAY = "(?<![如至当古现])今(?:天|日(?![头说份]))"
/** Not in "说明天气" or in "小明天天迟到". */
private const val TOMORROW = "(?<![声说证发透光聪文黎表阐申注])明(?:天(?!气|天(?!气))|日(?![方之香]))"
/** Not in "今后天天" or in "后天性". */
private const val AFTER_TOMORROW = "(?<![今明以之然最前先日雨午饭随背身幕皇太大])后天(?![气性赋晴津悔]|天(?!气))"
private const val ON_WEEKDAY = "(?:(这个?|本)|(下下个?|(?<![楼以当下])下个?)|" +
    "(?<![上下这本每逢隔单双个第小老四圆${NUMERALS}几半0-9])(?<!周|星期|礼拜|[周期拜]的))" +
    "(?:$WEEK ?的? ?(?=$WEEK))?$WEEK ?($WEEKDAY)"
private const val PERIOD = "($NUMBER) ?(天|周|个?星期|个?礼拜|个月|年)"
private const val LATER = "$PERIOD(?:之|以)?后(?![来备台续宫悔]|面(?![试谈签]))"
/** A year of three digits is one of Taiwan, "115年" is 2026. */
private const val IN_WORDS = "(?:([今明后去]|(?:民国 ?)?[0-9]{3,4})年 ?)?($NUMBER)月 ?($NUMBER)[日号](?![线楼])" +
    "(?: ?\\(?$WEEK($WEEKDAY)\\)?)?"
private const val YEAR_FIRST =
    "([0-9]{4})(?:-([0-9]{1,2})-|/([0-9]{1,2})/|\\.([0-9]{1,2})\\.)([0-9]{1,2})"
/** Without a year only a weekday or a word before it tells it from a fraction. */
private const val WITH_SLASH = "([0-9]{1,2})/([0-9]{1,2}) ?(?:\\($WEEK?($ANY_DAY)\\)|$WEEK($WEEKDAY))"
private const val AFTER_WORD = "于 ?([0-9]{1,2})/([0-9]{1,2})"

private val days = listOf(
    TODAY, TOMORROW, AFTER_TOMORROW, "大后天", ON_WEEKDAY, LATER, IN_WORDS, YEAR_FIRST, WITH_SLASH, AFTER_WORD,
)
private val A_DAY = days.joinToString("|", "(?:", ")") { plain(it) }

/** These make a day or time an attribute, a limit or a guess. */
private const val SUFFIX = " ?(?:的|左右|(?:之|以)?前(?![往去台端])|(?:之|以)后|后(?![勤台院续备面天])|起(?![床飞草诉来身]))"

/** Not a later one of the days after "every", which are understood. */
private const val FIRST_DAY =
    "(?<![每逢]|每个)(?<!$WEEK$ANY_DAY[\\s\\u00a0]?[、,，和及与跟]?[\\s\\u00a0]?)"

private const val EVERY_WEEKDAY =
    "(?:每个?|每?逢)(?:$WEEK ?)?$WEEK ?($ANY_DAY(?:(?: ?[、,，] ?)?$ANY_DAY|(?: ?[、,，和及与跟]? ?)$WEEK ?$ANY_DAY)*" +
        "(?:(?<=[一二三四五六])$AFTER_NUMBER|$AFTER_SUNDAY))"

private fun frequency(unit: String) = when (unit.last()) {
    '天', '日' -> Frequency.DAILY
    '月' -> Frequency.MONTHLY
    '年' -> Frequency.YEARLY
    else -> Frequency.WEEKLY
}

/** A date beside a weekday that it does not fall on is none. */
private fun dateOn(weekday: String?, day: Int, month: Int, year: Int?, today: LocalDate): Meaning? {
    val date = dayOf(day, month, year, today) as Meaning.Day?
    return date?.takeIf { weekday == null || it.date.dayOfWeek == weekdays[weekday] }
}

private fun dayBeside(weekday: String?, date: LocalDate) =
    if (weekday == null || date.dayOfWeek == weekdays[weekday]) Meaning.Day(date) else null

/** Something that is no date, and with it the time that would else be one for today. */
private fun notADay(pattern: String) = notADate("(?:$pattern)(?: ?$ANY_TIME)?")

internal val chineseRules = PhraseRules(
    rules = listOf(
        Rule(DAY, "$TODAY(?: ?\\(?$WEEK($WEEKDAY)\\)?)?") { (_, weekday), today -> dayBeside(weekday, today) },
        Rule(DAY, "$TOMORROW(?: ?\\(?$WEEK($WEEKDAY)\\)?)?") { (_, weekday), today ->
            dayBeside(weekday, today.plusDays(1))
        },
        Rule(DAY, "$AFTER_TOMORROW(?: ?\\(?$WEEK($WEEKDAY)\\)?)?") { (_, weekday), today ->
            dayBeside(weekday, today.plusDays(2))
        },
        Rule(DAY, "大后天") { _, today -> Meaning.Day(today.plusDays(3)) },
        // "明晚8点" holds a day and a time. After another character it may be a name: "小明晚8点到".
        Rule(DAY, "(?<![\\u4e00-\\u9fff])([今明])(?=[早晚]上? ?$ANY_HOUR)") { (_, day), today ->
            Meaning.Day(if (day == "明") today.plusDays(1) else today)
        },
        notADate("(?:(?<=[\\u4e00-\\u9fff])[今明]|[昨前当那])$ANY_TIME"),
        Rule(DAY, ON_WEEKDAY) { (_, thisWeek, laterWeek, name), today ->
            val day = weekdays.getValue(name!!)
            val inThisWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).with(day)
            when {
                thisWeek != null -> inThisWeek.takeIf { it >= today }?.let(Meaning::Day)
                laterWeek != null -> Meaning.Day(inThisWeek.plusWeeks(if (laterWeek.startsWith("下下")) 2 else 1))
                else -> nextWeekday(day, today)
            }
        },
        Rule(DAY, LATER) { (_, count, unit), today -> inPeriods(number(count!!), frequency(unit!!), today) },
        Rule(DAY, IN_WORDS) { (_, year, month, day, weekday), today ->
            val full = when (year) {
                null -> null
                "今" -> today.year
                "明" -> today.year + 1
                "后" -> today.year + 2
                "去" -> today.year - 1
                else -> year.filter(Char::isDigit).toInt().let { if (it < 1000) 1911 + it else it }
            }
            dateOn(weekday, number(day!!), number(month!!), full, today)
        },
        Rule(DAY, YEAR_FIRST) { groups, today ->
            val month = groups.subList(2, 5).firstNotNullOf { it }
            dayOf(groups[5]!!.toInt(), month.toInt(), groups[1]!!.toInt(), today)
        },
        Rule(DAY, WITH_SLASH) { (_, month, day, inBrackets, weekday), today ->
            dateOn(inBrackets ?: weekday, day!!.toInt(), month!!.toInt(), null, today)
        },
        Rule(DAY, AFTER_WORD) { (_, month, day), today -> dayOf(day!!.toInt(), month!!.toInt(), null, today) },

        Rule(TIME, CLOCK) { groups, _ ->
            val minute = when (groups[3]) {
                "半" -> "30"
                "一刻" -> "15"
                "三刻" -> "45"
                else -> (groups[4] ?: groups[5])?.let { "${number(it)}" }
            }
            timeWith(groups[1], number(groups[2]!!), minute)
        },
        Rule(TIME, DIGITAL) { (_, part, hour, minute), _ -> timeWith(part, hour!!.toInt(), minute) },

        Rule(REPEAT, "每(?:一?天|日)(?:一次(?!性))?") { _, _ -> repeating(Frequency.DAILY) },
        // "每晚8点", as above.
        Rule(REPEAT, "每(?=[早晚]上? ?$ANY_HOUR)") { _, _ -> repeating(Frequency.DAILY) },
        Rule(REPEAT, "每个?(周|星期|礼拜|月)(?![末期几刊])(?:一次(?!性))?") { (_, unit), _ -> repeating(frequency(unit!!)) },
        Rule(REPEAT, "每年(?:一次(?!性))?") { _, _ -> repeating(Frequency.YEARLY) },
        Rule(REPEAT, "每 ?$PERIOD(?:一次(?!性))?") { (_, count, unit), _ ->
            repeating(frequency(unit!!), number(count!!))
        },
        Rule(REPEAT, "${PERIOD}一次(?!性)") { (_, count, unit), _ -> repeating(frequency(unit!!), number(count!!)) },
        Rule(REPEAT, EVERY_WEEKDAY) { (_, names), _ -> onWeekdays(names!!, weekdays) },

        notADate("$A_DAY$SUFFIX"),
        notADate("$ANY_TIME$SUFFIX"),
        notADate("$A_DAY ?$ANY_TIME$SUFFIX"),
        notADate("(?:每(?:天|日|个?(?:周|星期|礼拜|月)|年)|${plain(EVERY_WEEKDAY)})(?: ?$ANY_TIME)?的"),
        notADay("$FIRST_DAY$A_DAY ?(?:[、/]|和|与|跟|及|或者?|还是) ?$A_DAY|今天明天|明天后天"),
        notADate("$ANY_TIME ?(?:[、/]|和|与|跟|及|或者?|还是) ?$ANY_TIME"),
        notADay("$A_DAY ?[到至] ?(?:下|月底|年底|周末|元旦|春节|国庆)"),
        // Several days without "every".
        notADay("$FIRST_DAY(?:这个?|本|下个?)?$WEEK$ANY_DAY(?: ?[、,，] ?$ANY_DAY(?![${NUMERALS}点时]))+"),
        notADay("(?:每个?|这个?|本|下个?)?$WEEK$ANY_DAY ?(?:[到至]|[-–—~]) ?$WEEK?$ANY_DAY"),
        notADay("$FIRST_DAY(?:这个?|本|下个?)?$WEEK$ANY_DAY(?: ?$WEEK$ANY_DAY)+|今?明后天"),
        // The second day of these spans has no month: "12月24日到26日".
        notADay("${plain(IN_WORDS)} ?(?:[到至和与及、]|[-–—~]) ?(?:$NUMBER ?月)? ?$NUMBER ?[日号]?"),
        notADate("$HAN_NUMBER ?(?:[到至]|[-–—~]) ?[${DIGITS}十]{1,3} ?(?:天|周|个?星期|个?礼拜|个月|年)(?:之|以)?后"),
        notADay("(?:农历|阴历|旧历)(?:[0-9]{4}年)?${plain(IN_WORDS)}"),
        notADay("(?:(?:上上?个?|隔|单|双|个|第)(?:$WEEK ?的? ?)?|黑色)$WEEK$ANY_DAY"),
        // "每周5" is a Friday or a number of times.
        notADate("每个?$WEEK ?[1-7](?![0-9])(?: ?$ANY_TIME)?"),
        notADate("今日事 ?[,，]? ?今日毕"),
        notADay("每?隔 ?${plain(PERIOD)}(?:一次)?"),
        notADay("每个?(?:周|星期|礼拜)末"),
        notADay("每$WEEK ?(?!一次)[${NUMERALS}0-9]+ ?(?:[次个节回场遍篇本顿斤趟题页项份块元杯瓶包人种些集天张条件章歌书]|小时)"),
        // "每月5号" is not every month from today on.
        notADay("每个?月 ?(?:(?!一次)$NUMBER[日号次]?|[底初末中月]|第|最后)"),
        notADay("每年 ?(?:$NUMBER(?:次|月(?! ?$NUMBER[日号]))|(?!一次)(?:春|夏|秋|冬|年|生日|圣诞|国庆|中秋|端午|清明|元旦|暑假|寒假))"),
        // Days that are not understood, before a time that would else be for today.
        notADate(
            "(?:昨[天日]|前天|周末|[上下]下?个?(?:周|星期|礼拜|月)|[月年][底初末]|" +
                // A holiday beside its date is no other day.
                "(?:节|元旦|除夕|中秋|端午|国庆|圣诞|平安夜|跨年夜?)(?<![日号天][\\u4e00-\\u9fff]{1,4})|生日|当天|次日|第二天|隔天|那天|(?<=[声说证发])明[天日]|" +
                "(?<![0-9${NUMERALS}]月)$NUMBER[日号]) ?$ANY_TIME",
        ),
        notADate("差 ?$NUMBER ?(?:分钟?|刻钟?) ?$ANY_TIME"),
    ),
    // Not in "明天早点起床" or "明天晚饭".
    daytimes = "上午|中午|下午(?!茶)|午后|傍晚|晚上|晚间|夜里|夜晚|深夜|半夜|凌晨|清晨|早晨|早上|一大?早|白天|" +
        "早(?![点些饭餐操茶教市]|一点)|晚(?![点些会饭餐]|一点)",
    until = "到|至|~",
    spelling = spellingOf(*TRADITIONAL.zip(SIMPLIFIED) { old, new -> "$old" to new }.toTypedArray(), *signs),
    spaced = false,
)
