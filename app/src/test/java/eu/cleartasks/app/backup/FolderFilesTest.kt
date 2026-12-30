package eu.cleartasks.app.backup

import java.io.IOException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderFilesTest {
    /** Ended by the system: nothing after it runs. */
    private class Killed : Error()

    /** In memory. The step number [stopAt] fails, or with [kills] is the last one there is. */
    private class FakeDocuments : Documents<Int> {
        val names = sortedMapOf<Int, String>()
        val contents = mutableMapOf<Int, String>()
        var stopAt = 0
        var kills = false
        private var steps = 0
        private var next = 0

        val files get() = names.entries.associate { (id, name) -> name to contents.getValue(id) }

        fun put(name: String, content: String) = (++next).also {
            names[it] = name
            contents[it] = content
        }

        private fun step() {
            steps++
            if (kills && stopAt in 1..steps) throw Killed()
            if (steps == stopAt) throw IOException("Step $steps")
        }

        override fun all(): Map<String, Int> {
            step()
            return names.entries.associate { (id, name) -> name to id }
        }

        override fun create(name: String): Int {
            step()
            return put(name, "")
        }

        override fun read(document: Int): ByteArray {
            step()
            return contents.getValue(document).toByteArray()
        }

        override fun write(document: Int, content: ByteArray) {
            contents[document] = "ha"
            step()
            contents[document] = content.decodeToString()
        }

        override fun rename(document: Int, name: String) {
            step()
            check(name !in names.values)
            names[document] = name
        }

        override fun remove(document: Int) {
            step()
            names -= document
        }
    }

    private val day = "cleartasks-2026-12-24-k3f9.ics"
    private val other = "cleartasks-2026-12-23-k3f9.ics"
    private val foreign = "cleartasks-2026-12-24-aaaa.part.ics"

    private fun folder() = FakeDocuments().apply {
        put(day, "old")
        put(other, "other")
        put(foreign, "of another phone")
    }

    private val replaced = mapOf(day to "new", other to "other", foreign to "of another phone")

    @Test
    fun `a file takes the place of the one of its name`() = runBlocking {
        val folder = folder()
        FolderFiles(folder).write(day, "new".toByteArray())
        assertEquals(replaced, folder.files)
    }

    /** Wherever it stops, the old content or the new is there, and the next backup leaves nothing lying about. */
    private fun stopEverywhere(kills: Boolean) {
        var stop = 1
        while (true) {
            val folder = folder()
            folder.stopAt = stop
            folder.kills = kills
            val stopped = try {
                runBlocking { FolderFiles(folder).write(day, "new".toByteArray()) }
                false
            } catch (_: IOException) {
                true
            } catch (_: Killed) {
                true
            }
            if (!stopped) break
            assertTrue("$stop: ${folder.files}", folder.files.values.any { it == "old" || it == "new" })
            assertEquals("other", folder.files[other])
            folder.stopAt = 0
            runBlocking { FolderFiles(folder).write("cleartasks-2026-12-25-k3f9.ics", "next".toByteArray()) }
            val left = folder.files - "cleartasks-2026-12-25-k3f9.ics"
            assertEquals("$stop", replaced.keys, left.keys)
            assertTrue("$stop: $left", left[day] in listOf("old", "new"))
            stop++
        }
        assertTrue("$stop", stop > 8)
    }

    @Test
    fun `a step that fails loses nothing`() = stopEverywhere(kills = false)

    @Test
    fun `an end at any step loses nothing`() = stopEverywhere(kills = true)

    @Test
    fun `where nothing can be renamed the old file stays`() {
        val folder = folder()
        val fixed = object : Documents<Int> by folder {
            override fun rename(document: Int, name: String) = throw UnsupportedOperationException()
        }
        assertThrows(IOException::class.java) { runBlocking { FolderFiles(fixed).write(day, "new".toByteArray()) } }
        assertEquals("old", folder.files[day])
        assertEquals(3, folder.files.size)
    }
}
