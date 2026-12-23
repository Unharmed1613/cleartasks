package eu.cleartasks.app.core.phrases

import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.WEDNESDAY

class GermanRulesTest {
    private val german = PhraseTester("de", "Müll")

    @Test
    fun `days next to today`() {
        german.check("heute", "2026-12-23")
        german.check("morgen", "2026-12-24")
        german.check("übermorgen", "2026-12-25")
    }

    @Test
    fun `a weekday is the first one after today`() {
        for (text in listOf(
            "Freitag", "am Freitag", "nächsten Freitag", "nächster Freitag", "nächste Freitag", "kommenden Freitag",
        )) german.check(text, "2026-12-25")
        german.check("Mittwoch", "2026-12-30")
    }

    @Test
    fun `distances from today`() {
        german.check("in 3 Tagen", "2026-12-26")
        german.check("in 2 Wochen", "2027-01-06")
        german.check("in einem Monat", "2027-01-23")
        german.check("in einer Woche", "2026-12-30")
        german.check("in einem Jahr", "2027-12-23")
        german.check("in 999 Tagen", "2029-09-17")
    }

    @Test
    fun `written dates`() {
        for (text in listOf(
            "24.12.", "24.12.2026", "24.12.26", "24. Dezember", "24. Dezember 2026", "2026-12-24", "am 24.12.",
        )) german.check(text, "2026-12-24")
        german.check("3. März", "2027-03-03")
    }

    @Test
    fun `a date without a year that has passed is the next one`() {
        german.check("22.12.", "2027-12-22")
        german.check("23.12.", "2026-12-23")
        german.check("29.02.", "2028-02-29")
    }

    @Test
    fun `times of day`() {
        german.check("morgen 18 Uhr", "2026-12-24", "18:00")
        german.check("morgen um 18 Uhr", "2026-12-24", "18:00")
        german.check("morgen 18:00", "2026-12-24", "18:00")
        german.check("18:30", "2026-12-23", "18:30")
        german.check("18:30 Uhr", "2026-12-23", "18:30")
        german.check("18.30 Uhr", "2026-12-23", "18:30")
        german.check("um 18:30", "2026-12-23", "18:30")
        german.check("8 Uhr", "2026-12-24", "08:00")
        german.check("heute 8 Uhr", "2026-12-23", "08:00")
    }

    @Test
    fun `minutes after the word for the hour`() {
        german.check("18 Uhr 30", "2026-12-23", "18:30")
        german.check("morgen um 18 Uhr 05", "2026-12-24", "18:05")
        // Minutes, or a number of people?
        german.checkNone("18 Uhr 30 Personen", "Treffen 18 Uhr 90")
    }

    @Test
    fun `spoken times are not read as the full hour`() {
        german.checkNone(
            "Arzt halb 8 Uhr", "Arzt um halb 8 Uhr", "Bus viertel vor 8 Uhr", "Bus Viertel nach 8 Uhr",
            "Bus dreiviertel 8 Uhr",
        )
    }

    @Test
    fun `a number before am is no English time`() = german.checkNone("Raum 3 am 24.12 buchen", "Raum 3 am 2. Gang")

    @Test
    fun `recurrences with one word`() {
        german.check("täglich", "2026-12-23", repeat = daily())
        german.check("jeden Tag", "2026-12-23", repeat = daily())
        german.check("wöchentlich", "2026-12-23", repeat = weekly(WEDNESDAY))
        german.check("jede Woche", "2026-12-23", repeat = weekly(WEDNESDAY))
        german.check("monatlich", "2026-12-23", repeat = monthly())
        german.check("jeden Monat", "2026-12-23", repeat = monthly())
        german.check("jährlich", "2026-12-23", repeat = yearly())
        german.check("jedes Jahr", "2026-12-23", repeat = yearly())
    }

    @Test
    fun `recurrences on weekdays`() {
        german.check("jeden Montag", "2026-12-28", repeat = weekly(MONDAY))
        german.check("jeden Mittwoch", "2026-12-23", repeat = weekly(WEDNESDAY))
        german.check("jeden Mittwoch 8 Uhr", "2026-12-30", "08:00", weekly(WEDNESDAY))
        german.check("jeden Montag und Donnerstag", "2026-12-24", repeat = weekly(MONDAY, THURSDAY))
    }

    @Test
    fun `recurrences with an interval`() {
        german.check("alle 2 Wochen", "2026-12-23", repeat = weekly(WEDNESDAY, interval = 2))
        german.check("alle 3 Tage", "2026-12-23", repeat = daily(3))
        german.check("alle 2 Monate", "2026-12-23", repeat = monthly(2))
        german.check("alle 2 Jahre", "2026-12-23", repeat = yearly(2))
    }

    @Test
    fun `a date beside a recurrence is its first`() =
        german.check("jeden Monat 31.12.", "2026-12-31", repeat = monthly())

    @Test
    fun `what only looks like a date stays`() = german.checkNone(
        "morgen",
        "Guten Morgen sagen",
        "Jeden Morgen Tabletten",
        "Tabletten jeden Morgen",
        "Am Morgen lüften",
        "Müll Heute Morgen",
        "Müll morgen früh",
        "Müll morgen Vormittag",
        "Müll morgen Mittag",
        "Müll morgen Nachmittag",
        "Müll morgen Abend",
        "Müll morgen Nacht",
        "Müll Freitag Abend",
        "Treffen 10 bis 12 Uhr",
        "Treffen 10-12 Uhr",
        "Treffen 10:00 bis 12:00",
        "Urlaub 24.12.–26.12.",
        "Urlaub 24.12. bis 26.12.",
        "Urlaub Montag bis Freitag",
        "Montag-Runde planen",
        "Die Montag-Runde",
        "Montagsrunde planen",
        "Müll 31.02.",
        "Müll 24.12.2025",
        "Müll 25:00",
        "Müll 25 Uhr",
        "Müll in 1000 Tagen",
        "Müll alle 100 Tage",
        "Müll alle 0 Tage",
        "Version 24.12 testen",
        "Bild 16:9",
        "3.50 € zahlen",
        "Mai planen",
        "Müll in 2 Stunden",
        "Treffen zwischen 10 und 12 Uhr",
        "Urlaub 24. bis 26. Dezember",
        "Montag/Dienstag planen",
        "morgen.de lesen",
        // "8 am" is no English time here.
        "Treffen 8 am Bahnhof",
    )
}
