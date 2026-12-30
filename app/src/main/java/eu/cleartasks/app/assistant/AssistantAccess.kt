package eu.cleartasks.app.assistant

import android.content.Context
import android.os.Build
import androidx.appfunctions.AppFunctionManager
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Where Android keeps which functions are on. */
interface FunctionStates {
    /** Throws while Android does not know the function yet, as shortly after an installation. */
    suspend fun set(id: String, on: Boolean)
}

/** Null where Android has no app functions: before Android 16, and in a work profile. */
fun systemFunctionStates(context: Context): FunctionStates? {
    if (Build.VERSION.SDK_INT < 36) return null
    val manager = AppFunctionManager.getInstance(context) ?: return null
    return object : FunctionStates {
        override suspend fun set(id: String, on: Boolean) = manager.setAppFunctionEnabled(
            id, if (on) AppFunctionManager.APP_FUNCTION_STATE_ENABLED else AppFunctionManager.APP_FUNCTION_STATE_DISABLED,
        )
    }
}

/** Tells Android whether the functions [ids] are [on]. */
class AssistantAccess(
    private val on: suspend () -> Boolean,
    private val states: FunctionStates,
    private val ids: List<String>,
) {
    // One after the other, so that the last word is the newest state of the switch.
    private val mutex = Mutex()

    /** False if Android has not taken every state. */
    suspend fun sync(): Boolean = mutex.withLock {
        val on = on()
        ids.map { id ->
            try {
                states.set(id, on)
                true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }.all { it }
    }

    /** Tries again after each of [pauses]. What is left then waits for the next start of the app. */
    suspend fun syncUntilDone(pauses: List<Duration> = listOf(5.seconds, 30.seconds)) {
        if (sync()) return
        for (pause in pauses) {
            delay(pause)
            if (sync()) return
        }
    }
}
