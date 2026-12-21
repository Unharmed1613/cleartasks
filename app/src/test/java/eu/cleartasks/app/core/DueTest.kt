package eu.cleartasks.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class DueTest {
    private val date = LocalDate.of(2026, 12, 22)

    @Test
    fun `without a time it is overdue from the next day on`() {
        val due = Due(date)

        assertFalse(due.isOverdue(LocalDateTime.of(2026, 12, 22, 23, 59)))
        assertTrue(due.isOverdue(LocalDateTime.of(2026, 12, 23, 0, 0)))
    }

    @Test
    fun `with a time it is overdue from that minute on`() {
        val due = Due(date, LocalTime.of(18, 0))

        assertFalse(due.isOverdue(LocalDateTime.of(2026, 12, 22, 17, 59)))
        assertTrue(due.isOverdue(LocalDateTime.of(2026, 12, 22, 18, 0)))
    }
}
