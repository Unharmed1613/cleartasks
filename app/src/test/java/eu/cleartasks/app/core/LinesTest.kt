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

    @Test
    fun bulletsGoWhereEveryLineHasOne() {
        val expected = mapOf(
            "- Brot\n- Milch" to listOf("Brot", "Milch"),
            "- Brot\nMilch" to listOf("- Brot", "Milch"),
            "1. A\n2) B" to listOf("A", "B"),
            "[ ] A\n[x] B" to listOf("A", "B"),
            "- [ ] A\n\n• B" to listOf("A", "B"),
            "☐ A\n☑ B" to listOf("A", "B"),
            "3 Eier\n2 Brote" to listOf("3 Eier", "2 Brote"),
            // A bullet is followed by a space.
            "-5 Grad\n-3 Grad" to listOf("-5 Grad", "-3 Grad"),
            // Dates, not numbers of a list.
            "24. Dezember Baum\n26. Dezember Oma" to listOf("24. Dezember Baum", "26. Dezember Oma"),
            "- A\n- \n- B" to listOf("A", "B"),
            "\n \n" to emptyList(),
        )
        assertEquals(expected, expected.mapValues { (text) -> taskLines(text) })
    }
}
