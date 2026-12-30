package eu.cleartasks.app.assistant

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.data.Settings
import java.io.File
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AssistantAccessTest {
    /** Refuses each of [failing] once per entry, as Android does before it knows the functions. */
    private class FakeStates(vararg failing: String) : FunctionStates {
        val failing = failing.toMutableList()
        val told = mutableListOf<Pair<String, Boolean>>()

        override suspend fun set(id: String, on: Boolean) {
            require(!failing.remove(id)) { "Not indexed yet" }
            told += id to on
        }
    }

    @Test
    fun tellsAndroidEveryState() = runBlocking {
        val states = FakeStates()
        assertTrue(AssistantAccess({ true }, states, listOf("a", "b")).sync())
        assertEquals(listOf("a" to true, "b" to true), states.told)
    }

    @Test
    fun oneFailureDoesNotStopTheOthers() = runBlocking {
        val states = FakeStates("a")
        assertFalse(AssistantAccess({ true }, states, listOf("a", "b")).sync())
        assertEquals(listOf("b" to true), states.told)
    }

    @Test
    fun triesAgainAndReadsTheSwitchAnew() = runBlocking {
        val states = FakeStates("a")
        val switch = mutableListOf(true, false)
        AssistantAccess({ switch.removeAt(0) }, states, listOf("a")).syncUntilDone(listOf(1.milliseconds, 1.milliseconds))
        assertEquals(listOf("a" to false), states.told)
    }

    @Test
    fun isOffByDefaultAndForgottenOnANewPhone() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val scope = CoroutineScope(Dispatchers.IO + Job())
        val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
        try {
            val settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
            assertFalse(settings.assistant.first())
            settings.setAssistant(true)
            assertTrue(settings.assistant.first())
            settings.forgetPhone()
            assertFalse(settings.assistant.first())
        } finally {
            scope.cancel()
            file.delete()
        }
    }
}
