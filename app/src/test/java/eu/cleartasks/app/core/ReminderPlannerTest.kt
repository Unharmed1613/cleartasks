package eu.cleartasks.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class ReminderPlannerTest {
    private val defaultTime = LocalTime.of(9, 0)
    private val berlin = ZoneId.of("Europe/Berlin")
    private val now = local("2026-12-22T12:00")

    private fun local(text: String) = LocalDateTime.parse(text).atZone(berlin)

    private fun task(
        date: String,
        time: String? = null,
        remind: Boolean = true,
        reminded: Boolean = false,
        completedAt: Instant? = null,
        id: Long = 1,
        snoozedUntil: Instant? = null,
    ) = Task(
        id = id,
        uid = "uid-$id",
        listId = 1,
        title = "Water the plants",
        due = Due(LocalDate.parse(date), time?.let(LocalTime::parse)),
        remind = remind,
        reminded = reminded,
        createdAt = Instant.EPOCH,
        modifiedAt = Instant.EPOCH,
        completedAt = completedAt,
        snoozedUntil = snoozedUntil,
    )

    private fun plan(vararg tasks: Task, at: ZonedDateTime = now) =
        planReminders(tasks.toList(), defaultTime, at)

    @Test
    fun `due today without a time is shown at once`() {
        val today = task("2026-12-22")

        assertEquals(ReminderPlan(listOf(today), null), plan(today))
    }

    @Test
    fun `the very minute is shown at once`() {
        val noon = task("2026-12-22", "12:00")

        assertEquals(ReminderPlan(listOf(noon), null), plan(noon))
    }

    @Test
    fun `the earliest coming reminder is next`() {
        val tomorrow = task("2026-12-23", id = 1)
        val evening = task("2026-12-22", "18:00", id = 2)

        val expected = local("2026-12-22T18:00").toInstant()
        assertEquals(ReminderPlan(emptyList(), expected), plan(tomorrow, evening))
    }

    @Test
    fun `a date without a time comes at the default time`() {
        val expected = local("2026-12-23T09:00").toInstant()

        assertEquals(ReminderPlan(emptyList(), expected), plan(task("2026-12-23")))
    }

    @Test
    fun `reminded, silent and done tasks are left out`() {
        for (date in listOf("2026-12-21", "2026-12-23")) {
            val plan = plan(
                task(date, reminded = true, id = 1),
                task(date, remind = false, id = 2),
                task(date, completedAt = Instant.EPOCH, id = 3),
            )

            assertEquals(ReminderPlan(emptyList(), null), plan)
        }
    }

    @Test
    fun `without tasks there is nothing next`() {
        assertNull(plan().nextAt)
    }

    @Test
    fun `a clock set back does not remind again`() {
        val nine = task("2026-12-22", "09:00", reminded = true)

        val plan = plan(nine, at = local("2026-12-22T08:00"))

        assertEquals(ReminderPlan(emptyList(), null), plan)
    }

    private fun alarm(at: String, now: String) =
        alarmInstant(LocalDateTime.parse(at), Instant.parse(now).atZone(berlin))

    @Test
    fun `an alarm is set in the current zone`() {
        val now = this.now.toInstant().toString()

        assertEquals(Instant.parse("2026-12-22T17:00:00Z"), alarm("2026-12-22T18:00", now))
    }

    @Test
    fun `a time the spring change skips comes when the clocks jump`() {
        assertEquals(
            Instant.parse("2027-03-28T01:00:00Z"),
            alarm("2027-03-28T02:30", "2027-03-27T12:00:00Z"),
        )
    }

    @Test
    fun `a skipped time does not hold back the one after the gap`() {
        val skipped = task("2027-03-28", "02:30", id = 1)
        val after = task("2027-03-28", "03:10", id = 2)
        val before = Instant.parse("2027-03-28T00:00:00Z").atZone(berlin)

        val wakeUp = plan(skipped, after, at = before).nextAt!!

        assertEquals(Instant.parse("2027-03-28T01:00:00Z"), wakeUp)
        val woken = plan(skipped, after, at = wakeUp.atZone(berlin))
        assertEquals(ReminderPlan(listOf(skipped), local("2027-03-28T03:10").toInstant()), woken)
    }

    @Test
    fun `a time that happens twice takes the first one`() {
        assertEquals(
            Instant.parse("2027-10-31T00:30:00Z"),
            alarm("2027-10-31T02:30", "2027-10-30T12:00:00Z"),
        )
    }

    @Test
    fun `in the repeated hour the alarm is not set in the past`() {
        // 02:10 for the second time: 02:30 is still ahead, its first occurrence is not.
        assertEquals(
            Instant.parse("2027-10-31T01:30:00Z"),
            alarm("2027-10-31T02:30", "2027-10-31T01:10:00Z"),
        )
    }

    @Test
    fun `a snoozed reminder waits for its new moment`() {
        val snoozed = task("2026-12-22", "09:00", snoozedUntil = local("2026-12-22T13:00").toInstant())

        assertEquals(ReminderPlan(emptyList(), local("2026-12-22T13:00").toInstant()), plan(snoozed))
        assertEquals(ReminderPlan(listOf(snoozed), null), plan(snoozed, at = local("2026-12-22T13:00")))
    }

    @Test
    fun `an earlier reminder comes before a snoozed one`() {
        val snoozed = task("2026-12-22", "09:00", snoozedUntil = local("2026-12-22T13:00").toInstant(), id = 1)
        val other = task("2026-12-22", "12:30", id = 2)

        assertEquals(local("2026-12-22T12:30").toInstant(), plan(snoozed, other).nextAt)
    }

    @Test
    fun `an hour stays an hour when the clocks go back`() {
        // 02:30 for the first time.
        val tapped = Instant.parse("2026-10-25T00:30:00Z")
        val until = tapped.plusSeconds(3600)
        val snoozed = task("2026-10-24", snoozedUntil = until)

        assertEquals(ReminderPlan(emptyList(), until), plan(snoozed, at = tapped.atZone(berlin)))
    }
}
