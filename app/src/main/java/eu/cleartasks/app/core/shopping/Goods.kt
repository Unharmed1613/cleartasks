package eu.cleartasks.app.core.shopping

import eu.cleartasks.app.core.Task
import java.text.Collator
import java.text.Normalizer
import java.time.Instant
import java.util.Locale

/**
 * Something that has been on a shopping list. [key] tells whether two texts mean the same good, and
 * [name] is how the user has written it, without a quantity. [department] is only set where the user
 * has chosen one. A [forgotten] good is not suggested.
 */
data class Good(
    val key: String,
    val name: String,
    val department: Department?,
    val enteredAt: Instant,
    val boughtAt: Instant?,
    val forgotten: Boolean = false,
)

/** Without case and the accents of Latin letters. The marks of other scripts are letters of their own. */
internal fun folded(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD)
    .filter { it !in '\u0300'..'\u036f' }
    .lowercase(Locale.ROOT)
    // Lower case can bring new accents, as with the Turkish İ.
    .filter { it !in '\u0300'..'\u036f' }
    .replace("ß", "ss")

/** Two texts with the same key mean the same good. */
fun goodsKey(text: String, language: String): String = folded(splitQuantity(text, language).name)

/** The words of a text that has been [folded]. */
internal fun wordsOf(text: String): List<String> = buildList {
    val word = StringBuilder()
    for (char in "$text ") {
        val part = char.isLetterOrDigit() || char == '\u200c' || char == '\u200d' ||
            char.category == CharCategory.NON_SPACING_MARK || char.category == CharCategory.COMBINING_SPACING_MARK
        if (part) word.append(char) else if (word.isNotEmpty()) {
            add(word.toString())
            word.clear()
        }
    }
}

/**
 * The department [text] belongs in: what the user has [chosen] for its key, else that of the most
 * words of it that [language] or else English knows. [Department.OTHER] if there is none, or more than one.
 */
fun departmentOf(text: String, language: String, chosen: Map<String, Department>): Department {
    val key = goodsKey(text, language)
    return chosen[key] ?: goodsLanguages(language).firstNotNullOfOrNull { it.find(key) } ?: Department.OTHER
}

/** Null if no word is known. */
private fun GoodsLanguage.find(key: String): Department? {
    val parts = if (spaced) wordsOf(key) else wordsOf(key).flatMap { word -> word.map(Char::toString) }
    val between = if (spaced) " " else ""
    for (size in minOf(longest, parts.size) downTo 1) {
        val found = parts.windowed(size).mapNotNull { departments[it.joinToString(between)] }.toSet()
        if (found.isNotEmpty()) return found.singleOrNull() ?: Department.OTHER
    }
    return null
}

/** The goods that what has been [typed] may become, the one bought last first. */
fun suggestGoods(goods: List<Good>, typed: String, language: String, limit: Int = 5): List<Good> {
    val start = goodsKey(typed, language)
    if (start.isEmpty()) return emptyList()
    return goods
        .filter { good -> !good.forgotten && (good.key.startsWith(start) || " $start" in good.key) }
        .sortedWith(compareByDescending<Good> { it.boughtAt ?: Instant.MIN }.thenByDescending { it.enteredAt })
        .take(limit)
}

/** Open entries under their departments in this [order], each by name without its quantity. Empty ones are left out. */
fun List<Task>.byDepartment(
    order: List<Department>, collator: Collator, language: String,
): List<Pair<Department, List<Task>>> {
    val entries = groupBy { it.department ?: Department.OTHER }
    return order.mapNotNull { department ->
        entries[department]?.let { tasks ->
            department to tasks.map { it to splitQuantity(it.title, language).name }
                .sortedWith(compareBy<Pair<Task, String>, String>(collator) { it.second }.thenBy { it.first.id })
                .map { it.first }
        }
    }
}
