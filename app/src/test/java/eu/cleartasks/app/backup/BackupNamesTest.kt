package eu.cleartasks.app.backup

import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.ics.writeIcs
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupNamesTest {
    @Test
    fun `the name holds the day and the installation`() {
        val name = backupName(LocalDate.parse("2026-12-24"), "k3f9")
        assertEquals("cleartasks-2026-12-24-k3f9.ics", name)
        assertEquals(listOf(SavedBackup(name, LocalDate.parse("2026-12-24"), own = true)), backupsAmong(listOf(name), "k3f9"))
        repeat(50) { assertTrue(isInstallId(newInstallId())) }
    }

    @Test
    fun `only files with exactly such a name count, the newest first`() {
        val names = listOf(
            "cleartasks-2026-12-22-k3f9.ics", "cleartasks-2026-12-24-aaaa.ics", "cleartasks-2026-12-24-k3f9.ics",
            // An export made by hand, a copy by Koofr, a day that does not exist, and others.
            "cleartasks-2026-12-24.ics", "cleartasks-2026-12-24-k3f9 (1).ics", "cleartasks-2026-13-45-k3f9.ics",
            "Cleartasks-2026-12-24-k3f9.ics", "cleartasks-2026-12-24-k3f9.ics.bak", "photo.jpg",
        )
        assertEquals(
            listOf("cleartasks-2026-12-24-k3f9.ics", "cleartasks-2026-12-24-aaaa.ics", "cleartasks-2026-12-22-k3f9.ics"),
            backupsAmong(names, "k3f9").map { it.name },
        )
    }

    @Test
    fun `the time of the export makes no difference, the content does`() {
        val made = Instant.parse("2026-12-24T10:00:00Z")
        val list = TaskList(id = 1, uid = "l", name = "Privat", createdAt = made)
        // A note that looks like the line that is left out.
        val task = Task(uid = "a", listId = 1, title = "Brief", note = "x\nDTSTAMP:1", createdAt = made, modifiedAt = made)
        fun print(task: Task, now: Instant) = fingerprint(writeIcs(listOf(list), listOf(task), emptyList(), LocalTime.of(9, 0), now))

        assertEquals(print(task, made), print(task, made.plusSeconds(90)))
        assertNotEquals(print(task, made), print(task.copy(note = "x\nDTSTAMP:2"), made))
        assertNotEquals(print(task, made), print(task.copy(title = "Brief!"), made))
    }
}
