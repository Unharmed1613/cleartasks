package eu.cleartasks.app.core.ics

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.MAX_NOTE_LENGTH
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
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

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
                due = due("2026-12-31", "18:30"), recurrence = Recurrence(Frequency.MONTHLY, 2, monthDay = 31, fromDone = true),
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

        val file = file(writeIcs(lists, tasks, emptyList(), LocalTime.of(9, 0), now))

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
        assertEquals(mapOf(Loss.RECURRENCE to 1), losses("DUE:20261224\nRRULE:FREQ=DAILY;COUNT=0"))
        assertEquals(mapOf(Loss.RECURRENCE to 1), losses("DUE:20261224\nRDATE:20261225"))
        assertEquals(mapOf(Loss.EXCEPTION to 1), losses("DUE:20261224\nRRULE:FREQ=DAILY\nEXDATE:20261225"))
        assertEquals(mapOf(Loss.TAGS to 1), losses("CATEGORIES:a\nCATEGORIES:12\nATTACH:https://example.org"))
        assertEquals(mapOf(Loss.TAGS to 1), losses("CATEGORIES:" + (1..11).joinToString(",") { "t$it" }))
        assertEquals(emptyMap<Loss, Int>(), losses("CATEGORIES:" + (1..10).joinToString(",") { "t$it" } + ",T1, "))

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
        assertEquals(listOf(listOf("Besorgung", "Stadt"), emptyList(), emptyList()), file.tasks.map { it.tags })
        assertEquals(listOf(null, "4358124096712234567", null), file.tasks.map { it.parentUid })
        assertEquals(emptyMap<Loss, Int>(), file.losses)
        assertFalse(file.complete)
    }

    @Test
    fun `a file in the style of Nextcloud`() {
        val file = sample("nextcloud")
        assertEquals("Haushalt", file.calendarName)
        assertEquals(listOf("Heizung ablesen", "Filter wechseln", "Filter kaufen"), file.tasks.map { it.title })
        assertEquals(listOf(due("2027-01-04", "09:00"), null, null), file.tasks.map { it.due })
        assertEquals(listOf(null, null, "0b1f2c1e-6a5a-4a57-9d1c-1d7c0a4be002"), file.tasks.map { it.parentUid })
        assertEquals(
            "Zählerstand notieren und an die Hausverwaltung schicken, Formular liegt im Flur",
            file.tasks[0].note,
        )
        // Without a zone it is the time of the phone.
        assertEquals(listOf(null, Instant.parse("2026-12-05T11:00:00Z"), null), file.tasks.map { it.completedAt })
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

    @Test
    fun `whose subtask it is`() {
        assertEquals("a,b", one("RELATED-TO;RELTYPE=PARENT:a\\,b").parentUid)
        assertEquals("x", one("RELATED-TO:x").parentUid)
        assertEquals("y", one("RELATED-TO;RELTYPE=SIBLING:x\nRELATED-TO:y").parentUid)
        assertNull(one("RELATED-TO;RELTYPE=CHILD:x").parentUid)
        assertNull(one("RELATED-TO: ").parentUid)
        assertEquals(3, one("X-CLEARTASKS-SUBPOSITION:3").subPosition)
    }

    @Test
    fun `tags as the app can have them`() {
        assertEquals(listOf("Garten", "Im_Haus", "a1"), one("CATEGORIES:Garten,Im Haus\nCATEGORIES:garten,#a1,7").tags)
        assertEquals(listOf("ab"), one("CATEGORIES:a\\,b").tags)
    }

    @Test
    fun `what version 1_4 writes comes back`() {
        val at = Instant.parse("2026-12-20T08:00:00Z")
        val order = Department.entries.reversed()
        val lists = listOf(
            TaskList(1, "l1", "Aufgaben", createdAt = at),
            TaskList(2, "l2", "Einkauf", createdAt = at, kind = ListKind.SHOPPING, departments = order),
        )
        val rule = Recurrence(Frequency.DAILY, end = RecurrenceEnd.OnDate(LocalDate.parse("2027-01-31")))
        val subtasks = listOf(Subtask("s1", "Eins", at, at, at), Subtask("s2", "Zwei", null, at, at))
        val tasks = listOf(
            Task(1, "t1", 1, "Packen", due("2026-12-24", "18:00"), rule, createdAt = at, modifiedAt = at, subtasks = subtasks, tags = listOf("Reise")),
            Task(2, "e1", 2, "2 l Milch", createdAt = at, modifiedAt = at, department = Department.CHILLED),
        )
        val goods = listOf(
            Good("milch", "Milch", null, at, at.plusSeconds(3)),
            Good("creme, rot", "Crème, rot", Department.BABY_PET, at, null, forgotten = true),
        )

        val file = file(writeIcs(lists, tasks, goods, LocalTime.of(9, 0), now))

        assertTrue(file.complete)
        assertEquals(goods, file.goods)
        assertEquals(listOf(ListKind.TASKS to Department.entries.toList(), ListKind.SHOPPING to order), file.lists.map { it.kind to it.departments })
        assertEquals(listOf(null, "t1", "t1", null), file.tasks.map { it.parentUid })
        assertEquals(listOf(null, 0, 1, null), file.tasks.map { it.subPosition })
        assertEquals(listOf(at, null), file.tasks.slice(1..2).map { it.completedAt })
        assertEquals(rule to listOf("Reise"), file.tasks[0].let { it.recurrence to it.tags })
        assertEquals(Department.CHILLED, file.tasks[3].department)
        assertEquals(emptyMap<Loss, Int>(), file.losses)
    }

    @Test
    fun `goods and lists with nonsense in them`() {
        fun calendar(line: String) = file("BEGIN:VCALENDAR\nX-CLEARTASKS-LISTDEF;X-UID=l:Leer\n$line\nEND:VCALENDAR")
        assertEquals(emptyList<Good>(), calendar("X-CLEARTASKS-GOOD:Milch").goods)
        assertEquals(emptyList<Good>(), calendar("X-CLEARTASKS-GOOD;X-ENTERED=20261220T080000Z: ").goods)
        assertEquals(null, calendar("X-CLEARTASKS-GOOD;X-DEPARTMENT=FOO;X-ENTERED=20261220T080000Z:Milch").goods.single().department)
        assertFalse(calendar("X-CLEARTASKS-FORMAT:1").complete)
        assertFalse(calendar("X-CLEARTASKS-FORMAT:zwei").complete)
        // A later format is understood as far as it goes.
        assertTrue(calendar("X-CLEARTASKS-FORMAT:3").complete)
        val list = calendar("X-CLEARTASKS-LISTDEF;X-UID=m;X-KIND=SHOPPING;X-DEPARTMENTS=\"DRINKS,FOO,DRINKS\":Markt").lists[1]
        assertEquals(listOf(Department.DRINKS) + (Department.entries - Department.DRINKS), list.departments)
    }

    @Test
    fun `files of version 1_2 and 1_3`() {
        for (version in listOf("1.2", "1.3")) {
            val file = sample("cleartasks-$version")
            assertEquals(listOf("Müll rausbringen", "Steuer abgeben", "Milch"), file.tasks.map { it.title })
            assertEquals(listOf(ListKind.TASKS, ListKind.TASKS), file.lists.map { it.kind })
            assertEquals(emptyMap<Loss, Int>(), file.losses)
            assertFalse(file.complete)
        }
        assertEquals(listOf(-1L, -2L, null), sample("cleartasks-1.3").tasks.map { it.position })
    }
}
