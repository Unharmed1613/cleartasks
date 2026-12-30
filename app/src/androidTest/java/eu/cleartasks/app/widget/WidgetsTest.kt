package eu.cleartasks.app.widget

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.WidgetChoice
import eu.cleartasks.app.core.WidgetContent
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import eu.cleartasks.app.reminders.AlarmSetter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
class WidgetsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val store = PreferenceDataStoreFactory.create(scope = scope) { file }
    private var now = ZonedDateTime.of(LocalDateTime.parse("2026-12-22T17:00"), ZoneId.of("Europe/Berlin"))

    private val host = object : WidgetHost {
        var ids = setOf(5, 6)
        var failing = false
        val shown = mutableMapOf<Int, WidgetContent?>()

        override fun widgetIds() = ids

        override fun show(widgetId: Int, content: WidgetContent?, today: LocalDate) {
            if (failing) throw IllegalStateException("host")
            shown[widgetId] = content
        }
    }
    private var alarm: Instant? = Instant.EPOCH

    private lateinit var db: TasksDb
    private lateinit var settings: Settings
    private lateinit var repository: TaskRepository
    private lateinit var widgets: Widgets
    private var list = 0L

    @Before
    fun setUp(): Unit = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        settings = Settings(store)
        repository = TaskRepository(db, settings, { now }, onChanged = {})
        widgets = Widgets(
            repository, settings, host, object : AlarmSetter { override fun set(at: Instant?) { alarm = at } }, { now },
        )
        list = repository.addList("Privat")
        repository.addList("Arbeit")
        repository.save(
            Task(
                uid = "a", listId = list, title = "Müll", due = Due(now.toLocalDate(), LocalTime.of(18, 0)),
                createdAt = now.toInstant(), modifiedAt = now.toInstant(),
            ),
        )
    }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
        file.delete()
    }

    @Test
    fun eachWidgetShowsItsChoiceAndTheAlarmWaitsForTheNextChange() = runBlocking {
        settings.setWidgetChoice(5, WidgetChoice.Today)
        settings.setWidgetChoice(6, WidgetChoice.OfList(list))
        widgets.refresh()
        assertNull(host.shown[5]!!.list)
        assertEquals("Privat", host.shown[6]!!.list!!.name)
        assertEquals(listOf(1, 1), host.shown.values.map { it!!.rows.size })
        assertEquals(now.plusHours(1).toInstant(), alarm)

        repository.deleteList(list)
        widgets.refresh()
        assertNull(host.shown[6])
        assertEquals(now.toLocalDate().plusDays(1).atStartOfDay(now.zone).toInstant(), alarm)
    }

    @Test
    fun withoutWidgetsThereIsNoAlarm() = runBlocking {
        host.ids = emptySet()
        widgets.refresh()
        assertNull(alarm)
    }

    @Test
    fun aFailureStaysHere() = runBlocking {
        host.failing = true
        widgets.refresh()
        host.failing = false
        widgets.refresh()
        assertEquals(2, host.shown.size)
    }

    @Test
    fun onANewPhoneNoWidgetHasAListAndEverythingIsAskedAgain() = runBlocking {
        settings.setWidgetChoice(5, WidgetChoice.Today)
        settings.setWidgetChoice(6, WidgetChoice.OfList(1))
        settings.setNotificationsAsked(true)
        settings.setExactAlarmsExplained(true)
        settings.setDefaultListId(3)
        settings.forgetPhone()
        assertNull(settings.widgetChoice(5).first())
        assertNull(settings.widgetChoice(6).first())
        assertEquals(false, settings.notificationsAsked.first())
        assertEquals(false, settings.exactAlarmsExplained.first())
        assertEquals(3L, settings.defaultListId.first())
    }

    @Test
    fun theChoiceGoesWithTheWidgetAndNonsenseIsNone() = runBlocking {
        settings.setWidgetChoice(5, WidgetChoice.OfList(3))
        settings.setWidgetChoice(6, WidgetChoice.Today)
        assertEquals(WidgetChoice.OfList(3), settings.widgetChoice(5).first())
        settings.removeWidgets(intArrayOf(5))
        assertNull(settings.widgetChoice(5).first())
        assertEquals(WidgetChoice.Today, settings.widgetChoice(6).first())
        store.edit { it[stringPreferencesKey("widget_6")] = "list:x" }
        assertNull(settings.widgetChoice(6).first())
    }

    @Test
    fun theAlarmLiesAheadWhenTheClocksGoBack() = runBlocking {
        // The second of the two hours from two to three.
        now = ZonedDateTime.of(LocalDateTime.parse("2026-10-25T02:10"), ZoneId.of("Europe/Berlin")).withLaterOffsetAtOverlap()
        repository.save(
            Task(
                uid = "b", listId = list, title = "Nachts", due = Due(now.toLocalDate(), LocalTime.of(2, 30)),
                createdAt = now.toInstant(), modifiedAt = now.toInstant(),
            ),
        )
        widgets.refresh()
        assertEquals(now.plusMinutes(20).toInstant(), alarm)
    }
}
