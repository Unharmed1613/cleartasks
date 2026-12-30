package eu.cleartasks.app.core

/** What another app has handed over, as the title and the note of a task. */
data class SharedText(val title: String, val note: String)

/** A first line that is longer than this is a paragraph rather than a title. */
const val MAX_SHARED_TITLE = 200

/** The [subject], or else the first line of [text], is the title and the rest the note; null when both are blank. */
fun sharedText(subject: String?, text: String?): SharedText? {
    val lines = text.orEmpty().trim().lines()
    val first = cleanTitle(lines.first())
    val named = cleanTitle(subject.orEmpty())
    val whole = named.ifEmpty { first }
    if (whole.isEmpty()) return null
    val title = shortened(whole)
    // A title that had to be cut is whole in the note.
    val rest = if (whole == first && title == whole) lines.drop(1) else lines
    val note = if (title != whole && whole != first) listOf(whole) + rest else rest
    return SharedText(title, cleanNote(limitNote(cleanNote(note.joinToString("\n")))))
}

private fun shortened(title: String): String {
    if (title.length <= MAX_SHARED_TITLE) return title
    val cut = title.take(MAX_SHARED_TITLE - 1).let { if (it.last().isHighSurrogate()) it.dropLast(1) else it }
    val words = cut.substringBeforeLast(" ", "")
    return words.ifEmpty { cut }.trimEnd() + "…"
}
