package eu.cleartasks.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime

class TitleReaderTest {
    private val now = LocalDateTime.parse("2026-12-22T12:00")
    private val tomorrow = LocalDate.parse("2026-12-23")

    private fun read(title: String, ignoredTags: Set<String> = emptySet(), chosenTags: List<String> = emptyList()) =
        readTitle(title, "de", now, ignoredTags = ignoredTags, chosenTags = chosenTags)

    private fun check(title: String, left: String, date: LocalDate?, vararg tags: String) {
        val read = read(title)
        assertEquals(left, read.title)
        assertEquals(date, read.phrase?.date)
        assertEquals(tags.toList(), read.tags.map { it.name })
    }

    @Test
    fun dateAndTagsAreTakenOut() {
        check("Oma morgen anrufen #Familie", "Oma anrufen", tomorrow, "Familie")
        check("#Familie Oma anrufen, morgen", "Oma anrufen", tomorrow, "Familie")
        check("Oma anrufen", "Oma anrufen", null)
    }

    @Test
    fun aTagIsNoDate() = check("#morgen Bericht", "Bericht", null, "morgen")

    @Test
    fun aTitleOfNothingButTagsStays() {
        check("#Familie #Oma", "#Familie #Oma", null)
        check("#Familie #morgen", "#Familie #morgen", null)
        check("morgen #Familie", "morgen", null, "Familie")
    }

    @Test
    fun whatIsTooMuchStaysInTheTitle() {
        val eleven = (1..11).joinToString(" ") { "#t$it" }
        assertEquals("Bericht #t11", read("Bericht $eleven").title)
        assertEquals("Bericht", read("Bericht #a #A").title)
        val full = (1..10).map { "t$it" }
        assertEquals("Bericht #neu", read("Bericht #neu #T1", chosenTags = full).title)
    }

    @Test
    fun ignoredTagsStay() {
        val read = read("Oma #Familie #wichtig", ignoredTags = setOf("familie"))
        assertEquals("Oma #Familie", read.title)
        assertEquals(listOf("wichtig"), read.tags.map { it.name })
        assertNull(read.phrase)
    }

    @Test
    fun withoutTagsOnlyTheDateCounts() {
        val read = readTitle("Oma morgen #Familie", "de", now, withTags = false)
        assertEquals("Oma #Familie", read.title)
        assertEquals(tomorrow, read.phrase?.date)
    }
}
