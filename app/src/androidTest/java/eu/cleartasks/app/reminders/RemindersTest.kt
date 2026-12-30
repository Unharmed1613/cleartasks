package eu.cleartasks.app.reminders

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.App
import eu.cleartasks.app.MainActivity
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.RemindAgain
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.ics.IcsFile
import eu.cleartasks.app.core.ics.IcsTask
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class RemindersTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")

    private var now = at("2026-12-22T12:00")
    private var changes = 0

    private class CountingNotifier(context: Context) : Notifier(context) {
        val shown = mutableListOf<Long>()
        var beforeShowing: (Task) -> Unit = {}

        override fun show(task: Task, listName: String, silent: Boolean) {
            beforeShowing(task)
            synchronized(shown) { shown += task.id }
            super.show(task, listName, silent)
        }
    }

    private val alarms = mutableListOf<Instant?>()
    private val notifier = CountingNotifier(context)

    private lateinit var db: TasksDb
    private lateinit var settings: Settings
    private lateinit var repository: TaskRepository
    private lateinit var reminders: Reminders
    private var list = 0L

    @Before
    fun setUp() = runBlocking {
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        // The app plans its own reminders when the process starts; that must be over first, or it
        // removes what a test is showing.
        (context.applicationContext as App).scope.coroutineContext.job.children.toList().joinAll()
        manager.cancelAll()
        awaitShowing()

        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        repository = TaskRepository(db, settings, { now }) { changes++ }
        val setter = object : AlarmSetter {
            override fun set(at: Instant?) {
                alarms += at
            }
        }
        reminders = Reminders(repository, settings, notifier, setter) { now }
        list = repository.addList("Home")
    }

    @After
    fun tearDown() {
        manager.cancelAll()
        // Not there when setUp failed; its own error must stay the one that is reported.
        if (::db.isInitialized) db.close()
        scope.cancel()
        file.delete()
    }

    private fun at(text: String) =
        ZonedDateTime.of(LocalDateTime.parse(text), ZoneId.of("Europe/Berlin"))

    private fun due(date: String, time: String? = null) =
        Due(LocalDate.parse(date), time?.let(LocalTime::parse))

    private suspend fun add(
        due: Due,
        title: String = "Water the plants",
        recurrence: Recurrence? = null,
        important: Boolean = false,
    ) = repository.save(
        Task(
            uid = UUID.randomUUID().toString(),
            listId = list,
            title = title,
            due = due,
            recurrence = recurrence,
            remind = true,
            important = important,
            createdAt = now.toInstant(),
            modifiedAt = now.toInstant(),
        ),
    )

    private suspend fun stored(id: Long) = repository.task(id)!!

    private fun showing() = manager.activeNotifications.filter { it.tag == "reminder" }

    /** Posting and removing take effect a moment after the call. */
    private fun awaitShowing(vararg ids: Long) {
        val expected = ids.map { it.toInt() }.toSet()
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (showing().map { it.id }.toSet() != expected && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(50)
        }
        assertEquals(expected, showing().map { it.id }.toSet())
    }

    private fun summaries() = manager.activeNotifications.filter { it.tag == "reminder-summary" }

    private fun awaitSummary(there: Boolean) {
        val deadline = SystemClock.uptimeMillis() + 5_000
        while (summaries().isNotEmpty() != there && SystemClock.uptimeMillis() < deadline) {
            SystemClock.sleep(50)
        }
        assertEquals(if (there) 1 else 0, summaries().size)
    }

    /** Two tasks whose reminders are on screen. */
    private suspend fun twoShown(): Pair<Long, Long> {
        val first = add(due("2026-12-22", "13:00"))
        val second = add(due("2026-12-22", "13:00"), title = "Feed the cat")
        now = at("2026-12-22T13:00")
        reminders.refresh()
        awaitShowing(first, second)
        return first to second
    }

    /** A task whose reminder is on screen. */
    private suspend fun shown(recurrence: Recurrence? = null): Long {
        val id = add(due("2026-12-22", "13:00"), recurrence = recurrence)
        now = at("2026-12-22T13:00")
        reminders.refresh()
        awaitShowing(id)
        return id
    }

    @Test
    fun aDueTaskIsShownWithItsListAndDueDate() = runBlocking {
        val id = shown()

        val notification = showing().single().notification
        assertEquals("Water the plants", notification.extras.getString(Notification.EXTRA_TITLE))
        val text = notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertTrue(text, text.startsWith("Home · ") && "22" in text)
        assertTrue(stored(id).reminded)
    }

    @Test
    fun theRemindersAreAGroupWithASummaryThatStaysWhenTapped() = runBlocking {
        shown()
        awaitSummary(true)

        val child = showing().single().notification
        val summary = summaries().single().notification
        assertEquals("reminders", child.group)
        assertEquals("reminders", summary.group)
        assertEquals(0, child.flags and Notification.FLAG_GROUP_SUMMARY)
        assertTrue(summary.flags and Notification.FLAG_GROUP_SUMMARY != 0)
        assertTrue(child.flags and Notification.FLAG_AUTO_CANCEL != 0)
        assertEquals(0, summary.flags and Notification.FLAG_AUTO_CANCEL)
        assertEquals(Notification.GROUP_ALERT_CHILDREN, summary.groupAlertBehavior)
        assertEquals("reminders", summary.channelId)
        assertEquals(
            context.getString(R.string.reminders_channel),
            summary.extras.getString(Notification.EXTRA_TITLE),
        )
        assertTrue(summary.contentIntent != null && summary.contentIntent != child.contentIntent)
    }

    @Test
    fun everyReminderHasButtonsOfItsOwn() = runBlocking {
        twoShown()

        val buttons = showing().map { it.notification.actions.toList() }

        val labels = listOf(R.string.checked_off, R.string.in_an_hour, R.string.tomorrow).map(context::getString)
        buttons.forEach { actions -> assertEquals(labels, actions.map { it.title.toString() }) }
        assertEquals(6, buttons.flatten().map { it.actionIntent }.toSet().size)
        // They sound, other than those that undo brings back.
        showing().forEach { assertEquals(Notification.GROUP_ALERT_ALL, it.notification.groupAlertBehavior) }
    }

    /** Both alarms go off at once, so a second pass follows the showing one right away. */
    @Test
    fun aPassRightAfterShowingKeepsTheReminderAndItsSummary() = runBlocking {
        val id = add(due("2026-12-22", "13:00"))
        now = at("2026-12-22T13:00")

        reminders.refresh()
        reminders.refresh()

        SystemClock.sleep(1_000)
        awaitShowing(id)
        awaitSummary(true)
    }

    @Test
    fun theSummaryStaysAsLongAsAReminderDoes() = runBlocking {
        val (first, second) = twoShown()

        repository.checkOff(first, stored(first).due)
        reminders.refresh()
        awaitShowing(second)
        awaitSummary(true)

        repository.checkOff(second, stored(second).due)
        reminders.refresh()
        awaitShowing()
        awaitSummary(false)
    }

    @Test
    fun theSummaryGoesOnceTheLastReminderHasBeenDismissed() = runBlocking {
        val id = shown()
        awaitSummary(true)
        manager.cancel("reminder", id.toInt())
        awaitShowing()

        reminders.refresh()

        awaitSummary(false)
    }

    @Test
    fun withoutAReminderThereIsNoSummary() = runBlocking {
        add(due("2026-12-22", "18:00"))

        reminders.refresh()

        SystemClock.sleep(500)
        awaitSummary(false)
    }

    @Test
    fun twoRefreshesAtOnceShowOneNotification() = runBlocking {
        val id = add(due("2026-12-22", "13:00"))
        now = at("2026-12-22T13:00")

        coroutineScope { repeat(2) { launch(Dispatchers.Default) { reminders.refresh() } } }

        assertEquals(listOf(id), notifier.shown)
        awaitShowing(id)
    }

    @Test
    fun refreshingAgainKeepsTheNotificationAndShowsNothingAnew() = runBlocking {
        val id = shown()

        repository.save(stored(id).copy(title = "Water the cactus"))
        reminders.refresh()

        assertEquals(listOf(id), notifier.shown)
        awaitShowing(id)
    }

    @Test
    fun checkingOffRemovesIt() = runBlocking {
        val id = shown()

        repository.checkOff(id, stored(id).due)
        reminders.refresh()

        awaitShowing()
    }

    @Test
    fun checkingOffARecurringTaskRemovesIt() = runBlocking {
        val id = shown(Recurrence(Frequency.DAILY))

        repository.checkOff(id, stored(id).due)
        reminders.refresh()

        awaitShowing()
    }

    @Test
    fun snoozingRemovesItUntilItsNewMoment() = runBlocking {
        val id = shown()
        val until = at("2026-12-22T14:00")

        repository.snooze(id, stored(id).due, until.toInstant())
        reminders.refresh()
        awaitShowing()
        awaitSummary(false)
        assertEquals(until.toInstant(), alarms.last())

        now = until
        reminders.refresh()
        reminders.refresh()
        awaitShowing(id)
        SystemClock.sleep(500)
        awaitShowing(id)
        assertEquals(listOf(id, id), notifier.shown)
    }

    @Test
    fun changingTheDueDateRemovesIt() = runBlocking {
        val id = shown()

        repository.save(stored(id).copy(due = due("2026-12-23", "13:00")))
        reminders.refresh()

        awaitShowing()
    }

    @Test
    fun switchingRemindingOffRemovesIt() = runBlocking {
        val id = shown()

        repository.save(stored(id).copy(remind = false))
        reminders.refresh()

        awaitShowing()
    }

    @Test
    fun deletingRemovesIt() = runBlocking {
        val id = shown()

        repository.delete(id)
        reminders.refresh()

        awaitShowing()
    }

    @Test
    fun theAlarmIsSetForTheEarliestComingReminder() = runBlocking {
        add(due("2026-12-23"))
        add(due("2026-12-22", "18:00"))

        reminders.refresh()

        assertEquals(listOf<Instant?>(at("2026-12-22T18:00").toInstant()), alarms)
        awaitShowing()
    }

    @Test
    fun withNothingComingTheAlarmsAreCancelled() = runBlocking {
        reminders.refresh()

        assertEquals(listOf<Instant?>(null), alarms)
    }

    @Test
    fun aDueDateChangedWhileItIsShownIsStillRemindedOf() = runBlocking {
        val id = add(due("2026-12-22", "13:00"))
        now = at("2026-12-22T13:00")
        notifier.beforeShowing = { task ->
            runBlocking { repository.save(task.copy(due = due("2026-12-23", "13:00"))) }
        }

        reminders.refresh()
        notifier.beforeShowing = {}
        reminders.refresh()

        assertFalse(stored(id).reminded)
        assertEquals(at("2026-12-23T13:00").toInstant(), alarms.last())
        awaitShowing()
    }

    @Test
    fun theAlarmIsSetEvenWhenShowingFails() = runBlocking {
        add(due("2026-12-22", "13:00"))
        add(due("2026-12-22", "18:00"))
        now = at("2026-12-22T13:00")
        notifier.beforeShowing = { error("cannot show") }

        assertTrue(runCatching { reminders.refresh() }.isFailure)

        assertEquals(listOf<Instant?>(at("2026-12-22T18:00").toInstant()), alarms)
    }

    @Test
    fun comingToTheForegroundPlansAnew() {
        // A reminder no stored task stands behind: the next planning removes it.
        manager.createNotificationChannel(
            NotificationChannel("reminders", "Reminders", NotificationManager.IMPORTANCE_HIGH),
        )
        val stale = Notification.Builder(context, "reminders")
            .setSmallIcon(R.drawable.ic_notification)
            .apply { extras.putString("eu.cleartasks.app.DUE", "2026-12-01") }
            .build()
        manager.notify("reminder", 999, stale)
        awaitShowing(999)

        val activity = instrumentation.startActivitySync(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        try {
            awaitShowing()
        } finally {
            activity.finish()
        }
    }

    @Test
    fun aReminderNeverShownComesAtALaterDefaultTime() = runBlocking {
        now = at("2026-12-22T10:00")
        // 9:00 has passed, so saving shows nothing.
        val id = add(Due(LocalDate.parse("2026-12-22")))
        reminders.refresh()
        assertEquals(emptyList<Long>(), notifier.shown)

        repository.setDefaultReminderTime(LocalTime.of(18, 0))
        reminders.refresh()

        assertEquals(at("2026-12-22T18:00").toInstant(), alarms.last())
        now = at("2026-12-22T18:00")
        reminders.refresh()
        assertEquals(listOf(id), notifier.shown)
        awaitShowing(id)
    }

    @Test
    fun aReminderAlreadyShownDoesNotComeAgainAtALaterDefaultTime() = runBlocking {
        val id = add(Due(LocalDate.parse("2026-12-23")))
        now = at("2026-12-23T09:00")
        reminders.refresh()
        awaitShowing(id)
        now = at("2026-12-23T10:00")

        repository.setDefaultReminderTime(LocalTime.of(18, 0))
        reminders.refresh()
        now = at("2026-12-23T18:00")
        reminders.refresh()

        assertEquals(null, alarms.last())
        assertEquals(listOf(id), notifier.shown)
    }

    /** Reminding switched off and on again, and done and reopened, keep what has been shown. */
    @Test
    fun aShownReminderStaysShownThroughTheSwitchAndReopening() = runBlocking {
        val id = add(Due(LocalDate.parse("2026-12-23")))
        now = at("2026-12-23T09:00")
        reminders.refresh()
        now = at("2026-12-23T10:00")
        repository.setDefaultReminderTime(LocalTime.of(18, 0))

        repository.save(stored(id).copy(remind = false))
        repository.save(stored(id).copy(remind = true))
        assertTrue(stored(id).reminded)
        repository.checkOff(id, stored(id).due)
        repository.reopen(id)

        assertTrue(stored(id).reminded)
    }

    @Test
    fun aNewDueDateIsRemindedOfAgain() = runBlocking {
        val id = add(Due(LocalDate.parse("2026-12-23")))
        now = at("2026-12-23T09:00")
        reminders.refresh()
        now = at("2026-12-23T10:00")
        // Today 9:00 again has passed for the new date's twin: nothing is shown yet for it.
        repository.save(stored(id).copy(due = due("2026-12-23", "08:00")))
        repository.save(stored(id).copy(due = Due(LocalDate.parse("2026-12-23"))))

        repository.setDefaultReminderTime(LocalTime.of(18, 0))

        assertFalse(stored(id).reminded)
    }

    /** An important task due at 13:00 that has been reminded of, with ten minutes chosen. */
    private suspend fun importantShown(): Long {
        settings.setRemindAgain(RemindAgain.TEN_MINUTES)
        val id = add(due("2026-12-22", "13:00"), important = true)
        refreshAt("2026-12-22T13:00")
        awaitShowing(id)
        return id
    }

    private suspend fun refreshAt(time: String) {
        now = at(time)
        reminders.refresh()
    }

    private fun alarmAt(time: String) = assertEquals(at(time).toInstant(), alarms.last())

    @Test
    fun anImportantTaskIsShownAgainUntilItIsDone() = runBlocking {
        val id = importantShown()
        alarmAt("2026-12-22T13:10")
        refreshAt("2026-12-22T13:09")
        assertEquals(listOf(id), notifier.shown)
        refreshAt("2026-12-22T13:10")
        refreshAt("2026-12-22T13:20")
        assertEquals(listOf(id, id, id), notifier.shown)

        repository.checkOff(id, stored(id).due)
        refreshAt("2026-12-22T13:30")

        assertEquals(listOf(id, id, id), notifier.shown)
        assertEquals(null, alarms.last())
        awaitShowing()
    }

    @Test
    fun aDismissedReminderComesBack() = runBlocking {
        val id = importantShown()
        manager.cancel("reminder", id.toInt())
        awaitShowing()

        refreshAt("2026-12-22T13:10")

        awaitShowing(id)
    }

    @Test
    fun anOverdueRecurringTaskIsShownAtItsNextDate() = runBlocking {
        val id = shown(Recurrence(Frequency.DAILY))
        alarmAt("2026-12-23T13:00")
        val text = showing().single().notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()

        refreshAt("2026-12-23T13:00")

        assertEquals(listOf(id, id), notifier.shown)
        awaitShowing(id)
        val again = showing().single().notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertEquals(text, again)
        val first = due("2026-12-22", "13:00")
        assertEquals(first, stored(id).due)
        repository.checkOff(id, first)
        assertEquals(due("2026-12-24", "13:00"), stored(id).due)
    }

    @Test
    fun afterAnUpdateOldTasksStaySilent() = runBlocking {
        settings.setRemindAgain(RemindAgain.TEN_MINUTES)
        repeat(3) { add(due("2026-12-0${it + 1}"), important = true) }
        add(due("2026-12-01"), recurrence = Recurrence(Frequency.DAILY))
        db.openHelper.writableDatabase.execSQL("UPDATE tasks SET reminded = 1, shown = 1, remindedAt = NULL")

        reminders.refresh()

        assertEquals(emptyList<Long>(), notifier.shown)
        alarmAt("2026-12-22T12:10")
    }

    @Test
    fun aStarSetLaterDoesNotRingAtOnce() = runBlocking {
        settings.setRemindAgain(RemindAgain.TEN_MINUTES)
        val id = shown()
        now = at("2026-12-22T15:00")
        repository.save(stored(id).copy(important = true))
        reminders.refresh()

        assertEquals(listOf(id), notifier.shown)
        alarmAt("2026-12-22T15:10")
        refreshAt("2026-12-22T15:10")
        assertEquals(listOf(id, id), notifier.shown)
    }

    @Test
    fun turningItOnDoesNotRingAtOnce() = runBlocking {
        val id = add(due("2026-12-22", "13:00"), important = true)
        refreshAt("2026-12-22T13:00")
        now = at("2026-12-22T15:00")
        repository.setRemindAgain(RemindAgain.TEN_MINUTES)
        reminders.refresh()

        assertEquals(listOf(id), notifier.shown)
        alarmAt("2026-12-22T15:10")
    }

    @Test
    fun aClockSetBackDoesNotSilenceIt() = runBlocking {
        val id = importantShown()

        refreshAt("2026-12-22T18:00")
        assertEquals(listOf(id, id), notifier.shown)

        refreshAt("2026-12-22T14:00")

        assertEquals(listOf(id, id), notifier.shown)
        alarmAt("2026-12-22T14:10")
        refreshAt("2026-12-22T14:10")
        assertEquals(listOf(id, id, id), notifier.shown)
    }

    @Test
    fun aClockSetBackBeforeTheDueDateBringsItWhenItIsDue() = runBlocking {
        val id = importantShown()

        refreshAt("2026-12-21T13:00")

        alarmAt("2026-12-22T13:00")
        refreshAt("2026-12-21T13:10")
        assertEquals(listOf(id), notifier.shown)
        refreshAt("2026-12-22T13:00")
        assertEquals(listOf(id, id), notifier.shown)
    }

    @Test
    fun twoRefreshesAtOnceShowARepeatedReminderOnce() = runBlocking {
        val id = importantShown()
        now = at("2026-12-22T13:10")

        coroutineScope { repeat(2) { launch(Dispatchers.Default) { reminders.refresh() } } }

        assertEquals(listOf(id, id), notifier.shown)
    }

    @Test
    fun refreshingReportsNoChange() = runBlocking {
        add(due("2026-12-22", "13:00"))
        now = at("2026-12-22T13:00")
        val before = changes

        reminders.refresh()

        assertEquals(before, changes)
    }

    @Test
    fun anImportThatBringsTheTaskAsDoneRemovesIt() = runBlocking {
        val id = shown()
        val task = stored(id)
        now = at("2026-12-22T14:00")
        val done = IcsTask(
            task.uid, null, task.title, "", task.due, null, true, false, now.toInstant(), null, now.toInstant(),
        )

        repository.importFile(IcsFile(null, emptyList(), listOf(done), emptyMap()), "x")
        reminders.refresh()

        awaitShowing()
    }
}
