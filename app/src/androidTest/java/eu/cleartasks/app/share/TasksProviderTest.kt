package eu.cleartasks.app.share

import android.content.ContentValues
import android.content.pm.PackageManager
import android.content.pm.ProviderInfo
import android.net.Uri
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TasksProviderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val base = tasksUri(context)
    private val tasks = Uri.withAppendedPath(base, "tasks")
    private val day = LocalDate.parse("2026-12-26")

    private lateinit var db: TasksDb
    private lateinit var stored: TaskRepository
    private lateinit var provider: TasksProvider
    private var home = 0L

    @Before
    fun setUp() = runBlocking {
        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        val settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        stored = TaskRepository(db, settings, { ZonedDateTime.parse("2026-12-26T12:00:00+01:00[Europe/Berlin]") }) {}
        provider = object : TasksProvider() {
            override val repository get() = stored
        }
        provider.attachInfo(context, ProviderInfo().apply { authority = base.authority })
        home = stored.addList("Home")
        stored.setListColor(home, ListColor.BLUE)
    }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
        file.delete()
    }

    private suspend fun add(title: String, due: Due? = null, recurrence: Recurrence? = null): Long {
        val now = ZonedDateTime.now().toInstant()
        return stored.save(
            Task(uid = UUID.randomUUID().toString(), listId = home, title = title, due = due, recurrence = recurrence, createdAt = now, modifiedAt = now),
        )
    }

    private fun rows(uri: Uri, vararg columns: String): List<List<String?>> =
        provider.query(uri, arrayOf(*columns), null, null, null).use { c ->
            generateSequence { if (c.moveToNext()) columns.indices.map(c::getString) else null }.toList()
        }

    private val done = ContentValues().apply { put("status", 2) }

    private val open = ContentValues().apply { put("status", 0) }

    private fun task(id: Long, seenDue: Long? = null): Uri = tasks.buildUpon().appendPath("$id")
        .apply { if (seenDue != null) appendQueryParameter("seen_due", "$seenDue") }.build()

    @Test
    fun offersOpenTasksButNoShopping() = runBlocking {
        val open = add("Bin", Due(day, null))
        val timed = add("Call", Due(day, LocalTime.of(9, 0)))
        val finished = add("Old")
        stored.checkOff(finished, null)
        val shop = stored.addList("Shop", ListKind.SHOPPING)
        assertNotNull(stored.addGoods(shop, listOf("Milk")))

        val blue = 0xFF4B99D2.toInt().toString()
        val midnight = Due(day, null).millis(ZoneId.systemDefault())
        val nine = Due(day, LocalTime.of(9, 0)).millis(ZoneId.systemDefault())
        assertEquals(
            listOf(
                listOf("$open", "Bin", "$midnight", "1", "0", "Home", blue),
                listOf("$timed", "Call", "$nine", "0", "0", "Home", blue),
            ),
            rows(tasks, "_id", "title", "due", "is_allday", "status", "list_name", "list_color"),
        )
        assertEquals(listOf(listOf("$home", "Home")), rows(Uri.withAppendedPath(base, "tasklists"), "_id", "list_name"))
        assertEquals(listOf(listOf("Call")), rows(task(timed), "title"))
    }

    @Test
    fun aSecondTapDoesNotMeetTheNextDate() = runBlocking {
        val due = Due(day, null)
        val id = add("Bin", due, Recurrence(Frequency.DAILY))
        val seen = due.millis(ZoneId.systemDefault())

        assertEquals(1, provider.update(task(id, seen), done, null, null))
        assertEquals(0, provider.update(task(id, seen), done, null, null))

        val next = stored.task(id)!!
        assertNull(next.completedAt)
        assertEquals(day.plusDays(1), next.due!!.date)
    }

    @Test
    fun checksOffOnlyWhatIsThere() = runBlocking {
        val id = add("Once")
        assertEquals(1, provider.update(task(id), done, null, null))
        assertNotNull(stored.task(id)!!.completedAt)
        assertEquals(0, provider.update(task(id), done, null, null))
        assertEquals(0, provider.update(task(9999), done, null, null))
        assertTrue(rows(tasks, "_id").isEmpty())
    }

    @Test
    fun takesACheckOffBackOnce() = runBlocking {
        val due = Due(day, null)
        val id = add("Bin", due)
        val seen = due.millis(ZoneId.systemDefault())
        assertEquals(0, provider.update(task(id, seen), open, null, null))

        assertEquals(1, provider.update(task(id, seen), done, null, null))
        assertEquals(1, provider.update(task(id, seen), open, null, null))
        assertNull(stored.task(id)!!.completedAt)
        assertEquals(listOf(listOf("Bin")), rows(tasks, "title"))
        assertEquals(0, provider.update(task(id, seen), open, null, null))
    }

    @Test
    fun takesARepeatingTaskBackToItsDate() = runBlocking {
        val due = Due(day, null)
        val id = add("Bin", due, Recurrence(Frequency.DAILY))
        val seen = due.millis(ZoneId.systemDefault())
        assertEquals(1, provider.update(task(id, seen), done, null, null))

        assertEquals(0, provider.update(task(id, seen + 1), open, null, null))
        assertEquals(1, provider.update(task(id, seen), open, null, null))
        assertEquals(due, stored.task(id)!!.due)
        // The done copy of the check-off is gone too.
        assertEquals(1, db.tasks().all().first().size)
    }

    @Test
    fun aDeletedTaskStaysDeleted() = runBlocking {
        val id = add("Once")
        assertEquals(1, provider.update(task(id), done, null, null))
        stored.delete(id)
        assertEquals(0, provider.update(task(id), open, null, null))
        assertNull(stored.task(id))
    }

    @Test
    fun saysThatItCanTakeBack() {
        val info = context.packageManager.resolveContentProvider(base.authority!!, PackageManager.GET_META_DATA)!!
        assertTrue(info.metaData.getBoolean("eu.cleartasks.CAN_UNDO"))
    }

    @Test
    fun leavesShoppingAlone() = runBlocking {
        val shop = stored.addList("Shop", ListKind.SHOPPING)
        stored.addGoods(shop, listOf("Milk"))
        val milk = db.tasks().all().first().single().task.id
        assertEquals(0, provider.update(task(milk), done, null, null))
        assertNull(stored.task(milk)!!.completedAt)
    }

    @Test
    fun refusesWhatItDoesNotUnderstand() {
        assertThrows(IllegalArgumentException::class.java) { provider.query(tasks, null, "due < 5", null, null) }
        assertThrows(IllegalArgumentException::class.java) { provider.query(tasks, arrayOf("rrule"), null, null, null) }
        assertThrows(IllegalArgumentException::class.java) { provider.query(Uri.withAppendedPath(base, "goods"), null, null, null, null) }
        val renamed = ContentValues().apply { put("title", "x") }
        assertThrows(IllegalArgumentException::class.java) { provider.update(task(1), renamed, null, null) }
        assertThrows(UnsupportedOperationException::class.java) { provider.delete(task(1), null, null) }
    }
}
