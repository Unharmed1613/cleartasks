package eu.cleartasks.app.data

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.core.shopping.Good
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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

    @Test
    fun `subtasks, tags and department survive the round trip`() {
        val task = Task(
            id = 7,
            uid = "uid-7",
            listId = 3,
            title = "Holiday",
            createdAt = created,
            modifiedAt = created,
            subtasks = listOf(
                Subtask("s-2", "Fetch the bag", created.plusSeconds(5), created, created.plusSeconds(5)),
                Subtask("s-1", "Find the passport", null, created, created),
            ),
            tags = listOf("Family", "to-do"),
            department = Department.CHILLED,
        )
        val entity = task.toEntity()

        assertEquals("Family to-do", entity.tags)
        // Whatever the order they are read in.
        assertEquals(task, TaskWithSubtasks(entity, task.subtaskEntities(7).reversed()).toTask())
    }

    @Test
    fun `a department that this version does not know is none`() {
        val task = Task(uid = "uid-1", listId = 1, title = "Milk", createdAt = created, modifiedAt = created)

        assertNull(task.toEntity().copy(department = "NOPE").toTask().department)
    }

    @Test
    fun `a shopping list keeps its order of departments`() {
        val order = Department.entries.reversed()
        val list = TaskList(
            uid = "uid-2", name = "Shop", createdAt = created, kind = ListKind.SHOPPING, departments = order,
        )

        assertEquals(list, list.toEntity().toTaskList())
        assertEquals("", list.copy(departments = Department.entries).toEntity().departments)
    }

    @Test
    fun `departments a list does not name follow in the usual order`() {
        val entity = TaskList(uid = "uid-2", name = "Shop", createdAt = created).toEntity()

        val order = entity.copy(departments = "DRINKS,NOPE,BAKERY,DRINKS").toTaskList().departments

        assertEquals(listOf(Department.DRINKS, Department.BAKERY, Department.PRODUCE), order.take(3))
        assertEquals(Department.entries.toSet(), order.toSet())
        assertEquals(Department.entries.size, order.size)
    }

    @Test
    fun `a good survives the round trip`() {
        val good = Good("milch", "Milch", Department.DRINKS, created, created.plusSeconds(9), forgotten = true)

        assertEquals(good, good.toEntity().toGood())
        val plain = good.copy(department = null, boughtAt = null, forgotten = false)
        assertEquals(plain, plain.toEntity().toGood())
    }
}
