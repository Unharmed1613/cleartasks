package eu.cleartasks.app.backup

import eu.cleartasks.app.data.ExportedTasks
import java.io.File
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupsTest {
    private class FakeSystem : BackupSystem {
        val waits = mutableListOf<Pair<Duration, Duration?>>()
        override var isScheduled = false
        var warnings = 0
        var warningShows = true

        override fun schedule(wait: Duration, atLatest: Duration?, needsNetwork: Boolean) {
            assertTrue(needsNetwork)
            waits += wait to atLatest
            isScheduled = true
        }

        override fun cancelScheduled() {
            isScheduled = false
        }

        override fun warn(): Boolean {
            if (warningShows) warnings++
            return warningShows
        }

        override fun cancelWarning() = Unit
    }

    private val koofr = FakeKoofr()
    private val system = FakeSystem()
    private val file: File = temporaryFile()
    private val sealer = PlainSealer()
    private val store = LinkStore(file, sealer)
    private var now = ZonedDateTime.parse("2026-12-24T14:20:00+01:00[Europe/Berlin]")
    private var tasks = "one"
    private var count = 1
    private val signIn = BrowserSignIn(FakeKoofr.KEYS, "test.app", koofr) { now.toInstant().toEpochMilli() }
    private val backups = Backups(
        store, FakeKoofr.KEYS, signIn, FakeGoogle(), FakeFolders(), koofr, { "k3f9" }, { ExportedTasks("DTSTAMP:$now\r\nSUMMARY:$tasks\r\n", count) }, { now }, system,
    )
    private val link get() = store.link.value!!
    private val names get() = koofr.files.orEmpty().keys.sorted()

    private fun state(page: String) = Regex("state=([^&]+)").find(page)!!.groupValues[1]

    private suspend fun connect() = backups.finishSignIn(state(backups.signInPage(BackupService.KOOFR)!!), "good")

    private fun name(day: String, id: String = "k3f9") = "cleartasks-2026-$day-$id.ics"

    @Test
    fun `the page asks for no more than the backups need`() = runBlocking {
        val page = backups.signInPage(BackupService.KOOFR)!!
        assertTrue(page.startsWith("https://app.koofr.net/oauth2/auth?client_id=id&response_type=code&"))
        assertTrue("scope=mounts.read%20files.read%20files.edit&" in page)
        assertTrue("redirect_uri=test.app%3A%2F%2Foauth%2Fkoofr&" in page)
        assertFalse("secret" in page)
    }

    @Test
    fun `signing in makes the folder and the first backup`() = runBlocking {
        connect()
        assertEquals(BackupMessage.CONNECTED, backups.message.value?.message)
        assertEquals(listOf(name("12-24")), names)
        assertTrue("SUMMARY:one" in koofr.files!!.values.single())
        assertEquals(now.toInstant().toEpochMilli(), link.savedAt)
        assertTrue(link.settled)
        assertNull(link.problem)
        assertEquals(link, LinkStore(file, sealer).link.value)
    }

    @Test
    fun `an answer nobody waits for does nothing`() = runBlocking {
        backups.finishSignIn("made up", "good")
        backups.finishSignIn(null, null)
        val state = state(backups.signInPage(BackupService.KOOFR)!!)
        backups.finishSignIn("made up", "good")
        assertNull(store.link.value)
        assertNull(backups.message.value?.message)
        assertEquals(0, koofr.requests.size)

        backups.finishSignIn(state, "good")
        val first = link
        backups.finishSignIn(state, "good")
        assertEquals(first, link)
    }

    @Test
    fun `saying no, a wrong code and a late answer leave it unconnected`() = runBlocking {
        backups.finishSignIn(state(backups.signInPage(BackupService.KOOFR)!!), null)
        assertEquals(BackupMessage.NOT_CONNECTED, backups.message.value?.message)
        backups.messageShown()
        backups.finishSignIn(state(backups.signInPage(BackupService.KOOFR)!!), "bad")
        assertEquals(BackupMessage.NOT_CONNECTED, backups.message.value?.message)
        backups.messageShown()
        val state = state(backups.signInPage(BackupService.KOOFR)!!)
        now = now.plusHours(1)
        backups.finishSignIn(state, "good")
        assertEquals(BackupMessage.NOT_CONNECTED, backups.message.value?.message)
        assertNull(store.link.value)
    }

    @Test
    fun `without a connection nothing goes to the network`() = runBlocking {
        backups.changed()
        backups.started()
        assertEquals(SaveResult.NOT_CONNECTED, backups.save(asked = true))
        assertNull(backups.list())
        assertEquals(0, koofr.requests.size)
        assertFalse(system.isScheduled)
    }

    @Test
    fun `only changes are saved, and one file is kept for each day`() = runBlocking {
        connect()
        // Twice for the first one: the folder was missing.
        assertEquals(2, koofr.asked("/put?"))
        now = now.plusHours(2)
        assertEquals(SaveResult.UNCHANGED, backups.save())
        assertEquals(2, koofr.asked("/put?"))
        tasks = "two"
        assertEquals(SaveResult.SAVED, backups.save())
        assertEquals(listOf(name("12-24")), names)
        assertTrue("SUMMARY:two" in koofr.files!!.values.single())
        now = now.plusDays(1)
        assertEquals(SaveResult.UNCHANGED, backups.save())
        assertEquals(SaveResult.SAVED, backups.save(asked = true))
        assertEquals(listOf(name("12-24"), name("12-25")), names)
    }

    @Test
    fun `seven of this installation stay, and all of the others`() = runBlocking {
        connect()
        koofr.files!! += mapOf(name("01-01", "aaaa") to "x", "cleartasks-2026-01-01.ics" to "x", "photo.jpg" to "x")
        repeat(9) {
            now = now.plusDays(3)
            tasks = "change $it"
            assertEquals(SaveResult.SAVED, backups.save())
        }
        val own = backups.list()!!.filter { it.own }
        assertEquals(7, own.size)
        assertEquals(now.toLocalDate(), own.first().day)
        assertTrue(names.containsAll(listOf(name("01-01", "aaaa"), "cleartasks-2026-01-01.ics", "photo.jpg")))
    }

    @Test
    fun `nothing is deleted when the new backup is not seen`() = runBlocking {
        connect()
        (10..18).forEach { koofr.files!![name("11-$it")] = "x" }
        // Koofr says yes but has not kept it.
        koofr.instead["/put?"] = FakeKoofr.answer(200)
        koofr.files!! -= name("12-24")
        tasks = "two"
        backups.save()
        assertEquals(9, names.size)
        koofr.instead.clear()
        koofr.instead["/list?"] = FakeKoofr.answer(200, "<html>")
        tasks = "three"
        assertEquals(SaveResult.SAVED, backups.save())
        assertEquals(10, names.size)
    }

    @Test
    fun `an app without tasks saves nothing`() = runBlocking {
        count = 0
        connect()
        assertEquals(SaveResult.EMPTY, backups.save(asked = true))
        assertEquals(emptyList<String>(), names)
    }

    @Test
    fun `backups that are there already are asked about first`() = runBlocking {
        koofr.files = mutableMapOf(name("12-20", "aaaa") to "old")
        connect()
        assertTrue(link.found)
        assertEquals(SaveResult.ASKING, backups.save(asked = true))
        assertEquals(listOf(name("12-20", "aaaa")), names)
        assertEquals("old", backups.read(backups.list()!!.single())!!.decodeToString())

        backups.settle()
        assertFalse(link.found)
        assertTrue(system.isScheduled)
        assertEquals(SaveResult.SAVED, backups.save())
        assertEquals(listOf(name("12-20", "aaaa"), name("12-24")), names)
    }

    @Test
    fun `an unread list does not pass for an empty one`() = runBlocking {
        koofr.files = mutableMapOf(name("12-20", "aaaa") to "old")
        koofr.instead["/list?"] = FakeKoofr.answer(200, "<html>")
        connect()
        assertFalse(link.settled)
        assertEquals(1, names.size)
        assertTrue(system.isScheduled)
        koofr.instead.clear()
        assertEquals(SaveResult.ASKING, backups.save())
    }

    @Test
    fun `a token that ran out or is refused is renewed`() = runBlocking {
        connect()
        tasks = "two"
        now = now.plusHours(2)
        assertEquals(SaveResult.SAVED, backups.save())
        koofr.valid = "another"
        tasks = "three"
        assertEquals(SaveResult.SAVED, backups.save())
        assertEquals(3, koofr.asked("/oauth2/token"))
    }

    @Test
    fun `once Koofr refuses, only signing in helps, and that asks nothing again`() = runBlocking {
        connect()
        koofr.valid = "another"
        koofr.refusesRefresh = true
        tasks = "two"
        assertEquals(SaveResult.FAILED, backups.save())
        assertEquals(BackupProblem.SIGN_IN_AGAIN, link.problem)
        val before = koofr.requests.size
        backups.save(asked = true)
        assertEquals(before, koofr.requests.size)

        connect()
        assertNull(link.problem)
        assertTrue(link.settled)
        assertTrue("SUMMARY:two" in koofr.files!!.values.single())
    }

    @Test
    fun `trouble is named, but not a missing network`() = runBlocking {
        connect()
        tasks = "two"
        koofr.offline = true
        assertEquals(SaveResult.RETRY, backups.save())
        assertNull(link.problem)
        koofr.offline = false
        koofr.instead["/put?"] = FakeKoofr.answer(503)
        assertEquals(SaveResult.RETRY, backups.save())
        assertEquals(BackupProblem.NO_ANSWER, link.problem)
        koofr.instead["/put?"] = FakeKoofr.answer(400, """{"error":{"code":"QuotaExceeded"}}""")
        assertEquals(SaveResult.RETRY, backups.save())
        assertEquals(BackupProblem.STORAGE_FULL, link.problem)
        koofr.instead.clear()
        val small = tasks
        tasks = "x".repeat(MAX_BACKUP_BYTES)
        assertEquals(SaveResult.FAILED, backups.save())
        assertEquals(BackupProblem.TOO_LARGE, link.problem)
        assertTrue("SUMMARY:one" in koofr.files!!.values.single())
        tasks = small
        assertEquals(SaveResult.SAVED, backups.save())
        assertNull(link.problem)
    }

    @Test
    fun `it waits five minutes after a change and an hour after a backup`() = runBlocking {
        connect()
        now = now.plusMinutes(10)
        backups.changed()
        assertEquals(Duration.ofMinutes(50) to Duration.ofDays(7), system.waits.last())
        now = now.plusMinutes(49)
        backups.changed()
        assertEquals(Duration.ofMinutes(5) to Duration.ofDays(7).minusMinutes(49), system.waits.last())
        // Opening the app does not put off what is planned.
        val planned = system.waits.size
        backups.started()
        assertEquals(planned, system.waits.size)
        // Nor does a clock set back by a year.
        now = now.minusYears(1)
        backups.changed()
        assertEquals(Duration.ofHours(1), system.waits.last().first)
    }

    @Test
    fun `after seven days without a backup it says so once`() = runBlocking {
        connect()
        tasks = "two"
        backups.changed()
        koofr.offline = true
        now = now.plusDays(6)
        backups.save()
        assertEquals(0, system.warnings)
        now = now.plusDays(1)
        system.warningShows = false
        backups.save()
        system.warningShows = true
        repeat(2) { backups.save() }
        assertEquals(1, system.warnings)

        koofr.offline = false
        assertEquals(SaveResult.SAVED, backups.save())
        assertNull(link.unsavedSince)
        tasks = "three"
        backups.changed()
        koofr.offline = true
        now = now.plusDays(8)
        backups.save()
        assertEquals(2, system.warnings)
    }

    @Test
    fun `turned off, the sign-in is gone and the backups stay`() = runBlocking {
        connect()
        backups.changed()
        backups.disconnect()
        assertNull(store.link.value)
        assertFalse(system.isScheduled)
        assertFalse("refresh" in file.readText())
        assertEquals(1, names.size)
    }

    @Test
    fun `a lost key means not connected, and never a crash`() = runBlocking {
        connect()
        sealer.broken = true
        assertNull(LinkStore(file, sealer).link.value)
        backups.changed()
        tasks = "two"
        assertEquals(SaveResult.RETRY, backups.save())
        assertNull(backups.signInPage(BackupService.KOOFR))
        backups.disconnect()
        file.writeText("{not json")
        sealer.broken = false
        assertNull(LinkStore(file, sealer).link.value)
        assertNotNull(store.link.value)
    }
}
