package eu.cleartasks.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Task
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class TaskRepositoryTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")

    private var now = at("2026-12-22T12:00")
    private var changes = 0
    private var whileChanged: () -> Unit = {}

    private lateinit var db: TasksDb
    private lateinit var settings: Settings
    private lateinit var repository: TaskRepository

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        repository = TaskRepository(db, settings, { now }) {
            assertFalse("onChanged ran inside a transaction", db.inTransaction())
            whileChanged()
            // Throws if the call runs in a cancelled scope.
            yield()
            changes++
        }
    }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
        file.delete()
    }

    private fun at(text: String) =
        ZonedDateTime.of(LocalDateTime.parse(text), ZoneId.of("Europe/Berlin"))

    private fun due(date: String, time: String? = null) =
        Due(LocalDate.parse(date), time?.let(LocalTime::parse))

    private fun draft(
        listId: Long,
        title: String = "Water the plants",
        due: Due? = null,
        recurrence: Recurrence? = null,
        remind: Boolean = true,
    ) = Task(
        uid = UUID.randomUUID().toString(),
        listId = listId,
        title = title,
        due = due,
        recurrence = recurrence,
        remind = remind,
        createdAt = now.toInstant(),
        modifiedAt = now.toInstant(),
    )

    private val weekly = Recurrence(Frequency.WEEKLY, weekdays = setOf(DayOfWeek.TUESDAY))

    private suspend fun allLists() = repository.lists.first()

    private suspend fun tasksOf(listId: Long) = repository.tasks(listId).first()

    private suspend fun stored(id: Long) = repository.task(id)!!

    /** How often [block] calls onChanged. */
    private suspend fun changesBy(block: suspend () -> Unit): Int {
        val before = changes
        block()
        return changes - before
    }

    @Test
    fun ensureFirstListCreatesOnlyOneList() = runBlocking {
        repository.ensureFirstList("Tasks")
        repository.ensureFirstList("Tasks")
        val list = allLists().single()
        assertEquals("Tasks", list.name)

        repository.renameList(list.id, "Home")
        repository.ensureFirstList("Tasks")

        assertEquals(listOf("Home"), allLists().map { it.name })
    }

    @Test
    fun listsAreOrderedByCreationThenId() = runBlocking {
        val second = repository.addList("B")
        val third = repository.addList("C")
        now = at("2026-12-22T11:00")
        val first = repository.addList("A")

        assertEquals(listOf(first, second, third), allLists().map { it.id })
    }

    @Test
    fun savingMarksAPassedReminderAsHandled() = runBlocking {
        val list = repository.addList("Home")

        val past = repository.save(draft(list, due = due("2026-12-22", "09:00")))
        val coming = repository.save(draft(list, due = due("2026-12-22", "18:00")))

        assertTrue(stored(past).reminded)
        assertFalse(stored(coming).reminded)
    }

    @Test
    fun savingSetsModifiedAt() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list))
        now = at("2026-12-22T13:00")

        repository.save(stored(id).copy(title = "Other"))

        assertEquals(now.toInstant(), stored(id).modifiedAt)
        assertEquals("Other", stored(id).title)
    }

    @Test
    fun savingOnlyANewTitleKeepsReminded() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list, due = due("2026-12-22", "09:00")))
        now = at("2026-12-22T08:00")

        // The caller's flag must not win over the stored one either.
        repository.save(stored(id).copy(title = "Other", reminded = false))

        assertTrue(stored(id).reminded)
    }

    @Test
    fun savingAChangedDueRecomputesReminded() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list, due = due("2026-12-22", "09:00")))

        repository.save(stored(id).copy(due = due("2026-12-23", "09:00")))

        assertFalse(stored(id).reminded)
    }

    @Test
    fun switchingRemindingOnForAReopenedPastTaskMarksItHandled() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list, due = due("2026-12-21"), remind = false))
        repository.checkOff(id, due("2026-12-21"))
        repository.reopen(id)
        assertFalse(stored(id).reminded)

        repository.save(stored(id).copy(remind = true))

        assertTrue(stored(id).reminded)
    }

    @Test
    fun savingAGoneTaskDoesNothing() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list))
        val task = stored(id)
        repository.delete(id)

        val calls = changesBy { assertEquals(id, repository.save(task)) }

        assertEquals(0, calls)
        assertEquals(emptyList<Task>(), tasksOf(list))
    }

    @Test
    fun undoAfterTheListWasDeletedDoesNothing() = runBlocking {
        repository.addList("Keep")
        val list = repository.addList("Home")
        val id = repository.save(draft(list, due = due("2026-12-22"), recurrence = weekly))
        val token = repository.checkOff(id, due("2026-12-22"))!!
        repository.deleteList(list)

        val calls = changesBy { repository.undo(token) }

        assertEquals(0, calls)
        assertNull(repository.task(id))
        assertEquals(emptyList<Task>(), tasksOf(list))
    }

    @Test
    fun undoAfterTheTaskMovedOutOfADeletedListDoesNothing() = runBlocking {
        val other = repository.addList("Keep")
        val list = repository.addList("Home")
        val id = repository.save(draft(list))
        val token = repository.checkOff(id, null)!!
        repository.save(stored(id).copy(listId = other))
        repository.deleteList(list)

        val calls = changesBy { repository.undo(token) }

        assertEquals(0, calls)
        assertEquals(other, stored(id).listId)
    }

    @Test
    fun undoRestoresARecurringTaskAndRemovesTheCopy() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list, due = due("2026-12-22", "18:00"), recurrence = weekly))
        val before = stored(id)
        now = at("2026-12-22T19:00")

        val token = repository.checkOff(id, before.due)!!
        assertEquals(due("2026-12-29", "18:00"), stored(id).due)
        assertEquals(2, tasksOf(list).size)
        repository.undo(token)

        assertEquals(listOf(before), tasksOf(list))
        assertEquals(0, changesBy { repository.undo(token) })
    }

    @Test
    fun undoKeepsATitleChangedSinceTheCheckOff() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list, due = due("2026-12-22", "18:00"), recurrence = weekly))
        val before = stored(id)
        val token = repository.checkOff(id, before.due)!!
        now = at("2026-12-22T12:05")
        repository.save(stored(id).copy(title = "Water the cactus"))

        repository.undo(token)

        assertEquals(
            listOf(before.copy(title = "Water the cactus", modifiedAt = now.toInstant())),
            tasksOf(list),
        )
    }

    @Test
    fun undoLeavesADueDateChangedSinceTheCheckOff() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list, due = due("2026-12-22", "18:00"), recurrence = weekly))
        val token = repository.checkOff(id, due("2026-12-22", "18:00"))!!
        repository.save(stored(id).copy(due = due("2026-12-31", "08:00")))
        val edited = stored(id)

        val calls = changesBy { repository.undo(token) }

        assertEquals(1, calls)
        assertEquals(listOf(edited), tasksOf(list))
    }

    /** Switched on after the check-off, the reminder of the restored past date must not be posted late. */
    @Test
    fun undoAfterRemindingWasSwitchedOnMarksAPassedReminderHandled() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(
            draft(list, due = due("2026-12-22", "09:00"), recurrence = weekly, remind = false),
        )
        val token = repository.checkOff(id, due("2026-12-22", "09:00"))!!
        repository.save(stored(id).copy(remind = true))

        repository.undo(token)

        assertEquals(due("2026-12-22", "09:00"), stored(id).due)
        assertTrue(stored(id).remind)
        assertTrue(stored(id).reminded)
    }

    @Test
    fun undoRestoresThatTheReminderHadBeenShown() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list, due = due("2026-12-22", "18:00"), recurrence = weekly))
        now = at("2026-12-22T18:00")
        repository.markReminded(listOf(stored(id)))
        val before = stored(id)
        assertTrue(before.shown)

        repository.undo(repository.checkOff(id, before.due)!!)

        assertEquals(listOf(before), tasksOf(list))
    }

    @Test
    fun checkingOffWithAStaleDueDoesNothing() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list, due = due("2026-12-22"), recurrence = weekly))
        assertNotNull(repository.checkOff(id, due("2026-12-22")))

        val calls = changesBy { assertNull(repository.checkOff(id, due("2026-12-22"))) }

        assertEquals(0, calls)
        assertEquals(1, tasksOf(list).count { it.completedAt != null })
        assertEquals(2, tasksOf(list).size)
    }

    @Test
    fun aDoneOrGoneTaskCannotBeCheckedOff() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list))
        repository.checkOff(id, null)

        assertNull(repository.checkOff(id, null))
        assertNull(repository.checkOff(id + 100, null))
    }

    @Test
    fun reopeningACopyMakesAOneOffTask() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list, due = due("2026-12-22"), recurrence = weekly))
        repository.checkOff(id, due("2026-12-22"))
        val running = stored(id)
        val copy = tasksOf(list).single { it.id != id }

        repository.reopen(copy.id)

        val reopened = stored(copy.id)
        assertNull(reopened.completedAt)
        assertNull(reopened.recurrence)
        assertEquals(due("2026-12-22"), reopened.due)
        assertEquals(running, stored(id))
    }

    @Test
    fun deletingAListDeletesItsTasksButNeverTheLastList() = runBlocking {
        val first = repository.addList("A")
        val second = repository.addList("B")
        val gone = repository.save(draft(first))
        val kept = repository.save(draft(second))

        assertTrue(repository.deleteList(first))
        assertNull(repository.task(gone))

        val calls = changesBy { assertFalse(repository.deleteList(second)) }

        assertEquals(0, calls)
        assertEquals(listOf(second), allLists().map { it.id })
        assertNotNull(repository.task(kept))
    }

    @Test
    fun aNewDefaultTimeThatHasPassedMarksTasksWithoutATime() = runBlocking {
        val list = repository.addList("Home")
        repository.setDefaultReminderTime(LocalTime.of(15, 0))
        val dateOnly = repository.save(draft(list, due = due("2026-12-22")))
        val timed = repository.save(draft(list, due = due("2026-12-22", "18:00")))
        val tomorrow = repository.save(draft(list, due = due("2026-12-23")))
        val silent = repository.save(draft(list, due = due("2026-12-22"), remind = false))
        assertFalse(stored(dateOnly).reminded)

        repository.setDefaultReminderTime(LocalTime.of(8, 0))

        assertEquals(LocalTime.of(8, 0), settings.defaultReminderTime.first())
        assertTrue(stored(dateOnly).reminded)
        assertFalse(stored(timed).reminded)
        assertFalse(stored(tomorrow).reminded)
        assertFalse(stored(silent).reminded)
    }

    @Test
    fun remindableAndOpenWithDue() = runBlocking {
        val list = repository.addList("Home")
        val other = repository.addList("Work")
        val coming = repository.save(draft(list, due = due("2026-12-23")))
        val silent = repository.save(draft(other, due = due("2026-12-23"), remind = false))
        repository.save(draft(list))
        val past = repository.save(draft(list, due = due("2026-12-21")))
        val done = repository.save(draft(list, due = due("2026-12-23")))
        repository.checkOff(done, due("2026-12-23"))

        assertEquals(listOf(coming), repository.remindable().map { it.id })
        assertEquals(setOf(coming, silent, past), repository.openWithDue.first().map { it.id }.toSet())
        assertEquals(4, repository.taskCount(list))

        assertEquals(0, changesBy { repository.markReminded(listOf(stored(coming))) })
        assertEquals(emptyList<Task>(), repository.remindable())
    }

    @Test
    fun markingLeavesATaskThatChangedSinceItWasRead() = runBlocking {
        val list = repository.addList("Home")
        val moved = repository.save(draft(list, due = due("2026-12-23")))
        val timed = repository.save(draft(list, due = due("2026-12-23", "09:00")))
        val silenced = repository.save(draft(list, due = due("2026-12-23")))
        val done = repository.save(draft(list, due = due("2026-12-23")))
        val renamed = repository.save(draft(list, due = due("2026-12-23")))
        val read = repository.remindable()

        repository.save(stored(moved).copy(due = due("2026-12-24")))
        repository.save(stored(timed).copy(due = due("2026-12-23", "10:00")))
        repository.save(stored(silenced).copy(remind = false))
        repository.checkOff(done, due("2026-12-23"))
        repository.save(stored(renamed).copy(title = "Other"))
        repository.markReminded(read)

        for (id in listOf(moved, timed, silenced, done)) assertFalse(stored(id).reminded)
        assertTrue(stored(renamed).reminded)
    }

    @Test
    fun aNewDefaultTimeKeepsAReminderThatWasAlreadyDue() = runBlocking {
        val list = repository.addList("Home")
        now = at("2026-12-22T08:00")
        val id = repository.save(draft(list, due = due("2026-12-22")))
        // 9:00 has passed, but the late alarm has not shown the reminder yet.
        now = at("2026-12-22T09:20")

        repository.setDefaultReminderTime(LocalTime.of(9, 15))

        assertFalse(stored(id).reminded)
    }

    @Test
    fun anUnchangedDefaultTimeMarksNothing() = runBlocking {
        val list = repository.addList("Home")
        now = at("2026-12-22T08:00")
        val id = repository.save(draft(list, due = due("2026-12-22")))
        // Its moment has passed, but the reminders have not shown it yet.
        now = at("2026-12-22T12:00")

        val calls = changesBy { repository.setDefaultReminderTime(LocalTime.of(9, 0)) }

        assertEquals(0, calls)
        assertFalse(stored(id).reminded)
    }

    @Test
    fun onChangedCompletesWhenTheCallerIsCancelledAfterTheCommit() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list))
        val calls = listOf<suspend () -> Unit>(
            { repository.save(draft(list)) },
            { repository.renameList(list, "House") },
            { repository.checkOff(id, null) },
            { repository.reopen(id) },
            { repository.delete(id) },
            { repository.setDefaultReminderTime(LocalTime.of(8, 0)) },
        )

        for ((index, call) in calls.withIndex()) {
            val count = changesBy {
                val job = launch { call() }
                whileChanged = { job.cancel() }
                job.join()
                whileChanged = {}
            }
            assertEquals("call $index", 1, count)
        }
    }

    @Test
    fun clearingDoneTasksKeepsTheOpenOnes() = runBlocking {
        val list = repository.addList("Home")
        val open = repository.save(draft(list))
        val done = repository.save(draft(list))
        repository.checkOff(done, null)

        repository.clearDone(list)

        assertEquals(listOf(open), tasksOf(list).map { it.id })
    }

    @Test
    fun everyChangeCallsOnChangedOnce() = runBlocking {
        var list = 0L
        var id = 0L
        lateinit var token: UndoToken

        assertEquals(1, changesBy { repository.ensureFirstList("Tasks") })
        assertEquals(1, changesBy { list = repository.addList("Home") })
        assertEquals(1, changesBy { repository.renameList(list, "House") })
        assertEquals(1, changesBy { repository.setSortOrder(list, SortOrder.TITLE) })
        assertEquals(1, changesBy { id = repository.save(draft(list)) })
        assertEquals(1, changesBy { repository.save(stored(id).copy(title = "Other")) })
        assertEquals(1, changesBy { token = repository.checkOff(id, null)!! })
        assertEquals(1, changesBy { repository.undo(token) })
        repository.checkOff(id, null)
        assertEquals(1, changesBy { repository.reopen(id) })
        repository.checkOff(id, null)
        assertEquals(1, changesBy { repository.clearDone(list) })
        id = repository.save(draft(list))
        lateinit var deleted: DeletedTask
        assertEquals(1, changesBy { deleted = repository.delete(id)!! })
        assertEquals(1, changesBy { repository.undoDelete(deleted) })
        assertEquals(1, changesBy { repository.deleteList(list) })
        assertEquals(1, changesBy { repository.setDefaultReminderTime(LocalTime.of(8, 0)) })
        assertEquals(SortOrder.DUE, allLists().single().sortOrder)
    }

    @Test
    fun callsThatChangeNothingStayQuiet() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list))

        val calls = changesBy {
            repository.ensureFirstList("Tasks")
            repository.renameList(list, "Home")
            repository.renameList(list + 100, "Gone")
            repository.setSortOrder(list, SortOrder.DUE)
            repository.delete(id + 100)
            repository.reopen(id)
            repository.reopen(id + 100)
            repository.clearDone(list)
            repository.deleteList(list)
            repository.setDefaultReminderTime(LocalTime.of(9, 0))
        }

        assertEquals(0, calls)
    }

    @Test
    fun undoingADeletionBringsBackTheVeryTask() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(
            draft(list, due = due("2026-12-22", "18:00"), recurrence = weekly)
                .copy(important = true, note = "Not the\ncactus"),
        )
        repository.save(draft(list, title = "Other"))
        val before = tasksOf(list)
        now = at("2026-12-22T13:00")

        val deleted = repository.delete(id)!!
        assertNull(repository.task(id))
        repository.undoDelete(deleted)

        assertEquals(before, tasksOf(list))
        assertEquals(0, changesBy { repository.undoDelete(deleted) })
        assertEquals(before, tasksOf(list))
        assertNull(repository.delete(id + 100))
    }

    @Test
    fun aDeletedTaskDoesNotComeBackWithoutItsList() = runBlocking {
        repository.addList("Keep")
        val list = repository.addList("Home")
        val deleted = repository.delete(repository.save(draft(list)))!!
        repository.deleteList(list)

        assertEquals(0, changesBy { repository.undoDelete(deleted) })
        assertEquals(emptyList<Task>(), tasksOf(list))
    }

    /** A task whose reminder has been shown at noon. */
    private suspend fun shownAtNoon(list: Long, recurrence: Recurrence? = null): Long {
        now = at("2026-12-22T11:00")
        val id = repository.save(draft(list, due = due("2026-12-22", "12:00"), recurrence = recurrence))
        now = at("2026-12-22T12:00")
        repository.markReminded(listOf(stored(id)))
        return id
    }

    private val one = at("2026-12-22T13:00").toInstant()

    @Test
    fun snoozingBringsTheReminderBackAndNothingElse() = runBlocking {
        val list = repository.addList("Home")
        val id = shownAtNoon(list)
        val before = stored(id)

        assertEquals(1, changesBy { assertNotNull(repository.snooze(id, before.due, one)) })

        assertEquals(before.copy(snoozedUntil = one, reminded = false), stored(id))
    }

    @Test
    fun aTaskThatIsNoLongerWhatWasSeenIsNotSnoozed() = runBlocking {
        val list = repository.addList("Home")
        val id = shownAtNoon(list)

        assertEquals(0, changesBy {
            assertNull(repository.snooze(id, due("2026-12-21", "12:00"), one))
            assertNull(repository.snooze(id + 100, due("2026-12-22", "12:00"), one))
        })
        repository.checkOff(id, due("2026-12-22", "12:00"))
        assertNull(repository.snooze(id, due("2026-12-22", "12:00"), one))
        assertNull(stored(id).snoozedUntil)
    }

    @Test
    fun undoingASnoozeRestoresTheTask() = runBlocking {
        val list = repository.addList("Home")
        val id = shownAtNoon(list)
        val before = stored(id)

        repository.undo(repository.snooze(id, before.due, one)!!)

        assertEquals(before, stored(id))
    }

    @Test
    fun undoingASnoozeLeavesATaskCheckedOffSince() = runBlocking {
        val list = repository.addList("Home")
        val id = shownAtNoon(list)
        val token = repository.snooze(id, stored(id).due, one)!!
        repository.checkOff(id, stored(id).due)
        val done = stored(id)

        assertEquals(0, changesBy { repository.undo(token) })

        assertEquals(done, stored(id))
    }

    @Test
    fun undoingACheckOffRestoresTheSnooze() = runBlocking {
        val list = repository.addList("Home")
        for (recurrence in listOf(null, weekly)) {
            val id = shownAtNoon(list, recurrence)
            repository.snooze(id, stored(id).due, one)
            val before = stored(id)

            val token = repository.checkOff(id, before.due)!!
            assertNull(stored(id).snoozedUntil)
            repository.undo(token)

            assertEquals(before, stored(id))
        }
    }

    @Test
    fun aSnoozeOutlivesANewTitleButNotANewDueDateOrSilence() = runBlocking {
        val list = repository.addList("Home")
        val id = shownAtNoon(list)
        val due = stored(id).due

        repository.snooze(id, due, one)
        repository.save(stored(id).copy(title = "Other"))
        assertEquals(one, stored(id).snoozedUntil)
        assertFalse(stored(id).reminded)

        repository.save(stored(id).copy(due = due("2026-12-24")))
        assertNull(stored(id).snoozedUntil)
        repository.save(stored(id).copy(due = due))
        assertTrue(stored(id).reminded)

        repository.snooze(id, due, one)
        repository.save(stored(id).copy(remind = false))
        assertNull(stored(id).snoozedUntil)
        repository.save(stored(id).copy(remind = true))
        assertTrue(stored(id).reminded)
    }

    @Test
    fun aNewDefaultTimeLeavesASnoozedReminder() = runBlocking {
        val list = repository.addList("Home")
        now = at("2026-12-22T08:00")
        val id = repository.save(draft(list, due = due("2026-12-22")))
        now = at("2026-12-22T09:00")
        repository.markReminded(listOf(stored(id)))
        val tomorrow = at("2026-12-23T09:00").toInstant()
        repository.snooze(id, stored(id).due, tomorrow)
        val before = stored(id)

        for (time in listOf(LocalTime.of(8, 0), LocalTime.of(20, 0), LocalTime.of(7, 0))) {
            repository.setDefaultReminderTime(time)
            assertEquals(before, stored(id))
        }
    }

    @Test
    fun aShownSnoozedReminderIsDealtWith() = runBlocking {
        val list = repository.addList("Home")
        val id = shownAtNoon(list)
        repository.snooze(id, stored(id).due, one)
        val read = repository.remindable().single()
        // Snoozed again while the reminder was being shown.
        val later = one.plusSeconds(3600)
        repository.snooze(id, stored(id).due, later)

        repository.markReminded(listOf(read))
        assertEquals(later, stored(id).snoozedUntil)
        assertFalse(stored(id).reminded)

        repository.markReminded(repository.remindable())
        assertNull(stored(id).snoozedUntil)
        assertTrue(stored(id).reminded)
    }

    @Test
    fun undoRestoresTheTimeOfTheLastChangeWithAFineClock() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list))
        val before = stored(id)
        now = at("2026-12-22T13:00").plusNanos(123_456_789)

        repository.undo(repository.checkOff(id, null)!!)

        assertEquals(before, stored(id))
    }

    @Test
    fun settingsStartWithDefaultsAndKeepWhatIsSet() = runBlocking {
        assertEquals(LocalTime.of(9, 0), settings.defaultReminderTime.first())
        assertNull(settings.lastListId.first())
        assertFalse(settings.notificationsAsked.first())
        assertFalse(settings.exactAlarmsExplained.first())

        settings.setLastListId(4)
        settings.setNotificationsAsked(true)
        settings.setExactAlarmsExplained(true)

        assertEquals(4L, settings.lastListId.first())
        assertTrue(settings.notificationsAsked.first())
        assertTrue(settings.exactAlarmsExplained.first())
    }

    @Test
    fun aListColourIsStoredAndOnlyAChangeCounts() = runBlocking {
        val list = repository.addList("Home")

        assertEquals(1, changesBy { repository.setListColor(list, ListColor.TEAL) })
        assertEquals(0, changesBy { repository.setListColor(list, ListColor.TEAL) })
        assertEquals(ListColor.TEAL, allLists().single().color)

        assertEquals(1, changesBy { repository.setListColor(list, null) })
        assertEquals(0, changesBy { repository.setListColor(list, null) })
        assertNull(allLists().single().color)
    }
}
