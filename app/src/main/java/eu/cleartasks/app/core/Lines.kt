package eu.cleartasks.app.core

/** So many lines are taken at once. */
const val MAX_LINES = 100

/** The lines of [text], each trimmed, without blank ones. */
fun splitLines(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }

private val bullet = Regex("""^(?:[-*+•‣◦▪·–]|(\d{1,3})[.)])(?:\s+|$)""")
private val box = Regex("""^(?:\[[ xX]?]|[☐☑☒])\s*""")

/** Like [splitLines], and without the bullets, numbers and boxes of a list if every line has one. */
fun taskLines(text: String): List<String> {
    val lines = splitLines(text)
    // A list is counted from 1 on; other numbers belong to the text, as in "24. December".
    val numbers = lines.mapNotNull { bullet.find(it)?.groups?.get(1)?.value?.toInt() }
    if (numbers.any { it != 1 } && numbers != (1..numbers.size).toList()) return lines
    val bare = lines.map { it.replaceFirst(bullet, "").replaceFirst(box, "") }
    return if (bare.indices.all { bare[it] != lines[it] }) bare.filter { it.isNotEmpty() } else lines
}
