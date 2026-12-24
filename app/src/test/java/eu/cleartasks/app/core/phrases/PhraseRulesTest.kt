package eu.cleartasks.app.core.phrases

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

class PhraseRulesTest {
    private fun time(hour: String, minute: String? = null, part: DayPart? = null) =
        (hourOf(hour, minute, part) as Meaning.Time?)?.time?.toString()

    @Test
    fun `a full hour of the small clock says nothing by itself`() {
        for (hour in 1..12) assertNull(time("$hour"))
        assertEquals("00:00", time("0"))
        assertEquals("13:00", time("13"))
        assertNull(time("24"))
        assertEquals("06:30", time("6", "30"))
    }

    @Test
    fun `a part of the day says which hour is meant`() {
        assertEquals("06:00", time("6", part = DayPart.MORNING))
        assertEquals("12:00", time("12", part = DayPart.NOON))
        assertEquals("13:00", time("1", part = DayPart.NOON))
        assertEquals("18:30", time("6", "30", DayPart.AFTERNOON))
        assertEquals("18:00", time("18", part = DayPart.EVENING))
        assertEquals("20:00", time("8", part = DayPart.EVENING))
        assertEquals("22:00", time("10", part = DayPart.NIGHT))
        assertEquals("02:00", time("2", part = DayPart.NIGHT))
    }

    @Test
    fun `a part of the day that does not fit leaves the hour open`() {
        assertNull(time("12", part = DayPart.MORNING))
        assertNull(time("18", part = DayPart.MORNING))
        assertNull(time("2", part = DayPart.EVENING))
        assertNull(time("12", part = DayPart.NIGHT))
        assertNull(time("6", part = DayPart.NIGHT))
    }

    @Test
    fun `digits and accents are spelled the plain way`() {
        val plain = spellingOf("áà" to 'a', "ıİI" to 'i')
        assertEquals("a A 36 i", "á A ٣६ ı".map(plain).joinToString(""))
        assertEquals("a", "À".map(plain).joinToString(""))
    }

    @Test
    fun `nothing is left between Chinese characters`() {
        val title = "和妈妈明天18:00吃饭"
        val phrase = DatePhrase(listOf(3..4, 5..9), now.toLocalDate(), LocalTime.of(18, 0), null)
        assertEquals("和妈妈吃饭", phrase.titleWithout(title))
    }
}
