package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.MAX_SUBTASKS
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.RecurrenceEnd
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** What the import makes of subtasks, tags and the end of a recurrence. */
class ImportSubtasksTest {
    private val now = Instant.parse("2026-12-23T09:00:00Z")
    private val noon = Instant.parse("2026-12-20T12:00:00Z")
    private val later = noon.plusSeconds(60)
    private val christmas = Due(LocalDate.parse("2026-12-24"))

    private val aufgaben = TaskList(1, "app-1", "Aufgaben", createdAt = noon)
    private val markt = TaskList(2, "app-2", "Markt", createdAt = noon, kind = ListKind.SHOPPING)

    private fun step(uid: String, title: String = uid, completedAt: Instant? = null, modifiedAt: Instant = noon) =
        Subtask(uid, title, completedAt, noon, modifiedAt)

    private fun stored(uid: String, vararg subtasks: Subtask, modifiedAt: Instant = noon, id: Long = 7, listId: Long = 1) =
        Task(id, uid, listId, uid, createdAt = noon, modifiedAt = modifiedAt, subtasks = subtasks.toList())

    private fun read(
        uid: String, parent: String? = null, title: String = uid, modifiedAt: Instant? = noon,
        completedAt: Instant? = null, position: Int? = null, listUid: String? = null,
    ) = IcsTask(
        uid, listUid, title, "", null, null, false, false, completedAt, noon, modifiedAt,
        parentUid = parent, subPosition = position,
    )

    private fun plan(
        vararg tasks: IcsTask, have: List<Task> = emptyList(), complete: Boolean = false, now: Instant = this.now,
        losses: Map<Loss, Int> = emptyMap(),
    ) = planImport(
        IcsFile(null, emptyList(), tasks.toList(), losses, complete), "Datei", listOf(aufgaben, markt), have,
        emptyList(), "de", now,
    ) { "new" }

    private fun PlannedTask.steps() = task.subtasks.map { it.uid }

    @Test
    fun `new subtasks come with their task, in their order`() {
        val plan = plan(read("s2", "t", position = 1), read("t"), read("s1", "t", "Eins", later, later, 0))
        val task = plan.inserts.single().task
        assertEquals("t", task.uid)
        assertEquals(listOf(Subtask("s1", "Eins", later, noon, later), step("s2")), task.subtasks)
        assertEquals(2, plan.subtasks)
        assertEquals(emptyMap<Loss, Int>(), plan.losses)
        // Without places it is the order of the file.
        assertEquals(listOf("b", "a"), plan(read("t"), read("b", "t"), read("a", "t")).inserts.single().steps())
    }

    @Test
    fun `task and subtask are compared one by one`() {
        val app = stored("t", step("alt"), step("neu", modifiedAt = now), modifiedAt = now)
        val plan = plan(
            read("t", title = "Anders"), read("alt", "t", "Aus der Datei", later), read("neu", "t", "Veraltet", later),
            have = listOf(app),
        )
        val update = plan.updates.single()
        assertEquals("t" to now, update.task.title to update.task.modifiedAt)
        assertEquals(listOf(step("alt", "Aus der Datei", modifiedAt = later), step("neu", modifiedAt = now)), update.task.subtasks)
        assertEquals(1, plan.subtasks)
        assertEquals("the task itself stays", 0 to 1, plan.updatedTasks to plan.unchanged)

        val other = plan(read("t", title = "Anders", modifiedAt = later), read("alt", "t", "Alt"), have = listOf(stored("t", step("alt"))))
        assertEquals("Anders" to listOf(step("alt")), other.updates.single().task.let { it.title to it.subtasks })
        assertEquals(1 to 0, other.updatedTasks to other.subtasks)
    }

    @Test
    fun `a new subtask of a task that only the app has goes to the end, and nothing is deleted`() {
        val app = stored("t", step("a"), step("b"))
        val plan = plan(read("c", "t", position = 0), have = listOf(app))
        assertEquals(listOf("a", "b", "c"), plan.updates.single().steps())
        assertEquals(noon, plan.updates.single().task.modifiedAt)
        assertFalse(plan.changesNothing)
        assertEquals(0, plan.unchanged)
        assertTrue(plan(read("t"), have = listOf(app)).changesNothing)
    }

    @Test
    fun `subtasks of a done task are done`() {
        val app = stored("t", step("a"), step("b", completedAt = noon))
        val plan = plan(read("t", modifiedAt = later, completedAt = later), read("c", "t"), have = listOf(app))
        assertEquals(listOf(later, noon, later), plan.updates.single().task.subtasks.map { it.completedAt })

        // Done in the app, and the file brings an open one.
        val done = stored("t", step("a", completedAt = noon)).copy(completedAt = noon)
        val steps = plan(read("a", "t", modifiedAt = later, title = "Neu"), read("b", "t"), have = listOf(done)).updates.single().task.subtasks
        assertEquals(listOf("Neu" to noon, "b" to noon), steps.map { it.title to it.completedAt })
    }

    @Test
    fun `a subtask that is more than one becomes a task`() {
        val rule = Recurrence(Frequency.DAILY)
        for (more in listOf(
            read("s", "t").copy(due = christmas), read("s", "t").copy(note = "x"), read("s", "t").copy(tags = listOf("a")),
            read("s", "t").copy(due = christmas, recurrence = rule),
        )) {
            val plan = plan(read("t"), more)
            assertEquals(listOf("t", "s"), plan.inserts.map { it.task.uid })
            assertEquals(mapOf(Loss.SUBTASK to 1), plan.losses)
            assertEquals(0, plan.subtasks)
        }
    }

    @Test
    fun `a star is lost, and said to be`() {
        val plan = plan(read("t"), read("s", "t").copy(important = true))
        assertEquals(listOf("s"), plan.inserts.single().steps())
        assertEquals(mapOf(Loss.SUBTASK_DETAILS to 1), plan.losses)
    }

    @Test
    fun `deeper levels hang on the topmost task`() {
        val deep = plan(read("c", "b"), read("b", "a"), read("a", "t"), read("t"))
        assertEquals(listOf("c", "b", "a"), deep.inserts.single().steps())
        // The one between has become a task, so it is the topmost of those below it.
        val between = plan(read("t"), read("a", "t").copy(note = "x"), read("b", "a"))
        assertEquals(mapOf("t" to emptyList(), "a" to listOf("b")), between.inserts.associate { it.task.uid to it.steps() })
        val inApp = plan(read("b", "a"), have = listOf(stored("t", step("a"))))
        assertEquals(listOf("a", "b"), inApp.updates.single().steps())
    }

    @Test
    fun `a circle, or a parent that is missing or a good, makes a task`() {
        val circle = plan(read("a", "b"), read("b", "a"), read("c", "a"), read("d", "d"))
        assertEquals(mapOf("a" to listOf("c"), "b" to emptyList(), "d" to emptyList()), circle.inserts.associate { it.task.uid to it.steps() })
        assertEquals(mapOf(Loss.SUBTASK to 3), circle.losses)

        val missing = plan(read("a", "weg"), read("b", "a"))
        assertEquals(listOf("a" to listOf("b")), missing.inserts.map { it.task.uid to it.steps() })
        assertEquals(mapOf(Loss.SUBTASK to 1), missing.losses)

        val good = plan(read("a", "g"), have = listOf(stored("g", listId = 2)))
        assertEquals(listOf("a"), good.inserts.map { it.task.uid })
        assertEquals(mapOf(Loss.SUBTASK to 1), good.losses)
    }

    @Test
    fun `what is a task in the app stays one`() {
        val plan = plan(read("t"), read("s", "t", "Anders", later), have = listOf(stored("t"), stored("s", id = 8)))
        assertEquals("Anders" to emptyList<Subtask>(), plan.updates.single().task.let { it.title to it.subtasks })
        assertEquals(mapOf(Loss.SUBTASK to 1), plan.losses)
    }

    @Test
    fun `what is a subtask in the app stays one`() {
        val app = stored("t", step("s"), step("x"))
        val alone = read("s", title = "Anders", modifiedAt = later, completedAt = later)
        val plan = plan(alone, have = listOf(app))
        assertEquals(listOf(Subtask("s", "Anders", later, noon, later), step("x")), plan.updates.single().task.subtasks)
        assertEquals(emptyList<PlannedTask>(), plan.inserts)
        assertEquals(emptyMap<Loss, Int>(), plan.losses)
        for (more in listOf(alone.copy(due = christmas), alone.copy(note = "x"), alone.copy(tags = listOf("a")))) {
            assertEquals(mapOf(Loss.SUBTASK_DETAILS to 1), plan(more, have = listOf(app)).losses)
        }
    }

    @Test
    fun `a task gets no more subtasks than it can have`() {
        val app = stored("t", *Array(MAX_SUBTASKS - 1) { step("a$it") })
        val plan = plan(read("b", "t"), read("c", "t"), have = listOf(app))
        assertEquals(MAX_SUBTASKS, plan.updates.single().task.subtasks.size)
        assertEquals(listOf("c"), plan.inserts.map { it.task.uid })
        assertEquals(mapOf(Loss.SUBTASK to 1), plan.losses)
    }

    @Test
    fun `a second import changes nothing`() {
        val file = arrayOf(
            read("t", completedAt = noon), read("a", "t"), read("b", "t", modifiedAt = now.plusSeconds(999)),
            read("c", "t", modifiedAt = null, completedAt = noon), read("u"), read("d", "u", modifiedAt = now.plusSeconds(999)),
        )
        val stored = plan(*file).inserts.mapIndexed { index, it -> it.task.copy(id = index + 1L, listId = 1) }
        assertEquals(listOf(3, 1), stored.map { it.subtasks.size })
        val second = plan(*file, have = stored, now = now.plusSeconds(60))
        assertTrue("$second", second.changesNothing)
        assertEquals(2, second.unchanged)
    }

    @Test
    fun `losses of the file and of the plan are added up`() {
        val plan = plan(read("a", "weg"), losses = mapOf(Loss.EVENT to 2))
        assertEquals(mapOf(Loss.EVENT to 2, Loss.SUBTASK to 1), plan.losses)
    }

    private val ends = Recurrence(Frequency.DAILY, end = RecurrenceEnd.AfterCount(4))

    @Test
    fun `an older file or another app leaves alone what it does not know`() {
        val app = stored("t").copy(due = christmas, recurrence = ends, tags = listOf("haus"))
        val file = read("t", title = "Neu", modifiedAt = later).copy(due = christmas, recurrence = ends.copy(end = null, interval = 2))
        val task = plan(file, have = listOf(app)).updates.single().task
        assertEquals(listOf("Neu", listOf("haus"), ends.copy(interval = 2)), listOf(task.title, task.tags, task.recurrence))
        assertTrue(plan(file.copy(title = "t", recurrence = ends.copy(end = null)), have = listOf(app)).changesNothing)

        // What it does say counts.
        val says = plan(file.copy(tags = listOf("Garten"), recurrence = ends.copy(end = RecurrenceEnd.AfterCount(2))), have = listOf(app))
        assertEquals(listOf("Garten") to RecurrenceEnd.AfterCount(2), says.updates.single().task.let { it.tags to it.recurrence?.end })

        val complete = plan(file, have = listOf(app), complete = true).updates.single().task
        assertEquals(emptyList<String>() to null, complete.tags to complete.recurrence?.end)
    }

    @Test
    fun `tags are spelled as in the app, and all alike`() {
        val app = stored("t").copy(tags = listOf("Haus"))
        val plan = plan(
            read("a").copy(tags = listOf("haus", "neu")), read("b").copy(tags = listOf("NEU")), have = listOf(app),
        )
        assertEquals(listOf(listOf("Haus", "neu"), listOf("neu")), plan.inserts.map { it.task.tags })
        val same = plan(read("t", modifiedAt = later).copy(tags = listOf("HAUS")), have = listOf(app))
        assertTrue(same.changesNothing)
    }
}
