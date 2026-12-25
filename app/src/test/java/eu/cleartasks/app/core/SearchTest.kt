package eu.cleartasks.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class SearchTest {
    private var ids = 0L

    private fun task(
        title: String,
        note: String = "",
        date: String? = null,
        important: Boolean = false,
        completed: String? = null,
    ) = Task(
        id = ++ids,
        uid = title,
        listId = 1,
        title = title,
        note = note,
        due = date?.let { Due(LocalDate.parse(it)) },
        important = important,
        createdAt = Instant.EPOCH,
        modifiedAt = Instant.EPOCH,
        completedAt = completed?.let(Instant::parse),
    )

    private fun found(query: String, vararg tasks: Task) = Searchable(tasks.toList()).search(query).open.map { it.title }

    @Test
    fun accentsAndCaseDoNotMatterButUmlautsAreNotWrittenOut() {
        assertEquals(listOf("Café"), found("cafe", task("Café"), task("Tee")))
        assertEquals(listOf("Cafe"), found("CAFÉ", task("Cafe")))
        // Written as a letter and an accent of its own, as files of other systems do.
        assertEquals(listOf("Cafe\u0301s"), found("cafés", task("Cafe\u0301s")))
        assertEquals(listOf("Straße fegen"), found("STRASSE", task("Straße fegen")))
        assertEquals(listOf("Strasse fegen"), found("straße", task("Strasse fegen")))
        assertEquals(listOf("Müll"), found("mull", task("Müll")))
        assertEquals(emptyList<String>(), found("muell", task("Müll")))
    }

    @Test
    fun everyWordHasToBeSomewhereInTitleOrNote() {
        val tasks = arrayOf(
            task("Milch einkaufen"),
            task("Einkaufen", note = "Brot\nMilch"),
            task("Milch"),
            task("Kaufhaus"),
        )
        assertEquals(setOf("Milch einkaufen", "Einkaufen"), found("kauf milch", *tasks).toSet())
        // Not across the seam between title and note.
        assertEquals(emptyList<String>(), found("ab", task("a", note = "b")))
    }

    @Test
    fun nothingIsFoundWithoutAWord() {
        assertEquals(SearchHits(emptyList(), emptyList()), Searchable(listOf(task("a"))).search(" \t "))
    }

    @Test
    fun openOnesComeByDueDateImportantFirstAndDoneOnesNewestFirst() {
        val hits = Searchable(
            listOf(
                task("x ohne"),
                task("x später", date = "2026-12-30"),
                task("x bald", date = "2026-12-24"),
                task("x wichtig", important = true),
                task("x alt", completed = "2026-12-01T10:00:00Z"),
                task("x neu", completed = "2026-12-02T10:00:00Z"),
            ),
        ).search("x")
        assertEquals(listOf("x wichtig", "x bald", "x später", "x ohne"), hits.open.map { it.title })
        assertEquals(listOf("x neu", "x alt"), hits.done.map { it.title })
    }

    @Test
    fun theNoteShowsTheLineWithTheHit() {
        val task = task("Einkaufen", note = "Brot\n\n  Frische Milch \nMilch")
        assertEquals("Frische Milch", matchingNoteLine(task, "milch"))
        assertEquals("Frische Milch", matchingNoteLine(task, "kauf milch"))
        assertNull(matchingNoteLine(task, "einkauf"))
        assertNull(matchingNoteLine(task, " "))
    }

    private fun Task.with(vararg subtasks: String) =
        copy(subtasks = subtasks.map { Subtask(it, it, null, Instant.EPOCH, Instant.EPOCH) })

    @Test
    fun subtasksAreFoundToo() {
        val holiday = task("Urlaub vorbereiten", note = "Hotel").with("Koffer holen", "Pass suchen")
        assertEquals(listOf("Urlaub vorbereiten"), found("Pass", holiday, task("Milch")))
        assertEquals(listOf("Urlaub vorbereiten"), found("urlaub koffer pass hotel", holiday))
        // Not across the seams between them.
        assertEquals(emptyList<String>(), found("holenpass", holiday))
    }

    @Test
    fun theSubtaskFoundIsTheFirstWithAWordTheTitleLacks() {
        val holiday = task("Urlaub vorbereiten").with("Urlaub eintragen", "Koffer holen", "Pass suchen", "Pass kopieren")
        assertEquals("Pass suchen", matchingSubtask(holiday, "urlaub pass")?.title)
        assertNull(matchingSubtask(holiday, "urlaub"))
        assertNull(matchingSubtask(holiday, "hotel"))
        assertNull(matchingSubtask(holiday, " "))
    }

    private fun Task.tagged(vararg names: String) = copy(tags = names.toList())

    @Test
    fun tagAndWordMustBothFit() {
        val tasks = Searchable(
            listOf(
                task("Oma anrufen").tagged("Familie", "Reise"),
                task("Oma malen"),
                task("Zoo").tagged("Familie"),
                task("Fertig", completed = "2026-12-01T10:00:00Z").tagged("Familie"),
            ),
        )
        assertEquals(listOf("Oma anrufen"), tasks.search("oma", setOf("familie")).open.map { it.title })
        val all = tasks.search(" ", setOf("familie"))
        assertEquals(listOf("Oma anrufen", "Zoo"), all.open.map { it.title })
        assertEquals(listOf("Fertig"), all.done.map { it.title })
        assertEquals(listOf("Oma anrufen"), tasks.search("", setOf("familie", "reise")).open.map { it.title })
        // The whole tag, not a part of it.
        assertEquals(emptyList<Task>(), tasks.search("", setOf("fam")).open)
    }

    @Test
    fun tagsAreFoundAsText() {
        val task = task("Zoo").tagged("Familie", "Reise")
        assertEquals(listOf("Zoo"), found("fam", task))
        assertEquals(listOf("Zoo"), found("#fam reise", task))
        assertEquals(emptyList<String>(), found("#ilie", task))
        assertEquals(emptyList<String>(), found("familiereise", task))
    }
}
