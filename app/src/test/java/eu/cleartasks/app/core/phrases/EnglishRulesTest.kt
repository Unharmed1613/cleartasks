package eu.cleartasks.app.core.phrases

import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.WEDNESDAY

class EnglishRulesTest {
    private val english = PhraseTester("en", "Trash")

    @Test
    fun `days next to today`() {
        english.check("today", "2026-12-23")
        english.check("tomorrow", "2026-12-24")
        english.check("day after tomorrow", "2026-12-25")
        english.check("the day after tomorrow", "2026-12-25")
    }

    @Test
    fun `a weekday is the first one after today`() {
        for (text in listOf("Friday", "on Friday", "next Friday")) english.check(text, "2026-12-25")
        english.check("Wednesday", "2026-12-30")
    }

    @Test
    fun `distances from today`() {
        english.check("in 3 days", "2026-12-26")
        english.check("in 2 weeks", "2027-01-06")
        english.check("in a month", "2027-01-23")
        english.check("in a year", "2027-12-23")
    }

    @Test
    fun `written dates`() {
        for (text in listOf(
            "December 24", "24 December", "December 24 2026", "December 24, 2026", "24 December 2026",
            "2026-12-24", "on December 24",
        )) english.check(text, "2026-12-24")
        english.check("December 22", "2027-12-22")
    }

    @Test
    fun `times of day`() {
        for (text in listOf("6 pm", "6pm", "at 6 pm", "6 PM")) english.check(text, "2026-12-23", "18:00")
        english.check("6:30 pm", "2026-12-23", "18:30")
        english.check("18:30", "2026-12-23", "18:30")
        english.check("12 pm", "2026-12-23", "12:00")
        english.check("12 am", "2026-12-24", "00:00")
        english.check("tomorrow 6 pm", "2026-12-24", "18:00")
    }

    @Test
    fun `recurrences with one word`() {
        english.check("daily", "2026-12-23", repeat = daily())
        english.check("every day", "2026-12-23", repeat = daily())
        english.check("weekly", "2026-12-23", repeat = weekly(WEDNESDAY))
        english.check("every week", "2026-12-23", repeat = weekly(WEDNESDAY))
        english.check("monthly", "2026-12-23", repeat = monthly())
        english.check("every month", "2026-12-23", repeat = monthly())
        english.check("yearly", "2026-12-23", repeat = yearly())
        english.check("every year", "2026-12-23", repeat = yearly())
    }

    @Test
    fun `recurrences on weekdays and with an interval`() {
        english.check("every Monday", "2026-12-28", repeat = weekly(MONDAY))
        english.check("every Monday and Thursday", "2026-12-24", repeat = weekly(MONDAY, THURSDAY))
        english.check("every 2 days", "2026-12-23", repeat = daily(2))
        english.check("every 2 weeks", "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
        english.check("every 2 months", "2026-12-23", repeat = monthly(2))
        english.check("every 2 years", "2026-12-23", repeat = yearly(2))
    }

    @Test
    fun `what only looks like a date stays`() = english.checkNone(
        "tomorrow",
        "Trash tomorrow morning",
        "Trash tomorrow afternoon",
        "Trash tomorrow evening",
        "Trash tomorrow night",
        "Trash Friday night",
        "Meeting 10:00-12:00",
        "Meeting 10 to 12 pm",
        "Holiday December 24 to December 26",
        "Monday-round planning",
        "Trash 13 pm",
        "Trash in 1000 days",
        "Trash every 100 days",
        "Trash in 2 hours",
        "May the plan work",
        "Picture 16:9",
        "Trash February 31",
        "Read today's paper",
        "Monday’s report",
        "Meeting between 10 and 12 pm",
    )
}
