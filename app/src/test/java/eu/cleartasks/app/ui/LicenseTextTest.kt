package eu.cleartasks.app.ui

import eu.cleartasks.app.ui.settings.licenseParagraphs
import org.junit.Assert.assertEquals
import org.junit.Test

class LicenseTextTest {
    @Test
    fun linesBrokenForAWidePageAreJoinedAndParagraphsKept() {
        assertEquals(
            listOf("One two three.", "Four."),
            licenseParagraphs("  One two\n   three.\n\n\nFour.\n"),
        )
    }

    @Test
    fun everyBulletStartsALineOfItsOwn() {
        assertEquals(
            listOf("Provided that:\n* first, which goes on.\n* second."),
            licenseParagraphs("Provided that:\n    * first,\nwhich goes on.\n    * second.\n"),
        )
    }
}
