package eu.cleartasks.app.share

import eu.cleartasks.app.core.Due
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class TaskColumnsTest {
    private val day = LocalDate.parse("2026-12-26")

    @Test
    fun aDayWithoutATimeIsMidnightInUtcEverywhere() {
        val midnight = Instant.parse("2026-12-26T00:00:00Z").toEpochMilli()
        for (zone in listOf("America/Los_Angeles", "Europe/Berlin", "Pacific/Auckland")) {
            assertEquals(zone, midnight, Due(day, null).millis(ZoneId.of(zone)))
        }
    }

    @Test
    fun aTimeIsMeantInTheZoneOfThePhone() {
        val due = Due(day, LocalTime.of(9, 30))
        assertEquals(Instant.parse("2026-12-26T08:30:00Z").toEpochMilli(), due.millis(ZoneId.of("Europe/Berlin")))
    }
}
