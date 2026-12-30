package eu.cleartasks.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class CheckOffTest {
    private val now = ZonedDateTime.of(LocalDateTime.parse("2026-12-22T12:00"), ZoneId.of("Europe/Berlin"))
    private val nine = LocalTime.of(9, 0)
    private val created = Instant.parse("2026-12-01T08:00:00Z")

    private fun due(date: String, time: String? = null) =
        Due(LocalDate.parse(date), time?.let(LocalTime::parse))

    private fun task(due: Due? = null, recurrence: Recurrence? = null, remind: Boolean = true) = Task(
        id = 7,
        uid = "uid-7",
        listId = 3,
        title = "Water the plants",
        due = due,
        recurrence = recurrence,
        remind = remind,
        createdAt = created,
        modifiedAt = created,
    )

    @Test
    fun `a one-off task is done now`() {
        val task = task(due("2026-12-21"))

        val result = checkOff(task, now) { "new" }

        assertEquals(task.copy(completedAt = now.toInstant(), modifiedAt = now.toInstant()), result.task)
        assertNull(result.doneCopy)
    }

    @Test
    fun `a recurring task moves on and leaves a done copy`() {
        val task = task(due("2026-12-21"), Recurrence(Frequency.WEEKLY, weekdays = setOf(MONDAY)))
            .copy(reminded = true)

        val result = checkOff(task, now) { "new" }

        assertEquals(
            task.copy(due = due("2026-12-28"), reminded = false, modifiedAt = now.toInstant()),
            result.task,
        )
        assertEquals(
            task.copy(
                id = 0,
                uid = "new",
                recurrence = null,
                createdAt = now.toInstant(),
                modifiedAt = now.toInstant(),
                completedAt = now.toInstant(),
            ),
            result.doneCopy,
        )
    }

    @Test
    fun `the done copy keeps the star and the note`() {
        val task = task(due("2026-12-21"), Recurrence(Frequency.WEEKLY, weekdays = setOf(MONDAY)))
            .copy(important = true, note = "Not the cactus")

        val result = checkOff(task, now) { "new" }

        for (left in listOf(result.task, result.doneCopy!!)) {
            assertEquals(true, left.important)
            assertEquals("Not the cactus", left.note)
        }
    }

    @Test
    fun `a note loses outer space and keeps its line breaks`() {
        assertEquals("a\nb", cleanNote("  a\nb \n"))
    }

    @Test
    fun `checking off ends a snooze`() {
        val task = task(due("2026-12-21"), Recurrence(Frequency.WEEKLY, weekdays = setOf(MONDAY)))
            .copy(snoozedUntil = now.toInstant().plusSeconds(60))

        val result = checkOff(task, now) { "new" }

        assertNull(result.task.snoozedUntil)
        assertNull(result.doneCopy!!.snoozedUntil)
        assertNull(checkOff(task.copy(recurrence = null), now) { "new" }.task.snoozedUntil)
    }

    private fun reopened(due: Due?, remind: Boolean = true): Task {
        val done = task(due, remind = remind).copy(completedAt = created, reminded = true)

        val task = reopen(done, now, nine)

        assertNull(task.completedAt)
        assertEquals(now.toInstant(), task.modifiedAt)
        return task
    }

    @Test
    fun `repeated reminders are counted anew`() {
        val weekly = Recurrence(Frequency.WEEKLY, weekdays = setOf(MONDAY))
        val reminded = task(due("2026-12-21"), weekly).copy(reminded = true, remindedAt = created)

        val result = checkOff(reminded, now) { "new" }

        assertNull(result.task.remindedAt)
        assertNull(result.doneCopy!!.remindedAt)
        assertNull(reopen(reminded.copy(completedAt = created), now, nine).remindedAt)
    }

    @Test
    fun `reopening with a past reminder does not remind again`() {
        assertEquals(true, reopened(due("2026-12-21")).reminded)
        assertEquals(true, reopened(due("2026-12-22")).reminded)
        assertEquals(true, reopened(due("2026-12-22", "12:00")).reminded)
    }

    @Test
    fun `reopening with a coming reminder reminds again`() {
        assertEquals(false, reopened(due("2026-12-23")).reminded)
        assertEquals(false, reopened(due("2026-12-22", "12:01")).reminded)
        assertEquals(false, reopened(null).reminded)
    }

    @Test
    fun `the reminder is at the due time, or the default time without one`() {
        assertEquals(
            LocalDateTime.parse("2026-12-24T18:00"),
            reminderAt(task(due("2026-12-24", "18:00")), nine),
        )
        assertEquals(LocalDateTime.parse("2026-12-24T09:00"), reminderAt(task(due("2026-12-24")), nine))
    }

    @Test
    fun `no reminder without a due date, with remind off or when done`() {
        assertNull(reminderAt(task(), nine))
        assertNull(reminderAt(task(due("2026-12-24"), remind = false), nine))
        assertNull(reminderAt(task(due("2026-12-24")).copy(completedAt = created), nine))
    }

    @Test
    fun `a title loses line breaks and outer spaces`() {
        assertEquals("Milch Brot", cleanTitle("  Milch\nBrot "))
        assertEquals("Milch Brot", cleanTitle("Milch\r\nBrot\n"))
    }

    @Test
    fun `the last time a recurring task is done like a one-off one`() {
        val task = task(due("2026-12-21"), Recurrence(Frequency.DAILY, end = RecurrenceEnd.AfterCount(1)))

        val result = checkOff(task, now) { "new" }

        assertNull(result.doneCopy)
        assertEquals(
            task.copy(recurrence = null, completedAt = now.toInstant(), modifiedAt = now.toInstant()), result.task,
        )
        // Opened again it is a one-off task.
        assertNull(reopen(result.task, now, nine).recurrence)
    }

    @Test
    fun `the task that moves on has one time less`() {
        val task = task(due("2026-12-21"), Recurrence(Frequency.DAILY, end = RecurrenceEnd.AfterCount(2)))

        assertEquals(RecurrenceEnd.AfterCount(1), checkOff(task, now) { "new" }.task.recurrence?.end)
    }

    private val passport = Subtask("a", "Passport", null, created, created)
    private val bag = Subtask("b", "Bag", created, created, created)

    @Test
    fun `checking off takes the open subtasks along`() {
        val task = task().copy(subtasks = listOf(passport, bag))

        val done = checkOff(task, now) { "new" }.task

        assertEquals(
            listOf(passport.copy(completedAt = now.toInstant(), modifiedAt = now.toInstant()), bag), done.subtasks,
        )
        assertEquals(done.subtasks, reopen(done, now, nine).subtasks)
    }

    @Test
    fun `a recurring task has all subtasks open again and its copy has them done`() {
        val task = task(due("2026-12-21"), Recurrence(Frequency.DAILY)).copy(subtasks = listOf(passport, bag))
        var uids = 0

        val result = checkOff(task, now) { "new-${++uids}" }

        assertEquals(
            listOf(passport, bag.copy(completedAt = null, modifiedAt = now.toInstant())), result.task.subtasks,
        )
        val copy = result.doneCopy!!
        assertEquals(listOf("Passport", "Bag"), copy.subtasks.map { it.title })
        assertEquals(listOf(now.toInstant(), created), copy.subtasks.map { it.completedAt })
        assertEquals(3, (copy.subtasks.map { it.uid } + copy.uid).filter { it.startsWith("new-") }.toSet().size)
    }
}
