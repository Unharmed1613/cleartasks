package eu.cleartasks.app.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemindAgainTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val nine = LocalTime.of(9, 0)

    private fun daily(date: String, time: String?, remindedAt: String, end: RecurrenceEnd? = null) = Task(
        uid = "uid",
        listId = 1,
        title = "Water the plants",
        due = Due(LocalDate.parse(date), time?.let(LocalTime::parse)),
        recurrence = Recurrence(Frequency.DAILY, end = end),
        remind = true,
        reminded = true,
        remindedAt = Instant.parse(remindedAt),
        createdAt = Instant.EPOCH,
        modifiedAt = Instant.EPOCH,
    )

    private fun again(task: Task, choice: RemindAgain = RemindAgain.OFF) = remindAgainAt(task, nine, choice, berlin)

    @Test
    fun `a recurrence that is over does not remind`() {
        assertNull(again(daily("2026-12-22", null, "2026-12-22T08:00:00Z", RecurrenceEnd.AfterCount(1))))
        val lastDay = RecurrenceEnd.OnDate(LocalDate.parse("2026-12-22"))
        assertNull(again(daily("2026-12-22", null, "2026-12-22T08:00:00Z", lastDay)))
    }

    @Test
    fun `in the repeated hour it does not come in the past`() {
        // 02:10 for the second time.
        val task = daily("2026-10-24", "02:30", "2026-10-25T01:10:00Z")

        assertEquals(Instant.parse("2026-10-25T01:30:00Z"), again(task))
    }

    @Test
    fun `a time the spring change skips comes when the clocks jump`() {
        val task = daily("2027-03-27", "02:30", "2027-03-27T01:30:00Z")

        assertEquals(Instant.parse("2027-03-28T01:00:00Z"), again(task))
    }

    @Test
    fun `the earlier of the two counts`() {
        val task = daily("2026-12-22", "09:00", "2026-12-22T08:00:00Z").copy(important = true)

        assertEquals(Instant.parse("2026-12-22T09:00:00Z"), again(task, RemindAgain.HOUR))
        assertEquals(Instant.parse("2026-12-23T08:00:00Z"), again(task, RemindAgain.OFF))
    }

    @Test
    fun `it never comes before the task itself is due`() {
        // Reminded of on the 21st, as the clock was set back after the reminder.
        val task = daily("2026-12-24", "09:00", "2026-12-21T08:00:00Z").copy(important = true, recurrence = null)

        for (choice in RemindAgain.entries - RemindAgain.OFF) {
            assertEquals(choice.name, Instant.parse("2026-12-24T08:00:00Z"), again(task, choice))
        }
    }

    @Test
    fun `in the hour that happens twice it does not wait for the second one`() {
        // Due and reminded of at 02:10 for the first time.
        val task = daily("2026-10-25", "02:10", "2026-10-25T00:10:00Z").copy(important = true)

        assertEquals(Instant.parse("2026-10-25T00:20:00Z"), again(task, RemindAgain.TEN_MINUTES))
    }

    @Test
    fun `without a reminder there is no second one`() {
        val task = daily("2026-12-22", "09:00", "2026-12-22T08:00:00Z")

        for (silent in listOf(
            task.copy(remind = false),
            task.copy(due = null),
            task.copy(completedAt = Instant.EPOCH),
            task.copy(reminded = false),
            task.copy(remindedAt = null),
            task.copy(snoozedUntil = Instant.EPOCH),
        )) {
            assertNull(again(silent.copy(important = true), RemindAgain.TEN_MINUTES))
        }
    }
}
