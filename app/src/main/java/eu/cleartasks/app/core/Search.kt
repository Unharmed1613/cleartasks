package eu.cleartasks.app.core

import java.text.Collator
import java.text.Normalizer
import java.util.Locale

data class SearchHits(val open: List<Task>, val done: List<Task>)

private val spaces = Regex("\\s+")

/** Without case and accents. An umlaut is an accented letter here, not two letters. */
private fun folded(text: String): String {
    val letters = if (text.all { it < '\u0080' }) text else buildString(text.length) {
        for (char in Normalizer.normalize(text, Normalizer.Form.NFD)) {
            if (char.category != CharCategory.NON_SPACING_MARK) append(char)
        }
    }
    return letters.lowercase(Locale.ROOT).replace("ß", "ss")
}

private fun words(query: String): List<String> = folded(query).split(spaces).filter { it.isNotEmpty() }

/** [tasks] made ready for looking through them again and again, which takes far longer than a search. */
class Searchable(tasks: List<Task>) {
    // A line break between title and note, which no word contains.
    private val texts = tasks.map { it to folded("${it.title}\n${it.note}") }

    /** The tasks that have every word of [query] in their title or note; none for a blank one. */
    fun search(query: String): SearchHits {
        val words = words(query)
        if (words.isEmpty()) return SearchHits(emptyList(), emptyList())
        val (open, done) = texts.filter { (_, text) -> words.all { it in text } }
            .map { (task) -> task }
            .partition { it.completedAt == null }
        return SearchHits(open.sortedFor(SortOrder.DUE, Collator.getInstance()), done.doneNewestFirst())
    }
}

/** The first line of the note with a word the title lacks; null when the title holds every word. */
fun matchingNoteLine(task: Task, query: String): String? {
    val title = folded(task.title)
    val missing = words(query).filter { it !in title }
    if (missing.isEmpty()) return null
    return task.note.lineSequence()
        .firstOrNull { line -> folded(line).let { text -> missing.any { it in text } } }
        ?.trim()
}
