package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency.DAILY
import eu.cleartasks.app.core.Frequency.MONTHLY
import eu.cleartasks.app.core.Frequency.WEEKLY
import eu.cleartasks.app.core.Frequency.YEARLY
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.RecurrenceEnd
import eu.cleartasks.app.core.toRRule
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForeignRRuleTest {
    /** A Thursday. */
    private val due = LocalDate.parse("2026-12-31")

    private val berlin = ZoneId.of("Europe/Berlin")

    private fun read(rrule: String, time: String? = null) =
        foreignRecurrence(rrule, Due(due, time?.let(LocalTime::parse)), berlin)

    private fun check(rrule: String, expected: Recurrence) = assertEquals(rrule, expected, read(rrule))

    @Test
    fun `rules that cleartasks has too`() {
        check("FREQ=DAILY", Recurrence(DAILY))
        check("FREQ=DAILY;INTERVAL=3", Recurrence(DAILY, 3))
        check("FREQ=WEEKLY", Recurrence(WEEKLY, weekdays = setOf(THURSDAY)))
        check("FREQ=WEEKLY;BYDAY=MO,TH", Recurrence(WEEKLY, weekdays = setOf(MONDAY, THURSDAY)))
        check("freq=weekly;byday=mo", Recurrence(WEEKLY, weekdays = setOf(MONDAY)))
        check("FREQ=WEEKLY;WKST=SU;BYDAY=MO,SU", Recurrence(WEEKLY, weekdays = setOf(MONDAY, SUNDAY)))
        check("FREQ=WEEKLY;INTERVAL=2;WKST=SU", Recurrence(WEEKLY, 2, setOf(THURSDAY)))
        for (day in listOf("", ";BYMONTHDAY=31", ";BYMONTHDAY=-1")) {
            check("FREQ=MONTHLY$day", Recurrence(MONTHLY, monthDay = 31))
        }
        check("FREQ=MONTHLY;BYMONTHDAY=15", Recurrence(MONTHLY, monthDay = 15))
        check("FREQ=YEARLY", Recurrence(YEARLY, monthDay = 31, month = 12))
        check("FREQ=YEARLY;BYMONTH=12;BYMONTHDAY=31", Recurrence(YEARLY, monthDay = 31, month = 12))
        check("FREQ=YEARLY;BYMONTH=12", Recurrence(YEARLY, monthDay = 31, month = 12))
    }

    @Test
    fun `everything cleartasks writes`() {
        val own = listOf(
            Recurrence(DAILY, 99),
            Recurrence(WEEKLY, 2, setOf(MONDAY, SUNDAY)),
            Recurrence(YEARLY, 4, monthDay = 29, month = 2),
        ) + (1..31).map { Recurrence(MONTHLY, monthDay = it) }
        for (rule in own) check(rule.toRRule(), rule)
    }

    @Test
    fun `rules that it does not have`() {
        for (rrule in listOf(
            "FREQ=MONTHLY;BYDAY=2TU",
            "FREQ=DAILY;COUNT=0",
            "FREQ=DAILY;COUNT=1000",
            "FREQ=DAILY;COUNT=5;UNTIL=20270101",
            "FREQ=DAILY;UNTIL=bald",
            "FREQ=DAILY;UNTIL=20270101T00",
            "FREQ=HOURLY",
            "FREQ=DAILY;INTERVAL=100",
            "FREQ=DAILY;INTERVAL=0",
            "FREQ=MONTHLY;BYMONTHDAY=1,15",
            "FREQ=MONTHLY;BYMONTHDAY=-2",
            "FREQ=MONTHLY;BYMONTHDAY=32",
            "FREQ=DAILY;BYDAY=MO",
            "FREQ=WEEKLY;BYDAY=1MO",
            "FREQ=MONTHLY;BYMONTHDAY=1,2,3;BYSETPOS=-1",
            "FREQ=MONTHLY;BYMONTHDAY=28,29,30;BYSETPOS=1",
            "FREQ=MONTHLY;BYMONTHDAY=28,29,30",
            "FREQ=YEARLY;BYMONTHDAY=31",
            "FREQ=YEARLY;BYMONTH=1,7",
            "FREQ=YEARLY;BYMONTH=13",
            "FREQ=DAILY;X-OTHER=1",
            "FREQ=DAILY;FREQ=WEEKLY",
            "FREQ=WEEKLY;INTERVAL=2;WKST=SU;BYDAY=MO,SU",
            "INTERVAL=2",
            "Unsinn",
            "",
        )) assertNull(rrule, read(rrule))
    }

    @Test
    fun `how a rule ends`() {
        fun end(part: String, time: String? = null) = read("FREQ=DAILY;$part", time)!!.end
        fun until(date: String) = RecurrenceEnd.OnDate(LocalDate.parse(date))
        assertEquals(until("2027-03-31"), end("UNTIL=20270331"))
        assertEquals(until("2027-03-31"), end("UNTIL=20270331", "18:00"))
        assertEquals(until("2027-03-31"), end("UNTIL=20270331T215959Z"))
        // In Berlin it is the next day already.
        assertEquals(until("2027-04-01"), end("UNTIL=20270331T221500Z"))
        assertEquals(until("2027-03-31"), end("UNTIL=20270331T180000", "18:00"))
        // It ends before the task would be due on that day.
        assertEquals(until("2027-03-30"), end("UNTIL=20270331T175959", "18:00"))
        assertEquals(until("2027-03-30"), end("UNTIL=20270331T155959Z", "18:00"))
        assertEquals(RecurrenceEnd.AfterCount(10), end("COUNT=10"))
        assertEquals(RecurrenceEnd.AfterCount(999), end("COUNT=999"))
    }

    @Test
    fun `an end comes back as it was written`() {
        for (time in listOf(null, "18:00")) for (end in listOf(RecurrenceEnd.OnDate(due.plusDays(9)), RecurrenceEnd.AfterCount(3))) {
            val rule = Recurrence(DAILY, 2, end = end)
            assertEquals(rule, read(rule.toRRule(time?.let(LocalTime::parse)), time))
        }
    }
}
