package eu.cleartasks.app.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY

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
}
