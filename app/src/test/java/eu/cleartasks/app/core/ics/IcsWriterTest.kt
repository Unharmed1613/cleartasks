package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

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
        writeIcs(listOf(privat), listOf(task), defaultTime, now).split("\r\n")

    @Test
    fun `a task with everything`() {
        val expected = """
            BEGIN:VCALENDAR
            VERSION:2.0
            PRODID:-//clearapps//cleartasks//EN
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

        assertEquals(expected, writeIcs(listOf(privat), listOf(trash), nine, now))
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
        val text = writeIcs(listOf(privat.copy(color = null)), listOf(bare), nine, now)

        for (absent in listOf("DESCRIPTION", "X-COLOR", "\nDUE:", "\nDUE;", "VALARM", "RRULE", "DTSTART", "SNOOZE", "POSITION")) {
            assertFalse(absent, absent in text)
        }
        assertTrue("PRIORITY:0\r\n" in text)
        assertFalse("VALARM", "VALARM" in lines(trash.copy(remind = false)).joinToString())
    }

    @Test
    fun `the user's own order`() {
        assertTrue("X-CLEARTASKS-POSITION:-3" in lines(trash.copy(position = -3)))
        assertTrue("X-SORT=MANUAL:" in writeIcs(listOf(privat.copy(sortOrder = SortOrder.MANUAL)), emptyList(), nine, now))
    }

    @Test
    fun `an empty list is there with its name escaped`() {
        val text = writeIcs(listOf(privat.copy(name = "Haus, Hof; mehr", sortOrder = SortOrder.TITLE)), emptyList(), nine, now)

        assertTrue("X-CLEARTASKS-LISTDEF;X-UID=\"l1\";X-COLOR=RED;X-SORT=TITLE:Haus\\, Hof\\; mehr\r\n" in text)
        assertFalse("VTODO" in text)
    }
}
