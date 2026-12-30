package eu.cleartasks.app.core

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NewTaskListTest {
    private fun list(id: Long, kind: ListKind = ListKind.TASKS) =
        TaskList(id = id, uid = "uid-$id", name = "List $id", createdAt = Instant.EPOCH, kind = kind)

    private val lists = listOf(list(1), list(2), list(3, ListKind.SHOPPING))

    @Test
    fun `the default list comes before the one opened last`() {
        assertEquals(2L, listForNewTask(lists, defaultId = 2, lastId = 1)?.id)
    }

    @Test
    fun `without a default list, or once it is deleted, it is the one opened last`() {
        assertEquals(1L, listForNewTask(lists, defaultId = null, lastId = 1)?.id)
        assertEquals(2L, listForNewTask(lists, defaultId = 99, lastId = 2)?.id)
    }

    @Test
    fun `a shopping list is none for tasks`() {
        assertEquals(2L, listForNewTask(lists, defaultId = 3, lastId = 2)?.id)
        assertEquals(1L, listForNewTask(lists, defaultId = null, lastId = 3)?.id)
    }

    @Test
    fun `with both gone it is the first`() {
        assertEquals(1L, listForNewTask(lists, defaultId = 99, lastId = 99)?.id)
        assertNull(listForNewTask(emptyList(), null, null))
    }
}
