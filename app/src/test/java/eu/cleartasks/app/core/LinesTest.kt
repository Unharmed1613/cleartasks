package eu.cleartasks.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LinesTest {
    @Test
    fun `lines are trimmed and blank ones left out`() {
        assertEquals(listOf("Milk", "Bread", "Eggs"), splitLines(" Milk\r\n\r\nBread\t\n   \nEggs\n"))
        assertEquals(listOf("Milk"), splitLines("Milk"))
        assertEquals(emptyList<String>(), splitLines(" \n \n"))
    }
}
