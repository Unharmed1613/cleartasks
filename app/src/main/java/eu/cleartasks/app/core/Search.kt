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

/** Whether [title] has every word of [query], as the search understands it. */
fun titleMatches(title: String, query: String): Boolean = folded(title).let { text -> words(query).all { it in text } }

/** [tasks] made ready for looking through them again and again, which takes far longer than a search. */
class Searchable(tasks: List<Task>) {
    private val keys = tasks.associate { task -> task.id to task.tags.map(::tagKey) }

    // Line breaks between title, tags, subtasks and note, which no word contains.
    private val texts = tasks.map { task ->
        task to folded((listOf(task.title) + task.tags.map { "#$it" } + task.subtasks.map { it.title } + task.note).joinToString("\n"))
    }

    /**
     * The tasks that have every word of [query] in their title, tags, subtasks or note and all of
     * the [tags], given by their keys; none where neither is given.
     */
    fun search(query: String, tags: Set<String> = emptySet()): SearchHits {
        val words = words(query)
        if (words.isEmpty() && tags.isEmpty()) return SearchHits(emptyList(), emptyList())
        val (open, done) = texts.filter { (task, text) -> keys.getValue(task.id).containsAll(tags) && words.all { it in text } }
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
