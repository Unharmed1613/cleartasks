package eu.cleartasks.app.assistant

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.Task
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
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AssistantTasksTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val now = ZonedDateTime.parse("2026-12-30T12:00:00+01:00[Europe/Berlin]")
    private val day = LocalDate.parse("2026-12-31")

    private lateinit var db: TasksDb
    private lateinit var settings: Settings
    private lateinit var stored: TaskRepository
    private lateinit var assistant: AssistantTasks

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        stored = TaskRepository(db, settings, { now }) {}
        assistant = AssistantTasks(stored, settings, { "My first list" }, { now }, DeletionNotice(context))
    }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
        file.delete()
    }

    private suspend fun add(
        listId: Long, title: String, due: Due? = null, recurrence: Recurrence? = null, note: String = "",
        subtasks: List<Subtask> = emptyList(),
    ): Long = stored.save(
        Task(
            uid = UUID.randomUUID().toString(), listId = listId, title = title, due = due, recurrence = recurrence, note = note,
            subtasks = subtasks, createdAt = now.toInstant(), modifiedAt = now.toInstant(),
        ),
    )

    private suspend fun all() = stored.allTasks.first()

    private suspend fun create(title: String, date: LocalDate? = null, time: LocalTime? = null, list: String? = null) =
        assistant.create(title, date, time, null, false, list)

    private inline fun <reified T : Throwable> refused(crossinline call: suspend () -> Unit): String =
        assertThrows(T::class.java) { runBlocking { call() } }.message!!

    @Test
    fun showsFiftyAndSaysHowManyThereAre() = runBlocking {
        val home = stored.addList("Home")
        repeat(51) { add(home, "Task $it") }
        val found = assistant.find(null, null, null, null)
        assertEquals(50, found.tasks.size)
        assertEquals(51, found.totalCount)
    }

    @Test
    fun neverHandsOutANote() = runBlocking {
        val steps = listOf(Subtask("s", "Step", now.toInstant(), now.toInstant(), now.toInstant()))
        add(stored.addList("Home"), "Call", Due(day, LocalTime.of(9, 0)), note = "secret", subtasks = steps)
        val task = assistant.find(null, null, null, null).tasks.single()
        assertFalse(task.toString().contains("secret"))
        assertEquals(listOf("Call", day, LocalTime.of(9, 0), "Home"), listOf(task.title, task.date, task.time, task.listName))
        assertEquals(listOf(AssistantSubtask("Step", true)), task.subtasks)
    }

    @Test
    fun findsShoppingEntriesToo() = runBlocking {
        val shop = stored.addList("Shop", ListKind.SHOPPING)
        stored.addGoods(shop, listOf("Milk"))
        assertEquals(listOf("Milk"), assistant.find("shop", null, null, null).tasks.map { it.title })
        assertEquals(listOf(AssistantList("Shop", true)), assistant.lists())
    }

    @Test
    fun aNewTaskGoesToTheDefaultList() = runBlocking {
        stored.addList("Home")
        val work = stored.addList("Work")
        settings.setDefaultListId(work)

        val answer = assistant.create(" Call\nAnna ", day, LocalTime.of(9, 0), " Number is new ", true, null)
        val task = all().single()
        assertEquals("Call Anna", task.title)
        assertEquals(work, task.listId)
        assertEquals(Due(day, LocalTime.of(9, 0)), task.due)
        assertTrue(task.remind)
        assertTrue(task.important)
        assertEquals("Number is new", task.note)
        assertEquals(AssistantTask(task.id, "Call Anna", day, LocalTime.of(9, 0), "Work", true, emptyList()), answer)

        create("Some day", list = "home")
        assertFalse(all().single { it.title == "Some day" }.remind)
        assertEquals("Home", assistant.find(null, null, null, "some").tasks.single().listName)
    }

    @Test
    fun anEmptyListNameIsNone() = runBlocking {
        assertEquals("My first list", create("Call", list = "").listName)
        assertEquals(1, assistant.find(" ", null, null, "").totalCount)
        stored.addList("Shop", ListKind.SHOPPING)
        assertEquals("Shop", assistant.addGoods(listOf("Milk"), "").listName)
    }

    @Test
    fun makesTheFirstListIfThereIsNone() = runBlocking {
        assertEquals("My first list", create("Call").listName)
        assertEquals("My first list", create("Write").listName)
        assertEquals(1, stored.lists.first().size)
    }

    @Test
    fun refusesWhatIsNotClear() = runBlocking {
        repeat(2) { stored.addList("Work") }
        stored.addList("Shop", ListKind.SHOPPING)
        refused<NotUnderstood> { create(" \n ") }
        refused<NotUnderstood> { create("Call", time = LocalTime.NOON) }
        refused<NotUnderstood> { create("Call", list = "Work") }
        refused<NotUnderstood> { create("Milk", list = "Shop") }
        refused<NotUnderstood> { assistant.find("Work", null, null, null) }
        assertTrue(all().isEmpty())
    }

    @Test
    fun anUnknownListIsNotThere() = runBlocking {
        stored.addList("Home")
        assertTrue(refused<NotThere> { create("Call", list = "Work") }.contains("Home"))
        refused<NotThere> { assistant.find("Work", null, null, null) }
        assertTrue(all().isEmpty())
    }

    @Test
    fun shoppingNeedsANameOnlyIfThereAreSeveral() = runBlocking {
        stored.addList("Home")
        refused<NotThere> { assistant.addGoods(listOf("Milk"), null) }

        stored.addList("Shop", ListKind.SHOPPING)
        assertEquals(AddedItems("Shop", listOf("2 Milk", "Bread")), assistant.addGoods(listOf("2 Milk\n", " ", "Bread"), null))
        refused<NotUnderstood> { assistant.addGoods(listOf("Milk"), "Home") }

        stored.addList("Market", ListKind.SHOPPING)
        val message = refused<NotUnderstood> { assistant.addGoods(listOf("Eggs"), null) }
        assertTrue(message.contains("Shop") && message.contains("Market"))
        assertEquals("Market", assistant.addGoods(listOf("Eggs"), "market").listName)
        assertEquals(setOf("2 Milk", "Bread", "Eggs"), all().map { it.title }.toSet())
    }

    @Test
    fun refusesEmptyAndTooManyItems() = runBlocking {
        stored.addList("Shop", ListKind.SHOPPING)
        refused<NotUnderstood> { assistant.addGoods(listOf(" ", ""), null) }
        refused<NotUnderstood> { assistant.addGoods(List(101) { "Thing $it" }, null) }
        assertTrue(all().isEmpty())
    }

    @Test
    fun checksOffATaskAndAShoppingEntry() = runBlocking {
        val id = add(stored.addList("Home"), "Call", Due(day))
        val shop = stored.addList("Shop", ListKind.SHOPPING)
        stored.addGoods(shop, listOf("Milk"))
        val milk = all().single { it.listId == shop }.id

        assertEquals(CheckedOffTask("Call", null, null), assistant.checkOff(id, day, null))
        assertEquals(CheckedOffTask("Milk", null, null), assistant.checkOff(milk, null, null))
        assertTrue(all().all { it.completedAt != null })
    }

    @Test
    fun aSecondCallDoesNotMeetTheNextDate() = runBlocking {
        val id = add(stored.addList("Home"), "Bin", Due(day, LocalTime.of(7, 0)), Recurrence(Frequency.DAILY))
        val next = day.plusDays(1)
        assertEquals(CheckedOffTask("Bin", next, LocalTime.of(7, 0)), assistant.checkOff(id, day, LocalTime.of(7, 0)))
        refused<NotThere> { assistant.checkOff(id, day, LocalTime.of(7, 0)) }
        assertEquals(next, stored.task(id)!!.due!!.date)
    }

    @Test
    fun anotherDateThanTheStoredOneIsRefused() = runBlocking {
        val home = stored.addList("Home")
        val id = add(home, "Call", Due(day))
        refused<NotThere> { assistant.checkOff(id, day.plusDays(1), null) }
        refused<NotThere> { assistant.checkOff(id, null, null) }
        refused<NotThere> { assistant.checkOff(9999, null, null) }
        refused<NotUnderstood> { assistant.checkOff(id, null, LocalTime.NOON) }
        assertNull(stored.task(id)!!.completedAt)

        assistant.checkOff(id, day, null)
        refused<NotThere> { assistant.checkOff(id, day, null) }
        assertNotNull(stored.task(id)!!.completedAt)
    }
}
