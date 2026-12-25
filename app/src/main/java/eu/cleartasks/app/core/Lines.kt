package eu.cleartasks.app.core

/** The lines of [text], each trimmed, without blank ones. */
fun splitLines(text: String): List<String> = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
