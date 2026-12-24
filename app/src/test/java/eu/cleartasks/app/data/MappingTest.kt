package eu.cleartasks.app.data

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class MappingTest {
    private val created = Instant.parse("2026-12-01T08:00:00.123Z")

    @Test
    fun `a task with every field survives the round trip`() {
        val task = Task(
            id = 7,
            uid = "uid-7",
            listId = 3,
            title = "Water the plants",
            due = Due(LocalDate.parse("2026-12-24"), LocalTime.parse("18:00")),
            recurrence = Recurrence(Frequency.WEEKLY, interval = 2, weekdays = setOf(DayOfWeek.MONDAY)),
            remind = true,
            reminded = true,
            shown = true,
            createdAt = created,
            modifiedAt = created.plusSeconds(1),
            completedAt = created.plusSeconds(2),
            important = true,
            note = "Not the\ncactus",
            snoozedUntil = created.plusSeconds(3),
            position = -4,
        )

        val entity = task.toEntity()

        assertEquals("2026-12-24", entity.dueDate)
        assertEquals("18:00", entity.dueTime)
        assertEquals("FREQ=WEEKLY;INTERVAL=2;WKST=MO;BYDAY=MO", entity.rrule)
        assertEquals(created.toEpochMilli(), entity.createdAt)
        assertEquals(task, entity.toTask())
    }

    @Test
    fun `a task with only a title survives the round trip`() {
        val task = Task(uid = "uid-1", listId = 1, title = "Milk", createdAt = created, modifiedAt = created)

        assertEquals(task, task.toEntity().toTask())
    }

    @Test
    fun `a list survives the round trip`() {
        val list = TaskList(id = 2, uid = "uid-2", name = "Home", sortOrder = SortOrder.TITLE, createdAt = created)

        assertEquals(list, list.toEntity().toTaskList())
    }

    @Test
    fun `the colour of a list survives the round trip`() {
        val list = TaskList(id = 2, uid = "uid-2", name = "Home", createdAt = created, color = ListColor.PURPLE)

        assertEquals("PURPLE", list.toEntity().color)
        assertEquals(list, list.toEntity().toTaskList())
    }

    @Test
    fun `a colour that this version does not know is none`() {
        val entity = TaskList(uid = "uid-2", name = "Home", createdAt = created).toEntity()

        assertNull(entity.color)
        assertNull(entity.copy(color = "NOPE").toTaskList().color)
    }
}
