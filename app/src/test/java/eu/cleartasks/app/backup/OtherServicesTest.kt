package eu.cleartasks.app.backup

import eu.cleartasks.app.data.ExportedTasks
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** What is different with Google Drive and Dropbox; [BackupsTest] has the rest. */
class OtherServicesTest {
    private object NoSystem : BackupSystem {
        override fun schedule(wait: Duration, atLatest: Duration?, needsNetwork: Boolean) = Unit
        override val isScheduled = false
        override fun cancelScheduled() = Unit
        override fun warn() = true
        override fun cancelWarning() = Unit
    }

    private val dropbox = FakeDropbox()
    private val drive = FakeDrive()
    private val google = FakeGoogle(drive)
    private val file = temporaryFile()
    private val store = LinkStore(file, PlainSealer())
    private var now = ZonedDateTime.parse("2026-12-24T14:20:00+01:00[Europe/Berlin]")
    private var tasks = "one"
    private val transport = Transport { if ("dropbox" in it.url) dropbox.send(it) else drive.send(it) }
    private fun backups(registration: Registration = FakeKoofr.KEYS) = Backups(
        store, registration, BrowserSignIn(registration, "test.app", transport) { now.toInstant().toEpochMilli() },
        google, FakeFolders(), transport, { "k3f9" }, { ExportedTasks("SUMMARY:$tasks ü\r\n", 1) }, { now }, NoSystem,
    )
    private val backups = backups()
    private val link get() = store.link.value!!

    private fun name(day: String, id: String = "k3f9") = "cleartasks-2026-$day-$id.ics"

    private fun part(page: String, name: String) = Regex("[?&]$name=([^&]+)").find(page)!!.groupValues[1]

    private suspend fun connectDropbox() {
        val page = backups.signInPage(BackupService.DROPBOX)!!
        dropbox.challenge = part(page, "code_challenge")
        backups.finishSignIn(part(page, "state"), "good")
    }

    private suspend fun connectGoogle() =
        backups.finishGoogle((backups.askGoogle() as GoogleGrant.Granted).token)

    private suspend fun saveOften() = repeat(9) {
        now = now.plusDays(1)
        tasks = "change $it"
        assertEquals(SaveResult.SAVED, backups.save())
    }

    @Test
    fun `only registered services are offered, and Google only with Play services`() {
        assertEquals(BackupService.entries, backups.services)
        assertEquals(listOf(BackupService.FOLDER), backups(Registration()).services)
        assertEquals(listOf(BackupService.FOLDER, BackupService.DROPBOX), backups(Registration(dropboxAppKey = "key")).services)
        google.available = false
        assertEquals(listOf(BackupService.FOLDER, BackupService.KOOFR, BackupService.DROPBOX), backups.services)
    }

    @Test
    fun `a link from before there was a choice leads to Koofr`() {
        file.writeText("""{"link":{"id":"x","access":"a","refresh":"r","expiresAt":5,"settled":true}}""")
        val old = LinkStore(file, PlainSealer()).link.value!!
        assertEquals(BackupService.KOOFR, old.service)
        assertEquals("r", old.refreshToken)
        assertTrue(old.settled)
    }

    @Test
    fun `Dropbox gets a proof instead of a secret`() = runBlocking {
        val page = backups.signInPage(BackupService.DROPBOX)!!
        assertTrue(page.startsWith("https://www.dropbox.com/oauth2/authorize?client_id=key&"))
        assertTrue("token_access_type=offline" in page && "code_challenge_method=S256" in page)
        // A code that someone else's sign-in has led to.
        dropbox.challenge = "another"
        backups.finishSignIn(part(page, "state"), "good")
        assertEquals(Told(BackupMessage.NOT_CONNECTED, BackupService.DROPBOX), backups.message.value)
        assertNull(store.link.value)

        connectDropbox()
        assertEquals(Told(BackupMessage.CONNECTED, BackupService.DROPBOX), backups.message.value)
        assertEquals(mapOf(name("12-24") to "SUMMARY:one ü\r\n"), dropbox.files.toMap())
        assertEquals(link, LinkStore(file, PlainSealer()).link.value)
    }

    @Test
    fun `Dropbox keeps seven, and all that is not ours`() = runBlocking {
        connectDropbox()
        dropbox.files += mapOf(name("01-01", "aaaa") to "x", "photo.jpg" to "x")
        saveOften()
        assertEquals(7, backups.list()!!.count { it.own })
        assertEquals(9, dropbox.files.size)
        assertTrue(name("01-01", "aaaa") in dropbox.files)
        assertEquals("SUMMARY:change 8 ü\r\n", backups.read(backups.list()!!.first())!!.decodeToString())
    }

    @Test
    fun `Dropbox tokens are renewed until it refuses`() = runBlocking {
        connectDropbox()
        now = now.plusHours(5)
        tasks = "two"
        assertEquals(SaveResult.SAVED, backups.save())
        dropbox.full = true
        tasks = "three"
        assertEquals(SaveResult.RETRY, backups.save())
        assertEquals(BackupProblem.STORAGE_FULL, link.problem)
        dropbox.valid = "another"
        dropbox.refusesRefresh = true
        assertEquals(SaveResult.FAILED, backups.save())
        assertEquals(BackupProblem.SIGN_IN_AGAIN, link.problem)
    }

    @Test
    fun `Drive gets one folder and one file for each day`() = runBlocking {
        connectGoogle()
        assertEquals(Told(BackupMessage.CONNECTED, BackupService.GOOGLE_DRIVE), backups.message.value)
        assertEquals(FakeGoogle.ACCOUNT, link.account)
        tasks = "two"
        assertEquals(SaveResult.SAVED, backups.save())
        now = now.plusDays(1)
        assertEquals(SaveResult.SAVED, backups.save(asked = true))
        assertEquals(listOf(name("12-24"), name("12-25")), drive.names)
        val folder = drive.entries.single { it.type == FakeDrive.FOLDER }
        assertEquals("cleartasks", folder.name)
        assertTrue(drive.entries.filter { it != folder }.all { it.parent == folder.id && it.text == "SUMMARY:two ü\r\n" })
        assertEquals(link, LinkStore(file, PlainSealer()).link.value)
        assertFalse(drive.valid in file.readText())
    }

    @Test
    fun `Drive keeps seven, and all that is not ours`() = runBlocking {
        connectGoogle()
        drive.add(name("01-01", "aaaa"), "text/calendar", null, "x")
        saveOften()
        assertEquals(7, backups.list()!!.count { it.own })
        assertTrue(name("01-01", "aaaa") in drive.names)
        assertEquals("SUMMARY:change 8 ü\r\n", backups.read(backups.list()!!.first())!!.decodeToString())
    }

    @Test
    fun `a folder in the bin is left there`() = runBlocking {
        connectGoogle()
        drive.entries.forEach { it.trashed = true }
        assertEquals(SaveResult.SAVED, backups.save(asked = true))
        val folder = drive.entries.single { it.type == FakeDrive.FOLDER && !it.trashed }
        assertEquals(folder.id, drive.entries.last().parent)
    }

    @Test
    fun `Drive names its trouble, but not a missing network`() = runBlocking {
        connectGoogle()
        tasks = "two"
        google.offline = true
        assertEquals(SaveResult.RETRY, backups.save())
        assertNull(link.problem)
        assertNull(backups.askGoogle())
        google.offline = false
        drive.full = true
        assertEquals(SaveResult.RETRY, backups.save())
        assertEquals(BackupProblem.STORAGE_FULL, link.problem)
        google.revoked = true
        assertEquals(SaveResult.FAILED, backups.save())
        assertEquals(BackupProblem.SIGN_IN_AGAIN, link.problem)

        google.revoked = false
        drive.full = false
        connectGoogle()
        assertNull(link.problem)
        assertEquals(listOf(name("12-24")), drive.names)
    }

    @Test
    fun `backups of another phone are asked about first`() = runBlocking {
        drive.add(name("12-20", "aaaa"), "text/calendar", null, "old")
        connectGoogle()
        assertTrue(link.found)
        assertEquals(SaveResult.ASKING, backups.save(asked = true))
        backups.settle()
        assertEquals(SaveResult.SAVED, backups.save())
        assertEquals(2, drive.names.size)
    }

    @Test
    fun `going to another service starts afresh`() = runBlocking {
        connectGoogle()
        backups.disconnect()
        dropbox.files[name("12-20", "aaaa")] = "old"
        connectDropbox()
        assertNull(link.savedAt)
        assertTrue(link.found)
        assertEquals(1, drive.names.size)
    }
}
