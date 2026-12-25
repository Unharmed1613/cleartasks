package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.core.shopping.Good
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/** What the import makes of shopping lists and remembered goods. */
class ImportGoodsTest {
    private val now = Instant.parse("2026-12-23T09:00:00Z")
    private val noon = Instant.parse("2026-12-20T12:00:00Z")
    private val later = noon.plusSeconds(60)

    private val aufgaben = TaskList(1, "app-1", "Aufgaben", createdAt = noon)
    private val markt = TaskList(2, "app-2", "Markt", createdAt = noon, kind = ListKind.SHOPPING)
    private val shop = IcsList("app-2", "Markt", null, SortOrder.DUE, ListKind.SHOPPING)

    private fun stored(uid: String, title: String, done: Boolean = false, id: Long = 7) = Task(
        id, uid, 2, title, createdAt = noon, modifiedAt = noon, completedAt = noon.takeIf { done },
        department = Department.OTHER,
    )

    private fun read(uid: String, title: String, modifiedAt: Instant = noon, listUid: String? = "app-2", department: Department? = null) =
        IcsTask(uid, listUid, title, "", null, null, false, false, null, noon, modifiedAt, department = department)

    private fun plan(
        tasks: List<IcsTask> = emptyList(), lists: List<IcsList> = listOf(shop), have: List<TaskList> = listOf(aufgaben, markt),
        haveTasks: List<Task> = emptyList(), goods: List<Good> = emptyList(), haveGoods: List<Good> = emptyList(),
        now: Instant = this.now, cleanUpBefore: Instant? = null, calendarName: String? = null, complete: Boolean = true,
    ) = planImport(
        IcsFile(calendarName, lists, tasks, emptyMap(), complete, goods), "Datei", have, haveTasks, haveGoods, "de", now,
        cleanUpBefore,
    ) { "new" }

    private fun good(name: String, department: Department? = null, enteredAt: Instant = noon, boughtAt: Instant? = null, forgotten: Boolean = false) =
        Good(name.lowercase(), name, department, enteredAt, boughtAt, forgotten)

    @Test
    fun `a list of the same name but another kind is another list`() {
        val file = shop.copy(uid = "f", name = "Aufgaben", departments = Department.entries.reversed())
        val made = plan(listOf(read("a", "Milch", listUid = "f")), listOf(file))
        assertEquals(
            TaskList(0, "f", "Aufgaben", SortOrder.DUE, now, null, ListKind.SHOPPING, Department.entries.reversed()),
            made.newLists.single(),
        )
        assertEquals("f", made.inserts.single().listUid)

        // A file without lists always means one for tasks.
        val loose = plan(listOf(read("a", "Milch", listUid = null)), emptyList(), calendarName = "Markt")
        assertEquals(ListKind.TASKS, loose.newLists.single().kind)
    }

    @Test
    fun `an empty shopping list takes over the order of the file`() {
        val order = Department.entries.reversed()
        val plan = plan(lists = listOf(shop.copy(uid = "f", color = ListColor.RED, departments = order)), tasks = listOf(read("a", "Milch", listUid = "f")))
        assertEquals(listOf(markt.copy(uid = "f", color = ListColor.RED, departments = order)), plan.adopted)
    }

    @Test
    fun `a good that is there already stays as it is`() {
        val have = listOf(stored("x", "3 Äpfel"), stored("y", "Milch", done = true, id = 8))
        val plan = plan(listOf(read("a", "äpfel", now), read("b", "2 l Milch", now), read("c", "Brot"), read("d", "2 Brot")), haveTasks = have)
        assertEquals(listOf("Brot"), plan.inserts.map { it.task.title })
        assertEquals(emptyList<PlannedTask>(), plan.updates)
        assertEquals(3, plan.unchanged)
    }

    @Test
    fun `a known entry takes over a newer version, unless that good is there`() {
        val have = listOf(stored("x", "Milch"), stored("y", "Brot", id = 8))
        val plan = plan(listOf(read("x", "2 l Milch", later, department = Department.CHILLED), read("y", "Milch", later)), haveTasks = have)
        val update = plan.updates.single().task
        assertEquals(listOf("x", "2 l Milch", Department.CHILLED, later), listOf(update.uid, update.title, update.department, update.modifiedAt))
        assertEquals(1, plan.unchanged)
    }

    @Test
    fun `an entry has nothing but a title and a department`() {
        val plain = read("a", "Milch")
        for (more in listOf(
            plain.copy(due = Due(LocalDate.parse("2026-12-24")), remind = true), plain.copy(note = "x"),
            plain.copy(important = true), plain.copy(tags = listOf("a")),
        )) {
            val plan = plan(listOf(more))
            val expected = Task(uid = "a", listId = 0, title = "Milch", createdAt = noon, modifiedAt = noon, department = Department.CHILLED)
            assertEquals(expected, plan.inserts.single().task)
            assertEquals(mapOf(Loss.GOODS_DETAILS to 1), plan.losses)
        }
        val subtask = plan(listOf(plain, read("b", "Brot").copy(parentUid = "a")))
        assertEquals(listOf("Milch", "Brot"), subtask.inserts.map { it.task.title })
        assertTrue(subtask.inserts.all { it.task.subtasks.isEmpty() })
        assertEquals(mapOf(Loss.GOODS_DETAILS to 1), subtask.losses)
        assertEquals(emptyMap<Loss, Int>(), plan(listOf(plain)).losses)
    }

    @Test
    fun `a missing department is found by the choice of the user, then by the word`() {
        val plan = plan(
            listOf(read("a", "Milch"), read("b", "Zeug"), read("c", "Brot"), read("d", "Käse", department = Department.OTHER)),
            goods = listOf(good("Brot", Department.FROZEN)), haveGoods = listOf(good("Zeug", Department.BABY_PET)),
        )
        assertEquals(
            listOf(Department.CHILLED, Department.BABY_PET, Department.FROZEN, Department.OTHER),
            plan.inserts.map { it.task.department },
        )
        // A file that knows no departments leaves that of the app.
        val app = stored("x", "Milch").copy(department = Department.DRINKS)
        val older = plan(listOf(read("x", "3 Milch", later)), haveTasks = listOf(app), complete = false)
        assertEquals(Department.DRINKS, older.updates.single().task.department)
    }

    @Test
    fun `an entry and a task stay what they are`() {
        val task = Task(9, "t", 1, "Milch", createdAt = noon, modifiedAt = noon)
        val plan = plan(
            listOf(read("t", "Milch holen", later), read("x", "Brot holen", later, listUid = "app-1")),
            haveTasks = listOf(task, stored("x", "Brot")),
        )
        assertEquals(mapOf("t" to "app-1", "x" to "app-2"), plan.updates.associate { it.task.uid to it.listUid })
        assertEquals(null, plan.updates.first { it.task.uid == "t" }.task.department)
    }

    @Test
    fun `entries have no place and are not counted as cleaned up`() {
        val plan = plan(
            listOf(read("a", "Milch").copy(completedAt = noon, position = 4), read("t", "Alt", listUid = "app-1").copy(completedAt = noon)),
            cleanUpBefore = later,
        )
        assertEquals(1, plan.cleanedUp)
        assertEquals(null, plan.inserts.first { it.task.uid == "a" }.task.position)
    }

    @Test
    fun `new goods come, a known one keeps its department and stays forgotten or not`() {
        val old = good("Milch", Department.DRINKS, enteredAt = noon, boughtAt = later)
        val file = listOf(good("Milch", Department.CHILLED, enteredAt = later, boughtAt = noon, forgotten = true), good("Brot"))
        val plan = plan(goods = file, haveGoods = listOf(old))
        assertEquals(listOf(old.copy(enteredAt = later), file[1]), plan.goods)
        assertFalse(plan.changesNothing)
        assertTrue(plan(goods = file, haveGoods = plan.goods).changesNothing)

        val forgotten = good("Milch", Department.DRINKS, forgotten = true)
        val again = plan(goods = listOf(good("Milch", enteredAt = later)), haveGoods = listOf(forgotten))
        assertEquals(listOf(forgotten.copy(enteredAt = later)), again.goods)

        // An older one still knows a department or a purchase that is missing.
        val gaps = plan(goods = listOf(good("Milch", Department.CHILLED, boughtAt = noon)), haveGoods = listOf(good("Milch", enteredAt = later)))
        assertEquals(listOf(good("Milch", Department.CHILLED, enteredAt = later, boughtAt = noon)), gaps.goods)
    }

    @Test
    fun `goods from the future`() {
        val file = listOf(good("Milch", enteredAt = now.plusSeconds(999), boughtAt = now.plusSeconds(999)))
        val first = plan(goods = file).goods
        assertEquals(listOf(good("Milch", enteredAt = now, boughtAt = now)), first)
        assertTrue(plan(goods = file, haveGoods = first, now = now.plusSeconds(60)).changesNothing)
    }
}
