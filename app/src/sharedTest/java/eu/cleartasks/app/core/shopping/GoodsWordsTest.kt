package eu.cleartasks.app.core.shopping

import eu.cleartasks.app.core.Task
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.text.Collator
import java.time.Instant
import java.util.Locale

class GoodsWordsTest {
    private fun key(text: String) = goodsKey(text, "de")

    private fun department(text: String, language: String = "de", chosen: Map<String, Department> = emptyMap()) =
        departmentOf(text, language, chosen)

    @Test
    fun theKeyKnowsNoQuantityCaseOrAccent() {
        assertEquals("apfel", key("6  Äpfel"))
        assertEquals(key("creme fraiche"), key("Crème  Fraîche"))
        assertEquals(key("susskartoffeln"), key("Süßkartoffeln 2 kg"))
        assertNotEquals(key("Apfel"), key("Birne"))
    }

    @Test
    fun theSignsOfHindiCount() {
        assertNotEquals(goodsKey("केला", "hi"), goodsKey("कला", "hi"))
        assertEquals("केला", goodsKey("2 केला", "hi"))
    }

    @Test
    fun aGoodIsFoundByItsWords() {
        assertEquals(Department.CHILLED, department("2 l Milch"))
        assertEquals(Department.CHILLED, department("Frische Milch"))
        assertEquals(Department.CHILLED, department("Bio-Milch, fettarm"))
        assertEquals(Department.PANTRY, department("Kokosmilch"))
        assertEquals(Department.OTHER, department("Milch Brot"))
        assertEquals(Department.OTHER, department("Geburtstagskerzen"))
        assertEquals(Department.HOUSEHOLD, department("toilet paper"))
        assertEquals(Department.OTHER, department(""))
        // More words tell more.
        assertEquals(Department.PANTRY, department("peanut butter", "en"))
    }

    @Test
    fun whatTheUserChoseComesFirst() {
        val chosen = mapOf("milch" to Department.DRINKS)
        assertEquals(Department.DRINKS, department("3 l Milch", chosen = chosen))
        assertEquals(Department.CHILLED, department("Frische Milch", chosen = chosen))
    }

    private fun good(name: String, entered: Long, bought: Long? = null, forgotten: Boolean = false) = Good(
        key(name), name, null, Instant.ofEpochSecond(entered), bought?.let(Instant::ofEpochSecond), forgotten,
    )

    @Test
    fun whatWasBoughtLastIsSuggestedFirst() {
        val goods = listOf(
            good("Milch", 1, 5), good("Frische Milch", 2, 9), good("Mildes Curry", 8), good("Minze", 9),
            good("Mehl", 1, 20), good("Mirabellen", 1, 30, forgotten = true),
        )
        fun suggested(typed: String, limit: Int = 5) = suggestGoods(goods, typed, "de", limit).map { it.name }

        assertEquals(listOf("Frische Milch", "Milch", "Minze", "Mildes Curry"), suggested("mi"))
        assertEquals(listOf("Frische Milch", "Milch", "Mildes Curry"), suggested("2 l Mil"))
        assertEquals(listOf("Frische Milch"), suggested("frische mi"))
        assertEquals(listOf("Frische Milch"), suggested("mi", limit = 1))
        assertEquals(emptyList<String>(), suggested(" "))
        assertEquals(emptyList<String>(), suggested("ilch"))
    }

    @Test
    fun entriesStandByDepartmentAndThenByName() {
        fun entry(title: String, department: Department?) = Task(
            uid = title, listId = 1, title = title, createdAt = Instant.EPOCH, modifiedAt = Instant.EPOCH,
            department = department,
        )
        val order = listOf(Department.CHILLED, Department.PRODUCE) +
            (Department.entries - Department.CHILLED - Department.PRODUCE)
        val shown = listOf(
            entry("Kerzen", null), entry("2 l Milch", Department.CHILLED), entry("Äpfel", Department.PRODUCE),
            entry("Butter", Department.CHILLED), entry("Zitronen", Department.PRODUCE),
        ).byDepartment(order, Collator.getInstance(Locale.GERMANY), "de")
        assertEquals(
            listOf(
                Department.CHILLED to listOf("Butter", "2 l Milch"),
                Department.PRODUCE to listOf("Äpfel", "Zitronen"),
                Department.OTHER to listOf("Kerzen"),
            ),
            shown.map { (department, entries) -> department to entries.map { it.title } },
        )
    }
}
