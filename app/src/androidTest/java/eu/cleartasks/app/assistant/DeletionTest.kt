package eu.cleartasks.app.assistant

import android.Manifest
import android.app.NotificationManager
import android.os.Build
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.data.DeletedTask
import eu.cleartasks.app.data.MAX_DELETED_TEXT
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeletionTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val now = ZonedDateTime.parse("2026-12-30T12:00:00+01:00[Europe/Berlin]")
    private val due = Due(LocalDate.parse("2026-12-31"), LocalTime.of(7, 0))

    private lateinit var db: TasksDb
    private lateinit var settings: Settings
    private lateinit var stored: TaskRepository
    private var failing = false

    /** How many notices there were when the rest of the app heard of the change. */
    private var shownWhenTold: Int? = null

    /** What was shown, in place of a notification. */
    private val shown = mutableListOf<DeletedTask>()

    private open inner class FakeNotice(override val possible: Boolean = true) : DeletionNotice(context) {
        override fun show(deleted: DeletedTask) {
            shown += deleted
        }
    }

    @Before
    fun setUp() {
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        stored = repository()
    }

    @After
    fun tearDown() {
        if (::db.isInitialized) db.close()
        scope.cancel()
        file.delete()
    }

    private fun repository() = TaskRepository(db, settings, { now }) {
        shownWhenTold = shown.size
        if (failing) error("refresh")
    }

    private fun assistant(notice: DeletionNotice) = AssistantTasks(stored, settings, { "Tasks" }, { now }, notice)

    private suspend fun add(title: String = "Bin", note: String = "", subtasks: List<Subtask> = emptyList()): Long {
        val list = stored.addList("Home")
        return stored.save(
            Task(
                uid = UUID.randomUUID().toString(), listId = list, title = title, due = due, note = note, subtasks = subtasks,
                createdAt = now.toInstant(), modifiedAt = now.toInstant(),
            ),
        )
    }

    private fun notices(id: Long) = manager.activeNotifications.filter { it.tag == "assistant-undo" && it.id == id.toInt() }

    private fun await(id: Long, count: Int) {
        repeat(50) {
            if (notices(id).size == count) return
            Thread.sleep(100)
        }
        assertEquals(count, notices(id).size)
    }

    @Test
    fun deletesOneTaskAndOffersUndo() = runBlocking {
        val id = add()
        val other = stored.save(stored.task(id)!!.copy(id = 0, uid = "other", title = "Other"))
        val notice = DeletionNotice(context)

        assertTrue(notice.possible)
        assertEquals(RemovedTask("Bin"), assistant(notice).delete(id, due.date, due.time))
        assertNull(stored.task(id))
        assertNotNull(stored.task(other))

        await(id, 1)
        val notification = notices(id).single().notification
        assertEquals(context.getString(R.string.assistant_deleted, "Bin"), notification.extras.getString("android.title"))
        assertEquals(listOf(context.getString(R.string.undo)), notification.actions.map { it.title })
        // None of our own; newer versions of Android take every notification away after three days.
        assertTrue(notification.timeoutAfter == 0L || notification.timeoutAfter >= 24 * 60 * 60 * 1000L)
        notice.cancel(id)
        await(id, 0)
    }

    @Test
    fun undoWorksWithoutTheProcessThatDeleted() = runBlocking {
        val id = add(note = "Behind the house", subtasks = listOf(Subtask("s", "Paper", null, now.toInstant(), now.toInstant())))
        val before = stored.task(id)
        assistant(FakeNotice()).delete(id, due.date, due.time)
        val intent = DeletionNotice(context).undoIntent(shown.single())

        val later = repository()
        undoDeletion(intent, later, DeletionNotice(context))
        assertEquals(before, later.task(id))
        // A second tap changes nothing.
        undoDeletion(intent, later, DeletionNotice(context))
        assertEquals(1, later.allTasks.first().size)
    }

    @Test
    fun deletesNothingWithoutNotifications() = runBlocking {
        val id = add()
        assertThrows(NotAllowed::class.java) {
            runBlocking { assistant(FakeNotice(possible = false)).delete(id, due.date, due.time) }
        }
        assertNotNull(stored.task(id))
        assertTrue(shown.isEmpty())
    }

    @Test
    fun deletesNothingThatIsTooLargeToBringBack() = runBlocking {
        val id = add(note = "x".repeat(MAX_DELETED_TEXT))
        assertThrows(NotAllowed::class.java) { runBlocking { assistant(FakeNotice()).delete(id, due.date, due.time) } }
        assertNotNull(stored.task(id))
        assertTrue(shown.isEmpty())
    }

    @Test
    fun aCancelledCallStillShowsTheNotice() = runBlocking {
        val id = add()
        lateinit var call: Job
        val cancelling = object : FakeNotice() {
            override val possible: Boolean
                get() = true.also { call.cancel() }
        }
        call = launch(Dispatchers.Default, start = kotlinx.coroutines.CoroutineStart.LAZY) {
            assistant(cancelling).delete(id, due.date, due.time)
        }
        call.join()
        assertNull(stored.task(id))
        assertEquals(1, shown.size)
    }

    @Test
    fun showsTheNoticeEvenIfWhatFollowsFails() = runBlocking {
        val id = add()
        failing = true
        assertThrows(IllegalStateException::class.java) { runBlocking { assistant(FakeNotice()).delete(id, due.date, due.time) } }
        assertNull(stored.task(id))
        assertEquals(1, shown.size)
    }

    @Test
    fun showsTheNoticeBeforeAnythingElseCanGoWrong() = runBlocking {
        val id = add()
        assistant(FakeNotice()).delete(id, due.date, due.time)
        // The process may die while reminders, widgets and the backup are brought in line.
        assertEquals(1, shownWhenTold)
    }

    @Test
    fun deletesNothingIfTheNoticeCannotBeShown() = runBlocking {
        val id = add()
        val broken = object : FakeNotice() {
            override fun show(deleted: DeletedTask) = error("no notice")
        }
        assertThrows(IllegalStateException::class.java) { runBlocking { assistant(broken).delete(id, due.date, due.time) } }
        assertNotNull(stored.task(id))
    }

    @Test
    fun deletesAShoppingEntry() = runBlocking {
        stored.addGoods(stored.addList("Shop", ListKind.SHOPPING), listOf("Milk"))
        val milk = stored.allTasks.first().single()
        assertEquals(RemovedTask("Milk"), assistant(FakeNotice()).delete(milk.id, null, null))
        stored.undoDelete(shown.single())
        assertEquals(milk, stored.allTasks.first().single())
    }

    @Test
    fun anotherDateDoneOrUnknownIsNotThere() = runBlocking {
        val id = add()
        val assistant = assistant(FakeNotice())
        fun refused(id: Long, date: LocalDate?) =
            assertThrows(NotThere::class.java) { runBlocking { assistant.delete(id, date, due.time.takeIf { date != null }) } }
        refused(id, due.date.plusDays(1))
        refused(id, null)
        refused(9999, due.date)
        stored.checkOff(id, due)
        refused(id, due.date)
        assertNotNull(stored.task(id))
        assertTrue(shown.isEmpty())
    }
}
