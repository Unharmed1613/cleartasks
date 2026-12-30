package eu.cleartasks.app.data

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.RecurrenceEnd
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.shopping.Department
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DeletedTaskTest {
    private fun at(milli: Long) = Instant.ofEpochMilli(1_798_000_000_123 + milli)

    private fun back(task: Task) = DeletedTask.fromText(DeletedTask(task).toText())?.task

    @Test
    fun `everything comes back`() {
        val task = Task(
            id = 7, uid = "u", listId = 3, title = "Bin \uD83D\uDE00 \"out\"", due = Due(LocalDate.parse("2026-12-31"), LocalTime.of(7, 5)),
            recurrence = Recurrence(Frequency.WEEKLY, 2, setOf(DayOfWeek.MONDAY), end = RecurrenceEnd.AfterCount(4)),
            remind = true, reminded = true, shown = true, createdAt = at(1), modifiedAt = at(2), completedAt = at(3),
            important = true, note = "Line\n\uD83D\uDE00".repeat(1500).take(10_000), snoozedUntil = at(4), remindedAt = at(5),
            position = -12, tags = listOf("home", "müll"), department = Department.entries.last(),
            subtasks = List(100) { Subtask("s$it", "Step $it", at(6).takeIf { _ -> it % 2 == 0 }, at(7), at(8)) },
        )
        assertEquals(task, back(task))
        val fromDone = task.copy(recurrence = Recurrence(Frequency.DAILY, 3, fromDone = true))
        assertEquals(fromDone, back(fromDone))
    }

    @Test
    fun `a task without anything optional comes back`() {
        val task = Task(id = 1, uid = "u", listId = 1, title = "Call", createdAt = at(0), modifiedAt = at(0))
        assertEquals(task, back(task))
    }

    @Test
    fun `text that cannot be read is null`() {
        val text = DeletedTask(Task(id = 1, uid = "u", listId = 1, title = "Call", createdAt = at(0), modifiedAt = at(0))).toText()
        val newer = text.replace("\"version\":1", "\"version\":2")
        for (unreadable in listOf("", "{}", newer, text.replace("Call\"", "Call"))) assertNull(DeletedTask.fromText(unreadable))
    }
}
