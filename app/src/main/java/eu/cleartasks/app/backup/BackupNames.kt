package eu.cleartasks.app.backup

import java.security.MessageDigest
import java.security.SecureRandom
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** A backup that lies at the service. [own] tells those of this installation from those of others. */
data class SavedBackup(val name: String, val day: LocalDate, val own: Boolean)

private val INSTALL_ID = Regex("[a-z0-9]{4}")
private val NAME = Regex("""cleartasks-(\d{4}-\d{2}-\d{2})-([a-z0-9]{4})\.ics""")

internal fun isInstallId(text: String) = INSTALL_ID.matches(text)

internal fun newInstallId(): String {
    val random = SecureRandom()
    val signs = ('a'..'z') + ('0'..'9')
    return (1..4).map { signs[random.nextInt(signs.size)] }.joinToString("")
}

internal fun backupName(day: LocalDate, installId: String) = "cleartasks-$day-$installId.ics"

/** Newest first. Files named otherwise are left out, so they are never deleted either. */
internal fun backupsAmong(names: List<String>, installId: String): List<SavedBackup> = names.mapNotNull { name ->
    val (day, id) = NAME.matchEntire(name)?.destructured ?: return@mapNotNull null
    try {
        SavedBackup(name, LocalDate.parse(day), own = id == installId)
    } catch (_: DateTimeParseException) {
        null
    }
}.sortedWith(compareByDescending<SavedBackup> { it.day }.thenByDescending { it.own }.thenBy { it.name })

/** The same for two exports that differ only in when they were made. */
internal fun fingerprint(ics: String): String {
    val content = ics.lineSequence().filterNot { it.startsWith("DTSTAMP:") }.joinToString("\n")
    return MessageDigest.getInstance("SHA-256").digest(content.toByteArray()).joinToString("") { "%02x".format(it) }
}
