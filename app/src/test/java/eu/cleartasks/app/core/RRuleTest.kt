package eu.cleartasks.app.core

import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class RRuleTest {
    private fun assertRRule(text: String, rule: Recurrence) {
        assertEquals(text, rule.toRRule())
        assertEquals(rule, parseRRule(rule.toRRule()))
    }

    @Test
    fun daily() = assertRRule("FREQ=DAILY;INTERVAL=1", Recurrence(Frequency.DAILY))

    @Test
    fun `weekly lists the weekdays from Monday on`() = assertRRule(
        "FREQ=WEEKLY;INTERVAL=2;WKST=MO;BYDAY=MO,TH",
        Recurrence(Frequency.WEEKLY, interval = 2, weekdays = setOf(THURSDAY, MONDAY)),
    )

    @Test
    fun `monthly on a day every month has`() = assertRRule(
        "FREQ=MONTHLY;INTERVAL=1;BYMONTHDAY=15",
        Recurrence(Frequency.MONTHLY, monthDay = 15),
    )

    @Test
    fun `monthly on the 29th`() = assertRRule(
        "FREQ=MONTHLY;INTERVAL=1;BYMONTHDAY=28,29;BYSETPOS=-1",
        Recurrence(Frequency.MONTHLY, monthDay = 29),
    )

    @Test
    fun `monthly on the 31st`() = assertRRule(
        "FREQ=MONTHLY;INTERVAL=1;BYMONTHDAY=28,29,30,31;BYSETPOS=-1",
        Recurrence(Frequency.MONTHLY, monthDay = 31),
    )

    @Test
    fun yearly() = assertRRule(
        "FREQ=YEARLY;INTERVAL=1;BYMONTH=12;BYMONTHDAY=24",
        Recurrence(Frequency.YEARLY, monthDay = 24, month = 12),
    )

    @Test
    fun `yearly on the leap day`() = assertRRule(
        "FREQ=YEARLY;INTERVAL=1;BYMONTH=2;BYMONTHDAY=28,29;BYSETPOS=-1",
        Recurrence(Frequency.YEARLY, monthDay = 29, month = 2),
    )

    @Test
    fun `an end date`() {
        val rule = Recurrence(Frequency.DAILY, end = RecurrenceEnd.OnDate(LocalDate.parse("2027-03-31")))

        assertRRule("FREQ=DAILY;INTERVAL=1;UNTIL=20270331", rule)
        assertEquals("FREQ=DAILY;INTERVAL=1;UNTIL=20270331T180000", rule.toRRule(LocalTime.of(18, 0)))
    }

    @Test
    fun `an end after a number of times`() = assertRRule(
        "FREQ=WEEKLY;INTERVAL=1;WKST=MO;BYDAY=MO;COUNT=10",
        Recurrence(Frequency.WEEKLY, weekdays = setOf(MONDAY), end = RecurrenceEnd.AfterCount(10)),
    )

    @Test
    fun `a number of times is from 1 to 999`() {
        for (count in listOf(0, 1000)) {
            assertThrows(IllegalArgumentException::class.java) { RecurrenceEnd.AfterCount(count) }
        }
        RecurrenceEnd.AfterCount(1)
        RecurrenceEnd.AfterCount(999)
    }

    @Test
    fun `what a rule counts from is stored, but no part of an RRULE`() {
        val rule = Recurrence(Frequency.DAILY, end = RecurrenceEnd.AfterCount(3), fromDone = true)
        assertEquals("FREQ=DAILY;INTERVAL=1;COUNT=3", rule.toRRule())
        assertEquals(rule, parseRRule(rule.toStoredRule()))
    }
}
