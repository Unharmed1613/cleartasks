package eu.cleartasks.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.core.CleanUp
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.RecurrenceEnd
import eu.cleartasks.app.core.RemindAgain
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.TagCount
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.ics.IcsFile
import eu.cleartasks.app.core.ics.IcsList
import eu.cleartasks.app.core.ics.IcsResult
import eu.cleartasks.app.core.ics.IcsTask
import eu.cleartasks.app.core.ics.Loss
import eu.cleartasks.app.core.ics.readIcs
import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.core.sortedFor
import java.io.File
import java.text.Collator
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.util.UUID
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
        repository.markReminded(listOf(stored(id)), now.toInstant())
        val before = stored(id)
        assertTrue(before.shown)

        repository.undo(repository.checkOff(id, before.due)!!)

        // Repeated reminders count anew.
        assertEquals(listOf(before.copy(remindedAt = null)), tasksOf(list))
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

        assertEquals(0, changesBy { repository.markReminded(listOf(stored(coming)), now.toInstant()) })
        assertEquals(emptyList<Task>(), repository.remindable())
    }

    @Test
    fun importantAndRecurringTasksStayRemindable() = runBlocking {
        val list = repository.addList("Home")
        val date = due("2026-12-22", "13:00")
        val plain = repository.save(draft(list, due = date))
        val important = repository.save(draft(list, due = date).copy(important = true))
        val recurring = repository.save(draft(list, due = date, recurrence = weekly))
        now = at("2026-12-22T13:00")
        repository.markReminded(listOf(plain, important, recurring).map { stored(it) }, now.toInstant())

        assertEquals(listOf(important, recurring), repository.remindable().map { it.id })
        assertEquals(now.toInstant(), stored(important).remindedAt)
        repository.checkOff(important, date)
        assertEquals(listOf(recurring), repository.remindable().map { it.id })
    }

    @Test
    fun countingStartsNowForWhatWasRemindedOfBefore() = runBlocking {
        val list = repository.addList("Home")
        val old = repository.save(draft(list, due = due("2026-12-21")))
        val coming = repository.save(draft(list, due = due("2026-12-23")))
        val silent = repository.save(draft(list, due = due("2026-12-21"), remind = false))
        val start = now.toInstant()

        assertEquals(0, changesBy { repository.startCounting(start) })
        assertEquals(listOf(start, null, null), listOf(old, coming, silent).map { stored(it).remindedAt })

        repository.startCounting(start.plusSeconds(60))
        assertEquals(start, stored(old).remindedAt)

        // The clock has been set back.
        repository.startCounting(start.minusSeconds(3600))
        assertEquals(start.minusSeconds(3600), stored(old).remindedAt)
    }

    @Test
    fun aChangeOfTheReminderCountsAnewAndAnyOtherDoesNot() = runBlocking {
        val list = repository.addList("Home")
        val date = due("2026-12-21")
        val changes = listOf<(Task) -> Task>(
            { it.copy(due = due("2026-12-20")) },
            { it.copy(important = true) },
            { it.copy(recurrence = weekly) },
            { it.copy(remind = false) },
        )
        for (change in changes) {
            val id = repository.save(draft(list, due = date))
            repository.startCounting(now.toInstant())

            repository.save(stored(id).copy(title = "Other", note = "New"))
            assertEquals(now.toInstant(), stored(id).remindedAt)
            repository.save(change(stored(id)))
            assertNull(stored(id).remindedAt)
        }
    }

    @Test
    fun anotherIntervalCountsAnewAndTheSameOneChangesNothing() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list, due = due("2026-12-21")).copy(important = true))
        repository.startCounting(now.toInstant())

        assertEquals(0, changesBy { repository.setRemindAgain(RemindAgain.OFF) })
        assertNotNull(stored(id).remindedAt)
        assertEquals(1, changesBy { repository.setRemindAgain(RemindAgain.HOUR) })
        assertNull(stored(id).remindedAt)
        assertEquals(RemindAgain.HOUR, settings.remindAgain.first())
    }

    @Test
    fun whenItWasRemindedOfStaysOutOfTheExport() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list, due = due("2026-12-21")).copy(important = true))
        val before = repository.exportIcs().text
        repository.startCounting(now.toInstant())

        val after = repository.exportIcs().text
        assertEquals(before, after)
        val file = (readIcs(after, now.zone, now.toInstant()) as IcsResult.Ok).file
        assertTrue(repository.importFile(file, "x").plan.changesNothing)
        assertEquals(now.toInstant(), stored(id).remindedAt)
    }

    @Test
    fun aTaskAnImportOpensAgainCountsAnew() = runBlocking {
        val list = repository.addList("Home")
        val today = now
        now = today.plusHours(1)
        val id = repository.save(draft(list, due = due("2026-12-21")).copy(important = true))
        val newer = (readIcs(repository.exportIcs().text, now.zone, now.toInstant()) as IcsResult.Ok).file
        now = today
        repository.startCounting(now.toInstant())
        repository.checkOff(id, due("2026-12-21"))
        now = today.plusHours(2)

        repository.importFile(newer, "x")

        assertNull(stored(id).completedAt)
        assertNull(stored(id).remindedAt)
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
        repository.markReminded(read, now.toInstant())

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
        repository.markReminded(listOf(stored(id)), now.toInstant())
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

        assertEquals(before.copy(remindedAt = null), stored(id))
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

            assertEquals(before.copy(remindedAt = null), stored(id))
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
        repository.markReminded(listOf(stored(id)), now.toInstant())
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

        repository.markReminded(listOf(read), now.toInstant())
        assertEquals(later, stored(id).snoozedUntil)
        assertFalse(stored(id).reminded)

        repository.markReminded(repository.remindable(), now.toInstant())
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

    private fun icsTask(
        uid: String,
        due: Due? = null,
        title: String = "Aus der Datei",
        modifiedAt: ZonedDateTime = now,
        completedAt: ZonedDateTime? = null,
        listUid: String? = null,
    ) = IcsTask(
        uid, listUid, title, "", due, null, due != null, false, completedAt?.toInstant(), now.toInstant(),
        modifiedAt.toInstant(),
    )

    private fun icsFile(vararg tasks: IcsTask, lists: List<IcsList> = emptyList()) =
        IcsFile("Tasks", lists, tasks.toList(), emptyMap())

    private suspend fun all() = repository.allTasks.first()

    @Test
    fun everythingMovesToAnotherPhone() = runBlocking {
        val first = repository.addList("Aufgaben")
        val work = repository.addList("Arbeit")
        repository.addList("Leer")
        repository.setListColor(first, ListColor.GREEN)
        repository.setSortOrder(work, SortOrder.TITLE)
        repository.save(draft(first, "Brief").copy(note = "a\nb", important = true))
        repository.save(draft(first, "Müll", due("2026-12-29"), weekly))
        val report = repository.save(draft(work, "Bericht", due("2026-12-23", "18:00")))
        repository.checkOff(repository.save(draft(work, "Alt")), null)
        repository.snooze(report, due("2026-12-23", "18:00"), now.plusHours(1).toInstant())
        val lists = allLists()
        val tasks = all()

        val exported = repository.exportIcs()
        assertEquals(4, exported.count)
        db.clearAllTables()
        repository.ensureFirstList("Aufgaben")
        val file = (readIcs(exported.text, now.zone, now.toInstant()) as IcsResult.Ok).file
        val done = repository.importFile(file, "Datei")

        assertTrue(done.remindersAhead)
        fun TaskList.plain() = listOf(uid, name, color, sortOrder)
        assertEquals(lists.map { it.plain() }, allLists().map { it.plain() })
        fun Task.plain(lists: List<TaskList>) = copy(
            id = 0, listId = 0, snoozedUntil = null, reminded = false,
            // Without a date there is nothing to remind of, which the file cannot say.
            remind = remind && due != null,
            createdAt = createdAt.truncatedTo(ChronoUnit.SECONDS), modifiedAt = modifiedAt.truncatedTo(ChronoUnit.SECONDS),
        ) to lists.single { it.id == listId }.uid
        assertEquals(tasks.map { it.plain(lists) }, all().map { it.plain(allLists()) })

        assertTrue(repository.previewImport(file, "Datei").changesNothing)
    }

    @Test
    fun importedRemindersThatHavePassedStaySilent() = runBlocking {
        repository.addList("Tasks")

        val past = repository.importFile(icsFile(icsTask("gestern", due("2026-12-21"))), "x")
        assertFalse(past.remindersAhead)
        val ahead = repository.importFile(icsFile(icsTask("morgen", due("2026-12-23"))), "x")
        assertTrue(ahead.remindersAhead)

        assertEquals(mapOf("gestern" to true, "morgen" to false), all().associate { it.uid to it.reminded })
        assertTrue(all().none { it.shown })
    }

    @Test
    fun aDoneTaskThatTheImportOpensDoesNotRemindOfThePast() = runBlocking {
        val list = repository.addList("Tasks")
        now = at("2026-12-20T12:00")
        val id = repository.save(draft(list, due = due("2026-12-21")))
        repository.checkOff(id, due("2026-12-21"))
        now = at("2026-12-22T12:00")

        repository.importFile(icsFile(icsTask(stored(id).uid, due("2026-12-21"))), "x")

        assertNull(stored(id).completedAt)
        assertTrue(stored(id).reminded)
    }

    @Test
    fun anUpdatedTaskKeepsItsReminderOnlyWithItsDueDate() = runBlocking {
        val list = repository.addList("Tasks")
        val date = due("2026-12-22", "11:00")
        val later = due("2026-12-24")
        now = at("2026-12-22T10:00")
        val same = repository.save(draft(list, "Gleich", date))
        val moved = repository.save(draft(list, "Verschoben", date))
        now = at("2026-12-22T11:00")
        repository.markReminded(all(), now.toInstant())
        val until = at("2026-12-22T15:00").toInstant()
        for (id in listOf(same, moved)) repository.snooze(id, date, until)
        now = at("2026-12-22T12:00")
        val changed = at("2026-12-22T11:30")

        repository.importFile(
            icsFile(
                icsTask(stored(same).uid, date, modifiedAt = changed),
                icsTask(stored(moved).uid, later, modifiedAt = changed),
            ),
            "x",
        )

        val kept = stored(same)
        assertEquals("Aus der Datei", kept.title)
        assertEquals(listOf(false, true, until), listOf(kept.reminded, kept.shown, kept.snoozedUntil))
        val fresh = stored(moved)
        assertEquals(listOf(false, false, null), listOf(fresh.reminded, fresh.shown, fresh.snoozedUntil))
        assertEquals(changed.toInstant(), kept.modifiedAt)
    }

    @Test
    fun aTaskChangedSinceThePreviewStays() = runBlocking {
        val list = repository.addList("Tasks")
        val id = repository.save(draft(list, "Alt"))
        now = at("2026-12-22T12:10")
        val file = icsFile(icsTask(stored(id).uid, modifiedAt = at("2026-12-22T12:05")))
        assertEquals(1, repository.previewImport(file, "x").updates.size)
        assertEquals("Alt", stored(id).title)

        repository.save(stored(id).copy(title = "Inzwischen geändert"))
        val done = repository.importFile(file, "x")

        assertEquals(1, done.plan.unchanged)
        assertEquals("Inzwischen geändert", stored(id).title)
    }

    @Test
    fun anImportThatFailsLeavesEverythingAsItWas() = runBlocking {
        val list = repository.addList("Tasks")
        val id = repository.save(draft(list, "Alt"))
        val lists = allLists()
        val tasks = all()
        db.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail BEFORE INSERT ON tasks WHEN NEW.title = 'Bumm' BEGIN SELECT RAISE(ABORT, 'no'); END",
        )
        val file = icsFile(
            icsTask(stored(id).uid, modifiedAt = now.plusMinutes(5)),
            icsTask("a", listUid = "neu"),
            icsTask("b", title = "Bumm"),
            lists = listOf(IcsList("neu", "Neu", null, SortOrder.DUE)),
        )
        now = at("2026-12-22T13:00")

        assertEquals(0, changesBy { assertTrue(runCatching { repository.importFile(file, "x") }.isFailure) })

        assertEquals(lists, allLists())
        assertEquals(tasks, all())
    }

    @Test
    fun anImportIsOneChangeAndNoneWhenThereIsNothingToDo() = runBlocking {
        val file = icsFile(icsTask("a"), icsTask("b"), lists = listOf(IcsList("neu", "Neu", null, SortOrder.DUE)))

        assertEquals(1, changesBy { repository.importFile(file, "x") })
        assertEquals(0, changesBy { assertTrue(repository.importFile(file, "x").plan.changesNothing) })
    }

    @Test
    fun aDeletedTaskThatAnImportHasBroughtBackIsThereOnce() = runBlocking {
        val list = repository.addList("Home")
        val id = repository.save(draft(list, "Brief"))
        val exported = repository.exportIcs()
        val file = (readIcs(exported.text, now.zone, now.toInstant()) as IcsResult.Ok).file
        val deleted = repository.delete(id)!!
        // So that the imported one gets another id.
        repository.save(draft(list, "Other"))
        repository.importFile(file, "x")

        assertEquals(0, changesBy { repository.undoDelete(deleted) })

        assertEquals(listOf("Brief", "Other"), all().map { it.title }.sorted())
    }

    // The user's own order

    private suspend fun add(listId: Long, title: String): Long {
        now = now.plusMinutes(1)
        return repository.save(draft(listId, title))
    }

    private suspend fun titles(listId: Long) = repository.tasks(listId).first().filter { it.completedAt == null }
        .sortedFor(SortOrder.MANUAL, Collator.getInstance(), now.toLocalDateTime()).map { it.title }

    @Test
    fun theFirstSwitchKeepsWhatIsShownAndALaterOneTheUsersOrder() = runBlocking {
        val list = repository.addList("Home")
        listOf("B", "C", "A").forEach { add(list, it) }
        repository.setSortOrder(list, SortOrder.TITLE)
        repository.setSortOrder(list, SortOrder.MANUAL)
        assertEquals(listOf("A", "B", "C"), titles(list))

        val (b, _, a) = repository.tasks(list).first()
        assertNull(repository.moveTask(a.id, b.id, below = true)!!.switched)
        repository.setSortOrder(list, SortOrder.NEWEST)
        add(list, "D")
        add(list, "E")
        repository.setSortOrder(list, SortOrder.MANUAL)
        assertEquals(listOf("E", "D", "B", "A", "C"), titles(list))
    }

    @Test
    fun movingIsNoChangeOfTheTask() = runBlocking {
        val list = repository.addList("Home")
        val ids = listOf("A", "B").map { add(list, it) }
        repository.setSortOrder(list, SortOrder.MANUAL)
        val before = repository.task(ids[0])!!
        changes = 0
        now = now.plusHours(1)

        assertNotNull(repository.moveTask(ids[0], ids[1], below = titles(list).first() == "A"))
        assertEquals(1, changes)
        assertEquals(before.modifiedAt, repository.task(ids[0])!!.modifiedAt)
        assertNull(repository.moveTask(ids[0], 999, below = true))
        assertEquals(1, changes)
    }

    @Test
    fun editingKeepsThePlaceAndAnotherListPutsItOnTop() = runBlocking {
        val list = repository.addList("Home")
        val other = repository.addList("Work")
        val moving = add(list, "Old")
        listOf(list, other).forEach { id -> listOf("1", "2").forEach { add(id, it) } }
        listOf(list, other).forEach { repository.setSortOrder(it, SortOrder.MANUAL) }
        assertEquals(listOf("2", "1", "Old"), titles(list))

        // As from a sheet that was opened before the task was moved.
        val seen = repository.task(moving)!!
        repository.moveTask(moving, repository.tasks(list).first().first { it.title == "2" }.id, below = false)
        repository.save(seen.copy(title = "Edited"))
        assertEquals(listOf("Edited", "2", "1"), titles(list))

        repository.save(repository.task(moving)!!.copy(listId = other))
        assertEquals(listOf("Edited", "2", "1"), titles(other))
    }

    @Test
    fun whatComesBackIsWhereItWas() = runBlocking {
        val list = repository.addList("Home")
        val ids = listOf("C", "B", "A").map { add(list, it) }
        repository.setSortOrder(list, SortOrder.MANUAL)

        val token = repository.checkOff(ids[1], null)!!
        assertEquals(listOf("A", "C"), titles(list))
        repository.undo(token)
        assertEquals(listOf("A", "B", "C"), titles(list))
        repository.checkOff(ids[1], null)
        repository.reopen(ids[1])
        assertEquals(listOf("A", "B", "C"), titles(list))
        repository.undoDelete(repository.delete(ids[1])!!)
        assertEquals(listOf("A", "B", "C"), titles(list))
    }

    @Test
    fun aDoneTaskThatNeverHadAPlaceComesBackOnTop() = runBlocking {
        val list = repository.addList("Home")
        val done = add(list, "Done")
        add(list, "B")
        repository.checkOff(done, null)
        repository.setSortOrder(list, SortOrder.MANUAL)
        add(list, "C")
        repository.reopen(done)
        assertEquals(listOf("Done", "C", "B"), titles(list))
    }

    @Test
    fun theOrderMovesToAnotherPhone() = runBlocking {
        val list = repository.addList("Home")
        val ids = listOf("C", "B", "A").map { add(list, it) }
        repository.setSortOrder(list, SortOrder.MANUAL)
        repository.moveTask(ids[0], ids[2], below = false)
        repository.setSortOrder(list, SortOrder.TITLE)
        assertEquals(listOf("C", "A", "B"), titles(list))
        val file = readIcs(repository.exportIcs().text, now.zone, now.toInstant()) as IcsResult.Ok

        db.clearAllTables()
        repository.addList("Tasks")
        repository.importFile(file.file, "File")
        val imported = repository.lists.first().first { it.name == "Home" }
        assertEquals(SortOrder.TITLE, imported.sortOrder)
        assertEquals(listOf("C", "A", "B"), titles(imported.id))
        repository.setSortOrder(imported.id, SortOrder.MANUAL)
        assertEquals(listOf("C", "A", "B"), titles(imported.id))
    }

    // Cleaning up

    @Test
    fun onlyWhatWasDoneLongAgoIsCleanedUpAndOnlyOnceSet() = runBlocking {
        val list = repository.addList("Home")
        val old = add(list, "Old")
        val open = add(list, "Open")
        val recent = add(list, "Recent")
        repository.checkOff(old, null)
        now = now.plusDays(7)
        repository.checkOff(recent, null)

        repository.cleanUp()
        assertNotNull(repository.task(old))
        assertEquals(1, repository.cleanUpCount(CleanUp.DAYS_7))
        assertEquals(0, repository.cleanUpCount(CleanUp.DAYS_30))
        assertEquals(0, repository.cleanUpCount(CleanUp.OFF))

        changes = 0
        repository.setCleanUp(CleanUp.DAYS_7)
        assertNull(repository.task(old))
        assertEquals(listOf(open, recent), repository.tasks(list).first().map { it.id })
        assertEquals(0, changes)
        now = now.plusDays(7)
        repository.cleanUp()
        assertEquals(listOf(open), repository.tasks(list).first().map { it.id })
    }

    private fun subtask(uid: String, title: String, done: Boolean = false) =
        Subtask(uid, title, now.toInstant().takeIf { done }, now.toInstant(), now.toInstant())

    private suspend fun withSubtasks(due: Due? = null, recurrence: Recurrence? = null): Task {
        val list = repository.addList("Home")
        val task = draft(list, "Holiday", due, recurrence)
            .copy(subtasks = listOf(subtask("b", "Bag", done = true), subtask("a", "Passport")), tags = listOf("Family"))
        return stored(repository.save(task))
    }

    @Test
    fun savingKeepsSubtasksAndTags() = runBlocking {
        val task = withSubtasks()
        assertEquals(listOf("Bag", "Passport"), task.subtasks.map { it.title })
        assertEquals(listOf(true, false), task.subtasks.map { it.completedAt != null })
        assertEquals(listOf("Family"), task.tags)

        repository.save(task.copy(title = "Holidays"))
        assertEquals(task.subtasks, stored(task.id).subtasks)
        assertEquals(listOf("Family"), stored(task.id).tags)
        assertEquals(task.subtasks, tasksOf(task.listId).single().subtasks)

        repository.save(stored(task.id).copy(subtasks = task.subtasks.reversed()))
        assertEquals(listOf("a", "b"), stored(task.id).subtasks.map { it.uid })
    }

    @Test
    fun deletingAndUndoBringsSubtasksBack() = runBlocking {
        val task = withSubtasks()

        val deleted = repository.delete(task.id)!!
        assertEquals(emptyList<Task>(), repository.allTasks.first())
        repository.undoDelete(deleted)

        assertEquals(task, stored(task.id))
    }

    @Test
    fun snoozeKeepsSubtasks() = runBlocking {
        val task = withSubtasks(due("2026-12-22", "18:00"))

        repository.snooze(task.id, task.due, now.toInstant().plusSeconds(3600))!!

        assertEquals(task.subtasks, stored(task.id).subtasks)
    }

    private suspend fun ending(count: Int, due: Due = due("2026-12-22", "18:00")): Task {
        val list = repository.addList("Home")
        val rule = weekly.copy(end = RecurrenceEnd.AfterCount(count))
        return stored(repository.save(draft(list, due = due, recurrence = rule)))
    }

    @Test
    fun undoBringsTheEndOfARecurrenceBack() = runBlocking {
        for (count in listOf(1, 3)) {
            val before = ending(count)
            val token = repository.checkOff(before.id, before.due)!!
            assertEquals(count == 1, stored(before.id).completedAt != null)

            repository.undo(token)

            assertEquals(listOf(before), tasksOf(before.listId))
        }
    }

    @Test
    fun undoCountsBackEvenIfTheDueDateHasMoved() = runBlocking {
        val before = ending(3)
        val token = repository.checkOff(before.id, before.due)!!
        val moved = stored(before.id)
        repository.save(moved.copy(due = due("2027-01-08")))

        repository.undo(token)

        assertEquals(due("2027-01-08"), stored(before.id).due)
        assertEquals(RecurrenceEnd.AfterCount(3), stored(before.id).recurrence?.end)
    }

    @Test
    fun undoKeepsAnEndChangedSince() = runBlocking {
        val before = ending(3)
        val token = repository.checkOff(before.id, before.due)!!
        repository.save(stored(before.id).copy(recurrence = weekly.copy(end = RecurrenceEnd.AfterCount(50))))

        repository.undo(token)

        assertEquals(RecurrenceEnd.AfterCount(50), stored(before.id).recurrence?.end)
        assertEquals(before.due, stored(before.id).due)
    }

    private fun Task.done() = subtasks.associate { it.title to (it.completedAt != null) }

    @Test
    fun aSubtaskIsCheckedOffAndOpenedAgain() = runBlocking {
        val task = withSubtasks()
        now = at("2026-12-22T13:00")

        assertEquals(1, changesBy { assertTrue(repository.setSubtaskDone(task.id, "a", true)) })
        // The last one leaves the task open.
        assertEquals(mapOf("Bag" to true, "Passport" to true), stored(task.id).done())
        assertNull(stored(task.id).completedAt)
        assertEquals(now.toInstant(), stored(task.id).modifiedAt)
        assertEquals(now.toInstant(), stored(task.id).subtasks.last().modifiedAt)
        assertEquals(task.subtasks.first(), stored(task.id).subtasks.first())

        assertEquals(0, changesBy { assertFalse(repository.setSubtaskDone(task.id, "a", true)) })
        assertTrue(repository.setSubtaskDone(task.id, "a", false))
        assertEquals(false, stored(task.id).done()["Passport"])
    }

    @Test
    fun theSubtasksOfADoneTaskStay() = runBlocking {
        val task = withSubtasks()
        repository.checkOff(task.id, null)
        val done = stored(task.id)
        assertEquals(setOf(true), done.done().values.toSet())

        assertEquals(0, changesBy { assertFalse(repository.setSubtaskDone(task.id, "a", false)) })
        assertFalse(repository.setSubtaskDone(task.id, "gone", true))
        assertFalse(repository.setSubtaskDone(999, "a", true))
        assertEquals(done, stored(task.id))

        repository.reopen(task.id)
        assertEquals(done.subtasks, stored(task.id).subtasks)
    }

    @Test
    fun undoBringsTheSubtasksBack() = runBlocking {
        for (rule in listOf(null, weekly)) {
            val task = withSubtasks(due("2026-12-22"), rule)
            val token = repository.checkOff(task.id, task.due)!!

            repository.undo(token)

            assertEquals(listOf(task), tasksOf(task.listId))
            repository.delete(task.id)
        }
    }

    @Test
    fun undoKeepsWhatHasChangedInTheSubtasksSince() = runBlocking {
        val task = withSubtasks(due("2026-12-22"), weekly)
        val token = repository.checkOff(task.id, task.due)!!
        repository.setSubtaskDone(task.id, "a", true)
        val moved = stored(task.id)
        repository.save(
            moved.copy(subtasks = listOf(moved.subtasks[0].copy(title = "Big bag"), moved.subtasks[1], subtask("c", "Key"))),
        )

        repository.undo(token)

        assertEquals(mapOf("Big bag" to true, "Passport" to true, "Key" to false), stored(task.id).done())
        assertEquals(1, tasksOf(task.listId).size)
    }

    @Test
    fun anotherOrderOfSubtasksIsNoChangeOfTheTask() = runBlocking {
        val task = withSubtasks()
        now = at("2026-12-22T13:00")

        assertEquals(1, changesBy { repository.save(task.copy(subtasks = task.subtasks.reversed())) })

        assertEquals(task.copy(subtasks = task.subtasks.reversed()), stored(task.id))
    }

    @Test
    fun movingToAnotherListTakesTheSubtasksAlong() = runBlocking {
        val task = withSubtasks()
        val other = repository.addList("Work")

        repository.save(task.copy(listId = other))

        assertEquals(task.subtasks, tasksOf(other).single().subtasks)
    }

    private suspend fun tagged(list: Long, title: String, vararg tags: String): Task =
        stored(repository.save(draft(list, title = title).copy(tags = tags.toList())))

    @Test
    fun aTagIsSpelledAsItIsAlready() = runBlocking {
        val list = repository.addList("Home")
        tagged(list, "a", "Familie")
        val other = tagged(list, "b", "familie", "Haus", "FAMILIE")

        assertEquals(listOf("Familie", "Haus"), other.tags)
        assertEquals(listOf(TagCount("Familie", 2), TagCount("Haus", 1)), repository.tags.first())

        // Done ones count too.
        repository.checkOff(other.id, null)
        assertEquals(2, repository.tags.first().size)
        repository.delete(other.id)
        assertEquals(listOf(TagCount("Familie", 1)), repository.tags.first())
    }

    @Test
    fun renamingATagJoinsItWithAnother() = runBlocking {
        val list = repository.addList("Home")
        val both = tagged(list, "both", "Familie", "Haus")
        val one = tagged(list, "one", "Familie")
        val other = tagged(list, "other", "Haus")
        now = now.plusHours(1)

        assertEquals(2, repository.renameTag("familie", "haus"))

        assertEquals(listOf("Haus"), stored(both.id).tags)
        assertEquals(listOf("Haus"), stored(one.id).tags)
        assertEquals(now.toInstant(), stored(one.id).modifiedAt)
        assertEquals(other, stored(other.id))
        assertEquals(listOf(TagCount("Haus", 3)), repository.tags.first())
    }

    @Test
    fun aTagCanChangeItsCaseAlone() = runBlocking {
        val task = tagged(repository.addList("Home"), "a", "familie", "Haus")
        assertEquals(1, repository.renameTag("familie", "Familie"))
        assertEquals(listOf("Familie", "Haus"), stored(task.id).tags)
        assertEquals(0, repository.renameTag("Familie", "Familie"))
        assertEquals(0, repository.renameTag("Familie", "!"))
        assertEquals(1, repository.renameTag("Familie", "Bald mal"))
        assertEquals(listOf("Bald_mal", "Haus"), stored(task.id).tags)
    }

    @Test
    fun deletingATagKeepsTheTasks() = runBlocking {
        val list = repository.addList("Home")
        val task = tagged(list, "a", "Familie", "Haus")
        val other = tagged(list, "b", "Haus")
        assertEquals(1, repository.deleteTag("FAMILIE"))
        assertEquals(listOf("Haus"), stored(task.id).tags)
        assertEquals(other, stored(other.id))
        assertEquals(listOf(TagCount("Haus", 2)), repository.tags.first())
    }

    private fun lines(list: Long, vararg titles: String) = titles.map { draft(list, title = it) }

    @Test
    fun linesKeepTheirOrder() = runBlocking {
        for (order in SortOrder.entries) {
            val list = repository.addList("L$order")
            tagged(list, "Z")
            repository.setSortOrder(list, order)
            changes = 0
            val entered = repository.addTasks(lines(list, "A", "B", "C"))
            assertEquals(3, entered.count)
            assertEquals(1, changes)
            val shown = repository.tasks(list).first().sortedFor(order, Collator.getInstance(), now.toLocalDateTime())
            assertEquals("$order", listOf("A", "B", "C"), shown.map { it.title } - "Z")
            if (order == SortOrder.MANUAL) assertEquals(listOf("A", "B", "C", "Z"), shown.map { it.title })
        }
    }

    @Test
    fun linesAreTakenBackTogetherExceptThoseChangedSince() = runBlocking {
        val list = repository.addList("Home")
        val entered = repository.addTasks(lines(list, "A", "B", "C", "D").map { it.copy(tags = listOf("neu")) })
        now = now.plusMinutes(1)
        val (_, b, c) = repository.tasks(list).first()
        repository.save(b.copy(title = "B2"))
        repository.checkOff(c.id, null)
        changes = 0

        repository.undoEntered(entered)

        assertEquals(listOf("B2", "C"), repository.tasks(list).first().map { it.title })
        assertEquals(1, changes)
        repository.undoEntered(entered)
        assertEquals(1, changes)
    }

    @Test
    fun whatVersion14KnowsMovesToAnotherPhoneToo() = runBlocking {
        val home = repository.addList("Home")
        val shop = repository.addList("Shop", ListKind.SHOPPING)
        repository.setDepartments(shop, Department.entries.reversed())
        val at = now.toInstant()
        val steps = listOf("c", "a", "b").map { Subtask(it, "Step $it", at.takeIf { _ -> it == "a" }, at, at) }
        val until = Recurrence(Frequency.DAILY, end = RecurrenceEnd.OnDate(LocalDate.parse("2027-03-31")))
        repository.save(draft(home, "Pack", due("2026-12-29", "18:00"), until).copy(subtasks = steps, tags = listOf("Trip", "x_1")))
        repository.save(draft(home, "Water", due("2026-12-29"), weekly.copy(end = RecurrenceEnd.AfterCount(3))))
        repository.addGoods(shop, listOf("2 l milk", "bread", "soap"))
        val entries = all().filter { it.listId == shop }.associateBy { it.title }
        repository.saveGoods(entries.getValue("soap").id, shop, "soap", Department.BABY_PET)
        repository.checkOff(entries.getValue("bread").id, null)
        repository.forgetGood("bread")

        val exported = repository.exportIcs()
        val goods = repository.goods.first().toSet()
        db.clearAllTables()
        val file = (readIcs(exported.text, now.zone, now.toInstant()) as IcsResult.Ok).file
        val done = repository.importFile(file, "File")

        assertEquals(emptyMap<Loss, Int>(), done.plan.losses)
        assertEquals(listOf("c", "a", "b"), all().first { it.title == "Pack" }.subtasks.map { it.uid })
        assertEquals(goods.map { it.key to it.forgotten }.toSet(), repository.goods.first().map { it.key to it.forgotten }.toSet())
        assertEquals(exported.text, repository.exportIcs().text)
        assertTrue(repository.previewImport(file, "File").changesNothing)
        assertEquals(0, changesBy { repository.importFile(file, "File") })
    }

    @Test
    fun aNewSubtaskFromAFileLeavesTheRestOfItsTaskAlone() = runBlocking {
        val list = repository.addList("Home")
        repository.save(draft(list, "Pack", due("2026-12-29"), weekly).copy(tags = listOf("Trip")))
        val before = all().single()
        val step = icsTask("s", title = "Socks").copy(parentUid = before.uid)

        repository.importFile(icsFile(step), "File")

        val after = all().single()
        assertEquals(listOf("Socks"), after.subtasks.map { it.title })
        assertEquals(before, after.copy(subtasks = emptyList()))
    }
}
