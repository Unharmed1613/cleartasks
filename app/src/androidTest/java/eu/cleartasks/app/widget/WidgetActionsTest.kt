package eu.cleartasks.app.widget

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class WidgetActionsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val now = ZonedDateTime.of(LocalDateTime.parse("2026-12-22T12:00"), ZoneId.of("Europe/Berlin"))
    private val today = Due(LocalDate.parse("2026-12-22"))

    /** Moves only when a test says so; the taps are told apart by the same time. */
    private val time = TestCoroutineScheduler()
    private var refreshes = 0

    private lateinit var db: TasksDb
    private lateinit var repository: TaskRepository
    private lateinit var actions: WidgetActions
    private var list = 0L

    /** What was just done, as each refresh found it. */
    private val seen = mutableListOf<List<String>>()

    @Before
    fun setUp(): Unit = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        val settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        repository = TaskRepository(db, settings, { now }, onChanged = { if (::actions.isInitialized) refresh() })
        list = repository.addList("Privat")
        actions = WidgetActions(repository, CoroutineScope(StandardTestDispatcher(time)), ::refresh) { time.currentTime }
    }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
        file.delete()
    }

    private fun refresh() {
        refreshes++
        seen += titles()
    }

    private fun titles() = actions.justDone.map { it.title }

    private fun passTime(millis: Long) {
        time.advanceTimeBy(millis)
        time.runCurrent()
    }

    private suspend fun add(title: String, due: Due? = today, recurrence: Recurrence? = null): Long = repository.save(
        Task(
            uid = title, listId = list, title = title, due = due, recurrence = recurrence,
            createdAt = now.toInstant(), modifiedAt = now.toInstant(),
        ),
    )

    private suspend fun task(id: Long) = repository.task(id)!!

    private suspend fun count() = repository.tasks(list).first().size

    @Test
    fun aTaskDoneIsRememberedForTenSeconds() = runBlocking {
        val id = add("a")
        val before = task(id)
        seen.clear()

        actions.done(id, today)
        assertNotNull(task(id).completedAt)
        assertEquals(listOf(before), actions.justDone)
        // Not drawn once without the row, which would make it blink.
        assertTrue("$seen", seen.isNotEmpty() && seen.all { it == listOf("a") })

        passTime(9_900)
        assertEquals(listOf("a"), titles())
        val drawn = refreshes
        passTime(200)
        assertEquals(emptyList<String>(), titles())
        assertEquals(drawn + 1, refreshes)
        assertNotNull(task(id).completedAt)
    }

    @Test
    fun undoTakesItBackAtOnce() = runBlocking {
        val id = add("a", due = null)
        val before = task(id)
        actions.done(id, null)
        passTime(1_000)
        actions.undo(id)
        assertEquals(before, task(id))
        assertEquals(emptyList<String>(), titles())
    }

    @Test
    fun twoTapsOnADailyTaskAreOneStepThatCanBeUndone() = runBlocking {
        val id = add("a", recurrence = Recurrence(Frequency.DAILY))
        val before = task(id)
        actions.done(id, today)
        // Drawn anew in between, the second tap lands on the way back; or it was on its way already.
        actions.undo(id)
        actions.done(id, today)
        passTime(1_000)
        actions.done(id, today)

        assertEquals(LocalDate.parse("2026-12-23"), task(id).due!!.date)
        assertEquals(2, count())
        assertEquals(listOf(before), actions.justDone)

        passTime(1_000)
        actions.undo(id)
        assertEquals(before, task(id))
        assertEquals(1, count())
    }

    @Test
    fun whatIsDoneOrGoneOrMovedOnlyGetsDrawn() = runBlocking {
        val gone = add("weg")
        repository.delete(gone)
        val done = add("fertig")
        repository.checkOff(done, today)
        val stored = task(done)
        val moved = add("verschoben")
        listOf(gone, done).forEach { id ->
            val drawn = refreshes
            actions.done(id, today)
            assertTrue(refreshes > drawn)
        }
        actions.done(moved, Due(today.date.minusDays(1)))
        assertEquals(stored, task(done))
        assertNull(task(moved).completedAt)
        assertEquals(emptyList<String>(), titles())

        val drawn = refreshes
        actions.undo(done)
        assertEquals(stored, task(done))
        assertTrue(refreshes > drawn)
    }

    @Test
    fun eachTaskHasItsOwnTenSeconds() = runBlocking {
        val a = add("a")
        val b = add("b")
        actions.done(a, today)
        passTime(6_000)
        actions.done(b, today)
        assertEquals(setOf("a", "b"), titles().toSet())
        passTime(5_000)
        assertEquals(listOf("b"), titles())
        actions.undo(b)
        assertNull(task(b).completedAt)
        assertNotNull(task(a).completedAt)
    }
}
