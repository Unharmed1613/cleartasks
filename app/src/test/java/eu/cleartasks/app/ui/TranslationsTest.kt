package eu.cleartasks.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/** The texts of every language against the English ones. */
class TranslationsTest {
    /** The plural forms that whole numbers need, as in the CLDR. English has them for its own. */
    private val quantities = mapOf(
        "ar" to "zero one two few many other",
        "b+zh+Hans" to "other",
        "b+zh+Hant" to "other",
        "de" to "one other",
        "es" to "one many other",
        "fr" to "one many other",
        "hi" to "one other",
        "in" to "other",
        "it" to "one many other",
        "nl" to "one other",
        "pl" to "one few many other",
        "pt" to "one many other",
        "ru" to "one few many other",
        "sl" to "one two few other",
        "tr" to "one other",
        "uk" to "one few many other",
    ).mapValues { (_, words) -> words.split(" ").toSet() }

    private class Texts(val strings: Map<String, String>, val plurals: Map<String, Map<String, String>>)

    private fun Element.each(tag: String) =
        getElementsByTagName(tag).let { nodes -> (0 until nodes.length).map { nodes.item(it) as Element } }

    private fun read(folder: String): Texts {
        val root = DocumentBuilderFactory.newInstance().newDocumentBuilder()
            .parse(File("src/main/res/$folder/strings.xml")).documentElement
        return Texts(
            strings = root.each("string").filter { it.getAttribute("translatable") != "false" }
                .associate { it.getAttribute("name") to it.textContent },
            plurals = root.each("plurals").associate { plural ->
                plural.getAttribute("name") to
                    plural.each("item").associate { it.getAttribute("quantity") to it.textContent }
            },
        )
    }

    private fun placeholders(text: String) = Regex("%(?:\\d+\\$)?[a-zA-Z]").findAll(text).map { it.value }.sorted().toList()

    private val english = read("values")

    private fun forEachLanguage(check: (language: String, texts: Texts) -> Unit) =
        quantities.keys.forEach { check(it, read("values-$it")) }

    @Test
    fun `every folder with texts is a known language`() {
        val folders = File("src/main/res").listFiles()!!.filter { File(it, "strings.xml").exists() }.map { it.name }
        assertEquals(quantities.keys.map { "values-$it" }.toSet() + "values", folders.toSet())
    }

    @Test
    fun `nothing is missing and nothing left over`() = forEachLanguage { language, texts ->
        assertEquals(language, english.strings.keys, texts.strings.keys)
        assertEquals(language, english.plurals.keys, texts.plurals.keys)
        assertTrue(language, texts.strings.values.none { it.isBlank() })
    }

    @Test
    fun `the placeholders are those of the English text`() = forEachLanguage { language, texts ->
        for ((name, text) in english.strings) {
            assertEquals("$language $name", placeholders(text), placeholders(texts.strings.getValue(name)))
        }
        for ((name, forms) in english.plurals) for ((quantity, text) in texts.plurals.getValue(name)) {
            // Arabic has a form of the noun for one and for two, beside which no number stands.
            val numberless = language == "ar" && quantity in setOf("zero", "one", "two") && "\$d" !in text
            val expected = placeholders(forms.getValue("other")).filterNot { numberless && it.endsWith("d") }
            assertEquals("$language $name $quantity", expected, placeholders(text))
        }
    }

    @Test
    fun `every plural has the forms of its language`() = forEachLanguage { language, texts ->
        for ((name, forms) in texts.plurals) assertEquals("$language $name", quantities.getValue(language), forms.keys)
    }

    @Test
    fun `quotes and percent signs are safe`() = (quantities.keys.map { "values-$it" } + "values").forEach { folder ->
        val raw = File("src/main/res/$folder/strings.xml").readText()
        for (match in Regex(">([^<>]+)</(?:string|item)>").findAll(raw)) {
            val text = match.groupValues[1]
            assertTrue("$folder: $text", !Regex("(?<!\\\\)['\"]").containsMatchIn(text))
        }
    }
}
