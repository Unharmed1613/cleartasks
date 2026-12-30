package eu.cleartasks.app.ui

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.R
import eu.cleartasks.app.backup.BackupMessage
import eu.cleartasks.app.backup.BackupProblem
import eu.cleartasks.app.backup.BackupSystem
import eu.cleartasks.app.backup.Backups
import eu.cleartasks.app.backup.BrowserSignIn
import eu.cleartasks.app.backup.FakeDrive
import eu.cleartasks.app.backup.FakeFolders
import eu.cleartasks.app.backup.FakeGoogle
import eu.cleartasks.app.backup.FakeKoofr
import eu.cleartasks.app.backup.FolderAccess
import eu.cleartasks.app.backup.GoogleAccess
import eu.cleartasks.app.backup.GoogleBackup
import eu.cleartasks.app.backup.LinkStore
import eu.cleartasks.app.backup.PlainSealer
import eu.cleartasks.app.backup.Transport
import eu.cleartasks.app.backup.temporaryFile
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import eu.cleartasks.app.ui.settings.BackupViewModel
import eu.cleartasks.app.ui.settings.DataScreen
import eu.cleartasks.app.ui.settings.DataViewModel
import eu.cleartasks.app.ui.settings.SettingsViewModel
import eu.cleartasks.app.ui.theme.ClearTasksTheme
import java.io.File
import java.time.Duration
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Backups that lead nowhere, for tests of the other settings. */
internal fun fakeBackups(
    repository: TaskRepository, koofr: Transport = FakeKoofr(), google: GoogleAccess = FakeGoogle(),
    folders: FolderAccess = FakeFolders(),
): Backups {
    val now = ZonedDateTime.parse("2026-12-24T14:20:00+01:00[Europe/Berlin]")
    return Backups(
        LinkStore(temporaryFile(), PlainSealer()),
        FakeKoofr.KEYS, BrowserSignIn(FakeKoofr.KEYS, "test.app", koofr) { now.toInstant().toEpochMilli() },
        google, folders, koofr, { "k3f9" }, repository::exportIcs, { now },
        object : BackupSystem {
            override fun schedule(wait: Duration, atLatest: Duration?, needsNetwork: Boolean) = Unit
            override val isScheduled = false
            override fun cancelScheduled() = Unit
            override fun warn() = true
            override fun cancelWarning() = Unit
        },
    )
}

@RunWith(AndroidJUnit4::class)
class BackupSectionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val koofr = FakeKoofr()
    private val drive = FakeDrive()
    private val folders = FakeFolders("a")
    private val google = GoogleBackup(context)
    private val pages = mutableListOf<String>()

    private lateinit var db: TasksDb
    private lateinit var repository: TaskRepository
    private lateinit var backups: Backups
    private var list = 0L

    @Before
    fun setUp() {
        google.on = false
        // Else Android's question would cover the screen.
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        val store = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        // Read the empty store once, before the screen does. A first read that starts while the test thread
        // waits for its own, in add(), can leave both waiting for good.
        runBlocking { store.defaultReminderTime.first() }
        repository = TaskRepository(db, store, ZonedDateTime::now, onChanged = {})
        backups = fakeBackups(repository, { if ("googleapis" in it.url) drive.send(it) else koofr.send(it) }, FakeGoogle(drive), folders)
        list = runBlocking { repository.addList("Privat") }
        val settings = SettingsViewModel(repository, store, FakePermissionStates(), refreshReminders = {})
        val data = DataViewModel(repository, FakeDocuments(), ZonedDateTime::now, "Import")
        val model = BackupViewModel(backups, google)
        compose.setContent {
            // Takes the page instead of the browser.
            val own = LocalContext.current
            val taking = object : ContextWrapper(own) {
                override fun startActivity(intent: Intent) {
                    pages += intent.dataString.orEmpty()
                }
            }
            CompositionLocalProvider(LocalContext provides (taking as Context)) {
                ClearTasksTheme(darkTheme = false) { DataScreen(data, model, settings, onBack = {}) }
            }
        }
    }

    @After
    fun tearDown() {
        google.on = false
        db.close()
        scope.cancel()
        file.delete()
    }

    /** With the service in its place where the sentence names it. */
    private fun text(id: Int, service: String = "Koofr") = context.getString(id, service)

    private fun there(text: String) =
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(id: Int) = compose.waitUntil(5_000) { there(text(id)) }

    private fun row(id: Int) = compose.onNode(hasText(text(id))).performScrollTo().performClick()

    private fun answer(id: Int) = compose.onNode(hasText(text(id)) and hasAnyAncestor(isDialog())).performClick()

    private fun add(uid: String) = runBlocking {
        val now = ZonedDateTime.now().toInstant()
        repository.save(Task(uid = uid, listId = list, title = uid, createdAt = now, modifiedAt = now))
    }

    private fun titles() = runBlocking { repository.allTasks.first() }.map { it.title }

    private fun signIn() {
        row(R.string.backup_automatic)
        waitFor(R.string.backup_where)
        compose.onNodeWithText("Koofr").performClick()
        waitFor(R.string.backup_connect_text)
        answer(R.string.backup_connect)
        compose.waitUntil(5_000) { pages.isNotEmpty() }
        val state = Regex("state=([^&]+)").find(pages.last())!!.groupValues[1]
        runBlocking { backups.finishSignIn(state, "good") }
    }

    @Test
    fun connectingBacksUpAndTurningOffForgets() {
        add("Brief")
        assertTrue(there(text(R.string.backup_off)))
        assertFalse(there(text(R.string.backup_now)))
        row(R.string.backup_automatic)
        answer(R.string.cancel)
        assertEquals(emptyList<String>(), pages)

        signIn()
        waitFor(R.string.backup_connected)
        waitFor(R.string.backup_now)
        assertEquals(1, koofr.files!!.size)
        compose.onNode(hasText(context.getString(R.string.backup_saved_at, "%").substringBefore("%"), substring = true)).assertExists()

        row(R.string.backup_automatic)
        answer(R.string.backup_disconnect)
        waitFor(R.string.backup_off)
        assertNull(backups.link.value)
        assertEquals(1, koofr.files!!.size)
    }

    @Test
    fun googleDriveNeedsNoBrowser() {
        add("Brief")
        row(R.string.backup_automatic)
        waitFor(R.string.backup_where)
        compose.onNodeWithText("Google Drive").performClick()
        compose.waitUntil(5_000) { there(text(R.string.backup_own_files)) }
        answer(R.string.backup_connect)
        compose.waitUntil(5_000) { there(text(R.string.backup_connected, "Google Drive")) }
        waitFor(R.string.backup_now)
        assertEquals(1, drive.names.size)
        assertEquals(emptyList<String>(), pages)
        assertTrue(there(FakeGoogle.ACCOUNT))
    }

    @Test
    fun theGoogleBackupIsOffUntilItIsSwitchedOn() {
        val row = compose.onNode(isToggleable() and hasText(text(R.string.google_backup)))
        row.performScrollTo().assertIsOff().performClick().assertIsOn()
        assertTrue(GoogleBackup(context).on)
        row.performClick().assertIsOff()
        assertFalse(GoogleBackup(context).on)
        // Whatever was switched on before, Android 8 gets nothing.
        google.on = true
        assertFalse(GoogleBackup(context, apiLevel = 27).on)
    }

    @Test
    fun aFolderIsExplainedAndNamedWhenItIsGone() {
        add("Brief")
        row(R.string.backup_automatic)
        waitFor(R.string.backup_where)
        compose.onNodeWithText(text(R.string.backup_folder)).performClick()
        waitFor(R.string.backup_folder_text)
        answer(R.string.cancel)
        runBlocking { backups.chooseFolder("a") }
        waitFor(R.string.backup_folder_on)
        assertTrue(there("Documents/a"))
        assertEquals(1, folders.folders.getValue("a").size)

        folders.folders.clear()
        row(R.string.backup_now)
        waitFor(R.string.backup_folder_gone)
        waitFor(R.string.backup_folder_choose)
        row(R.string.backup_automatic)
        waitFor(R.string.backup_folder_kept)
        answer(R.string.backup_disconnect)
        waitFor(R.string.backup_off)
    }

    @Test
    fun aNewPhoneIsAskedAndGetsItsTasksBack() {
        add("Brief")
        koofr.files = mutableMapOf("cleartasks-2026-12-20-aaaa.ics" to runBlocking { repository.exportIcs() }.text)
        // The last list cannot be deleted, so another one takes its place.
        runBlocking {
            repository.addList("Neu")
            repository.deleteList(list)
        }
        assertEquals(emptyList<String>(), titles())

        signIn()
        waitFor(R.string.backup_found_text)
        answer(R.string.backup_found_choose)
        waitFor(R.string.backup_other_device)
        answer(R.string.cancel)
        // Not an answer yet.
        waitFor(R.string.backup_found_text)
        answer(R.string.backup_found_choose)
        waitFor(R.string.backup_other_device)
        compose.onNodeWithText(text(R.string.backup_other_device)).performClick()
        waitFor(R.string.import_title)
        answer(R.string.import_now)
        compose.waitUntil(5_000) { titles() == listOf("Brief") }
        assertEquals(setOf("Neu", "Privat"), runBlocking { repository.lists.first() }.map { it.name }.toSet())
        assertTrue(backups.link.value!!.settled)
    }

    @Test
    fun notNowKeepsTheOldBackupsAndGoesOn() {
        add("Brief")
        koofr.files = mutableMapOf("cleartasks-2026-12-20-aaaa.ics" to "old")
        signIn()
        waitFor(R.string.backup_found_text)
        answer(R.string.backup_found_not_now)
        compose.waitUntil(5_000) { backups.link.value!!.settled }
        compose.waitForIdle()
        row(R.string.backup_now)
        compose.waitUntil(5_000) { koofr.files!!.size == 2 }
        assertEquals("old", koofr.files!!["cleartasks-2026-12-20-aaaa.ics"])
    }

    @Test
    fun anEndedSignInIsNamedAndCanBeRenewed() {
        add("Brief")
        signIn()
        koofr.valid = "another"
        koofr.refusesRefresh = true
        waitFor(R.string.backup_now)
        row(R.string.backup_now)
        waitFor(R.string.backup_signed_out)
        assertEquals(BackupProblem.SIGN_IN_AGAIN, backups.link.value!!.problem)
        assertFalse(there(text(R.string.backup_now)))

        pages.clear()
        row(R.string.backup_sign_in_again)
        compose.waitUntil(5_000) { pages.isNotEmpty() }
        runBlocking { backups.finishSignIn(Regex("state=([^&]+)").find(pages.last())!!.groupValues[1], "good") }
        waitFor(R.string.backup_now)
        assertNull(backups.link.value!!.problem)
    }

    @Test
    fun everyMessageHasItsSentence() {
        val sentences = mapOf(
            BackupMessage.NOT_CONNECTED to R.string.backup_not_connected,
            BackupMessage.NOTHING_TO_SAVE to R.string.backup_nothing,
            BackupMessage.NOT_SAVED to R.string.backup_not_done,
            BackupMessage.NO_BACKUPS to R.string.backup_none,
            BackupMessage.NOT_READ to R.string.backup_not_read,
        )
        for ((message, sentence) in sentences) {
            backups.tell(message)
            waitFor(sentence)
            backups.messageShown()
            compose.waitUntil(15_000) { !there(text(sentence)) }
        }
    }
}
