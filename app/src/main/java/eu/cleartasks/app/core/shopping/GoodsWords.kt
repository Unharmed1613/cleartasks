package eu.cleartasks.app.core.shopping

import eu.cleartasks.app.core.shopping.words.EnglishGoods
import eu.cleartasks.app.core.shopping.words.GermanGoods

/**
 * What a language calls the goods of each department. Spellings of the same good stand in one text,
 * with | between them.
 */
class GoodsLanguage(
    val words: Map<Department, List<String>>,
    val units: Set<String>,
    /** "of" in "2 cans of beans". */
    val joins: Set<String> = emptySet(),
    /** False for Chinese, whose words stand without spaces. */
    val spaced: Boolean = true,
) {
    /** The department for each word or group of words, written like a key. */
    internal val departments: Map<String, Department> by lazy {
        words.flatMap { (department, entries) ->
            entries.flatMap { it.split('|') }.map { wordsOf(folded(it)).joinToString(" ") to department }
        }.toMap()
    }

    /** How many words, or signs without [spaced], the longest of them has. */
    internal val longest: Int by lazy {
        departments.keys.maxOf { if (spaced) it.count { char -> char == ' ' } + 1 else it.length }
    }
}

/** The words of the app's [language], then the English ones. */
internal fun goodsLanguages(language: String): List<GoodsLanguage> = listOfNotNull(
    when (language) {
        "de" -> GermanGoods
        else -> null
    },
    EnglishGoods,
)
