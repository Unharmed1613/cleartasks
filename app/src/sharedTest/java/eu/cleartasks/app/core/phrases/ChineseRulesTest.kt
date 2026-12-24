package eu.cleartasks.app.core.phrases

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.LocalDate
import java.time.LocalTime

class ChineseRulesTest {
    private val chinese = PhraseTester("zh", "开会")

    /** Chinese writes without spaces, and the date mostly comes first. */
    private fun check(typed: String, title: String, date: String, time: String? = null, repeat: PhraseRepeat? = null) {
        val phrase = findDatePhrase(typed, "zh", now)
        assertNotNull(typed, phrase)
        assertEquals(typed, LocalDate.parse(date), phrase!!.date)
        assertEquals(typed, time?.let(LocalTime::parse), phrase.time)
        assertEquals(typed, repeat, phrase.repeat)
        assertEquals(typed, title, phrase.titleWithout(typed))
    }

    @Test
    fun betweenOtherWords() {
        check("明天下午6点开会", "开会", "2026-12-24", "18:00")
        check("明天下午6點開會", "開會", "2026-12-24", "18:00")
        check("明天18:30开会", "开会", "2026-12-24", "18:30")
        check("明天18：30开会", "开会", "2026-12-24", "18:30")
        check("12月24日18点开会", "开会", "2026-12-24", "18:00")
        check("和妈妈明天吃饭", "和妈妈吃饭", "2026-12-24")
        check("周五下午3点半看牙医", "看牙医", "2026-12-25", "15:30")
        check("周三三点半开会", "开会", "2026-12-30", "03:30")
        check("明天，买牛奶", "买牛奶", "2026-12-24")
        check("后天交房租", "交房租", "2026-12-25")
        check("開會後天下午三點", "開會", "2026-12-25", "15:00")
        check("2026-12-24开会", "开会", "2026-12-24")
        check("每周三一起吃饭", "一起吃饭", "2026-12-23", repeat = weekly(WEDNESDAY))
        check("今天前往机场", "前往机场", "2026-12-23")
        check("明天早点起床", "早点起床", "2026-12-24")
        check("明天晚饭吃火锅", "晚饭吃火锅", "2026-12-24")
        check("周一家长会", "家长会", "2026-12-28")
        check("今天周三开会", "开会", "2026-12-23")
        check("周一起床跑步", "起床跑步", "2026-12-28")
        check("每周日语课", "日语课", "2026-12-23", repeat = weekly(WEDNESDAY))
        check("每周三日语课", "日语课", "2026-12-23", repeat = weekly(WEDNESDAY))
    }

    @Test
    fun notOutOfALongerNumber() {
        chinese.check("12月24日18点", "2026-12-24", "18:00")
        chinese.checkNone(
            "开会118:305", "开会118:30", "开会18:305", "开会2.18:30", "开会18:30:15", "开会118点", "开会3.18点",
            "开会112026-12-24", "开会2026-12-245", "付1113天后",
        )
    }

    @Test
    fun daysNextToToday() {
        chinese.check("今天", "2026-12-23")
        chinese.check("今日", "2026-12-23")
        chinese.check("明天", "2026-12-24")
        chinese.check("明日", "2026-12-24")
        chinese.check("后天", "2026-12-25")
        chinese.check("後天", "2026-12-25")
        chinese.check("大后天", "2026-12-26")
        chinese.check("明天（周四）", "2026-12-24")
    }

    @Test
    fun weekdays() {
        for (text in listOf("周五", "週五", "星期五", "礼拜五", "禮拜五", "这周五", "這週五", "本周五", "这个星期五")) {
            chinese.check(text, "2026-12-25")
        }
        chinese.check("周三", "2026-12-30")
        chinese.check("周一", "2026-12-28")
        for (text in listOf("周日", "週日", "星期日", "星期天", "禮拜天")) chinese.check(text, "2026-12-27")
    }

    @Test
    fun nextIsInTheNextCalendarWeek() {
        for (text in listOf("下周五", "下週五", "下星期五", "下个星期五", "下個禮拜五")) chinese.check(text, "2027-01-01")
        chinese.check("下周一", "2026-12-28")
        chinese.check("下周日", "2027-01-03")
        chinese.check("下下周一", "2027-01-04")
    }

    @Test
    fun distancesFromToday() {
        for (text in listOf("3天后", "3天後", "三天后", "三天之后", "3天以后")) chinese.check(text, "2026-12-26")
        chinese.check("十三天后", "2027-01-05")
        chinese.check("113天后", "2027-04-15")
        chinese.check("两周后", "2027-01-06")
        chinese.check("兩週後", "2027-01-06")
        chinese.check("2个星期后", "2027-01-06")
        chinese.check("一周后", "2026-12-30")
        chinese.check("一个月后", "2027-01-23")
        chinese.check("3個月後", "2027-03-23")
        chinese.check("一年后", "2027-12-23")
        chinese.check("两年后", "2028-12-23")
    }

    @Test
    fun writtenDates() {
        for (text in listOf(
            "12月24日", "12月24号", "12月24號", "十二月二十四日", "2026年12月24日", "今年12月24日", "12月24日周四",
            "12月24日（星期四）", "１２月２４日", "2026-12-24", "2026/12/24", "2026.12.24", "12/24（四）", "12/24週四",
            "於12/24",
        )) chinese.check(text, "2026-12-24")
        chinese.check("1月1日", "2027-01-01")
        chinese.check("五月一号", "2027-05-01")
        chinese.check("12月22日", "2027-12-22")
        chinese.check("明年12月30日", "2027-12-30")
        chinese.check("2月29日", "2028-02-29")
    }

    @Test
    fun timesOfDay() {
        for (text in listOf(
            "18:30", "18点30分", "18點30分", "18点30", "18点半", "十八点半", "18时30分", "下午6点半", "下午六點半",
            "下午6:30", "晚上6点30分", "傍晚六点半",
        )) chinese.check(text, "2026-12-23", "18:30")
        chinese.check("6点半", "2026-12-24", "06:30")
        chinese.check("18点", "2026-12-23", "18:00")
        chinese.check("明天二十点", "2026-12-24", "20:00")
        chinese.check("明天8点一刻", "2026-12-24", "08:15")
        chinese.check("明天六点五分", "2026-12-24", "06:05")
        chinese.check("明天六点零五", "2026-12-24", "06:05")
    }

    @Test
    fun fullHoursNeedAPartOfTheDay() {
        chinese.check("下午3点", "2026-12-23", "15:00")
        chinese.check("下午3点钟", "2026-12-23", "15:00")
        chinese.check("明天早上八点", "2026-12-24", "08:00")
        chinese.check("明天上午10点", "2026-12-24", "10:00")
        chinese.check("明天中午12点", "2026-12-24", "12:00")
        chinese.check("明天中午1点", "2026-12-24", "13:00")
        chinese.check("明天凌晨2点", "2026-12-24", "02:00")
        chinese.check("晚上十点", "2026-12-23", "22:00")
        chinese.check("今晚8点", "2026-12-23", "20:00")
        chinese.check("明晚8点", "2026-12-24", "20:00")
        chinese.check("明早8點", "2026-12-24", "08:00")
        chinese.check("周五晚8点", "2026-12-25", "20:00")
        chinese.checkNone("开会6点", "开会六点", "开会12点", "开会晚上12点", "开会下周三点")
    }

    @Test
    fun recurrences() {
        for (text in listOf("每天", "每日", "每天一次")) chinese.check(text, "2026-12-23", repeat = daily())
        for (text in listOf("每周", "每週", "每星期", "每个星期", "每個禮拜", "每周一次", "一周一次")) {
            chinese.check(text, "2026-12-23", repeat = weekly(WEDNESDAY))
        }
        for (text in listOf("每月", "每个月", "每個月", "每月一次")) chinese.check(text, "2026-12-23", repeat = monthly())
        chinese.check("每年", "2026-12-23", repeat = yearly())
        chinese.check("每年12月24日", "2026-12-24", repeat = yearly())
        chinese.check("每天早上8点", "2026-12-24", "08:00", daily())
        chinese.check("每晚8点", "2026-12-23", "20:00", daily())
    }

    @Test
    fun recurrencesOnWeekdays() {
        for (text in listOf("每周一", "每週一", "每个星期一", "每個禮拜一", "每逢周一")) {
            chinese.check(text, "2026-12-28", repeat = weekly(MONDAY))
        }
        for (text in listOf("每周一和周五", "每周一、周五", "每週一、五", "每周一五")) {
            chinese.check(text, "2026-12-25", repeat = weekly(MONDAY, FRIDAY))
        }
        chinese.check("每周二、四、六", "2026-12-24", repeat = weekly(TUESDAY, THURSDAY, SATURDAY))
        chinese.check("每周六日", "2026-12-26", repeat = weekly(SATURDAY, SUNDAY))
        chinese.check("每周三下午3点", "2026-12-23", "15:00", weekly(WEDNESDAY))
    }

    @Test
    fun recurrencesWithAnInterval() {
        for (text in listOf("每2周", "每两周", "每兩週", "每两个星期", "每两周一次", "两周一次")) {
            chinese.check(text, "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
        }
        chinese.check("每3天", "2026-12-23", repeat = daily(3))
        chinese.check("每三個月", "2026-12-23", repeat = monthly(3))
        chinese.check("每两年", "2026-12-23", repeat = yearly(2))
    }

    @Test
    fun wordsInsideOtherWordsStay() = chinese.checkNone(
        "明天",
        "准备今天的会议", "准备明天下午3点的会议", "整理每天的账单", "写每周五的报告",
        "说明天气情况", "整理证明天数", "小明天天迟到", "通知小明晚8点到", "今后天天跑步", "研究后天性免疫", "拍雨后天晴",
        "看今日头条", "玩明日方舟", "如今天气冷",
        "本周日程安排", "下周日程", "写周日记", "看下周天气", "小周一起吃饭", "买周六福项链", "这周三十人聚餐",
        "早一点睡", "早点睡", "晚两点出门", "有一点累",
        "下一个周五聚会", "最后一个周五聚会", "第二周五节课", "隔周五打扫", "上周五的照片", "每个工作日打卡",
        "买十二月刊", "饭后天冷",
    )

    @Test
    fun frequenciesThatAreNotUnderstoodStay() = chinese.checkNone(
        "跑步每周三次", "跑步每週3次", "读书每周一本", "上每周三节课", "每周末跑步", "每隔两天浇水", "每月5号交房租",
        "每月15號下午3點交房租", "每个月底对账", "每年春节回家", "每年5月体检", "每个月第一个周五聚会", "跑步每月两次",
    )

    @Test
    fun partsOfTheDayAloneStay() = chinese.checkNone(
        "明天早上开会", "明天上午开会", "明天中午开会", "明天下午开会", "明天晚上开会", "明晚开会", "今晚开会", "后天傍晚跑步",
        "周五晚上看电影", "下周五下午开会", "明天夜裡出發", "早上好", "每晚刷牙",
    )

    @Test
    fun spansStay() = chinese.checkNone(
        "下午3点到5点开会", "14:00-16:00开会", "14:00至16:00开会", "14点到16点开会", "14到16点开会", "13点和15点之间打电话",
        "周一到周五上班", "周一至周五上班", "周一到五上班", "每周一到周五早上8点上班", "周六、周日休息",
        "12月24日到26日放假", "12月24日-1月2日放假", "12月24-26日放假", "明天或后天打电话", "明天和后天休息", "两三天后去",
        "3到5天后取货", "三到五天后取货", "周五前交报告", "明天之前交报告",
    )

    @Test
    fun otherNumbersAndDaysStay() = chinese.checkNone(
        "买1/2斤糖", "完成12/24", "测试24.12版本", "比分3:2", "画16:9", "跑十三点五公里", "提18点建议", "18点30人聚餐",
        "开会2月31日", "开会2025年12月24日", "开会去年12月24日", "开会12月24日周五", "开会25点", "开会25:00", "开会100周一次",
        "农历12月24日祭灶", "十二月後出發", "第3天后复查", "几天后复查", "三天内完成", "满18时间到",
        "昨天下午3点的照片", "昨晚8点拍照", "周末下午3点看电影", "下周下午3点开会", "24号下午3点开会", "差五分18点出发", "18点左右到",
        "3小时后关火", "半年后复查",
    )

    @Test
    fun titlesAsTyped() {
        check("明天交房租3500", "交房租3500", "2026-12-24")
        check("下週三下午兩點看醫生", "看醫生", "2026-12-30", "14:00")
        check("下午三点十五分开会", "开会", "2026-12-23", "15:15")
        check("下周三下午两点四十五分面试", "面试", "2026-12-30", "14:45")
        check("晚上七點四十出發", "出發", "2026-12-23", "19:40")
        check("凌晨2點起來看球", "起來看球", "2026-12-24", "02:00")
        check("晚上8点到家", "到家", "2026-12-23", "20:00")
        check("三天後面試", "面試", "2026-12-26")
        check("三天后面试", "面试", "2026-12-26")
        check("明天晚飯吃火鍋", "晚飯吃火鍋", "2026-12-24")
        check("周三部门会议", "部门会议", "2026-12-30")
        check("週三門診", "門診", "2026-12-30")
        check("周一同学聚会", "同学聚会", "2026-12-28")
        check("下周一定期体检", "定期体检", "2026-12-28")
        check("買菜後天", "買菜", "2026-12-25")
        for (text in listOf("下周周五", "下周的周五", "下週星期五")) check("${text}开会", "开会", "2027-01-01")
        check("6月1日儿童节下午2点表演", "儿童节表演", "2027-06-01", "14:00")
        check("民國116年1月5日繳費", "繳費", "2027-01-05")
        check("117年1月5日繳費", "繳費", "2028-01-05")
        check("每周五周六加班", "加班", "2026-12-25", repeat = weekly(FRIDAY, SATURDAY))
        check("每周周一开会", "开会", "2026-12-28", repeat = weekly(MONDAY))
        check("每周一、三、五下午3点游泳", "游泳", "2026-12-23", "15:00", weekly(MONDAY, WEDNESDAY, FRIDAY))
        check("每周一、周三、周五下午3点游泳", "游泳", "2026-12-23", "15:00", weekly(MONDAY, WEDNESDAY, FRIDAY))
        check("每週二和週四下午5點游泳", "游泳", "2026-12-24", "17:00", weekly(TUESDAY, THURSDAY))
        check("每周五周六下午3点打球", "打球", "2026-12-25", "15:00", weekly(FRIDAY, SATURDAY))
    }

    @Test
    fun titlesAsTypedWithoutADate() = chinese.checkNone(
        "下周一定去", "下周一共五个会", "下周一家人聚餐", "下周三门考试", "下周三件事", "下周一起吃饭", "这周一直加班",
        "上周周五开会", "上周的周五开会", "周五周六加班", "周五周六下午3点加班", "明后天去", "一天后悔", "黑色星期五购物",
        "上午9点30分钟会议", "下午两点半小时会议", "早上8点半价咖啡", "每周5开会", "端午節下午3點包粽子", "國慶節晚上7點聚餐",
        "跨年夜晚上10点", "国庆后天津游", "坐12月25號線", "今日事今日毕", "民国114年1月5日缴费", "一周三次健身",
        "三天打鱼两天晒网", "五点钟方向", "下午3点多开会", "三天后面的楼",
    )
}
