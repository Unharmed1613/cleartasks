package eu.cleartasks.app.ui

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.core.Due
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.Locale

@RunWith(AndroidJUnit4::class)
class DevicePatternsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val words = DueWords(today = "Heute", tomorrow = "Morgen")

    private fun german(date: String) = dueText(
        Due(LocalDate.parse(date)),
        LocalDate.of(2026, 12, 22),
        Locale.GERMANY,
        deviceDuePatterns(context, Locale.GERMANY),
        words,
    )

    // Days and months below 10 are the ones a short pattern would write with one digit.
    @Test
    fun germanDatesHaveTwoDigitsForDayAndMonth() {
        assertEquals("Mo., 04.01.2027", german("2027-01-04"))
        assertEquals("Fr., 04.09.", german("2026-09-04"))
    }
}
