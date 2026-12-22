package eu.cleartasks.app.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.Collator
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale

class SortingTest {
    private val collator = Collator.getInstance(Locale.GERMANY)
    private val now = LocalDateTime.parse("2026-12-22T12:00")

    private fun task(
        id: Long,
        title: String = "Task $id",
        date: String? = null,
        time: String? = null,
        created: String = "2026-12-01T00:00:00Z",
        completed: String? = null,
    ) = Task(
        id = id,
        uid = "uid-$id",
        listId = 1,
        title = title,
        due = date?.let { Due(LocalDate.parse(it), time?.let(LocalTime::parse)) },
        createdAt = Instant.parse(created),
        modifiedAt = Instant.parse(created),
        completedAt = completed?.let(Instant::parse),
    )

    private fun List<Task>.ids() = map { it.id }

    private fun List<Task>.idsFor(order: SortOrder) = sortedFor(order, collator).ids()

    @Test
    fun `due puts the earliest first and undated last, newest first`() {
        val tasks = listOf(
            task(1, date = "2026-12-24", time = "18:00"),
            task(2, created = "2026-12-01T00:00:00Z"),
            task(3, date = "2026-12-24"),
            task(4, date = "2026-12-22"),
            task(5, created = "2026-12-02T00:00:00Z"),
        )

        assertEquals(listOf(4L, 3L, 1L, 5L, 2L), tasks.idsFor(SortOrder.DUE))
    }

    @Test
    fun `equal due dates and equal undated tasks are ordered by id`() {
        val tasks = listOf(
            task(4),
            task(2, date = "2026-12-24"),
            task(3),
            task(1, date = "2026-12-24"),
        )

        assertEquals(listOf(1L, 2L, 3L, 4L), tasks.idsFor(SortOrder.DUE))
    }

    @Test
    fun `newest and oldest follow the creation time, then the id`() {
        val tasks = listOf(
            task(3, created = "2026-12-02T00:00:00Z"),
            task(2, created = "2026-12-01T00:00:00Z"),
            task(4, created = "2026-12-03T00:00:00Z"),
            task(1, created = "2026-12-02T00:00:00Z"),
        )

        assertEquals(listOf(4L, 1L, 3L, 2L), tasks.idsFor(SortOrder.NEWEST))
        assertEquals(listOf(2L, 1L, 3L, 4L), tasks.idsFor(SortOrder.OLDEST))
    }

    @Test
    fun `title follows the rules of the language`() {
        val tasks = listOf(
            task(1, "Zebra"),
            task(2, "banane"),
            task(3, "Äpfel"),
            task(4, "Apfel"),
        )

        assertEquals(listOf(4L, 3L, 2L, 1L), tasks.idsFor(SortOrder.TITLE))
    }

    @Test
    fun `equal titles are ordered by id`() =
        assertEquals(listOf(1L, 2L), listOf(task(2, "Milch"), task(1, "Milch")).idsFor(SortOrder.TITLE))

    @Test
    fun `done tasks are listed latest first, then by id`() {
        val tasks = listOf(
            task(1, completed = "2026-12-20T10:00:00Z"),
            task(3, completed = "2026-12-22T10:00:00Z"),
            task(2, completed = "2026-12-22T10:00:00Z"),
        )

        assertEquals(listOf(2L, 3L, 1L), tasks.doneNewestFirst().ids())
    }

    @Test
    fun `today splits what is overdue from what is still due today`() {
        val tasks = listOf(
            task(1, date = "2026-12-22", time = "18:00"),
            task(2, date = "2026-12-22", time = "09:00"),
            task(3, date = "2026-12-23"),
            task(4, date = "2026-12-22"),
            task(5),
            task(6, date = "2026-12-21"),
        )

        val sections = todaySections(tasks, now)

        assertEquals(listOf(6L, 2L), sections.overdue.ids())
        assertEquals(listOf(4L, 1L), sections.today.ids())
    }
}
