package eu.cleartasks.app.core.ics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IcsLinesTest {
    @Test
    fun `text is escaped and comes back`() {
        val text = "a;b,c\\d\ne"

        assertEquals("a\\;b\\,c\\\\d\\ne", escapeText(text))
        assertEquals(text, unescapeText(escapeText(text)))
        assertEquals("a\nb", unescapeText("a\\Nb"))
        // Not a line break, but a backslash and the letter n.
        assertEquals("\\n", unescapeText(escapeText("\\n")))
        assertEquals("a\\n", escapeText("a\r\n"))
    }

    @Test
    fun `folding cuts no character in two and comes back`() {
        for (length in 66..76) {
            val line = "x".repeat(length) + "😀ü" + "ü😀".repeat(60)

            val folded = foldLine(line)

            val lines = folded.split("\r\n")
            assertTrue(lines.size > 1)
            assertTrue(lines.all { it.toByteArray().size <= 75 })
            assertTrue(lines.drop(1).all { it.startsWith(" ") })
            assertTrue(lines.none { it.last().isHighSurrogate() || it.trimStart().first().isLowSurrogate() })
            assertEquals(listOf(line), unfoldLines(folded))
        }
        assertEquals("x".repeat(75), foldLine("x".repeat(75)))
    }

    @Test
    fun `folded lines come back with either line end, space or tab`() {
        assertEquals(listOf("abcd", "ef"), unfoldLines("ab\r\n cd\r\nef\r\n"))
        assertEquals(listOf("abcd", "ef"), unfoldLines("ab\n\tcd\nef"))
        assertEquals(listOf("ab cd"), unfoldLines("ab\r\n  cd"))
    }

    @Test
    fun `a property is taken apart`() {
        assertEquals(
            IcsProperty("DUE", mapOf("TZID" to "Europe/Berlin"), "20261224T180000"),
            parseProperty("""DUE;TZID="Europe/Berlin":20261224T180000"""),
        )
        assertEquals(
            IcsProperty("SUMMARY", mapOf("X-A" to "a:b;c,d", "LANGUAGE" to "de"), "Bad: putzen; heute"),
            parseProperty("""summary;x-a="a:b;c,d";Language=de:Bad: putzen; heute"""),
        )
        assertEquals(IcsProperty("SUMMARY", emptyMap(), ""), parseProperty("SUMMARY:"))
        for (line in listOf("", "SUMMARY", ":value", "<html>:x", "DUE;TZID=\"open:x")) assertNull(line, parseProperty(line))
    }

    @Test
    fun `a character that another app has folded in two comes back`() {
        val bytes = "SUMMARY:Müll 😀 bringen".toByteArray()
        for (fold in listOf("\r\n ", "\n\t")) {
            for (cut in 1 until bytes.size) {
                val folded = bytes.copyOf(cut) + fold.toByteArray() + bytes.drop(cut)
                assertEquals(listOf("SUMMARY:Müll 😀 bringen"), unfoldLines(icsText(folded)))
            }
        }
        assertEquals("a\r\nb\n", icsText("a\r\nb\n".toByteArray()))
    }
}
