package eu.cleartasks.app.core.phrases

import eu.cleartasks.app.core.Frequency
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** A Wednesday. */
internal val now: LocalDateTime = LocalDateTime.parse("2026-12-23T10:00")

internal fun daily(interval: Int = 1) = PhraseRepeat(Frequency.DAILY, interval)
internal fun weekly(vararg days: DayOfWeek, interval: Int = 1) =
    PhraseRepeat(Frequency.WEEKLY, interval, days.toSet())
internal fun monthly(interval: Int = 1) = PhraseRepeat(Frequency.MONTHLY, interval)
internal fun yearly(interval: Int = 1) = PhraseRepeat(Frequency.YEARLY, interval)

internal class PhraseTester(private val language: String, private val title: String) {
    /** [text] after [title] is recognized as all of this, and leaves only the title. */
    fun check(text: String, date: String, time: String? = null, repeat: PhraseRepeat? = null) {
        val typed = "$title $text"
        val phrase = findDatePhrase(typed, language, now)
        assertNotNull(typed, phrase)
        assertEquals(typed, LocalDate.parse(date), phrase!!.date)
        assertEquals(typed, time?.let(LocalTime::parse), phrase.time)
        assertEquals(typed, repeat, phrase.repeat)
        assertEquals(typed, title, phrase.titleWithout(typed))
    }

    fun checkNone(vararg titles: String) {
        for (typed in titles) assertNull(typed, findDatePhrase(typed, language, now))
    }
}
