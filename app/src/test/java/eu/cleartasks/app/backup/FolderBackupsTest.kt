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

/** What is different with a folder on the phone; [BackupsTest] has the rest. */
class FolderBackupsTest {
    private object System : BackupSystem {
        var network: Boolean? = null
        override fun schedule(wait: Duration, atLatest: Duration?, needsNetwork: Boolean) {
            network = needsNetwork
        }
        override val isScheduled = false
        override fun cancelScheduled() = Unit
        override fun warn() = true
        override fun cancelWarning() = Unit
    }

    private val folders = FakeFolders("a", "b")
    private val file = temporaryFile()
    private val store = LinkStore(file, PlainSealer())
    private var now = ZonedDateTime.parse("2026-12-24T14:20:00+01:00[Europe/Berlin]")
    private var tasks = "one"
    private val koofr = FakeKoofr()
    private val backups = Backups(
        store, FakeKoofr.KEYS, BrowserSignIn(FakeKoofr.KEYS, "test.app", koofr) { now.toInstant().toEpochMilli() },
        FakeGoogle(), folders, koofr, { "k3f9" }, { ExportedTasks("SUMMARY:$tasks\r\n", 1) }, { now }, System,
    )
    private val link get() = store.link.value!!
    private fun files(folder: String = "a") = folders.folders.getValue(folder)

    @Test
    fun `choosing a folder makes the first backup and never needs a network`() = runBlocking {
        backups.chooseFolder("a")
        assertEquals(Told(BackupMessage.CONNECTED, BackupService.FOLDER), backups.message.value)
        assertEquals(setOf("cleartasks-2026-12-24-k3f9.ics"), files().keys)
        assertEquals("Documents/a", link.account)
        assertEquals(link, LinkStore(file, PlainSealer()).link.value)
        backups.changed()
        assertEquals(false, System.network)
        assertEquals(0, koofr.requests.size)
    }

    @Test
    fun `seven stay there too, and other files are left alone`() = runBlocking {
        files()["cleartasks-2026-12-24.ics"] = "export"
        backups.chooseFolder("a")
        repeat(9) {
            now = now.plusDays(1)
            tasks = "change $it"
            assertEquals(SaveResult.SAVED, backups.save())
        }
        assertEquals(8, files().size)
        assertEquals("export", files()["cleartasks-2026-12-24.ics"])
        assertEquals("SUMMARY:change 8\r\n", backups.read(backups.list()!!.first())!!.decodeToString())
    }

    @Test
    fun `a folder that is gone is named until it is back or another one is chosen`() = runBlocking {
        backups.chooseFolder("a")
        val gone = folders.folders.remove("a")!!
        tasks = "two"
        assertEquals(SaveResult.FAILED, backups.save())
        assertEquals(BackupProblem.FOLDER_GONE, link.problem)
        assertNull(backups.list())
        folders.folders["a"] = gone
        assertEquals(SaveResult.SAVED, backups.save())
        assertNull(link.problem)

        folders.folders.remove("a")
        backups.chooseFolder("b")
        assertNull(link.problem)
        assertEquals(setOf("b"), folders.kept)
        assertEquals(1, files("b").size)
    }

    @Test
    fun `backups in another folder are asked about, those in the same one not again`() = runBlocking {
        backups.chooseFolder("a")
        files("b")["cleartasks-2026-12-20-aaaa.ics"] = "old"
        backups.chooseFolder("a")
        assertFalse(link.found)
        backups.chooseFolder("b")
        assertTrue(link.found)
        assertEquals(1, files("b").size)
    }

    @Test
    fun `a folder that cannot be kept changes nothing`() = runBlocking {
        backups.chooseFolder("a")
        backups.chooseFolder("nowhere")
        assertEquals(Told(BackupMessage.NOT_CONNECTED, BackupService.FOLDER), backups.message.value)
        assertEquals("a", link.folder)
        assertEquals(setOf("a"), folders.kept)
    }

    @Test
    fun `a folder that takes no files is named at once`() = runBlocking {
        folders.broken = true
        backups.chooseFolder("a")
        assertEquals(BackupProblem.NO_ANSWER, link.problem)
    }

    @Test
    fun `a full phone is named`() = runBlocking {
        backups.chooseFolder("a")
        folders.full = true
        tasks = "two"
        assertEquals(SaveResult.RETRY, backups.save())
        assertEquals(BackupProblem.STORAGE_FULL, link.problem)
    }

    @Test
    fun `turned off, the access is given back and the files stay`() = runBlocking {
        backups.chooseFolder("a")
        backups.disconnect()
        assertNull(store.link.value)
        assertEquals(emptySet<String>(), folders.kept)
        assertEquals(1, files().size)
    }
}
