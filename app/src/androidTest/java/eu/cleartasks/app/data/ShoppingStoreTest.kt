package eu.cleartasks.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.core.CleanUp
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.shopping.Department
import java.io.File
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShoppingStoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private var now = ZonedDateTime.parse("2026-12-22T12:00+01:00[Europe/Berlin]")
    private var changes = 0
    private lateinit var db: TasksDb
    private lateinit var settings: Settings
    private lateinit var repository: TaskRepository
    private var shop = 0L
    private var other = 0L
    private var home = 0L

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        repository = TaskRepository(db, settings, { now }, language = { "de" }) { changes++ }
        home = repository.addList("Privat")
        shop = repository.addList("Einkauf", ListKind.SHOPPING)
        other = repository.addList("Baumarkt", ListKind.SHOPPING)
    }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
        file.delete()
    }

    /** Each step at a time of its own, as in life. */
    private suspend fun enter(vararg lines: String, list: Long = shop): GoodsEntered {
        now = now.plusSeconds(1)
        return repository.addGoods(list, lines.toList())!!
    }

    private suspend fun entries(list: Long = shop) = repository.tasks(list).first()
    private suspend fun open(list: Long = shop) = entries(list).filter { it.completedAt == null }.map { it.title }
    private suspend fun entry(title: String, list: Long = shop) = entries(list).single { it.title == title }
    private suspend fun goods() = repository.goods.first().associateBy { it.key }

    private suspend fun checkOff(title: String, list: Long = shop) {
        now = now.plusSeconds(1)
        repository.checkOff(entry(title, list).id, null)
    }

    private suspend fun change(entry: Task, title: String = entry.title, list: Long = entry.listId, department: Department? = null) =
        repository.run {
            now = now.plusSeconds(1)
            saveGoods(entry.id, list, title, department)
        }

    @Test
    fun entriesGetTheirDepartment() = runBlocking {
        val entered = enter("6 Äpfel", " ", "Geburtstagswimpel")
        assertEquals(emptyList<String>(), entered.merged)
        assertEquals(Department.PRODUCE, entry("6 Äpfel").department)
        assertEquals(Department.OTHER, entry("Geburtstagswimpel").department)
        assertEquals("Äpfel", goods().getValue("apfel").name)
        assertNull(goods().getValue("apfel").department)
        assertNull(repository.addGoods(home, listOf("Milch")))
        assertNull(repository.addGoods(999, listOf("Milch")))
    }

    @Test
    fun aGoodStandsOnTheListOnce() = runBlocking {
        enter("Milch")
        assertEquals(listOf("2 l Milch"), enter("2 l Milch").merged)
        assertEquals(listOf("2 l Milch"), open())
        assertEquals(listOf("2 l Milch"), enter("milch").merged)
        assertEquals(listOf("2 l Milch"), open())
        // Each list for itself.
        assertEquals(emptyList<String>(), enter("Milch", list = other).merged)
    }

    @Test
    fun whatWasBoughtComesBack() = runBlocking {
        enter("2 l Milch")
        val id = entry("2 l Milch").id
        checkOff("2 l Milch")
        assertEquals(emptyList<String>(), enter("Milch").merged)
        assertEquals(listOf("Milch"), open())
        assertEquals(id, entries().single().id)
    }

    @Test
    fun twiceInTheLinesIsOneEntryWithTheLastQuantity() = runBlocking {
        val entered = enter("2 Gurken", "Brot", "3 Gurken", "Gurken")
        assertEquals(listOf("3 Gurken", "Brot"), open())
        assertEquals(emptyList<String>(), entered.merged)
    }

    @Test
    fun enteringIsTakenBackAsAWhole() = runBlocking {
        enter("Milch", "Brot")
        checkOff("Brot")
        val before = entries()
        val known = goods()
        val entered = enter("2 l Milch", "2 Brot", "Butter")
        assertEquals(listOf("2 l Milch", "2 Brot", "Butter"), open())
        changes = 0

        repository.undoEntered(entered.entered)

        assertEquals(before, entries())
        assertEquals(known, goods())
        assertEquals(1, changes)
    }

    @Test
    fun whatWasChangedSinceStays() = runBlocking {
        val entered = enter("Milch", "Brot")
        checkOff("Milch")
        change(entry("Brot"), "Brot", department = Department.OTHER)
        repository.undoEntered(entered.entered)
        assertEquals(listOf("Milch", "Brot"), entries().map { it.title })
        assertEquals(setOf("milch", "brot"), goods().keys)
    }

    @Test
    fun changingAnEntryIntoAnotherGoodJoinsThem() = runBlocking {
        enter("Milch", "Butter")
        val milk = entry("Milch")
        val before = entries()
        val done = change(entry("Butter"), "2 l Milch")!!
        assertEquals(listOf("2 l Milch"), done.merged)
        assertEquals(listOf(milk.id), entries().map { it.id })
        assertEquals(listOf("2 l Milch"), open())
        repository.undoEntered(done.entered)
        assertEquals(before, entries())
    }

    @Test
    fun movingJoinsToo() = runBlocking {
        enter("3 Schrauben")
        enter("Schrauben", list = other)
        checkOff("Schrauben", other)
        val done = change(entry("3 Schrauben"), list = other)!!
        assertEquals(listOf("3 Schrauben"), done.merged)
        assertEquals(emptyList<Task>(), entries())
        assertEquals(listOf("3 Schrauben"), open(other))

        enter("Leim")
        assertEquals(emptyList<String>(), change(entry("Leim"), list = other)!!.merged)
        assertEquals(listOf("3 Schrauben", "Leim"), open(other))
    }

    @Test
    fun reopeningAndTakingBackADeletionLeaveOneToo() = runBlocking {
        enter("2 l Milch")
        val milk = entry("2 l Milch")
        val deleted = repository.delete(milk.id)!!
        enter("Milch")
        repository.undoDelete(deleted)
        assertEquals(listOf("Milch"), open())

        // Two of the same good, as an older version or another language may have left them.
        checkOff("Milch")
        val twin = db.tasks().insert(milk.copy(id = 0, uid = "twin", title = "3 Milch").toEntity())
        now = now.plusSeconds(1)
        repository.reopen(entry("Milch").id)
        assertEquals(listOf(twin), entries().map { it.id })
        assertEquals(listOf("3 Milch"), open())
    }

    @Test
    fun theUsersDepartmentCountsFromThenOn() = runBlocking {
        enter("Milch")
        enter("Milch", list = other)
        change(entry("Milch"), department = Department.DRINKS)
        assertEquals(Department.DRINKS, entry("Milch").department)
        assertEquals(Department.CHILLED, entry("Milch", other).department)
        assertEquals(Department.DRINKS, goods().getValue("milch").department)

        repository.delete(entry("Milch", other).id)
        enter("2 l Milch", list = other)
        assertEquals(Department.DRINKS, entry("2 l Milch", other).department)
        // Another good gets its own again.
        change(entry("2 l Milch", other), "Brot")
        assertEquals(Department.BAKERY, entry("Brot", other).department)
        assertTrue("brot" in goods())
    }

    @Test
    fun aForgottenGoodKeepsItsDepartment() = runBlocking {
        enter("Milch")
        change(entry("Milch"), department = Department.DRINKS)
        repository.forgetGood("milch")
        assertEquals(true to Department.DRINKS, goods().getValue("milch").run { forgotten to department })
        enter("Milch")
        assertFalse(goods().getValue("milch").forgotten)
    }

    @Test
    fun checkingOffLeavesNoCopyAndRemembersIt() = runBlocking {
        enter("Milch")
        checkOff("Milch")
        assertNotNull(entries().single().completedAt)
        assertEquals(now.toInstant(), goods().getValue("milch").boughtAt)
        repository.clearDone(shop)
        assertEquals(emptyList<Task>(), entries())
        assertEquals(setOf("milch"), goods().keys)
    }

    @Test
    fun oneListForTasksStays() = runBlocking {
        assertFalse(repository.deleteList(home))
        assertTrue(repository.deleteList(shop))
        assertTrue(repository.deleteList(other))
        assertFalse(repository.deleteList(home))
        val second = repository.addList("Arbeit")
        assertTrue(repository.deleteList(home))
        assertEquals(listOf(second), repository.lists.first().map { it.id })
    }

    @Test
    fun cleaningUpLeavesTheGoodsThatWereBought() = runBlocking {
        enter("Milch")
        checkOff("Milch")
        val task = repository.save(task(home, "alt"))
        repository.checkOff(task, null)
        now = now.plusDays(40)
        assertEquals(1, repository.cleanUpCount(CleanUp.DAYS_30))
        repository.setCleanUp(CleanUp.DAYS_30)
        assertNull(repository.task(task))
        assertEquals(1, entries().size)
    }

    private fun task(list: Long, title: String, due: Due? = null) = Task(
        uid = title, listId = list, title = title, due = due, createdAt = now.toInstant(), modifiedAt = now.toInstant(),
    )

    @Test
    fun nothingChangesFromOneKindToTheOther() = runBlocking {
        val id = repository.save(task(home, "Miete", Due(now.toLocalDate())))
        val task = repository.task(id)!!
        repository.save(task.copy(title = "Neu", listId = shop))
        assertEquals("Neu" to home, repository.task(id)!!.run { title to listId })

        enter("Milch")
        change(entry("Milch"), "Butter", list = home)
        assertEquals(listOf("Butter"), open())
        assertNull(repository.saveGoods(id, shop, "Butter", null))
        assertNull(repository.saveGoods(999, shop, "Butter", null))
    }

    @Test
    fun theDepartmentsHaveAnOrderForEachList() = runBlocking {
        val order = Department.entries.reversed()
        changes = 0
        repository.setDepartments(shop, order)
        repository.setDepartments(shop, order)
        assertEquals(1, changes)
        val lists = repository.lists.first().associateBy { it.id }
        assertEquals(order, lists.getValue(shop).departments)
        assertEquals(Department.entries.toList(), lists.getValue(other).departments)
    }

    @Test
    fun theLastListForTasksIsKeptApart() = runBlocking {
        settings.setLastListId(home, ListKind.TASKS)
        settings.setLastListId(shop, ListKind.SHOPPING)
        assertEquals(shop, settings.lastListId.first())
        assertEquals(home, settings.lastTaskListId.first())
    }
}
