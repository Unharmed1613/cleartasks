package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.RecurrenceEnd
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.core.shopping.Good
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IcsWriterTest {
    private val now = Instant.parse("2026-12-23T09:00:00.500Z")
    private val nine = LocalTime.of(9, 0)
    private val privat = TaskList(id = 1, uid = "l1", name = "Privat", createdAt = now, color = ListColor.RED)
    private val trash = Task(
        id = 5,
        uid = "t1",
        listId = 1,
        title = "Müll",
        due = Due(LocalDate.parse("2026-12-24")),
        recurrence = Recurrence(Frequency.WEEKLY, weekdays = setOf(DayOfWeek.THURSDAY)),
        remind = true,
        createdAt = Instant.parse("2026-12-20T08:00:00.999Z"),
        modifiedAt = Instant.parse("2026-12-21T08:00:00Z"),
        important = true,
        note = "blaue Tonne",
    )

    private fun lines(task: Task, defaultTime: LocalTime = nine) =
        writeIcs(listOf(privat), listOf(task), emptyList(), defaultTime, now).split("\r\n")

    @Test
    fun `a task with everything`() {
        val expected = """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//clearapps//cleartasks//EN
            X-CLEARTASKS-FORMAT:2
            X-CLEARTASKS-LISTDEF;X-UID="l1";X-COLOR=RED;X-SORT=DUE:Privat
            BEGIN:VTODO
            UID:t1
            DTSTAMP:20261223T090000Z
            CREATED:20261220T080000Z
            LAST-MODIFIED:20261221T080000Z
            SUMMARY:Müll
            DESCRIPTION:blaue Tonne
            DUE;VALUE=DATE:20261224
            RRULE:FREQ=WEEKLY;INTERVAL=1;WKST=MO;BYDAY=TH
            PRIORITY:1
            STATUS:NEEDS-ACTION
            X-CLEARTASKS-LIST:l1
            BEGIN:VALARM
            ACTION:DISPLAY
            DESCRIPTION:Müll
            TRIGGER;RELATED=END:PT9H
            END:VALARM
            END:VTODO
            END:VCALENDAR
        """.trimIndent().lines().joinToString("") { "$it\r\n" }

        assertEquals(expected, writeIcs(listOf(privat), listOf(trash), emptyList(), nine, now))
    }

    @Test
    fun `the reminder comes with the time, or at the default time`() {
        val timed = lines(trash.copy(due = Due(LocalDate.parse("2026-12-24"), LocalTime.of(18, 0))))
        assertTrue("DUE:20261224T180000" in timed)
        assertTrue("TRIGGER;RELATED=END:PT0S" in timed)
        assertTrue("TRIGGER;RELATED=END:PT7H30M" in lines(trash, LocalTime.of(7, 30)))
    }

    @Test
    fun `a done task`() {
        val done = lines(trash.copy(completedAt = Instant.parse("2026-12-22T10:00:00Z"), recurrence = null))
        assertTrue("STATUS:COMPLETED" in done)
        assertTrue("COMPLETED:20261222T100000Z" in done)
        assertFalse("STATUS:NEEDS-ACTION" in done)
    }

    @Test
    fun `what a task does not have is not written`() {
        val bare = trash.copy(due = null, recurrence = null, remind = false, important = false, note = "", snoozedUntil = now)
        val text = writeIcs(listOf(privat.copy(color = null)), listOf(bare), emptyList(), nine, now)

        for (absent in listOf("DESCRIPTION", "X-COLOR", "\nDUE:", "\nDUE;", "VALARM", "RRULE", "DTSTART", "SNOOZE", "POSITION", "CATEGORIES", "DEPARTMENT", "RELATED-TO", "KIND")) {
            assertFalse(absent, absent in text)
        }
        assertTrue("PRIORITY:0\r\n" in text)
        assertFalse("VALARM", "VALARM" in lines(trash.copy(remind = false)).joinToString())
    }

    @Test
    fun `the user's own order`() {
        assertTrue("X-CLEARTASKS-POSITION:-3" in lines(trash.copy(position = -3)))
        assertTrue("X-SORT=MANUAL:" in writeIcs(listOf(privat.copy(sortOrder = SortOrder.MANUAL)), emptyList(), emptyList(), nine, now))
    }

    @Test
    fun `an empty list is there with its name escaped`() {
        val text = writeIcs(listOf(privat.copy(name = "Haus, Hof; mehr", sortOrder = SortOrder.TITLE)), emptyList(), emptyList(), nine, now)

        assertTrue("X-CLEARTASKS-LISTDEF;X-UID=\"l1\";X-COLOR=RED;X-SORT=TITLE:Haus\\, Hof\\; mehr\r\n" in text)
        assertFalse("VTODO" in text)
    }

    @Test
    fun `tags and the end of a recurrence`() {
        val rule = Recurrence(Frequency.DAILY, end = RecurrenceEnd.OnDate(LocalDate.parse("2027-03-31")))
        val due = Due(LocalDate.parse("2026-12-24"), LocalTime.of(18, 0))
        assertTrue("CATEGORIES:haus,Garten" in lines(trash.copy(tags = listOf("haus", "Garten"))))
        assertTrue("RRULE:FREQ=DAILY;INTERVAL=1;UNTIL=20270331T180000" in lines(trash.copy(due = due, recurrence = rule)))
        assertTrue("RRULE:FREQ=DAILY;INTERVAL=1;UNTIL=20270331" in lines(trash.copy(recurrence = rule)))
        assertTrue(
            "RRULE:FREQ=DAILY;INTERVAL=1;COUNT=3" in lines(trash.copy(recurrence = rule.copy(end = RecurrenceEnd.AfterCount(3)))),
        )
    }

    @Test
    fun `subtasks come behind their task`() {
        val at = Instant.parse("2026-12-21T08:00:00Z")
        val subtasks = listOf(Subtask("s1", "Tüte", at.plusSeconds(5), at, at), Subtask("s2", "Tonne, blau", null, at, at))
        val written = lines(trash.copy(subtasks = subtasks))
        val expected = """
            BEGIN:VTODO
            UID:s1
            DTSTAMP:20261223T090000Z
            CREATED:20261221T080000Z
            LAST-MODIFIED:20261221T080000Z
            SUMMARY:Tüte
            STATUS:COMPLETED
            COMPLETED:20261221T080005Z
            RELATED-TO:t1
            X-CLEARTASKS-LIST:l1
            X-CLEARTASKS-SUBPOSITION:0
            END:VTODO
            BEGIN:VTODO
            UID:s2
            DTSTAMP:20261223T090000Z
            CREATED:20261221T080000Z
            LAST-MODIFIED:20261221T080000Z
            SUMMARY:Tonne\, blau
            STATUS:NEEDS-ACTION
            RELATED-TO:t1
            X-CLEARTASKS-LIST:l1
            X-CLEARTASKS-SUBPOSITION:1
            END:VTODO
            END:VCALENDAR
        """.trimIndent().lines()
        assertEquals(expected, written.dropLast(1).takeLast(expected.size))
    }

    @Test
    fun `a shopping list and the goods`() {
        val order = listOf(Department.DRINKS) + (Department.entries - Department.DRINKS)
        val shop = privat.copy(color = null, kind = ListKind.SHOPPING, departments = order)
        val entry = Task(uid = "e", listId = 1, title = "2 Cola", createdAt = now, modifiedAt = now, department = Department.DRINKS)
        val goods = listOf(
            Good("cola", "Cola", Department.DRINKS, now, now.plusSeconds(1)),
            Good("salz; fein", "Salz; fein", null, now, null, forgotten = true),
        )
        val text = unfoldLines(writeIcs(listOf(shop), listOf(entry), goods, nine, now))
        val names = order.joinToString(",") { it.name }
        assertTrue("X-CLEARTASKS-LISTDEF;X-UID=\"l1\";X-SORT=DUE;X-KIND=SHOPPING;X-DEPARTMENTS=\"$names\":Privat" in text)
        assertTrue("X-CLEARTASKS-DEPARTMENT:DRINKS" in text)
        assertTrue("X-CLEARTASKS-GOOD;X-DEPARTMENT=DRINKS;X-ENTERED=20261223T090000Z;X-BOUGHT=20261223T090001Z:Cola" in text)
        assertTrue("X-CLEARTASKS-GOOD;X-ENTERED=20261223T090000Z;X-FORGOTTEN=TRUE:Salz\\; fein" in text)
    }
}
