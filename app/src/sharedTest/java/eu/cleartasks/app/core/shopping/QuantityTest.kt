package eu.cleartasks.app.core.shopping

import org.junit.Assert.assertEquals
import org.junit.Test

class QuantityTest {
    private fun check(text: String, quantity: String?, name: String, language: String = "de") =
        assertEquals(text, Quantified(quantity, name), splitQuantity(text, language))

    private fun allName(text: String, language: String = "de") = check(text, null, text, language)

    @Test
    fun aQuantityInFront() {
        check("6 Äpfel", "6", "Äpfel")
        check("2 l Milch", "2 l", "Milch")
        check("2l Milch", "2l", "Milch")
        check("2x Milch", "2x", "Milch")
        check("2 x Milch", "2 x", "Milch")
        check("1,5 kg Mehl", "1,5 kg", "Mehl")
        check("½ Brot", "½", "Brot")
        check("1 ½ l Milch", "1 ½ l", "Milch")
        check("2-3 Zitronen", "2-3", "Zitronen")
        check("2 x 500 g Nudeln", "2 x 500 g", "Nudeln")
        check("2 Packungen Nudeln", "2 Packungen", "Nudeln")
        check("3 Pck. Vanillezucker", "3 Pck.", "Vanillezucker")
    }

    @Test
    fun aQuantityBehind() {
        check("Milch 2 l", "2 l", "Milch")
        check("Milch x2", "x2", "Milch")
        check("Milch 2x", "2x", "Milch")
        check("Mehl 2 x 500 g", "2 x 500 g", "Mehl")
        check("Frische Milch 2", "2", "Frische Milch")
    }

    @Test
    fun withOneInFrontASecondOneBelongsToTheName() = check("2 Cola 1,5 l", "2", "Cola 1,5 l")

    @Test
    fun inDoubtItIsTheName() {
        listOf("Milch 3,5 %", "7up", "12", "2 l", "2 x 500 g", "Milch", "", "4711", "2 & 3").forEach { allName(it) }
    }

    @Test
    fun otherLanguages() {
        check("2 cans of beans", "2 cans of", "beans", "en")
        check("2 cans of beans", "2 cans of", "beans")
        allName("7up", "en")
    }
}
