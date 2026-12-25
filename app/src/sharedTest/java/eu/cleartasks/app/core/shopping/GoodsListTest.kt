package eu.cleartasks.app.core.shopping

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The words of one language. [quantified] are texts with a quantity and the names in them, [unknown]
 * are goods that no word stands for.
 */
abstract class GoodsListTest(
    private val language: String,
    private val quantified: Map<String, String>,
    private val unknown: List<String>,
) {
    private val words = goodsLanguages(language).first().words

    private fun spellings(entry: String) = entry.split('|')

    @Test
    fun thereAreEnoughGoodsAndNoneBelongsNowhere() {
        val count = words.values.sumOf { it.size }
        assertTrue("$count", count >= 180)
        assertEquals(null, words[Department.OTHER])
        assertEquals(Department.entries - Department.OTHER, words.keys.sorted())
    }

    @Test
    fun everyWordIsThereOnce() {
        val keys = words.values.flatten().flatMap { entry -> spellings(entry).map { goodsKey(it, language) }.distinct() }
        assertEquals(emptySet<String>(), keys.groupBy { it }.filterValues { it.size > 1 }.keys)
    }

    @Test
    fun everyWordIsFoundInItsDepartment() {
        val wrong = words.flatMap { (department, entries) ->
            entries.flatMap(::spellings).map { it to departmentOf(it, language, emptyMap()) }
                .filter { it.second != department }
        }
        assertEquals(emptyList<Any>(), wrong)
    }

    @Test
    fun quantitiesAreUnderstood() {
        assertTrue("${quantified.size}", quantified.size >= 20)
        assertEquals(quantified, quantified.mapValues { (text) -> splitQuantity(text, language).name })
        assertTrue(quantified.keys.all { splitQuantity(it, language).quantity != null })
    }

    @Test
    fun whatIsUnknownIsOther() {
        assertTrue("${unknown.size}", unknown.size >= 10)
        assertEquals(emptyList<String>(), unknown.filter { departmentOf(it, language, emptyMap()) != Department.OTHER })
    }
}
