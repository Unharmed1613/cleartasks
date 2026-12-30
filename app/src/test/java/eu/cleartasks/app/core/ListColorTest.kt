package eu.cleartasks.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ListColorTest {
    @Test
    fun `the palette is the one the owner chose`() {
        val chosen = setOf(
            "C05476", "E3683E", "D8BE5E", "489160", "6E72C3", "A75ABA",
            "D85675", "DD7835", "BCC256", "429A8E", "828BC2", "957367",
            "DA5234", "E0963C", "85AD59", "4B99D2", "AE9CCE", "7C7C7C",
            "D6837A", "E7BA51", "55B080", "668BE1", "A479B1", "A5998C",
        )
        assertEquals(chosen, ListColor.entries.map { "%06X".format(it.argb and 0xFFFFFF) }.toSet())
        assertEquals(24, ListColor.entries.size)
        assertTrue(ListColor.entries.all { it.argb ushr 24 == 0xFF })
    }

    /** Lists and exports up to 1.6 have these names. */
    @Test
    fun `the first eight colours keep their names`() {
        val first = setOf("RED", "ORANGE", "YELLOW", "GREEN", "TEAL", "BLUE", "PURPLE", "PINK")
        assertTrue(ListColor.entries.map { it.name }.containsAll(first))
    }
}
