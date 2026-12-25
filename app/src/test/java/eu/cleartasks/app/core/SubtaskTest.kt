package eu.cleartasks.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class SubtaskTest {
    private val then = Instant.parse("2026-12-01T08:00:00Z")
    private val now = Instant.parse("2026-12-22T11:00:00Z")

    private fun subtask(uid: String, title: String = uid, done: Boolean = false) =
        Subtask(uid, title, then.takeIf { done }, then, then)

    private fun List<Subtask>.drafts() = map { SubtaskDraft(it.uid, it.title, it.completedAt != null) }

    private val a = subtask("a")
    private val b = subtask("b", done = true)

    @Test
    fun `the count says how many are done`() {
        val task = Task(uid = "t", listId = 1, title = "t", createdAt = then, modifiedAt = then)
        assertNull(task.subtaskCount)
        assertEquals(SubtaskCount(1, 2), task.copy(subtasks = listOf(a, b)).subtaskCount)
    }

    @Test
    fun `an unchanged sheet changes nothing`() {
        val opened = listOf(a, b).drafts()
        assertEquals(listOf(a, b), mergeSubtasks(listOf(a, b), opened, opened, now))
    }

    @Test
    fun `what was checked off meanwhile stays checked off under its new title`() {
        val opened = listOf(a).drafts()
        val checked = a.copy(completedAt = now, modifiedAt = now)

        val merged = mergeSubtasks(listOf(checked), listOf(SubtaskDraft("a", " New ")), opened, now.plusSeconds(1))

        assertEquals(listOf(checked.copy(title = "New", modifiedAt = now.plusSeconds(1))), merged)
    }

    @Test
    fun `a title changed elsewhere stays unless the sheet has changed it`() {
        val opened = listOf(a).drafts()
        val renamed = a.copy(title = "Elsewhere", modifiedAt = now)
        assertEquals(listOf(renamed), mergeSubtasks(listOf(renamed), opened, opened, now))
    }

    @Test
    fun `what was deleted meanwhile stays away and what was added stands at the end`() {
        val opened = listOf(a, b).drafts()
        val added = subtask("c")
        assertEquals(listOf(b, added), mergeSubtasks(listOf(added, b), opened, opened, now))
    }

    @Test
    fun `the sheet deletes, adds and reorders`() {
        val opened = listOf(a, b, subtask("c")).drafts()
        val draft = listOf(opened[2], SubtaskDraft("n", "New"), opened[0], SubtaskDraft("m", "  "))

        val merged = mergeSubtasks(listOf(a, b, subtask("c")), draft, opened, now)

        assertEquals(listOf(subtask("c"), Subtask("n", "New", null, now, now), a), merged)
    }

    @Test
    fun `one that is emptied goes`() {
        val opened = listOf(a, b).drafts()
        assertEquals(listOf(b), mergeSubtasks(listOf(a, b), listOf(SubtaskDraft("a", " "), opened[1]), opened, now))
    }
}
