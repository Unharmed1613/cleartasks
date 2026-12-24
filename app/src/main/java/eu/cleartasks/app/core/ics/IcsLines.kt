package eu.cleartasks.app.core.ics

import java.util.Locale

/** One line of an iCalendar file. Names are upper case, [value] is as it was written. */
data class IcsProperty(val name: String, val params: Map<String, String>, val value: String)

/** RFC 5545 counts bytes, without the line end. */
private const val MAX_LINE_BYTES = 75

/** Breaks a line that is too long into several, none of them within a character. */
fun foldLine(line: String): String = buildString {
    var bytes = 0
    var index = 0
    while (index < line.length) {
        val char = line.codePointAt(index)
        val size = when {
            char < 0x80 -> 1
            char < 0x800 -> 2
            char < 0x10000 -> 3
            else -> 4
        }
        if (bytes + size > MAX_LINE_BYTES) {
            append("\r\n ")
            bytes = 1
        }
        appendCodePoint(char)
        bytes += size
        index += Character.charCount(char)
    }
}

private val FOLD = Regex("\r?\n[ \t]")
/** The text of a file. Unfolded first: some apps fold by bytes, within a character. */
fun icsText(bytes: ByteArray): String {
    val kept = ByteArray(bytes.size)
    var size = 0
    var index = 0
    while (index < bytes.size) {
        val lineEnd = when {
            bytes[index] == LF -> 1
            bytes[index] == CR && bytes.getOrNull(index + 1) == LF -> 2
            else -> 0
        }
        val next = bytes.getOrNull(index + lineEnd)
        if (lineEnd > 0 && (next == SPACE || next == TAB)) {
            index += lineEnd + 1
        } else {
            kept[size++] = bytes[index++]
        }
    }
    return String(kept, 0, size)
}

private const val CR = '\r'.code.toByte()
private const val LF = '\n'.code.toByte()
private const val SPACE = ' '.code.toByte()
private const val TAB = '\t'.code.toByte()

private val LINE_END = Regex("\r?\n")

/** The lines of [text] as they were before folding, without empty ones. */
fun unfoldLines(text: String): List<String> = text.replace(FOLD, "").split(LINE_END).filter { it.isNotBlank() }

fun escapeText(text: String): String = text
    .replace("\\", "\\\\")
    .replace(";", "\\;")
    .replace(",", "\\,")
    .replace("\r\n", "\n")
    .replace('\r', '\n')
    .replace("\n", "\\n")

fun unescapeText(text: String): String = buildString {
    var index = 0
    while (index < text.length) {
        val char = text[index++]
        if (char != '\\' || index == text.length) {
            append(char)
        } else {
            val escaped = text[index++]
            append(if (escaped == 'n' || escaped == 'N') '\n' else escaped)
        }
    }
}

/** Null for a line that is no property. The value of a parameter may hold : ; and , in quotes. */
fun parseProperty(line: String): IcsProperty? {
    var quoted = false
    val ends = mutableListOf<Int>()
    val colon = line.indices.firstOrNull { index ->
        when (line[index]) {
            '"' -> quoted = !quoted
            ';' -> if (!quoted) ends += index
            ':' -> if (!quoted) return@firstOrNull true
        }
        false
    } ?: return null
    val parts = (listOf(-1) + ends).zip(ends + colon) { from, to -> line.substring(from + 1, to) }
    val name = parts.first()
    if (name.isEmpty() || !name.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' }) return null
    return IcsProperty(
        name = name.uppercase(Locale.ROOT),
        params = parts.drop(1).associate {
            it.substringBefore('=').uppercase(Locale.ROOT) to it.substringAfter('=', "").replace("\"", "")
        },
        value = line.substring(colon + 1),
    )
}
