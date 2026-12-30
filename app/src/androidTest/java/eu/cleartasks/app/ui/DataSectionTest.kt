package eu.cleartasks.app.ui

import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.R
import eu.cleartasks.app.backup.GoogleBackup
import eu.cleartasks.app.core.CleanUp
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.ics.IcsResult
import eu.cleartasks.app.core.ics.readIcs
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import eu.cleartasks.app.ui.settings.BackupViewModel
import eu.cleartasks.app.ui.settings.DataScreen
import eu.cleartasks.app.ui.settings.DataViewModel
import eu.cleartasks.app.ui.settings.Documents
import eu.cleartasks.app.ui.settings.MAX_IMPORT_BYTES
import eu.cleartasks.app.ui.settings.SettingsViewModel
import eu.cleartasks.app.ui.theme.ClearTasksTheme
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
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

/** One document in memory instead of Android's files; [content] null cannot be read. */
internal class FakeDocuments(var content: ByteArray? = null, var name: String? = "Termine.ics") : Documents {
    var failing = false

    override suspend fun write(uri: Uri, text: String) {
        if (failing) throw IOException("full")
        content = text.toByteArray()
    }

    override suspend fun read(uri: Uri): ByteArray? {
        val bytes = content ?: throw IOException("gone")
        return bytes.takeIf { it.size <= MAX_IMPORT_BYTES }
    }

    override suspend fun name(uri: Uri): String? = name
}

@RunWith(AndroidJUnit4::class)
class DataSectionTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val now = ZonedDateTime.of(LocalDateTime.parse("2026-12-22T12:00"), ZoneId.of("Europe/Berlin"))
    private val documents = FakeDocuments()

    private lateinit var db: TasksDb
    private lateinit var repository: TaskRepository
    private lateinit var settings: SettingsViewModel
    private lateinit var model: DataViewModel
    private val backup by lazy { BackupViewModel(fakeBackups(repository), GoogleBackup(context)) }
    private var list = 0L

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        val store = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        repository = TaskRepository(db, store, { now }, onChanged = {})
        settings = SettingsViewModel(repository, store, FakePermissionStates(), refreshReminders = {})
        model = DataViewModel(repository, documents, { now }, "Import")
        list = runBlocking { repository.addList("Privat") }
    }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
        file.delete()
    }

    private fun show() = compose.setContent {
        ClearTasksTheme(darkTheme = false) { DataScreen(model, backup, settings, onBack = {}) }
    }

    private fun text(id: Int) = context.getString(id)

    private fun count(id: Int, count: Int) = context.resources.getQuantityString(id, count, count)

    private fun waitFor(text: String) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun there(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    /** The row behind the dialog has the same name. */
    private fun confirm() =
        compose.onNode(hasText(text(R.string.import_now)) and hasAnyAncestor(isDialog())).performClick()

    private fun tasks(): List<Task> = runBlocking { repository.allTasks.first() }

    private fun add(uid: String) = runBlocking {
        repository.save(
            Task(uid = uid, listId = list, title = uid, createdAt = now.toInstant(), modifiedAt = now.toInstant()),
        )
    }

    private fun open(content: String) {
        documents.content = content.toByteArray()
        compose.runOnUiThread { model.read(Uri.EMPTY) }
    }

    private fun calendar(vararg todos: String) = "BEGIN:VCALENDAR\r\n" +
        todos.joinToString("") { "BEGIN:VTODO\r\n$it\r\nEND:VTODO\r\n" } + "END:VCALENDAR\r\n"

    /** Two new tasks, one of them due tomorrow with a reminder and a tag that cannot be one, and a newer version of "alt". */
    private val mixed = calendar(
        "UID:neu1\nSUMMARY:Neu\nDUE:20261223T180000\nCATEGORIES:123\nBEGIN:VALARM\nTRIGGER;RELATED=END:PT0S\nEND:VALARM",
        "UID:neu2\nSUMMARY:Noch eine",
        "UID:alt\nSUMMARY:Anders\nLAST-MODIFIED:20261222T105900Z",
    )

    /** Stored a minute before the version in [mixed] was changed. */
    private fun addOld() {
        add("alt")
        db.openHelper.writableDatabase.execSQL(
            "UPDATE tasks SET modifiedAt = ${now.minusMinutes(2).toInstant().toEpochMilli()}",
        )
    }

    /** So much 5,000 tasks with notes and 20,000 subtasks write. */
    @Test
    fun aLargeExportCanBeReadAgain() {
        val note = "DESCRIPTION:Eine lange Notiz" + "\r\n  mit einer Zeile, die umbrochen wurde, wie es die App auch tut".repeat(50)
        documents.content = calendar(*Array(5_000) { "UID:$it\r\nSUMMARY:Aufgabe $it\r\n$note" }).toByteArray()
        assertTrue(documents.content!!.size > 15_000_000)
        show()
        compose.runOnUiThread { model.read(Uri.EMPTY) }
        compose.waitUntil(30_000) { there(text(R.string.import_title)) }
    }

    @Test
    fun exportingWritesAReadableFileAndSaysHowMany() {
        add("Brief")
        add("Paket")
        show()

        compose.runOnUiThread { model.export(Uri.EMPTY) }

        waitFor(count(R.plurals.exported, 2))
        val read = readIcs(String(documents.content!!), now.zone, now.toInstant()) as IcsResult.Ok
        assertEquals(setOf("Brief", "Paket"), read.file.tasks.map { it.title }.toSet())
    }

    @Test
    fun thePreviewSaysWhatWouldHappenAndCancellingChangesNothing() {
        addOld()
        show()

        open(mixed)

        waitFor(text(R.string.import_title))
        compose.onNodeWithText(count(R.plurals.import_new, 2)).assertIsDisplayed()
        compose.onNodeWithText(count(R.plurals.import_updated, 1)).assertIsDisplayed()
        compose.onNodeWithText(count(R.plurals.import_new_lists, 1)).assertIsDisplayed()
        compose.onNodeWithText(count(R.plurals.lost_tags, 1)).assertIsDisplayed()
        assertFalse(there(count(R.plurals.import_unchanged, 0)))
        assertFalse(there(count(R.plurals.lost_events, 0)))

        compose.onNodeWithText(text(R.string.cancel)).performClick()
        compose.waitForIdle()

        assertNull(model.preview)
        assertEquals(listOf("alt"), tasks().map { it.title })
    }

    @Test
    fun confirmingImportsAndCallsForThePermissions() {
        addOld()
        show()
        open(mixed)
        waitFor(text(R.string.import_title))
        assertFalse(model.remindersImported)

        confirm()

        waitFor(text(R.string.imported))
        assertEquals(setOf("Neu", "Noch eine", "Anders"), tasks().map { it.title }.toSet())
        // Named after the file, which has no calendar name.
        assertEquals(listOf("Privat", "Termine"), runBlocking { repository.lists.first() }.map { it.name })
        assertTrue(model.remindersImported)

        open(mixed)
        waitFor(text(R.string.import_nothing_new))
        compose.onNodeWithText(count(R.plurals.lost_tags, 1)).assertIsDisplayed()
        assertFalse(there(text(R.string.cancel)))
        compose.onNodeWithText(text(R.string.ok)).performClick()
        compose.waitForIdle()
        assertNull(model.preview)
    }

    @Test
    fun aFileWithNothingReadableIsNotCalledKnown() {
        show()
        open(calendar("UID:a\nDUE:bald\nSUMMARY:x"))
        waitFor(text(R.string.import_nothing))
        compose.onNodeWithText(count(R.plurals.lost_unreadable, 1)).assertIsDisplayed()
    }

    @Test
    fun everyFailureHasItsSentence() {
        show()
        fun says(sentence: Int) {
            waitFor(text(sentence))
            compose.runOnUiThread { model.messageShown() }
            compose.waitUntil(15_000) { !there(text(sentence)) }
        }
        open("<html></html>")
        says(R.string.not_a_calendar)
        open(calendar("UID:a\nSUMMARY:x").dropLast(20))
        says(R.string.incomplete_file)
        open("BEGIN:VCALENDAR\nEND:VCALENDAR")
        says(R.string.no_tasks_in_file)
        open("x".repeat(MAX_IMPORT_BYTES + 1))
        says(R.string.file_too_large)
        documents.content = null
        compose.runOnUiThread { model.read(Uri.EMPTY) }
        says(R.string.read_failed)
        documents.failing = true
        compose.runOnUiThread { model.export(Uri.EMPTY) }
        says(R.string.export_failed)

        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail BEFORE INSERT ON tasks BEGIN SELECT RAISE(ABORT, 'no'); END",
        )
        open(calendar("UID:a\nSUMMARY:x"))
        waitFor(text(R.string.import_title))
        confirm()
        says(R.string.import_failed)
        assertEquals(emptyList<Task>(), tasks())
    }

    @Test
    fun thePreviewSurvivesANewActivity() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            ClearTasksTheme(darkTheme = false) { DataScreen(model, backup, settings, onBack = {}) }
        }
        open(mixed)
        waitFor(text(R.string.import_title))

        restoration.emulateSavedInstanceStateRestore()

        waitFor(text(R.string.import_title))
        confirm()
        compose.waitUntil(5_000) { tasks().size == 3 }
    }

    private fun addDone(uid: String, daysAgo: Long) = runBlocking {
        val done = now.minusDays(daysAgo).toInstant()
        repository.save(
            Task(uid = uid, listId = list, title = uid, createdAt = done, modifiedAt = done, completedAt = done),
        )
    }

    private fun chooseCleanUp(days: Int) {
        compose.onNodeWithText(text(R.string.clean_up)).performScrollTo().performClick()
        compose.onNode(hasText(count(R.plurals.clean_up_after, days)) and hasAnyAncestor(isDialog())).performClick()
    }

    @Test
    fun cleaningUpAsksBeforeItDeletesAndCancellingKeepsAll() {
        addDone("alt", 8)
        addDone("neu", 6)
        add("offen")
        show()

        chooseCleanUp(7)
        waitFor(count(R.plurals.clean_up_text, 1))
        compose.onNodeWithText(text(R.string.cancel)).performClick()
        compose.waitForIdle()
        compose.onNode(hasText(text(R.string.clean_up)) and hasText(text(R.string.clean_up_off))).assertExists()
        assertEquals(3, tasks().size)

        chooseCleanUp(7)
        waitFor(count(R.plurals.clean_up_text, 1))
        compose.onNode(hasText(text(R.string.delete)) and hasAnyAncestor(isDialog())).performClick()
        waitFor(count(R.plurals.clean_up_after, 7))
        compose.waitUntil(5_000) { tasks().size == 2 }
        assertEquals(setOf("neu", "offen"), tasks().map { it.title }.toSet())
    }

    @Test
    fun withNothingToDeleteTheChoiceHoldsAtOnce() {
        addDone("neu", 6)
        show()
        chooseCleanUp(30)
        waitFor(count(R.plurals.clean_up_after, 30))
        assertFalse(there(text(R.string.clean_up_title)))
        assertEquals(1, tasks().size)
    }

    @Test
    fun thePreviewSaysWhatWillBeCleanedUp() {
        val old = calendar("UID:a\nSUMMARY:x\nSTATUS:COMPLETED\nCOMPLETED:20261201T100000Z", "UID:b\nSUMMARY:y")
        show()
        open(old)
        waitFor(text(R.string.import_title))
        assertFalse(there(count(R.plurals.import_cleaned_up, 1)))
        compose.onNodeWithText(text(R.string.cancel)).performClick()

        runBlocking { repository.setCleanUp(CleanUp.DAYS_7) }
        open(old)
        waitFor(count(R.plurals.import_cleaned_up, 1))
    }

    @Test
    fun thePreviewCountsSubtasksAndGoodsByThemselves() {
        addOld()
        show()
        open(
            "BEGIN:VCALENDAR\r\nX-CLEARTASKS-FORMAT:2\r\nX-CLEARTASKS-GOOD;X-ENTERED=20261220T080000Z:Milch\r\n" +
                calendar(
                    "UID:s1\nSUMMARY:Eins\nRELATED-TO:alt", "UID:s2\nSUMMARY:Zwei\nRELATED-TO:alt",
                    "UID:neu\nSUMMARY:Neu", "UID:s3\nSUMMARY:Drei\nRELATED-TO:neu\nPRIORITY:1",
                ).removePrefix("BEGIN:VCALENDAR\r\n"),
        )

        waitFor(text(R.string.import_title))
        compose.onNodeWithText(count(R.plurals.import_new, 1)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.import_subtasks, 3)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.import_goods, 1)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.lost_subtask_details, 1)).assertIsDisplayed()
        assertFalse(there(count(R.plurals.import_updated, 1)))

        confirm()
        waitFor(text(R.string.imported))
        assertEquals(mapOf("alt" to 2, "Neu" to 1), tasks().associate { it.title to it.subtasks.size })
    }
}
