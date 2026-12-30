package eu.cleartasks.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedTextTest {
    private fun assertShared(title: String, note: String, subject: String?, text: String?) =
        assertEquals(SharedText(title, note), sharedText(subject, text))

    @Test
    fun `the first line is the title and the rest the note`() {
        assertShared("Milk", "", null, "Milk")
        assertShared("Trip", "Passport\n\nTickets", null, "\n  Trip \r\nPassport\n\nTickets\n")
        assertShared("https://example.org/a", "", null, "https://example.org/a")
    }

    @Test
    fun `a subject is the title and the whole text the note`() {
        assertShared("An article", "https://example.org/a", " An article ", "https://example.org/a")
        assertShared("Two lines", "Text", "Two\nlines", "Text")
        assertShared("Only this", "", "Only this", null)
    }

    @Test
    fun `what the subject says is not said again`() {
        assertShared("An article", "https://example.org/a", "An article", "An article\nhttps://example.org/a")
        assertShared("An article", "", "An article", "An article")
    }

    @Test
    fun `nothing makes no task`() {
        assertNull(sharedText(null, null))
        assertNull(sharedText(" ", "\n "))
    }

    @Test
    fun `a paragraph is shortened as the title and stays whole in the note`() {
        val long = "word ".repeat(100).trim()
        val shared = sharedText(null, "$long\nMore")!!
        assertTrue(shared.title.length <= MAX_SHARED_TITLE)
        assertTrue(shared.title.endsWith("word…"))
        assertEquals("$long\nMore", shared.note)
        assertEquals("x".repeat(MAX_SHARED_TITLE - 1) + "…", sharedText(null, "x".repeat(500))!!.title)
    }

    @Test
    fun `the note keeps to its limit`() =
        assertEquals(MAX_NOTE_LENGTH, sharedText("Book", "x".repeat(MAX_NOTE_LENGTH + 5))!!.note.length)
}
