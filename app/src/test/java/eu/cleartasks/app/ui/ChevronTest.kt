package eu.cleartasks.app.ui

import androidx.compose.ui.unit.LayoutDirection
import eu.cleartasks.app.ui.home.chevronRotation
import org.junit.Assert.assertEquals
import org.junit.Test

/** The arrow is mirrored in right-to-left layouts before it is turned. */
class ChevronTest {
    @Test
    fun foldedItIsNotTurned() {
        assertEquals(0f, chevronRotation(unfolded = false, LayoutDirection.Ltr))
        assertEquals(0f, chevronRotation(unfolded = false, LayoutDirection.Rtl))
    }

    // Clockwise turns a right arrow downwards, anticlockwise a left arrow.
    @Test
    fun unfoldedItPointsDownInBothDirections() {
        assertEquals(90f, chevronRotation(unfolded = true, LayoutDirection.Ltr))
        assertEquals(-90f, chevronRotation(unfolded = true, LayoutDirection.Rtl))
    }
}
