package eu.cleartasks.app.core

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
    // Line breaks between title, subtasks and note, which no word contains.
    private val texts = tasks.map { task ->
        task to folded((listOf(task.title) + task.subtasks.map { it.title } + task.note).joinToString("\n"))
    }

    /** The tasks that have every word of [query] in their title, subtasks or note; none for a blank one. */
    fun search(query: String): SearchHits {
        val words = words(query)
        if (words.isEmpty()) return SearchHits(emptyList(), emptyList())
        val (open, done) = texts.filter { (_, text) -> words.all { it in text } }
            .map { (task) -> task }
            .partition { it.completedAt == null }
        return SearchHits(open.sortedWith(importantFirst.then(byDue)), done.doneNewestFirst())
    }
}

/** Whether a text has a word of [query] that the title of [task] lacks. */
private fun fillsIn(task: Task, query: String): (String) -> Boolean {
    val title = folded(task.title)
    val missing = words(query).filter { it !in title }
    return { text -> missing.isNotEmpty() && folded(text).let { folded -> missing.any { it in folded } } }
}

/** The first line of the note with a word the title lacks; null when the title holds every word. */
fun matchingNoteLine(task: Task, query: String): String? =
    task.note.lineSequence().firstOrNull(fillsIn(task, query))?.trim()

/** The first subtask with a word the title lacks; null when the title holds every word. */
fun matchingSubtask(task: Task, query: String): Subtask? {
    val matches = fillsIn(task, query)
    return task.subtasks.firstOrNull { matches(it.title) }
}
