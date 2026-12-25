package eu.cleartasks.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/** Runs on the device too: Android reads letters by tables of its own. */
class TagsTest {
    private fun found(title: String) = findTags(title).map { it.name }

    @Test
    fun aTagIsAWordBehindAHash() {
        assertEquals(listOf("Familie"), found("Oma anrufen #Familie"))
        assertEquals(listOf("2026-plan"), found("#2026-plan x"))
        assertEquals(listOf("a", "b"), found("Kauf #a, #b."))
        assertEquals(listOf("परिवार"), found("दवा #परिवार"))
        assertEquals(listOf("عائلة"), found("اتصل #عائلة"))
        assertEquals(listOf("家"), found("买菜 #家，快"))
        assertEquals(listOf(TagMatch(4..11, "Familie")), findTags("Oma #Familie!"))
        assertEquals(1, found("#" + "x".repeat(30) + " y").size)
    }

    @Test
    fun otherHashesAreText() {
        val texts = listOf(
            "Haus #3", "C# lernen", "example.org/#top x", "#" + "x".repeat(31) + " y", "# x", "#-", "#a#b", "#node.js", "",
        )
        texts.forEach { assertEquals(it, emptyList<String>(), found(it)) }
    }

    @Test
    fun aNewTagIsMadeToFit() {
        assertEquals("Haus_und_Hof", cleanTag("  #Haus und  Hof! "))
        assertEquals("a-b_c", cleanTag("a-b_c"))
        assertEquals("x".repeat(30), cleanTag("x".repeat(40)))
        assertNull(cleanTag("12"))
        assertNull(cleanTag(" #! "))
    }

    @Test
    fun whatIsMadeToFitIsFound() =
        listOf("Haus und Hof", "परिवार के", "x".repeat(40), "É-1").forEach {
            assertEquals(listOf(cleanTag(it)), found("#${cleanTag(it)} y"))
        }

    @Test
    fun aKnownSpellingWinsAndNothingIsThereTwice() {
        assertEquals(listOf("Familie", "neu"), unifyTags(listOf("familie", "neu", "FAMILIE", "Neu"), listOf("Familie")))
        assertEquals(MAX_TAGS, unifyTags((1..12).map { "t$it" }, emptyList()).size)
    }

    @Test
    fun theMostUsedTagComesFirst() {
        fun task(vararg tags: String) = Task(
            uid = "t", listId = 1, title = "t", createdAt = Instant.EPOCH, modifiedAt = Instant.EPOCH, tags = tags.toList(),
        )
        assertEquals(
            listOf(TagCount("b", 3), TagCount("a", 1), TagCount("c", 1)),
            tagsByUse(listOf(task("c", "b"), task("a", "b"), task("B"), task())),
        )
    }

    @Test
    fun aTagIsBeingTypedUpToTheCursor() {
        assertEquals(4..4, tagBeingTyped("Oma #", 5))
        assertEquals(4..7, tagBeingTyped("Oma #Fam", 8))
        assertEquals(4..7, tagBeingTyped("Oma #Fam morgen", 8))
        assertNull(tagBeingTyped("Oma #Fam", 6))
        assertNull(tagBeingTyped("Oma #Fam ", 9))
        assertNull(tagBeingTyped("C#", 2))
        assertNull(tagBeingTyped("Oma", 3))
        assertNull(tagBeingTyped("", 0))
    }
}
