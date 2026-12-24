package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ImportPlanTest {
    private val now = Instant.parse("2026-12-23T09:00:00Z")
    private val noon = Instant.parse("2026-12-20T12:00:00Z")

    private val aufgaben = TaskList(1, "app-1", "Aufgaben", createdAt = noon)
    private val einkauf = TaskList(2, "app-2", "Einkauf", createdAt = noon)

    private fun stored(uid: String, listId: Long = 1, modifiedAt: Instant = noon, id: Long = 7) =
        Task(id, uid, listId, "Gespeichert", createdAt = noon.minusSeconds(99), modifiedAt = modifiedAt)

    private fun read(
        uid: String, listUid: String? = null, modifiedAt: Instant? = noon, title: String = "Aus der Datei",
        createdAt: Instant? = noon,
    ) = IcsTask(uid, listUid, title, "", null, null, false, false, null, createdAt, modifiedAt)

    private fun list(uid: String, name: String, color: ListColor? = null, sortOrder: SortOrder = SortOrder.DUE) =
        IcsList(uid, name, color, sortOrder)

    private var uids = 0

    private fun plan(
        tasks: List<IcsTask> = emptyList(), lists: List<IcsList> = emptyList(),
        have: List<TaskList> = listOf(aufgaben), haveTasks: List<Task> = emptyList(),
        calendarName: String? = null, now: Instant = this.now,
    ) = planImport(IcsFile(calendarName, lists, tasks, emptyMap()), "Datei", have, haveTasks, now) { "new-${++uids}" }

    @Test
    fun `an unknown task is new, a known one gives way only to a newer version`() {
        assertEquals(listOf("neu"), plan(listOf(read("neu"))).inserts.map { it.task.uid })

        val update = plan(listOf(read("t", modifiedAt = noon.plusSeconds(1))), haveTasks = listOf(stored("t")))
            .updates.single()
        assertEquals(stored("t").copy(title = "Aus der Datei", modifiedAt = noon.plusSeconds(1)), update.task)
        assertEquals("app-1", update.listUid)

        for (modified in listOf(noon, noon.minusSeconds(1), null)) {
            val same = plan(listOf(read("t", modifiedAt = modified)), haveTasks = listOf(stored("t")))
            assertEquals(1, same.unchanged)
            assertTrue(same.changesNothing)
        }
        // The file knows no more than seconds.
        assertTrue(plan(listOf(read("t")), haveTasks = listOf(stored("t", modifiedAt = noon.plusMillis(500)))).changesNothing)
    }

    @Test
    fun `a newer version that says the same changes nothing`() {
        val same = read("t", modifiedAt = now.plusSeconds(999), title = "Gespeichert")
        assertTrue(plan(listOf(same), haveTasks = listOf(stored("t"))).changesNothing)
    }

    @Test
    fun `no time lies in the future, and missing ones are now`() {
        val later = now.plusSeconds(60)
        val future = plan(listOf(read("a", modifiedAt = later, createdAt = later))).inserts.single().task
        assertEquals(now to now, future.createdAt to future.modifiedAt)
        val missing = plan(listOf(read("a", modifiedAt = null, createdAt = null))).inserts.single().task
        assertEquals(now to now, missing.createdAt to missing.modifiedAt)
        val known = plan(listOf(read("t", modifiedAt = later)), haveTasks = listOf(stored("t"))).updates.single()
        assertEquals(now, known.task.modifiedAt)
    }

    @Test
    fun `a list is known by its uid and keeps its name`() {
        val plan = plan(listOf(read("a", "app-1")), listOf(list("app-1", "Anders", ListColor.RED)))
        assertEquals(emptyList<TaskList>(), plan.newLists + plan.adopted)
        assertEquals("app-1", plan.inserts.single().listUid)
    }

    @Test
    fun `a list of the same name takes the tasks, an empty one also the rest`() {
        val lists = listOf(list("file-1", "aufgaben", ListColor.RED, SortOrder.TITLE))
        val tasks = listOf(read("a", "file-1"))

        val full = plan(tasks, lists, haveTasks = listOf(stored("t")))
        assertEquals(emptyList<TaskList>(), full.newLists + full.adopted)
        assertEquals("app-1", full.inserts.single().listUid)

        val empty = plan(tasks, lists)
        assertEquals(emptyList<TaskList>(), empty.newLists)
        assertEquals(
            listOf(aufgaben.copy(uid = "file-1", color = ListColor.RED, sortOrder = SortOrder.TITLE)), empty.adopted,
        )
        assertEquals("file-1", empty.inserts.single().listUid)
    }

    @Test
    fun `two lists of one name stay two`() {
        val lists = listOf(list("f1", "Einkauf"), list("f2", "Einkauf"))
        val tasks = listOf(read("a", "f1"), read("b", "f2"))

        val one = plan(tasks, lists, listOf(einkauf), listOf(stored("t", listId = 2)))
        assertEquals(listOf("f2"), one.newLists.map { it.uid })
        assertEquals(listOf("app-2", "f2"), one.inserts.map { it.listUid })

        val none = plan(tasks, lists)
        assertEquals(listOf("f1", "f2"), none.newLists.map { it.uid })
        assertEquals(listOf("f1", "f2"), none.inserts.map { it.listUid })

        // The second one is known by its uid, which leaves none to go by its name.
        val byUid = plan(tasks, lists, listOf(einkauf.copy(uid = "f2")), listOf(stored("t", listId = 2)))
        assertEquals(listOf("f1"), byUid.newLists.map { it.uid })
        assertEquals(listOf("f1", "f2"), byUid.inserts.map { it.listUid })
    }

    @Test
    fun `a new task without a list goes to one named after the calendar or the file`() {
        val loose = listOf(read("a"), read("b", "nicht beschrieben"))
        val named = plan(loose, calendarName = "Haushalt")
        assertEquals(listOf("Haushalt"), named.newLists.map { it.name })
        assertEquals(setOf(named.newLists.single().uid), named.inserts.map { it.listUid }.toSet())
        assertEquals(listOf("Datei"), plan(loose).newLists.map { it.name })
        assertEquals(listOf("app-1", "app-1"), plan(loose, calendarName = "AUFGABEN").inserts.map { it.listUid })

        val known = plan(
            listOf(read("t", modifiedAt = noon.plusSeconds(1))), have = listOf(aufgaben, einkauf),
            haveTasks = listOf(stored("t", listId = 2)), calendarName = "Haushalt",
        )
        assertEquals(emptyList<TaskList>(), known.newLists)
        assertEquals("app-2", known.updates.single().listUid)
    }

    @Test
    fun `an empty list of the file is new too`() {
        val plan = plan(lists = listOf(list("f1", "Reise", ListColor.BLUE)))
        assertEquals(listOf(TaskList(0, "f1", "Reise", SortOrder.DUE, now, ListColor.BLUE)), plan.newLists)
        assertFalse(plan.changesNothing)
    }

    @Test
    fun `a second import of the same file changes nothing`() {
        val lists = listOf(list("f1", "Aufgaben", ListColor.RED), list("f2", "Aufgaben"), list("f3", "Einkauf"))
        val tasks = listOf(
            read("a", "f1"), read("b", "f2"), read("c"), read("d", modifiedAt = null),
            read("e", "f3", modifiedAt = now.plusSeconds(3600)), read("t", "f3", modifiedAt = noon.plusSeconds(5)),
        )
        val file = IcsFile("Kalender", lists, tasks, emptyMap())
        val haveLists = listOf(aufgaben, einkauf)
        val haveTasks = listOf(stored("t", listId = 2).copy(due = Due(LocalDate.parse("2026-12-24"))))

        val first = planImport(file, "Datei", haveLists, haveTasks, now) { "new" }
        assertFalse(first.changesNothing)
        val adopted = first.adopted.associateBy { it.id }
        val storedLists = haveLists.map { adopted[it.id] ?: it } +
            first.newLists.mapIndexed { index, list -> list.copy(id = 100L + index) }
        fun PlannedTask.placed(id: Long) =
            task.copy(id = id, listId = storedLists.single { it.uid == listUid }.id)
        val updated = first.updates.associate { it.task.id to it.placed(it.task.id) }
        val storedTasks = haveTasks.map { updated[it.id] ?: it } +
            first.inserts.mapIndexed { index, planned -> planned.placed(100L + index) }

        val second = planImport(file, "Datei", storedLists, storedTasks, now.plusSeconds(60)) { "newer" }

        assertTrue("$second", second.changesNothing)
        assertEquals(tasks.size, second.unchanged)
    }
}
