package eu.cleartasks.app.core

import java.util.Locale

const val MAX_TAGS = 10
const val MAX_TAG_LENGTH = 30

/** A tag in a title; [range] includes the #. */
data class TagMatch(val range: IntRange, val name: String)

/** How many tasks have a tag. */
data class TagCount(val name: String, val count: Int)

/** The same for every spelling of a tag. */
fun tagKey(name: String): String = name.lowercase(Locale.ROOT)

// Character by character rather than with a regular expression, which Android reads differently.

private fun isTagCharacter(code: Int) = Character.isLetterOrDigit(code) || code == '-'.code || code == '_'.code ||
    // Hindi and Arabic write vowels as marks, and join or part letters with characters of no width.
    code == 0x200C || code == 0x200D ||
    when (Character.getType(code).toByte()) {
        Character.NON_SPACING_MARK, Character.COMBINING_SPACING_MARK -> true
        else -> false
    }

private fun hasLetter(text: String) = text.codePoints().anyMatch(Character::isLetter)

private fun isSpace(char: Char) = char.isWhitespace() || char == '\u00a0'

private const val POINTS = ".,;:!?…)]}\"'“”’»،؛؟।॥"
private const val CHINESE_POINTS = "。，、；：！？）」』》"

/** Where the tag characters from [from] on end. */
private fun endOfName(title: String, from: Int): Int {
    var at = from
    while (at < title.length) {
        val code = title.codePointAt(at)
        if (!isTagCharacter(code)) break
        at += Character.charCount(code)
    }
    return at
}

/** Whether a word can end before [at]: at a space, or at points with nothing right behind them. */
private fun wordEnds(title: String, at: Int): Boolean {
    if (title.getOrNull(at)?.let { it in CHINESE_POINTS } == true) return true
    var next = at
    while (next < title.length && title[next] in POINTS) next++
    return next == title.length || isSpace(title[next])
}

private fun startsWord(title: String, at: Int) = at == 0 || isSpace(title[at - 1])

/** The tags in [title], in order: a # at the start of a word and a name with a letter in it. */
fun findTags(title: String): List<TagMatch> = title.indices
    .filter { title[it] == '#' && startsWord(title, it) }
    .mapNotNull { hash ->
        val end = endOfName(title, hash + 1)
        val name = title.substring(hash + 1, end)
        TagMatch(hash until end, name).takeIf { name.length <= MAX_TAG_LENGTH && hasLetter(name) && wordEnds(title, end) }
    }

/** [raw], typed as the name of a tag, as one can be; null if no letter is left. */
fun cleanTag(raw: String): String? = buildString {
    for (word in raw.split(' ', '\u00a0', '\t', '\n', '\r')) {
        val part = buildString {
            word.codePoints().filter(::isTagCharacter).forEach { appendCodePoint(it) }
        }
        if (part.isEmpty()) continue
        if (isNotEmpty()) append('_')
        append(part)
    }
}.let { name ->
    val cut = name.take(MAX_TAG_LENGTH)
    if (cut.length < name.length && cut.last().isHighSurrogate()) cut.dropLast(1) else cut
}.takeIf(::hasLetter)

/** [names] as a task gets them: spelled as in [existing], each once, and no more than it can have. */
fun unifyTags(names: List<String>, existing: List<String>): List<String> {
    val spelled = existing.asReversed().associateBy(::tagKey)
    return names.map { spelled[tagKey(it)] ?: it }.distinctBy(::tagKey).take(MAX_TAGS)
}

/** All tags of [tasks], the most used first. */
fun tagsByUse(tasks: List<Task>): List<TagCount> = countTags(tasks.flatMap { it.tags })

internal fun countTags(names: List<String>): List<TagCount> = names
    .groupBy(::tagKey)
    .map { (key, names) -> key to TagCount(names.first(), names.size) }
    .sortedWith(compareByDescending<Pair<String, TagCount>> { it.second.count }.thenBy { it.first })
    .map { it.second }

/** The tag whose end is being typed at [cursor], with its #; the name may still be empty. */
fun tagBeingTyped(title: String, cursor: Int): IntRange? {
    if (cursor !in 1..title.length) return null
    val hash = title.lastIndexOf('#', cursor - 1)
    if (hash < 0 || !startsWord(title, hash) || endOfName(title, hash + 1) != cursor) return null
    return hash until cursor
}
