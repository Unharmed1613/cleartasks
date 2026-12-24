package eu.cleartasks.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class CleanUpTest {
    private val berlin = ZoneId.of("Europe/Berlin")

    private fun at(text: String) = LocalDateTime.parse(text).atZone(berlin)

    private fun CleanUp.takes(done: String, now: String) = at(done).toInstant() < before(at(now))!!

    @Test
    fun `counts the days of the calendar`() {
        assertEquals(false, CleanUp.DAYS_7.takes("2027-01-01T00:00", now = "2027-01-07T23:59"))
        assertEquals(true, CleanUp.DAYS_7.takes("2027-01-01T23:59", now = "2027-01-08T00:00"))
        assertEquals(false, CleanUp.DAYS_7.takes("2027-01-02T00:00", now = "2027-01-08T23:59"))
        assertEquals(true, CleanUp.DAYS_30.takes("2027-01-01T12:00", now = "2027-01-31T00:01"))
        assertEquals(false, CleanUp.DAYS_90.takes("2027-01-01T12:00", now = "2027-03-31T12:00"))
        assertEquals(true, CleanUp.DAYS_90.takes("2027-01-01T12:00", now = "2027-04-01T00:00"))
    }

    @Test
    fun `a day of 23 or 25 hours is a day`() {
        // The clocks change on March 28 and on October 31.
        assertEquals(Instant.parse("2027-03-27T23:00:00Z"), CleanUp.DAYS_7.before(at("2027-04-03T10:00")))
        assertEquals(Instant.parse("2027-03-28T22:00:00Z"), CleanUp.DAYS_7.before(at("2027-04-04T10:00")))
        assertEquals(Instant.parse("2027-10-30T22:00:00Z"), CleanUp.DAYS_7.before(at("2027-11-06T10:00")))
        assertEquals(Instant.parse("2027-10-31T23:00:00Z"), CleanUp.DAYS_7.before(at("2027-11-07T10:00")))
    }

    @Test
    fun `what is done in the future stays, and off deletes nothing`() {
        assertEquals(false, CleanUp.DAYS_7.takes("2027-06-01T12:00", now = "2027-01-08T12:00"))
        assertNull(CleanUp.OFF.before(at("2027-01-08T12:00")))
    }
}
