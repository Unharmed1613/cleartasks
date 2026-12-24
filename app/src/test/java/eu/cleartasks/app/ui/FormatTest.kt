package eu.cleartasks.app.ui

import eu.cleartasks.app.core.Due
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

class FormatTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val patterns = DuePatterns(withoutYear = "EEE, dd.MM.", withYear = "EEE, dd.MM.yyyy", time = "HH:mm")
    private val words = DueWords(today = "Heute", tomorrow = "Morgen")

    private fun text(date: String, time: String? = null) = dueText(
        Due(LocalDate.parse(date), time?.let(LocalTime::parse)),
        today,
        Locale.GERMANY,
        patterns,
        words,
    )

    @Test
    fun todayIsAWord() = assertEquals("Heute", text("2026-12-22"))

    @Test
    fun tomorrowIsAWordAndKeepsItsTime() = assertEquals("Morgen, 18:00", text("2026-12-23", "18:00"))

    @Test
    fun anotherDayOfThisYearLeavesTheYearOut() = assertEquals("Do., 24.12.", text("2026-12-24"))

    @Test
    fun aDayOfAnotherYearNamesTheYear() = assertEquals("Mo., 04.01.2027", text("2027-01-04"))

    @Test
    fun aPastDayIsWrittenAsADate() = assertEquals("Mo., 21.12., 09:30", text("2026-12-21", "09:30"))

    @Test
    fun tomorrowWinsOverTheYear() = assertEquals(
        "Morgen",
        dueText(Due(LocalDate.of(2027, 1, 1)), LocalDate.of(2026, 12, 31), Locale.GERMANY, patterns, words),
    )

    @Test
    fun aDayOfUpcomingNamesTomorrowAndAnotherYear() {
        val patterns = DuePatterns("EEE dd.MM.", "EEE dd.MM.y", "HH:mm")
        fun day(date: String, today: String) =
            dayText(LocalDate.parse(date), LocalDate.parse(today), Locale.ENGLISH, patterns, DueWords("Today", "Tomorrow"))

        assertEquals("Tomorrow, Thu 24.12.", day("2026-12-24", "2026-12-23"))
        assertEquals("Fri 25.12.", day("2026-12-25", "2026-12-23"))
        assertEquals("Tomorrow, Fri 01.01.2027", day("2027-01-01", "2026-12-31"))
        assertEquals("Sat 02.01.2027", day("2027-01-02", "2026-12-31"))
    }

    @Test
    fun arabicAndChineseHaveTheirOwnMarks() {
        fun tomorrow(language: String, word: String) = dueText(
            Due(LocalDate.parse("2026-12-23"), LocalTime.parse("18:00")), LocalDate.parse("2026-12-22"),
            Locale.forLanguageTag(language), DuePatterns("dd.MM.", "dd.MM.y", "HH:mm"), DueWords("-", word),
        )
        assertEquals("明天 18:00", tomorrow("zh-Hant-TW", "明天"))
        assertEquals("Demain, 18:00", tomorrow("fr", "Demain"))
        assertTrue(tomorrow("ar", "غدًا").startsWith("غدًا، "))
        assertEquals("周一、周五", enumerated(listOf("周一", "周五"), Locale.CHINA))
        assertEquals("Mo., Fr.", enumerated(listOf("Mo.", "Fr."), Locale.GERMAN))
    }
}
