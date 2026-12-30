package eu.cleartasks.app.reminders

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.App
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.RecurrenceEnd
import eu.cleartasks.app.core.RemindAgain
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The buttons of a reminder, with real notifications over a database in memory. */
@RunWith(AndroidJUnit4::class)
class ReminderActionsTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val alarmTimes = mutableListOf<Instant?>()
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")

    private var now = at("2026-12-22T12:00")
    private val noon = Due(LocalDate.parse("2026-12-22"), LocalTime.NOON)

    private lateinit var db: TasksDb
    private lateinit var settings: Settings
    private lateinit var repository: TaskRepository
    private lateinit var reminders: Reminders
    private lateinit var actions: ReminderActions
    private var list = 0L

    @Before
    fun setUp() = runBlocking {
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        // The app plans its own reminders when the process starts; that must be over first.
        (context.applicationContext as App).scope.coroutineContext.job.children.toList().joinAll()
        manager.cancelAll()
        await("reminder", there = false)

        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        repository = TaskRepository(db, settings, { now }) { reminders.refresh() }
        val notifier = Notifier(context)
        val alarms = object : AlarmSetter {
            override fun set(at: Instant?) {
                alarmTimes += at
            }
        }
        reminders = Reminders(repository, settings, notifier, alarms) { now }
        actions = ReminderActions(repository, settings, notifier) { now }
        list = repository.addList("Home")
    }

    @After
    fun tearDown() {
        manager.cancelAll()
        if (::db.isInitialized) db.close()
        scope.cancel()
        file.delete()
    }

    private fun at(text: String) =
        ZonedDateTime.of(LocalDateTime.parse(text), ZoneId.of("Europe/Berlin"))

    private fun posted(tag: String) = manager.activeNotifications.filter { it.tag == tag }

    /** Posting and removing take effect a moment after the call. */
    private fun await(tag: String, there: Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (posted(tag).isNotEmpty() != there && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(50)
        }
        assertEquals(tag, if (there) 1 else 0, posted(tag).size)
    }

    private fun undoText(): String {
        await("reminder-undo", there = true)
        return posted("reminder-undo").single().notification.extras.getString(Notification.EXTRA_TEXT)!!
    }

    /** A task due now whose reminder is on screen. */
    private suspend fun shown(recurrence: Recurrence? = null, important: Boolean = false): Task {
        val id = repository.save(
            Task(
                uid = "plants",
                listId = list,
                title = "Water the plants",
                due = noon,
                recurrence = recurrence,
                remind = true,
                important = important,
                createdAt = now.toInstant(),
                modifiedAt = now.toInstant(),
            ),
        )
        // What is due already when it is saved is not reminded of.
        db.openHelper.writableDatabase.execSQL("UPDATE tasks SET reminded = 0")
        reminders.refresh()
        await("reminder", there = true)
        return repository.task(id)!!
    }

    private suspend fun tasks() = repository.tasks(list).first()

    @Test
    fun doneChecksOffAndUndoBringsTheReminderBack() = runBlocking {
        val before = shown()

        actions.done(before.id, noon)

        assertNotNull(repository.task(before.id)!!.completedAt)
        await("reminder", there = false)
        await("reminder-summary", there = false)
        assertEquals(context.getString(R.string.checked_off), undoText())
        val message = posted("reminder-undo").single().notification
        assertEquals("Water the plants", message.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(10_000, message.timeoutAfter)
        assertEquals(Notification.GROUP_ALERT_SUMMARY, message.groupAlertBehavior)
        assertEquals(1, message.actions.size)

        actions.undo(before.id)

        assertEquals(before, repository.task(before.id))
        await("reminder-undo", there = false)
        await("reminder", there = true)
        await("reminder-summary", there = true)
        val again = posted("reminder").single().notification
        assertEquals(3, again.actions.size)
        assertEquals(Notification.GROUP_ALERT_SUMMARY, again.groupAlertBehavior)
        // The next planning must know it as shown.
        reminders.refresh()
        SystemClock.sleep(500)
        await("reminder", there = true)
    }

    @Test
    fun doneTwiceMovesARecurringTaskOnlyOnce() = runBlocking {
        val before = shown(Recurrence(Frequency.DAILY))

        actions.done(before.id, noon)
        actions.done(before.id, noon)

        assertEquals(noon.copy(date = LocalDate.parse("2026-12-23")), repository.task(before.id)!!.due)
        assertEquals(2, tasks().size)
        val tomorrow = context.getString(R.string.tomorrow)
        assertTrue(undoText(), undoText().startsWith(context.getString(R.string.next_time, tomorrow)))

        actions.undo(before.id)

        assertEquals(listOf(before), tasks())
    }

    @Test
    fun inAnHourSnoozesAndKeepsTheDueDate() = runBlocking {
        val before = shown()

        actions.inAnHour(before.id, noon)

        val after = repository.task(before.id)!!
        assertEquals(at("2026-12-22T13:00").toInstant(), after.snoozedUntil)
        assertEquals(noon, after.due)
        await("reminder", there = false)
        val today = context.getString(R.string.today)
        assertTrue(undoText(), undoText().startsWith(context.getString(R.string.next_reminder, today)))

        actions.undo(before.id)

        assertEquals(before, repository.task(before.id))
        await("reminder", there = true)
        await("reminder-undo", there = false)
    }

    /** With the clock at [time] and all planned anew. */
    private suspend fun refreshAt(time: String) {
        now = at(time)
        reminders.refresh()
    }

    @Test
    fun inAnHourAnImportantTaskIsSilentForThatHour() = runBlocking {
        settings.setRemindAgain(RemindAgain.TEN_MINUTES)
        val before = shown(important = true)

        actions.inAnHour(before.id, noon)
        assertEquals(at("2026-12-22T13:00").toInstant(), alarmTimes.last())
        refreshAt("2026-12-22T12:30")
        await("reminder", there = false)

        refreshAt("2026-12-22T13:00")
        await("reminder", there = true)
        assertEquals(at("2026-12-22T13:10").toInstant(), alarmTimes.last())
    }

    @Test
    fun undoCountsAnew() = runBlocking {
        settings.setRemindAgain(RemindAgain.TEN_MINUTES)
        val before = shown(important = true)
        now = at("2026-12-22T12:09")
        actions.done(before.id, noon)

        actions.undo(before.id)

        await("reminder", there = true)
        assertEquals(
            Notification.GROUP_ALERT_SUMMARY, posted("reminder").single().notification.groupAlertBehavior,
        )
        assertEquals(at("2026-12-22T12:19").toInstant(), alarmTimes.last())
    }

    @Test
    fun aSecondTapAfterASnoozeChangesNothing() = runBlocking {
        val seconds = listOf(actions::inAnHour, actions::tomorrow, actions::done)
        for (second in seconds) {
            val before = shown()

            actions.inAnHour(before.id, noon)
            second(before.id, noon)

            assertEquals(at("2026-12-22T13:00").toInstant(), repository.task(before.id)!!.snoozedUntil)
            actions.undo(before.id)
            assertEquals(before, repository.task(before.id))
            repository.delete(before.id)
        }
    }

    @Test
    fun tomorrowMeansTheSetTimeOfTheNextDay() = runBlocking {
        val task = shown()
        actions.tomorrow(task.id, noon)
        assertEquals(at("2026-12-23T09:00").toInstant(), repository.task(task.id)!!.snoozedUntil)

        actions.undo(task.id)
        repository.setDefaultReminderTime(LocalTime.of(7, 30))
        actions.tomorrow(task.id, noon)

        assertEquals(at("2026-12-23T07:30").toInstant(), repository.task(task.id)!!.snoozedUntil)
    }

    /** Runs each button on a task that [change] has changed since its reminder came. */
    private suspend fun nothingAfter(change: suspend (Task) -> Unit) {
        val buttons = listOf(actions::done, actions::inAnHour, actions::tomorrow)
        for (button in buttons) {
            val task = shown()
            change(task)
            // Removing the summary takes its group along, so that must be over.
            await("reminder", there = false)
            await("reminder-summary", there = false)
            // As if the planning had not removed it yet.
            Notifier(context).show(task, "Home")
            await("reminder", there = true)
            val before = tasks()

            button(task.id, noon)

            assertEquals(before, tasks())
            await("reminder", there = false)
            SystemClock.sleep(300)
            await("reminder-undo", there = false)
            repository.delete(task.id)
        }
    }

    @Test
    fun aDeletedTaskOnlyLosesItsReminder() = runBlocking { nothingAfter { repository.delete(it.id) } }

    @Test
    fun aDoneTaskOnlyLosesItsReminder() = runBlocking { nothingAfter { repository.checkOff(it.id, it.due) } }

    @Test
    fun aTaskWithAnotherDueDateOnlyLosesItsReminder() = runBlocking {
        nothingAfter { repository.save(it.copy(due = Due(LocalDate.parse("2026-12-24")))) }
    }

    @Test
    fun undoAfterTheAppWasEndedOnlyRemovesTheMessage() = runBlocking {
        val task = shown()
        actions.done(task.id, noon)
        await("reminder-undo", there = true)
        val done = repository.task(task.id)

        ReminderActions(repository, settings, Notifier(context)) { now }.undo(task.id)

        await("reminder-undo", there = false)
        assertEquals(done, repository.task(task.id))
        assertNull(posted("reminder").firstOrNull())
    }

    @Test
    fun theLastTimeSaysDoneWithoutADate() = runBlocking {
        val before = shown(Recurrence(Frequency.DAILY, end = RecurrenceEnd.AfterCount(1)))

        actions.done(before.id, noon)

        assertTrue(undoText(), undoText().startsWith(context.getString(R.string.checked_off)))
        actions.undo(before.id)
        assertEquals(listOf(before), tasks())
    }
}
