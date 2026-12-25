package eu.cleartasks.app.core

import eu.cleartasks.app.core.shopping.Department
import java.text.Collator
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetContentTest {
    private val now = LocalDateTime.parse("2026-12-22T17:00")
    private val lists = listOf(
        TaskList(id = 1, uid = "1", name = "Privat", createdAt = Instant.EPOCH, color = ListColor.GREEN),
        TaskList(id = 2, uid = "2", name = "Arbeit", sortOrder = SortOrder.TITLE, createdAt = Instant.EPOCH),
    )

    private fun task(
        id: Long,
        title: String,
        due: String? = null,
        time: String? = null,
        list: Long = 1,
        important: Boolean = false,
    ) = Task(
        id = id,
        uid = "$id",
        listId = list,
        title = title,
        due = due?.let { Due(LocalDate.parse(it), time?.let(LocalTime::parse)) },
        important = important,
        createdAt = Instant.EPOCH,
        modifiedAt = Instant.EPOCH,
    )

    private fun content(choice: WidgetChoice, open: List<Task>, justDone: List<Task> = emptyList()) =
        widgetContent(choice, lists, open, justDone, now, Collator.getInstance(Locale.GERMANY), "de")

    private fun WidgetContent?.titles() = this!!.rows.map { if (it.justDone) "(${it.task.title})" else it.task.title }

    @Test
    fun aListHasItsOwnOrder() {
        val open = listOf(
            task(1, "ohne"), task(2, "morgen", "2026-12-23"), task(3, "heute", "2026-12-22"),
            task(4, "wichtig", important = true),
            task(5, "Zebra", list = 2), task(6, "ändern", list = 2), task(7, "Bären", list = 2),
        )
        val privat = content(WidgetChoice.OfList(1), open)
        assertEquals(listOf("wichtig", "heute", "morgen", "ohne"), privat.titles())
        assertEquals("Privat", privat!!.list!!.name)
        assertTrue(privat.rows.all { it.listName == null && it.listColor == null })
        assertEquals(listOf("ändern", "Bären", "Zebra"), content(WidgetChoice.OfList(2), open).titles())
    }

    @Test
    fun todayHasOverdueOnesFirstAndNamesTheLists() {
        val open = listOf(
            task(1, "abends", "2026-12-22", "18:00", important = true),
            task(2, "vorbei", "2026-12-22", "16:00", list = 2),
            task(3, "gestern", "2026-12-21"),
            task(4, "morgen", "2026-12-23"),
            task(5, "ohne"),
        )
        val today = content(WidgetChoice.Today, open)!!
        assertEquals(listOf("gestern", "vorbei", "abends"), today.titles())
        assertEquals(listOf(true, true, false), today.rows.map { it.overdue })
        assertEquals(listOf("Privat", "Arbeit", "Privat"), today.rows.map { it.listName })
        assertEquals(listOf(ListColor.GREEN, null, ListColor.GREEN), today.rows.map { it.listColor })
        assertNull(today.list)
    }

    @Test
    fun aTaskJustDoneStaysWhereItWas() {
        val open = listOf(task(1, "a", "2026-12-22"), task(3, "c", "2026-12-24"))
        val done = listOf(task(2, "b", "2026-12-23"))
        assertEquals(listOf("a", "(b)", "c"), content(WidgetChoice.OfList(1), open, done).titles())
        assertEquals(listOf("a"), content(WidgetChoice.Today, open, done).titles())
        assertEquals(emptyList<String>(), content(WidgetChoice.OfList(2), open, done).titles())

        val overdue = content(WidgetChoice.Today, open, listOf(task(4, "d", "2026-12-21")))!!
        assertEquals(listOf("(d)", "a"), overdue.titles())
        assertFalse(overdue.rows.any { it.overdue })
    }

    @Test
    fun aRecurringOneIsOpenAtItsNewPlaceAsWell() {
        val before = task(1, "Müll", "2026-12-21")
        val open = listOf(task(2, "x", "2026-12-22"), task(1, "Müll", "2026-12-28"))
        assertEquals(listOf("(Müll)", "x", "Müll"), content(WidgetChoice.OfList(1), open, listOf(before)).titles())
    }

    @Test
    fun aTaskThatIsOpenAgainIsNotShownAsDone() {
        val task = task(1, "a", "2026-12-22")
        assertEquals(listOf("a"), content(WidgetChoice.OfList(1), listOf(task), listOf(task)).titles())
        // Edited after it was reopened in the app.
        val renamed = task.copy(title = "b")
        assertEquals(listOf("b"), content(WidgetChoice.OfList(1), listOf(renamed), listOf(task)).titles())
    }

    @Test
    fun aHundredRowsAreShownAndTheRestIsInTheApp() {
        val open = List(101) { task(it + 1L, "$it", "2026-12-22") }
        val all = content(WidgetChoice.Today, open)!!
        assertEquals(100, all.rows.size)
        assertTrue(all.more)
        assertFalse(content(WidgetChoice.Today, open.drop(1))!!.more)
    }

    @Test
    fun aDeletedListHasNoContent() = assertNull(content(WidgetChoice.OfList(9), emptyList()))

    @Test
    fun itChangesWhenSomethingBecomesOverdueAndAtMidnight() {
        val due = listOf(
            task(1, "a", "2026-12-22", "20:00"), task(2, "b", "2026-12-22", "18:00"), task(3, "c", "2026-12-22"),
        )
        fun next(at: String) = nextWidgetChange(due, LocalDateTime.parse(at)).toString()
        assertEquals("2026-12-22T18:00", next("2026-12-22T17:00"))
        assertEquals("2026-12-22T20:00", next("2026-12-22T18:00"))
        assertEquals("2026-12-23T00:00", next("2026-12-22T21:00"))
        assertEquals("2026-12-22T00:00", next("2026-12-21T21:00"))
    }

    @Test
    fun aRecurringOneStaysUnderTheFingerInEveryOrder() {
        val before = task(1, "Müll", "2026-12-21", list = 2)
        val open = listOf(task(2, "Akte", list = 2), task(1, "Müll", "2026-12-28", list = 2), task(3, "Zebra", list = 2))
        for (order in listOf(SortOrder.TITLE, SortOrder.NEWEST, SortOrder.OLDEST)) {
            val sorted = lists.map { it.copy(sortOrder = order) }
            val rows = widgetContent(WidgetChoice.OfList(2), sorted, open, listOf(before), now, Collator.getInstance(Locale.GERMANY), "de")
            assertEquals("$order", listOf("(Müll)", "Müll"), rows.titles().filter { "Müll" in it })
        }
    }

    @Test
    fun aListHasWhatIsOverdueByItsTimeFirst() {
        val open = listOf(task(1, "heute", "2026-12-22"), task(2, "vorbei", "2026-12-22", "09:00"))

        assertEquals(listOf("vorbei", "heute"), content(WidgetChoice.OfList(1), open).titles())
    }

    @Test
    fun aShoppingListIsInTheOrderOfItsDepartments() {
        val order = listOf(Department.DRINKS, Department.PRODUCE) + (Department.entries - Department.DRINKS - Department.PRODUCE)
        val shop = TaskList(3, "3", "Einkauf", createdAt = Instant.EPOCH, kind = ListKind.SHOPPING, departments = order)
        fun good(id: Long, title: String, department: Department?) = task(id, title, list = 3).copy(department = department)
        val open = listOf(
            good(1, "6 Äpfel", Department.PRODUCE), good(2, "Kerzen", null), good(3, "2 Birnen", Department.PRODUCE),
            good(4, "Saft", Department.DRINKS),
        )
        val content = widgetContent(
            WidgetChoice.OfList(3), lists + shop, open, emptyList(), now, Collator.getInstance(Locale.GERMANY), "de",
        )
        assertEquals(listOf("Saft", "6 Äpfel", "2 Birnen", "Kerzen"), content.titles())
    }
}
