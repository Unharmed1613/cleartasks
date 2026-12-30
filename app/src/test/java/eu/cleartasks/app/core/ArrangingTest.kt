package eu.cleartasks.app.core

import java.text.Collator
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ArrangingTest {
    private val collator = Collator.getInstance(Locale.GERMANY)

    private fun task(
        id: Long, position: Long? = null, important: Boolean = false, done: Boolean = false,
        createdDay: Int = 1, title: String = "Task $id",
    ): Task {
        val created = Instant.parse("2026-12-%02dT00:00:00Z".format(createdDay))
        return Task(
            id = id, uid = "uid-$id", listId = 1, title = title, createdAt = created, modifiedAt = created,
            completedAt = created.takeIf { done }, important = important, position = position,
        )
    }

    private val noon = LocalDateTime.parse("2026-12-22T12:00")

    private fun List<Task>.shown() = filter { it.completedAt == null }.sortedFor(SortOrder.MANUAL, collator, noon).map { it.id }

    /** The list once [changes] are stored. */
    private fun List<Task>.with(changes: List<Task>) = map { task -> changes.firstOrNull { it.id == task.id } ?: task }

    private fun List<Task>.afterMove(id: Long, neighbour: Long, below: Boolean) = with(moved(id, neighbour, below)!!)

    @Test
    fun `tasks without a place stand on top, the newest first`() {
        val tasks = listOf(task(1, 0), task(2, createdDay = 2), task(3, -1), task(4, createdDay = 3))
        assertEquals(listOf(4L, 2L, 3L, 1L), tasks.shown())
    }

    @Test
    fun `important tasks stand on top here too`() =
        assertEquals(listOf(3L, 1L, 2L), listOf(task(1, 0), task(2, 1), task(3, 2, important = true)).shown())

    @Test
    fun `the first switch keeps what is shown, and the star does not count for the place`() {
        val tasks = listOf(task(1, title = "C"), task(2, title = "B", important = true), task(3, title = "A"))
        val placed = tasks.placedAsShown(SortOrder.TITLE, collator, noon, first = 5)
        assertEquals(tasks.sortedFor(SortOrder.TITLE, collator, noon).map { it.id }, placed.shown())
        assertEquals(listOf(3L to 5L, 2L to 6L, 1L to 7L), placed.map { it.id to it.position })
        assertEquals(listOf(3L, 2L, 1L), placed.map { it.copy(important = false) }.shown())
    }

    @Test
    fun `a task moves up and down`() {
        val tasks = (1L..4L).map { task(it, it) }
        assertEquals(listOf(4L, 1L, 2L, 3L), tasks.afterMove(4, 1, below = false).shown())
        assertEquals(listOf(2L, 3L, 1L, 4L), tasks.afterMove(1, 3, below = true).shown())
        assertEquals(listOf(2L, 1L, 3L, 4L), tasks.afterMove(1, 2, below = true).shown())
    }

    @Test
    fun `a move leaves the places of the other group and of done tasks`() {
        val tasks = listOf(task(1, 0), task(2, 1, important = true), task(3, 2, done = true), task(4, 3), task(5, 4))
        val moved = tasks.afterMove(5, 1, below = false)
        assertEquals(listOf(2L, 5L, 1L, 4L), moved.shown())
        assertEquals(1L, moved.first { it.id == 2L }.position)
        assertEquals(2L, moved.first { it.id == 3L }.position)
        // Without its star the task is where it was, between the others.
        assertEquals(listOf(5L, 2L, 1L, 4L), moved.map { it.copy(important = false) }.shown())
    }

    @Test
    fun `a move says nothing about content`() {
        val tasks = (1L..3L).map { task(it, it) }
        for (change in tasks.moved(3, 1, below = false)!!) {
            assertEquals(tasks.first { it.id == change.id }, change.copy(position = change.id))
        }
    }

    @Test
    fun `equal places are told apart by a move`() {
        val tasks = listOf(task(1, 0), task(2, 0), task(3, 0))
        assertEquals(listOf(1L, 3L, 2L), tasks.afterMove(3, 2, below = false).shown())
    }

    @Test
    fun `a move without meaning does nothing`() {
        val tasks = listOf(task(1, 0), task(2, 1), task(3, 2, important = true), task(4, 3, done = true))
        assertNull(tasks.moved(9, 1, below = true))
        assertNull(tasks.moved(1, 9, below = true))
        assertNull(tasks.moved(1, 1, below = true))
        assertNull(tasks.moved(1, 3, below = true))
        assertNull(tasks.moved(1, 4, below = true))
        assertNull(tasks.moved(4, 1, below = true))
        assertNull(tasks.moved(1, 2, below = false))
    }

    @Test
    fun `while one is dragged, what comes and goes finds its place`() {
        val tasks = (1L..4L).map { task(it, it) }
        assertEquals(listOf(3L, 1L, 2L, 4L), tasks.arrangedAs(listOf(3, 1, 2, 4)).map { it.id })
        // 2 is gone, 9 has come in on top and 8 at the end.
        val changed = listOf(task(9, 0)) + tasks.filter { it.id != 2L } + task(8, 9)
        assertEquals(listOf(3L, 9L, 1L, 4L, 8L), changed.arrangedAs(listOf(3, 1, 2, 4)).map { it.id })
        // 9 comes before the one that is held, whose place on the screen is not that of the list.
        assertEquals(listOf(9L, 2L, 1L, 3L), (listOf(task(9, 0)) + tasks.take(3)).arrangedAs(listOf(2, 1, 3), held = 1).map { it.id })
        val starred = tasks.map { it.copy(important = it.id == 4L) }
        assertEquals(listOf(4L, 3L, 1L, 2L), starred.arrangedAs(listOf(3, 1, 2, 4)).map { it.id })
    }

    @Test
    fun `under headings the one dragged is with the task it has passed last`() {
        val (a, b, c) = listOf(1L, 2L, 3L).map { task(it) }
        val sections = listOf(SectionOfTasks(DueSection.TODAY, listOf(a, b)), SectionOfTasks(DueSection.NO_DATE, listOf(c)))
        fun shown(order: List<Long>, beside: Long?) =
            sections.arrangedAs(order, held = 1, moved = 1, beside = beside).map { it.tasks.map { task -> task.id } }

        assertEquals(listOf(listOf(1L, 2L), listOf(3L)), shown(listOf(1, 2, 3), beside = null))
        assertEquals(listOf(listOf(2L, 1L), listOf(3L)), shown(listOf(2, 1, 3), beside = 2))
        assertEquals(listOf(listOf(2L), listOf(3L, 1L)), shown(listOf(2, 3, 1), beside = 3))
        assertEquals(listOf(listOf(2L), listOf(1L, 3L)), shown(listOf(2, 1, 3), beside = 3))
    }

    @Test
    fun `the first switch keeps what is overdue on top`() {
        val day = LocalDate.parse("2026-12-22")
        val tasks = listOf(task(1).copy(due = Due(day)), task(2).copy(due = Due(day, LocalTime.of(9, 0))))

        assertEquals(listOf(2L, 1L), tasks.placedAsShown(SortOrder.DUE, collator, noon).shown())
    }
}
