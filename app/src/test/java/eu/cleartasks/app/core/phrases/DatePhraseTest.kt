package eu.cleartasks.app.core.phrases

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

class DatePhraseTest {
    @Test
    fun `a colon beside the phrase goes with it only at an edge`() {
        fun left(title: String) = findDatePhrase(title, "de", now)!!.titleWithout(title)
        assertEquals("Bad putzen", left("Heute: Bad putzen"))
        assertEquals("Abgabe", left("Abgabe: morgen"))
        assertEquals("Bad: putzen", left("Bad heute: putzen"))
        assertEquals("Einkauf: Milch", left("Einkauf: Milch heute"))
    }

    private fun find(
        title: String,
        language: String = "de",
        chosen: String? = null,
        ignored: Set<String> = emptySet(),
    ) = findDatePhrase(title, language, now, chosen?.let(LocalDate::parse), ignored)

    private fun date(text: String) = LocalDate.parse(text)

    @Test
    fun `English always counts, other languages only when set`() {
        assertEquals(date("2026-12-24"), find("Müll tomorrow")?.date)
        assertNull(find("Müll morgen", language = "en"))
        assertNull(find("Müll morgen", language = "fr"))
        assertEquals(date("2026-12-24"), find("Müll tomorrow", language = "fr")?.date)
    }

    @Test
    fun `case does not matter`() = assertEquals(date("2026-12-24"), find("Müll MORGEN")?.date)

    @Test
    fun `a chosen date gives way only to a named one`() {
        for (text in listOf("18 Uhr", "täglich", "jeden Montag")) {
            assertEquals(text, date("2027-02-01"), find("Müll $text", chosen = "2027-02-01")?.date)
        }
        assertEquals(date("2026-12-24"), find("Müll morgen", chosen = "2027-02-01")?.date)
    }

    @Test
    fun `weekly takes the weekday of the chosen date`() =
        assertEquals(setOf(date("2027-02-01").dayOfWeek), find("Müll wöchentlich", chosen = "2027-02-01")?.repeat?.weekdays)

    @Test
    fun `day and time may stand apart`() {
        val title = "Morgen Müll rausbringen 18 Uhr"
        val phrase = find(title)!!

        assertEquals("Müll rausbringen", phrase.titleWithout(title))
        assertEquals(date("2026-12-24"), phrase.date)
        assertEquals(LocalTime.of(18, 0), phrase.time)
        assertEquals(listOf("Morgen", "18 Uhr"), phrase.parts.map { title.substring(it) })
        assertEquals(setOf("morgen", "18 uhr"), phrase.texts(title))
    }

    @Test
    fun `of each kind the last mention counts`() {
        val title = "Montag Bericht für Dienstag"
        val phrase = find(title)!!

        assertEquals(date("2026-12-29"), phrase.date)
        assertEquals("Montag Bericht für", phrase.titleWithout(title))
    }

    @Test
    fun `what the phrase leaves is tidied up`() {
        for ((title, left) in listOf(
            "Müll, morgen" to "Müll",
            "Müll – morgen" to "Müll",
            "Müll - morgen" to "Müll",
            "Morgen, Müll" to "Müll",
            "Müll morgen rausbringen" to "Müll rausbringen",
            "Müll (gelb) morgen" to "Müll (gelb)",
        )) assertEquals(title, left, find(title)!!.titleWithout(title))
    }

    @Test
    fun `an ignored text is not recognized, others are`() {
        val phrase = find("Müll morgen 18 Uhr", ignored = setOf("morgen"))!!

        assertEquals(date("2026-12-23"), phrase.date)
        assertEquals(LocalTime.of(18, 0), phrase.time)
        assertEquals(1, phrase.parts.size)
        assertNull(find("Müll Morgen", ignored = setOf("morgen")))
    }

    @Test
    fun `phraseTexts names every match`() {
        assertEquals(setOf("montag", "dienstag"), phraseTexts("Montag Bericht Dienstag", "de", now))
        assertEquals(setOf("morgen"), phraseTexts("Morgen", "de", now))
        assertEquals(emptySet<String>(), phraseTexts("Bericht", "de", now))
    }

    @Test
    fun `a title of nothing but phrases and punctuation stays`() {
        assertNull(find("morgen 18 Uhr"))
        assertNull(find("morgen, 18 Uhr"))
        assertNull(find(" morgen "))
    }

    @Test
    fun `two spaces and other spaces do not matter`() {
        assertEquals(LocalTime.of(18, 0), find("Müll morgen 18\u00a0Uhr")?.time)
        assertEquals(date("2026-12-26"), find("Müll in  3  Tagen")?.date)
    }

    @Test
    fun `without a named day nothing begins before the earliest`() {
        fun found(text: String): Pair<String, String?> {
            val phrase = findDatePhrase("Müll $text", "de", now, earliest = date("2026-12-24"))!!
            return phrase.date.toString() to phrase.time?.toString()
        }
        assertEquals("2026-12-24" to "18:00", found("18 Uhr"))
        assertEquals("2026-12-24" to "08:00", found("8 Uhr"))
        assertEquals("2026-12-24" to null, found("täglich"))
        assertEquals("2026-12-24" to null, found("wöchentlich"))
        assertEquals("2026-12-30" to null, found("jeden Mittwoch"))
        assertEquals("2026-12-28" to null, found("jeden Montag"))
        assertEquals("2026-12-23" to null, found("heute"))
        assertEquals("2026-12-25" to null, found("Freitag"))
        val weekly = findDatePhrase("Müll wöchentlich", "de", now, earliest = date("2026-12-24"))!!
        assertEquals(setOf(DayOfWeek.THURSDAY), weekly.repeat!!.weekdays)
    }
}
