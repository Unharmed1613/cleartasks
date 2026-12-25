package eu.cleartasks.app.core

import eu.cleartasks.app.core.phrases.DatePhrase
import eu.cleartasks.app.core.phrases.findDatePhrase
import eu.cleartasks.app.core.phrases.saysSomething
import eu.cleartasks.app.core.phrases.withoutParts
import java.time.LocalDate
import java.time.LocalDateTime

/** [title] is what is left once phrase and tags are taken out. */
data class ReadTitle(val title: String, val phrase: DatePhrase?, val tags: List<TagMatch>)

/** Stands in for a tag while a date is looked for: a sign of no meaning, like the points of a title. */
private const val HIDDEN = "_"

/**
 * What [title] says besides its text. The first ones are as in [findDatePhrase]. [ignoredTags] holds
 * the keys of tags that are to stay in the title, and so do those that are too many for a task
 * that has [chosenTags] already. A title of nothing but tags is a title.
 */
fun readTitle(
    title: String,
    language: String,
    now: LocalDateTime,
    chosen: LocalDate? = null,
    ignored: Set<String> = emptySet(),
    earliest: LocalDate = now.toLocalDate(),
    ignoredTags: Set<String> = emptySet(),
    chosenTags: List<String> = emptyList(),
    withTags: Boolean = true,
): ReadTitle {
    val keys = chosenTags.map(::tagKey).toMutableSet()
    val tags = if (!withTags) emptyList() else findTags(title).filter {
        val key = tagKey(it.name)
        key !in ignoredTags && (key in keys || keys.size < MAX_TAGS && keys.add(key))
    }
    if (tags.isNotEmpty() && !saysSomething(withoutParts(title, tags.map { it.range }))) {
        return ReadTitle(title, null, emptyList())
    }
    // Of the same length, so that every place stays the same.
    val hidden = tags.fold(title) { text, tag ->
        text.replaceRange(tag.range, HIDDEN.repeat(tag.range.last - tag.range.first + 1))
    }
    val phrase = findDatePhrase(hidden, language, now, chosen, ignored, earliest)
    val parts = phrase?.parts.orEmpty() + tags.map { it.range }
    return ReadTitle(if (parts.isEmpty()) title else withoutParts(title, parts), phrase, tags)
}
