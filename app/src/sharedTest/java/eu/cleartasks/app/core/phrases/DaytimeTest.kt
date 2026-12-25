package eu.cleartasks.app.core.phrases

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek

/** German and English: a part of the day between a day and a time, and a day beside a month. */
class DaytimeTest {
    private val german = PhraseTester("de", "Kino")
    private val english = PhraseTester("en", "Cinema")

    @Test
    fun germanDaytimeBeforeATime() {
        german.check("morgen Abend 19:30", "2026-12-24", "19:30")
        german.check("morgen Abend um 19.30 Uhr", "2026-12-24", "19:30")
        german.check("morgen Abend 18 Uhr 30", "2026-12-24", "18:30")
        german.check("morgen Abend 8 Uhr", "2026-12-24", "20:00")
        german.check("morgen früh 8 Uhr", "2026-12-24", "08:00")
        german.check("übermorgen Nachmittag um 3 Uhr", "2026-12-25", "15:00")
        german.check("heute Abend 20 Uhr", "2026-12-23", "20:00")
        german.check("heute Morgen 8 Uhr", "2026-12-23", "08:00")
        german.check("Freitag Morgen 8 Uhr", "2026-12-25", "08:00")
        german.check("jeden Freitag Abend 19 Uhr", "2026-12-25", "19:00", weekly(DayOfWeek.FRIDAY))
        german.check("am Freitag Mittag 12:30", "2026-12-25", "12:30")
    }

    @Test
    fun germanDaytimeElsewhere() {
        german.check("morgen 8 Uhr", "2026-12-24", "08:00")
        PhraseTester("de", "Schöner Abend").check("19 Uhr", "2026-12-23", "19:00")
        // The night after Friday, or before?
        german.checkNone("Kino Freitag Nacht 1 Uhr", "Kino morgen Abend 18 Uhr 30 Personen", "Kino morgen Abend 19 bis 21 Uhr")
    }

    @Test
    fun englishDaytimeBeforeATime() {
        english.check("tomorrow evening 7:30 pm", "2026-12-24", "19:30")
        english.check("tomorrow evening at 7:30", "2026-12-24", "19:30")
        english.check("tomorrow morning at 8 am", "2026-12-24", "08:00")
        english.check("Friday night 9 pm", "2026-12-25", "21:00")
        english.checkNone("Cinema Friday night 1 am")
        PhraseTester("en", "Quiet evening").check("7 pm", "2026-12-23", "19:00")
    }

    @Test
    fun theNumberBeforeTheMonthIsTheDay() {
        german.check("8. April 14 Uhr", "2027-04-08", "14:00")
        german.check("8.April 14 Uhr", "2027-04-08", "14:00")
        german.check("18. August 14 Uhr", "2027-08-18", "14:00")
        english.check("8 April 2 pm", "2027-04-08", "14:00")
        PhraseTester("nl", "Feest").check("8 april 14 uur", "2027-04-08", "14:00")
        PhraseTester("nl", "Kerstdiner").check("25 december 17 uur", "2026-12-25", "17:00")
        PhraseTester("sl", "Zabava").check("8. april 14 h", "2027-04-08", "14:00")
        PhraseTester("en", "Room 101").check("April 14", "2027-04-14")
    }

    @Test
    fun theNumberAfterTheMonthMayCountSomething() {
        val title = "Feest 1 april 20 personen"
        val phrase = findDatePhrase(title, "nl", now)!!
        assertEquals("2027-04-01", phrase.date.toString())
        assertEquals("Feest 20 personen", phrase.titleWithout(title))
    }

    @Test
    fun englishOrdinals() {
        english.check("April 8th 2 pm", "2027-04-08", "14:00")
        english.check("8th April 2 pm", "2027-04-08", "14:00")
        english.check("on the 1st of April", "2027-04-01")
    }
}
