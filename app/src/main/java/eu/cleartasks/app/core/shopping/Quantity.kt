package eu.cleartasks.app.core.shopping

import java.util.concurrent.ConcurrentHashMap

/** [name] is what is to be bought; [quantity] is null where none was understood. */
data class Quantified(val quantity: String?, val name: String)

private const val FRACTION = "[½¼¾⅓⅔⅛]"
private const val NUMBER = "(?:\\p{Nd}+(?:[.,٫/]\\p{Nd}+)?(?: ?$FRACTION)?|$FRACTION)"
private const val AMOUNT = "$NUMBER(?: ?[-–] ?$NUMBER)?"

private class QuantityRules(words: List<GoodsLanguage>) {
    private val spaced = words.first().spaced
    private val unit = words.flatMap { it.units }.sortedByDescending { it.length }
        .joinToString("|", "(?:", ")") { Regex.escape(it) }

    // A word that ends in an apostrophe stands right before the next one.
    private val join = words.flatMap { it.joins }.sortedByDescending { it.length }
        .joinToString("|", "(?:", ")?") { if (it.last() == '\'') "${it.dropLast(1)}['’]" else "${Regex.escape(it)} " }
    private val counted = "$AMOUNT(?: ?[x×] ?$AMOUNT)?"
    private val quantity = "(?:[x×] ?)?$counted(?: ?$unit\\.?)?(?: ?[x×])?"

    private val nothingElse = regex("^$quantity$")
    private val inFront = listOfNotNull(
        regex("^($counted(?: ?$unit\\.?)?(?: ?[x×])? ${if (join == "(?:)?") "" else join})(.+)$"),
        // "2瓶牛奶": the unit tells where the quantity ends.
        regex("^($counted ?$unit)(.+)$").takeIf { !spaced },
    )
    private val behind = listOfNotNull(
        regex("^(.+?) ($quantity)$"),
        regex("^(.+?)($counted ?$unit)$").takeIf { !spaced },
    )

    private fun regex(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    fun split(text: String): Quantified? {
        if (nothingElse.matches(text)) return null
        for (rule in inFront) rule.find(text)?.let { return of(it.groupValues[1], it.groupValues[2]) }
        for (rule in behind) rule.find(text)?.let { return of(it.groupValues[2], it.groupValues[1]) }
        return null
    }

    private fun of(quantity: String, name: String): Quantified? =
        Quantified(quantity.trim(), name.trim()).takeIf { name.any(Char::isLetter) }
}

private val rules = ConcurrentHashMap<String, QuantityRules>()
private val spaces = Regex("[\\s\u00a0]+")

/**
 * Takes a number at the start of [text], or else at its end, from the name of the good, with the
 * units of [language] and of English. In doubt everything is the name.
 */
fun splitQuantity(text: String, language: String): Quantified {
    val clean = text.replace(spaces, " ").trim()
    return rules.getOrPut(language) { QuantityRules(goodsLanguages(language)) }.split(clean) ?: Quantified(null, clean)
}
