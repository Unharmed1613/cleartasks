package eu.cleartasks.app.core

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantRulesTest {
    private val day = LocalDate.parse("2026-12-30")
    private val then = Instant.EPOCH

    private fun list(name: String) = TaskList(uid = name, name = name, createdAt = then)

    private fun task(
        title: String, date: LocalDate? = null, time: LocalTime? = null, listId: Long = 1,
        important: Boolean = false, done: Boolean = false, note: String = "", tags: List<String> = emptyList(),
        subtasks: List<Subtask> = emptyList(),
    ) = Task(
        uid = title, listId = listId, title = title, due = date?.let { Due(it, time) }, createdAt = then, modifiedAt = then,
        completedAt = then.takeIf { done }, important = important, note = note, tags = tags, subtasks = subtasks,
    )

    private fun found(tasks: List<Task>, wanted: Wanted) = openTasks(tasks, wanted).map { it.title }

    @Test
    fun `the exact name wins over other cases`() {
        val lists = listOf(list("Work"), list("work"))
        assertEquals(listOf("work"), listsCalled("work", lists).map { it.name })
        assertEquals(listOf("work"), listsCalled(" work ", lists).map { it.name })
    }

    @Test
    fun `without an exact name case does not matter`() {
        val lists = listOf(list("Work"), list("work"), list("Home"))
        assertEquals(listOf("Work", "work"), listsCalled("WORK", lists).map { it.name })
        assertEquals(emptyList<TaskList>(), listsCalled("x", lists))
    }

    @Test
    fun `a range up to today has the overdue ones and none without a date`() {
        val tasks = listOf(task("late", day.minusDays(9)), task("today", day), task("later", day.plusDays(1)), task("some day"))
        assertEquals(listOf("late", "today"), found(tasks, Wanted(to = day)))
        assertEquals(listOf("today", "later"), found(tasks, Wanted(from = day)))
    }

    @Test
    fun `without a range tasks without a date are there too`() {
        val tasks = listOf(task("today", day), task("some day"), task("elsewhere", listId = 2))
        assertEquals(listOf("today", "some day", "elsewhere"), found(tasks, Wanted()))
        assertEquals(listOf("elsewhere"), found(tasks, Wanted(listId = 2)))
    }

    @Test
    fun `done tasks are never found`() {
        assertEquals(emptyList<String>(), found(listOf(task("done", day, done = true)), Wanted()))
    }

    @Test
    fun `words are looked for in the title only`() {
        assertTrue(titleMatches("Herrn Müller anrufen", "anrufen muller"))
        assertFalse(titleMatches("Call", "call back"))
        val hidden = task("Call", note = "secret", tags = listOf("secret"), subtasks = listOf(Subtask("s", "secret", null, then, then)))
        assertEquals(emptyList<String>(), found(listOf(hidden), Wanted(words = "secret")))
        assertEquals(listOf("Call"), found(listOf(hidden), Wanted(words = " ")))
    }

    @Test
    fun `important first, then by due date`() {
        val tasks = listOf(
            task("undated"), task("evening", day, LocalTime.of(18, 0)), task("star", important = true),
            task("morning", day, LocalTime.of(8, 0)),
        )
        assertEquals(listOf("star", "morning", "evening", "undated"), found(tasks, Wanted()))
    }
}
