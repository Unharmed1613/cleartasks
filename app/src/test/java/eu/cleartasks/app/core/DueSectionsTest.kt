package eu.cleartasks.app.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.text.Collator
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DueSectionsTest {
    /** A Wednesday. */
    private val now = LocalDateTime.parse("2026-12-30T12:00")

    private fun task(title: String, date: String? = null, time: String? = null, important: Boolean = false, id: Long = 0) =
        Task(
            id = id, uid = title, listId = 1, title = title,
            due = date?.let { Due(LocalDate.parse(it), time?.let(LocalTime::parse)) },
            createdAt = Instant.EPOCH, modifiedAt = Instant.EPOCH, important = important,
        )

    private fun sectionOf(
        date: String?, time: String? = null, now: LocalDateTime = this.now, weekStart: DayOfWeek = DayOfWeek.MONDAY,
    ) = dueSections(listOf(task("t", date, time), task("x", "2020-01-01", important = true)), now, weekStart)
        .single { it.section != DueSection.IMPORTANT }.section

    @Test
    fun `each due date has its section`() {
        assertEquals(DueSection.OVERDUE, sectionOf("2026-12-29"))
        assertEquals(DueSection.OVERDUE, sectionOf("2026-12-30", "09:00"))
        assertEquals(DueSection.TODAY, sectionOf("2026-12-30"))
        assertEquals(DueSection.TODAY, sectionOf("2026-12-30", "18:00"))
        assertEquals(DueSection.TOMORROW, sectionOf("2026-12-31"))
        assertEquals(DueSection.THIS_WEEK, sectionOf("2027-01-01"))
        assertEquals(DueSection.THIS_WEEK, sectionOf("2027-01-03"))
        assertEquals(DueSection.LATER, sectionOf("2027-01-04"))
        assertEquals(DueSection.NO_DATE, sectionOf(null))
    }

    @Test
    fun `the week ends before the day it starts with here`() {
        assertEquals(DueSection.THIS_WEEK, sectionOf("2027-01-02", weekStart = DayOfWeek.SUNDAY))
        assertEquals(DueSection.LATER, sectionOf("2027-01-03", weekStart = DayOfWeek.SUNDAY))
    }

    @Test
    fun `at the end of a week tomorrow is tomorrow and the rest is later`() {
        val saturday = LocalDateTime.parse("2027-01-02T12:00")
        assertEquals(DueSection.TOMORROW, sectionOf("2027-01-03", now = saturday))
        assertEquals(DueSection.LATER, sectionOf("2027-01-04", now = saturday))
        val sunday = saturday.plusDays(1)
        assertEquals(DueSection.TOMORROW, sectionOf("2027-01-04", now = sunday))
        assertEquals(DueSection.LATER, sectionOf("2027-01-05", now = sunday))
    }

    @Test
    fun `sections come in order, without empty ones, and hold the order of the list`() {
        val tasks = listOf(
            task("none", id = 1), task("today", "2026-12-30", id = 2), task("passed", "2026-12-30", "09:00", id = 3),
            task("star", "2027-05-01", important = true, id = 4), task("star passed", "2026-12-30", "09:00", true, id = 5),
            task("star today", "2026-12-30", important = true, id = 6),
        )

        val sections = dueSections(tasks, now, DayOfWeek.MONDAY)

        assertEquals(
            listOf(DueSection.IMPORTANT, DueSection.OVERDUE, DueSection.TODAY, DueSection.NO_DATE),
            sections.map { it.section },
        )
        assertEquals(listOf("star passed", "star today", "star"), sections.first().tasks.map { it.title })
        assertEquals(tasks.sortedFor(SortOrder.DUE, Collator.getInstance(), now), sections.flatMap { it.tasks })
    }

    @Test
    fun `without any due date there are no sections`() {
        assertEquals(emptyList<Any>(), dueSections(listOf(task("a"), task("b", important = true)), now, DayOfWeek.MONDAY))
        assertEquals(emptyList<Any>(), dueSections(emptyList(), now, DayOfWeek.MONDAY))
    }
}
