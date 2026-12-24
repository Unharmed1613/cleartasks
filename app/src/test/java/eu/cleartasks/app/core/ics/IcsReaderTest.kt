package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.MAX_NOTE_LENGTH
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

class IcsReaderTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val now = Instant.parse("2026-12-23T09:00:00Z")

    private fun read(text: String) = readIcs(text, zone, now)

    private fun file(text: String) = (read(text) as IcsResult.Ok).file

    /** A calendar of tasks, each given by its lines. */
    private fun calendar(vararg todos: String) = "BEGIN:VCALENDAR\r\nVERSION:2.0\r\n" +
        todos.joinToString("") { "BEGIN:VTODO\r\n${it.trimIndent().replace("\n", "\r\n")}\r\nEND:VTODO\r\n" } +
        "END:VCALENDAR\r\n"

    private fun todo(lines: String) = file(calendar("UID:u\nSUMMARY:Brief\n" + lines.trimIndent()))

    private fun one(lines: String) = todo(lines).tasks.single()

    private fun due(date: String, time: String? = null) = Due(LocalDate.parse(date), time?.let(LocalTime::parse))

    private fun Instant.seconds() = truncatedTo(ChronoUnit.SECONDS)

    @Test
    fun `what cleartasks writes comes back`() {
        val stamp = Instant.parse("2026-12-20T08:00:00.789Z")
        val lists = listOf(
            TaskList(1, "l1", "Einkauf", SortOrder.TITLE, stamp, ListColor.TEAL),
            TaskList(2, "l2", "Einkauf", SortOrder.DUE, stamp),
            TaskList(3, "l3", "Leer; \\ und, \"so\" 😀", SortOrder.NEWEST, stamp, ListColor.PINK),
        )
        val tasks = listOf(
            Task(
                id = 1, uid = "t1", listId = 1, title = "Müll: raus; oder, \\nicht\\ 😀".repeat(5),
                due = due("2026-12-31", "18:30"), recurrence = Recurrence(Frequency.MONTHLY, 2, monthDay = 31),
                remind = true, createdAt = stamp, modifiedAt = stamp.plusSeconds(5), important = true,
                note = "Zeile 1\n\n  Zeile, 3; \\n ü".repeat(20),
            ),
            Task(
                id = 2, uid = "t2", listId = 2, title = "Fertig", due = due("2026-12-01"), remind = true,
                createdAt = stamp, modifiedAt = stamp, completedAt = stamp.plusSeconds(9),
            ),
            Task(
                id = 3, uid = "t3", listId = 2, title = "Wöchentlich", due = due("2026-12-24"),
                recurrence = Recurrence(Frequency.WEEKLY, weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY)),
                createdAt = stamp, modifiedAt = stamp,
            ),
            Task(id = 4, uid = "t4", listId = 1, title = "Nur ein Titel", position = -7, createdAt = stamp, modifiedAt = stamp),
        )

        val file = file(writeIcs(lists, tasks, LocalTime.of(9, 0), now))

        assertEquals(lists.map { IcsList(it.uid, it.name, it.color, it.sortOrder) }, file.lists)
        assertEquals(
            tasks.map { task ->
                IcsTask(
                    task.uid, lists.first { it.id == task.listId }.uid, task.title, task.note, task.due,
                    task.recurrence, task.remind, task.important, task.completedAt?.seconds(),
                    task.createdAt.seconds(), task.modifiedAt.seconds(), task.position,
                )
            },
            file.tasks,
        )
        assertEquals(emptyMap<Loss, Int>(), file.losses)
        assertNull(file.calendarName)
    }

    @Test
    fun `due dates become local time`() {
        assertEquals(due("2026-12-24", "18:00"), one("DUE:20261224T170000Z").due)
        assertEquals(due("2026-12-24", "18:00"), one("DUE;TZID=America/New_York:20261224T120000").due)
        assertEquals(due("2026-12-24", "12:00"), one("DUE:20261224T120000").due)
        assertEquals(due("2026-12-24"), one("DUE;VALUE=DATE:20261224").due)
        assertEquals(due("2026-12-24"), one("DUE:20261224").due)
        assertEquals(
            due("2026-12-24", "18:00"),
            one("DUE;TZID=/freeassociation.sourceforge.net/America/New_York:20261224T120000").due,
        )
        val unknown = todo("DUE;TZID=Foo/Bar:20261224T120000")
        assertEquals(due("2026-12-24", "12:00"), unknown.tasks.single().due)
        assertEquals(mapOf(Loss.TIME_ZONE to 1), unknown.losses)
    }

    @Test
    fun `priorities from 1 to 4 are important`() {
        for ((priority, important) in listOf(0 to false, 1 to true, 4 to true, 5 to false, 9 to false)) {
            assertEquals("$priority", important, one("PRIORITY:$priority").important)
        }
    }

    @Test
    fun `what counts as done`() {
        val modified = Instant.parse("2026-12-20T08:00:00Z")
        assertEquals(modified, one("STATUS:CANCELLED\nLAST-MODIFIED:20261220T080000Z").completedAt)
        assertEquals(now, one("STATUS:CANCELLED").completedAt)
        assertEquals(modified, one("COMPLETED:20261220T080000Z").completedAt)
        assertNull(one("STATUS:NEEDS-ACTION\nCOMPLETED:20261220T080000Z").completedAt)
        assertNull(one("STATUS:IN-PROCESS").completedAt)
        val done = todo("STATUS:COMPLETED\nDUE:20261224\nRRULE:FREQ=DAILY")
        assertNull(done.tasks.single().recurrence)
        assertEquals(emptyMap<Loss, Int>(), done.losses)
    }

    @Test
    fun `without a title the note gives one`() {
        val file = file(
            calendar(
                "UID:1\nDESCRIPTION:\\n  \\nErste Zeile\\nZweite",
                "UID:2\nSUMMARY: ",
                "UID:3\nDUE:morgen\nSUMMARY:Kaputt",
                "UID:4\nSUMMARY:Gut",
            ),
        )
        assertEquals(listOf("Erste Zeile", "Gut"), file.tasks.map { it.title })
        assertEquals(mapOf(Loss.UNTITLED to 1, Loss.UNREADABLE to 1), file.losses)
    }

    @Test
    fun `what cannot be taken over is counted`() {
        fun losses(lines: String) = todo(lines).losses
        assertEquals(mapOf(Loss.RECURRENCE to 1), losses("RRULE:FREQ=DAILY"))
        assertEquals(mapOf(Loss.RECURRENCE to 1), losses("DUE:20261224\nRRULE:FREQ=DAILY;COUNT=3"))
        assertEquals(mapOf(Loss.RECURRENCE to 1), losses("DUE:20261224\nRDATE:20261225"))
        assertEquals(mapOf(Loss.EXCEPTION to 1), losses("DUE:20261224\nRRULE:FREQ=DAILY\nEXDATE:20261225"))
        assertEquals(mapOf(Loss.SUBTASK to 1), losses("RELATED-TO:x"))
        assertEquals(emptyMap<Loss, Int>(), losses("RELATED-TO;RELTYPE=CHILD:x"))
        assertEquals(mapOf(Loss.TAGS to 1), losses("CATEGORIES:a\nCATEGORIES:b\nATTACH:https://example.org"))

        val long = todo("DESCRIPTION:" + "x".repeat(12_000))
        assertEquals(MAX_NOTE_LENGTH, long.tasks.single().note.length)
        assertEquals(mapOf(Loss.NOTE_CUT to 1), long.losses)

        val series = file(calendar("UID:u\nSUMMARY:Serie", "UID:u\nRECURRENCE-ID:20261224\nSUMMARY:Ausnahme"))
        assertEquals(listOf("Serie"), series.tasks.map { it.title })
        assertEquals(mapOf(Loss.EXCEPTION to 1), series.losses)
    }

    @Test
    fun `an alarm turns reminding on and loses its own time`() {
        fun alarm(trigger: String, due: String = "DUE:20261224T180000", more: String = "") =
            todo("$due\n${more}BEGIN:VALARM\nACTION:DISPLAY\n$trigger\nEND:VALARM")

        fun check(file: IcsFile, remind: Boolean, lost: Boolean) {
            assertEquals(remind, file.tasks.single().remind)
            assertEquals(if (lost) mapOf(Loss.ALARM_TIME to 1) else emptyMap(), file.losses)
        }
        check(alarm("TRIGGER;RELATED=END:-PT15M"), remind = true, lost = true)
        check(alarm("TRIGGER;RELATED=END:PT0S"), remind = true, lost = false)
        check(alarm("TRIGGER:-P0D"), remind = true, lost = false)
        check(alarm("TRIGGER;VALUE=DATE-TIME:20261224T170000Z"), remind = true, lost = false)
        check(alarm("TRIGGER;VALUE=DATE-TIME:20261224T160000Z"), remind = true, lost = true)
        check(alarm("TRIGGER:PT0S", more = "DTSTART:20261224T080000\n"), remind = true, lost = true)
        check(alarm("TRIGGER:PT0S", due = "PRIORITY:0"), remind = false, lost = true)
        check(alarm("TRIGGER;RELATED=END:PT9H", "DUE:20261224", "X-CLEARTASKS-LIST:l\n"), remind = true, lost = false)
        check(todo("DUE:20261224T180000"), remind = false, lost = false)
    }

    @Test
    fun `of one uid the newest version counts`() {
        val file = file(
            calendar(
                "UID:u\nSUMMARY:Alt\nLAST-MODIFIED:20261220T080000Z\nCATEGORIES:x",
                "UID:u\nSUMMARY:Neu\nLAST-MODIFIED:20261221T080000Z",
                "UID:u\nSUMMARY:Ohne",
            ),
        )
        assertEquals(listOf("Neu"), file.tasks.map { it.title })
        assertEquals(emptyMap<Loss, Int>(), file.losses)
    }

    @Test
    fun `without a uid the content gives a lasting one`() {
        fun uid(lines: String) = file(calendar(lines)).tasks.single().uid
        val first = uid("SUMMARY:Brief\nDTSTAMP:20261220T080000Z")
        assertEquals(first, uid("SUMMARY:Brief\nDTSTAMP:20261221T080000Z"))
        assertNotEquals(first, uid("SUMMARY:Paket"))
    }

    @Test
    fun `loose files are read too`() {
        val text = "\uFEFFbegin:vcalendar\nx-wr-calname:Erste\nbegin:x-own\nfoo:bar\nend:x-own\n" +
            "begin:vtodo\nuid:1\nsummary:Eins\nend:vtodo\nend:vcalendar\n" +
            "BEGIN:VCALENDAR\nX-WR-CALNAME:Zweite\nBEGIN:VTODO\nUID:2\nSUMMARY:Zwei\nkaputte Zeile\nEND:VTODO\nEND:VCALENDAR"
        val file = file(text)
        assertEquals("Erste", file.calendarName)
        assertEquals(listOf("Eins", "Zwei"), file.tasks.map { it.title })
    }

    @Test
    fun `files that are refused`() {
        val good = calendar("UID:u\nSUMMARY:Brief")
        assertEquals(IcsResult.Incomplete, read(good.replace("END:VCALENDAR\r\n", "")))
        assertEquals(IcsResult.Incomplete, read(good.replace("END:VTODO\r\n", "")))
        assertEquals(IcsResult.Incomplete, read(good.take(good.length / 2)))
        for (text in listOf("", " \r\n", "<!DOCTYPE html><html></html>", "PK\u0003\u0004\u0000\uFFFD\n\u0001", "BEGIN:VCARD\nEND:VCARD")) {
            assertEquals(text, IcsResult.NotACalendar, read(text))
        }
        val event = "BEGIN:VCALENDAR\nBEGIN:VEVENT\nUID:1\nEND:VEVENT\nEND:VCALENDAR"
        assertEquals(IcsResult.NoTasks, read(event))
        assertEquals(1, file("BEGIN:VCALENDAR\nX-CLEARTASKS-LISTDEF;X-UID=l:Leer\nEND:VCALENDAR").lists.size)
        assertEquals(mapOf(Loss.UNREADABLE to 1), file(calendar("SUMMARY:x\nDUE:bald")).losses)
    }

    private fun sample(name: String) =
        file(javaClass.getResource("/ics/$name.ics")!!.readText())

    @Test
    fun `a file in the style of Tasks_org`() {
        val file = sample("tasksorg")
        assertNull(file.calendarName)
        assertEquals(listOf("Fahrrad zur Werkstatt", "Ventil kaufen", "Blumen gießen"), file.tasks.map { it.title })
        assertEquals(listOf(due("2026-12-29", "17:30"), null, due("2026-12-27")), file.tasks.map { it.due })
        assertEquals("Bremse vorne, Licht hinten", file.tasks[0].note)
        assertEquals(listOf(true, false, false), file.tasks.map { it.important })
        assertEquals(listOf(true, false, false), file.tasks.map { it.remind })
        assertEquals(Recurrence(Frequency.WEEKLY, 2, setOf(DayOfWeek.SUNDAY)), file.tasks[2].recurrence)
        assertEquals(mapOf(Loss.SUBTASK to 1, Loss.TAGS to 1), file.losses)
    }

    @Test
    fun `a file in the style of Nextcloud`() {
        val file = sample("nextcloud")
        assertEquals("Haushalt", file.calendarName)
        assertEquals(listOf("Heizung ablesen", "Filter wechseln"), file.tasks.map { it.title })
        assertEquals(listOf(due("2027-01-04", "09:00"), null), file.tasks.map { it.due })
        assertEquals(
            "Zählerstand notieren und an die Hausverwaltung schicken, Formular liegt im Flur",
            file.tasks[0].note,
        )
        // Without a zone it is the time of the phone.
        assertEquals(listOf(null, Instant.parse("2026-12-05T11:00:00Z")), file.tasks.map { it.completedAt })
        assertEquals(mapOf(Loss.RECURRENCE to 1, Loss.ALARM_TIME to 1), file.losses)
    }

    @Test
    fun `a file in the style of Apple`() {
        val file = sample("apple")
        assertEquals("Einkauf", file.calendarName)
        assertEquals(listOf("Geschenkpapier", "Kerzen"), file.tasks.map { it.title })
        assertEquals(listOf(due("2026-12-23", "18:00"), null), file.tasks.map { it.due })
        assertEquals(listOf(true, false), file.tasks.map { it.remind })
        assertEquals(listOf(false, true), file.tasks.map { it.important })
        assertEquals(mapOf(Loss.TAGS to 1, Loss.EVENT to 1), file.losses)
    }

    @Test
    fun `a place that is no number is none`() {
        assertEquals(12L, one("X-CLEARTASKS-POSITION:12").position)
        for (value in listOf("", "first", "1.5", "99999999999999999999")) {
            assertNull(value, one("X-CLEARTASKS-POSITION:$value").position)
        }
        assertNull(one("PRIORITY:0").position)
    }
}
