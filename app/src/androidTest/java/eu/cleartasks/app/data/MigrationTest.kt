package eu.cleartasks.app.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase.CONFLICT_ABORT
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MigrationTest {
    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), TasksDb::class.java)

    @Test
    fun version1KeepsEverythingAndGetsTheDefaults() {
        val (lists, tasks) = create(1) {}

        val new = helper.runMigrationsAndValidate(NAME, 6, true)

        assertEquals(lists.map { it + ("color" to null) + listDefaults }, new.rows("SELECT * FROM lists ORDER BY id"))
        val added = mapOf("important" to "0", "note" to "", "snoozedUntil" to null, "position" to null)
        assertEquals(tasks.map { it + added + taskDefaults }, new.rows("SELECT * FROM tasks ORDER BY id"))
    }

    @Test
    fun version2KeepsEverythingAndGetsNoColour() {
        val (lists, tasks) = create(2) {
            execSQL("UPDATE tasks SET important = 1, note = 'By mail', snoozedUntil = 1700000003000 WHERE id = 1")
        }

        val new = helper.runMigrationsAndValidate(NAME, 6, true)

        assertEquals(lists.map { it + ("color" to null) + listDefaults }, new.rows("SELECT * FROM lists ORDER BY id"))
        assertEquals(tasks.map { it + ("position" to null) + taskDefaults }, new.rows("SELECT * FROM tasks ORDER BY id"))
    }

    @Test
    fun version3KeepsEverythingAndNoTaskHasAPlace() {
        val (lists, tasks) = create(3) {
            execSQL("UPDATE lists SET color = 'TEAL' WHERE id = 1")
            execSQL("UPDATE tasks SET important = 1, note = 'By mail' WHERE id = 3")
        }

        val new = helper.runMigrationsAndValidate(NAME, 6, true)

        assertEquals(lists.map { it + listDefaults }, new.rows("SELECT * FROM lists ORDER BY id"))
        assertEquals(tasks.map { it + ("position" to null) + taskDefaults }, new.rows("SELECT * FROM tasks ORDER BY id"))
    }

    @Test
    fun version4KeepsEverythingAndGetsTheDefaults() {
        val (lists, tasks) = create(4) {
            execSQL("UPDATE lists SET color = 'TEAL', sortOrder = 'MANUAL' WHERE id = 1")
            execSQL("UPDATE tasks SET important = 1, note = 'By mail', position = -3 WHERE id = 1")
        }

        val new = helper.runMigrationsAndValidate(NAME, 6, true)

        assertEquals(lists.map { it + listDefaults }, new.rows("SELECT * FROM lists ORDER BY id"))
        assertEquals(tasks.map { it + taskDefaults }, new.rows("SELECT * FROM tasks ORDER BY id"))
        assertEquals(emptyList<Any>(), new.rows("SELECT * FROM subtasks"))
        assertEquals(emptyList<Any>(), new.rows("SELECT * FROM goods"))
    }

    @Test
    fun version5KeepsEverythingAndNothingWasRemindedOf() {
        val (lists, tasks) = create(5) {
            execSQL("UPDATE lists SET departments = 'DRINKS' WHERE id = 1")
            execSQL("UPDATE tasks SET tags = 'garden', important = 1, reminded = 1, shown = 1 WHERE id = 1")
        }

        val new = helper.runMigrationsAndValidate(NAME, 6, true)

        assertEquals(lists, new.rows("SELECT * FROM lists ORDER BY id"))
        assertEquals(tasks.map { it + ("remindedAt" to null) }, new.rows("SELECT * FROM tasks ORDER BY id"))
    }

    /** What versions 5 and 6 have added. */
    private val listDefaults = mapOf("kind" to "TASKS", "departments" to "")
    private val taskDefaults = mapOf("tags" to "", "department" to null, "remindedAt" to null)

    /** A database as [version] left it, with [change] on top; returns its lists and tasks. */
    private fun create(
        version: Int, change: SupportSQLiteDatabase.() -> Unit,
    ): Pair<List<Map<String, String?>>, List<Map<String, String?>>> {
        val old = helper.createDatabase(NAME, version)
        old.list(1, "Work")
        old.list(2, "Home")
        old.task(1, 1, "Report", "2026-12-21", "18:00", "FREQ=WEEKLY;INTERVAL=1;WKST=MO;BYDAY=MO", null)
        old.task(2, 1, "Trash", "2026-12-20", null, null, 1_700_000_002_000)
        old.task(3, 2, "Milk", null, null, null, null)
        old.change()
        val lists = old.rows("SELECT * FROM lists ORDER BY id")
        val tasks = old.rows("SELECT * FROM tasks ORDER BY id")
        old.close()
        return lists to tasks
    }

    private fun SupportSQLiteDatabase.list(id: Long, name: String) = insert(
        "lists",
        CONFLICT_ABORT,
        ContentValues().apply {
            put("id", id)
            put("uid", "list-$id")
            put("name", name)
            put("sortOrder", "DUE")
            put("createdAt", 1_700_000_000_000)
        },
    )

    private fun SupportSQLiteDatabase.task(
        id: Long, listId: Long, title: String, date: String?, time: String?, rrule: String?, completedAt: Long?,
    ) = insert(
        "tasks",
        CONFLICT_ABORT,
        ContentValues().apply {
            put("id", id)
            put("uid", "task-$id")
            put("listId", listId)
            put("title", title)
            put("dueDate", date)
            put("dueTime", time)
            put("rrule", rrule)
            put("remind", date != null)
            put("reminded", completedAt != null)
            put("shown", completedAt != null)
            put("createdAt", 1_700_000_000_000)
            put("modifiedAt", 1_700_000_001_000)
            put("completedAt", completedAt)
        },
    )

    private fun SupportSQLiteDatabase.rows(sql: String): List<Map<String, String?>> = query(sql).use { cursor ->
        generateSequence { if (cursor.moveToNext()) cursor.row() else null }.toList()
    }

    private fun Cursor.row() = columnNames.withIndex().associate { (index, name) -> name to getString(index) }

    private companion object {
        const val NAME = "migration-test.db"
    }
}
