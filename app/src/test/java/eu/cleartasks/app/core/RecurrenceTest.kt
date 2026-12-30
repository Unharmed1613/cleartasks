package eu.cleartasks.app.core

import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class RecurrenceTest {
    private val weeklyMonday = Recurrence(Frequency.WEEKLY, weekdays = setOf(MONDAY))
    private val daily = Recurrence(Frequency.DAILY)
    private val monthly31 = Recurrence(Frequency.MONTHLY, monthDay = 31)
    private val biweeklyMondayThursday =
        Recurrence(Frequency.WEEKLY, interval = 2, weekdays = setOf(MONDAY, THURSDAY))
    private val leapDay = Recurrence(Frequency.YEARLY, monthDay = 29, month = 2)

    private fun date(text: String) = LocalDate.parse(text)

    /** [due] and [expected] share the time of day; [now] is noon unless a case says otherwise. */
    private fun assertNext(
        rule: Recurrence,
        due: String,
        now: String,
        expected: String,
        time: String? = null,
        nowTime: String = "12:00",
    ) {
        val dueTime = time?.let(LocalTime::parse)

        val next = rule.nextDue(Due(date(due), dueTime), date(now).atTime(LocalTime.parse(nowTime)))

        assertEquals("$rule, due $due, now $now $nowTime", Due(date(expected), dueTime), next)
    }

    @Test
    fun `weekly skips to the next weekday in the future`() =
        assertNext(weeklyMonday, due = "2026-12-21", now = "2026-12-22", expected = "2026-12-28")

    @Test
    fun `checked off early it counts from the due date`() =
        assertNext(weeklyMonday, due = "2026-12-28", now = "2026-12-22", expected = "2027-01-04")

    @Test
    fun `daily skips missed days and is tomorrow at the earliest`() =
        assertNext(daily, due = "2026-12-17", now = "2026-12-22", expected = "2026-12-23")

    @Test
    fun `with a time the next one can still be today`() = assertNext(
        daily, due = "2026-12-21", now = "2026-12-22", expected = "2026-12-22",
        time = "18:00", nowTime = "10:00",
    )

    @Test
    fun `with a time that is now the next one is tomorrow`() = assertNext(
        daily, due = "2026-12-21", now = "2026-12-22", expected = "2026-12-23",
        time = "18:00", nowTime = "18:00",
    )

    @Test
    fun `an interval of days is counted from the due date`() = assertNext(
        Recurrence(Frequency.DAILY, interval = 3),
        due = "2026-12-17", now = "2026-12-22", expected = "2026-12-23",
    )

    @Test
    fun `monthly uses the last day of a shorter month`() =
        assertNext(monthly31, due = "2027-01-31", now = "2027-01-31", expected = "2027-02-28")

    @Test
    fun `monthly returns to the original day after a shorter month`() =
        assertNext(monthly31, due = "2027-02-28", now = "2027-02-28", expected = "2027-03-31")

    @Test
    fun `monthly crosses the year`() =
        assertNext(monthly31, due = "2026-12-31", now = "2026-12-31", expected = "2027-01-31")

    @Test
    fun `biweekly takes the later weekday of the same week`() = assertNext(
        biweeklyMondayThursday, due = "2026-12-21", now = "2026-12-21", expected = "2026-12-24",
    )

    @Test
    fun `biweekly skips a week after the last weekday`() = assertNext(
        biweeklyMondayThursday, due = "2026-12-24", now = "2026-12-24", expected = "2027-01-04",
    )

    @Test
    fun `yearly leap day falls on 28 February in common years`() =
        assertNext(leapDay, due = "2028-02-29", now = "2028-02-29", expected = "2029-02-28")

    @Test
    fun `yearly leap day returns in leap years`() =
        assertNext(leapDay, due = "2031-02-28", now = "2031-02-28", expected = "2032-02-29")

    @Test
    fun `monthly every second month clamps and then returns to the original day`() {
        val rule = monthly31.copy(interval = 2)

        assertNext(rule, due = "2026-12-31", now = "2026-12-31", expected = "2027-02-28")
        assertNext(rule, due = "2027-02-28", now = "2027-02-28", expected = "2027-04-30")
    }

    @Test
    fun `missed months are skipped in steps of the interval`() = assertNext(
        monthly31.copy(interval = 3), due = "2026-01-31", now = "2026-12-22", expected = "2027-01-31",
    )

    @Test
    fun `a long overdue leap day moves to the next February`() =
        assertNext(leapDay, due = "2024-02-29", now = "2026-12-22", expected = "2027-02-28")

    @Test
    fun `biweekly from a day that is not chosen starts two weeks later`() = assertNext(
        weeklyMonday.copy(interval = 2), due = "2026-12-23", now = "2026-12-23", expected = "2027-01-04",
    )

    @Test
    fun `reanchored monthly takes the new day`() = assertEquals(
        Recurrence(Frequency.MONTHLY, monthDay = 15),
        monthly31.reanchored(date("2027-03-15")),
    )

    @Test
    fun `reanchored yearly takes the new day and month`() = assertEquals(
        Recurrence(Frequency.YEARLY, monthDay = 2, month = 5),
        Recurrence(Frequency.YEARLY, monthDay = 24, month = 12).reanchored(date("2027-05-02")),
    )

    @Test
    fun `reanchored weekly keeps its weekdays`() =
        assertEquals(weeklyMonday, weeklyMonday.reanchored(date("2026-12-23")))

    @Test
    fun `a new recurrence keeps only what its frequency needs`() {
        val date = date("2026-12-24")
        val days = setOf(MONDAY)

        assertEquals(Recurrence(Frequency.DAILY, 3), recurrenceFrom(Frequency.DAILY, 3, days, date))
        assertEquals(
            Recurrence(Frequency.WEEKLY, 2, weekdays = days),
            recurrenceFrom(Frequency.WEEKLY, 2, days, date),
        )
        assertEquals(
            Recurrence(Frequency.MONTHLY, monthDay = 24),
            recurrenceFrom(Frequency.MONTHLY, 1, days, date),
        )
        assertEquals(
            Recurrence(Frequency.YEARLY, monthDay = 24, month = 12),
            recurrenceFrom(Frequency.YEARLY, 1, days, date),
        )
    }

    @Test
    fun `invalid values are rejected`() {
        val invalid = listOf<() -> Recurrence>(
            { Recurrence(Frequency.DAILY, interval = 0) },
            { Recurrence(Frequency.DAILY, interval = 100) },
            { Recurrence(Frequency.WEEKLY) },
            { Recurrence(Frequency.MONTHLY) },
            { Recurrence(Frequency.MONTHLY, monthDay = 32) },
            { Recurrence(Frequency.YEARLY, monthDay = 1) },
            { Recurrence(Frequency.YEARLY, monthDay = 1, month = 13) },
        )

        invalid.forEach { assertThrows(IllegalArgumentException::class.java) { it() } }
        Recurrence(Frequency.DAILY, interval = 99)
    }

    @Test
    fun `first matching date is the next chosen weekday`() = assertEquals(
        date("2026-12-28"),
        firstMatchingDate(setOf(MONDAY), date("2026-12-22")),
    )

    @Test
    fun `first matching date can be today`() = assertEquals(
        date("2026-12-22"),
        firstMatchingDate(setOf<DayOfWeek>(TUESDAY), date("2026-12-22")),
    )

    private val overdue = Due(date("2026-12-20"))
    private val christmas = date("2026-12-25").atTime(12, 0)

    @Test
    fun `a count goes down once per check-off, whatever was skipped`() {
        assertEquals(
            Due(date("2026-12-26")) to daily.copy(end = RecurrenceEnd.AfterCount(2)),
            daily.copy(end = RecurrenceEnd.AfterCount(3)).advanced(overdue, christmas),
        )
        assertNull(daily.copy(end = RecurrenceEnd.AfterCount(1)).advanced(overdue, christmas))
    }

    @Test
    fun `the end date still counts, the day after does not`() {
        fun until(text: String) = daily.copy(end = RecurrenceEnd.OnDate(date(text))).advanced(overdue, christmas)

        assertEquals(Due(date("2026-12-26")), until("2026-12-26")?.first)
        assertNull(until("2026-12-25"))
        // Due after the end: this is the last time.
        assertNull(until("2026-12-01"))
    }

    @Test
    fun `without an end the rule stays as it is`() =
        assertEquals(Due(date("2026-12-26")) to daily, daily.advanced(overdue, christmas))

    @Test
    fun `reanchored keeps the end`() {
        val end = RecurrenceEnd.AfterCount(4)
        assertEquals(end, monthly31.copy(end = end).reanchored(date("2027-03-15")).end)
    }

    private fun afterDone(rule: Recurrence, due: String, now: String) =
        rule.copy(fromDone = true).checkedOff(Due(date(due), LocalTime.of(18, 0)), date(now).atTime(12, 0))

    @Test
    fun `from the check-off it counts whole intervals, late or early`() {
        val everyTen = Recurrence(Frequency.DAILY, interval = 10)
        assertEquals(date("2027-01-01"), afterDone(everyTen, due = "2026-12-01", now = "2026-12-22")!!.first.date)
        assertEquals(date("2027-01-01"), afterDone(everyTen, due = "2026-12-28", now = "2026-12-22")!!.first.date)
        assertEquals(LocalTime.of(18, 0), afterDone(everyTen, due = "2026-12-01", now = "2026-12-22")!!.first.time)
        // Only the check-off counts that way: until then it is due as planned.
        assertEquals(everyTen.nextDue(Due(date("2026-12-01")), date("2026-12-22").atStartOfDay()),
            everyTen.copy(fromDone = true).nextDue(Due(date("2026-12-01")), date("2026-12-22").atStartOfDay()))
    }

    @Test
    fun `months and years from the check-off keep to its day`() {
        val (due, rule) = afterDone(monthly31, due = "2026-12-31", now = "2027-01-31")!!
        assertEquals(date("2027-02-28"), due.date)
        assertEquals(28, rule.monthDay)
        assertEquals(true, rule.fromDone)
        val (leap, yearly) = afterDone(leapDay, due = "2027-02-28", now = "2027-03-05")!!
        assertEquals(date("2028-03-05"), leap.date)
        assertEquals(3 to 5, yearly.month to yearly.monthDay)
    }

    @Test
    fun `from the check-off it ends as any other`() {
        val twice = daily.copy(end = RecurrenceEnd.AfterCount(2))
        assertEquals(RecurrenceEnd.AfterCount(1), afterDone(twice, "2026-12-22", "2026-12-22")!!.second.end)
        assertNull(afterDone(daily.copy(end = RecurrenceEnd.AfterCount(1)), "2026-12-22", "2026-12-22"))
        assertNull(afterDone(daily.copy(end = RecurrenceEnd.OnDate(date("2026-12-22"))), "2026-12-01", "2026-12-22"))
    }

    @Test
    fun `weekdays never count from the check-off`() {
        assertThrows(IllegalArgumentException::class.java) { weeklyMonday.copy(fromDone = true) }
    }
}
