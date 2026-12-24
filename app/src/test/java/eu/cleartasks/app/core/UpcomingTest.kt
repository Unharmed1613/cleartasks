package eu.cleartasks.app.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class UpcomingTest {
    private val today = LocalDate.parse("2026-12-28")
    private val created = Instant.parse("2026-12-01T00:00:00Z")

    private fun task(id: Long, date: String?, time: String? = null, important: Boolean = false) = Task(
        id = id,
        uid = "uid-$id",
        listId = 1,
        title = "Task $id",
        due = date?.let { Due(LocalDate.parse(it), time?.let(LocalTime::parse)) },
        createdAt = created,
        modifiedAt = created,
        important = important,
    )

    private fun sections(vararg tasks: Task) =
        upcomingSections(tasks.toList(), today).map { it.date.toString() to it.tasks.map(Task::id) }

    @Test
    fun `it begins tomorrow and ends in seven days, over the turn of the year`() {
        assertEquals(
            listOf("2026-12-29" to listOf(3L), "2026-12-31" to listOf(4L), "2027-01-04" to listOf(5L)),
            sections(
                task(6, "2027-01-05"),
                task(5, "2027-01-04"),
                task(1, "2026-12-27"),
                task(2, "2026-12-28", "23:00"),
                task(4, "2026-12-31"),
                task(3, "2026-12-29"),
                task(7, null),
            ),
        )
    }

    @Test
    fun `within a day the important come first, then those without a time, then by time`() {
        assertEquals(
            listOf("2026-12-29" to listOf(3L, 4L, 2L, 1L)),
            sections(
                task(1, "2026-12-29", "12:00"),
                task(2, "2026-12-29", "08:00"),
                task(3, "2026-12-29", "18:00", important = true),
                task(4, "2026-12-29"),
            ),
        )
    }

    @Test
    fun `a daily task appears once`() {
        val daily = task(1, "2026-12-29").copy(recurrence = Recurrence(Frequency.DAILY))

        assertEquals(listOf("2026-12-29" to listOf(1L)), sections(daily))
    }
}
