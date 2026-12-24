package eu.cleartasks.app.widget

import android.os.SystemClock
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.UndoToken
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Ten seconds after the tap Android freezes the process, and the row would stay for good. */
private const val UNDO_MILLIS = 9_000L
private const val DOUBLE_TAP_MILLIS = 600L

/** What the circles of a widget do. [refresh] draws the widgets, which ask for [justDone]. */
class WidgetActions(
    private val repository: TaskRepository,
    private val scope: CoroutineScope,
    private val refresh: suspend () -> Unit,
    /** Milliseconds that only ever go forward. */
    private val elapsed: () -> Long = SystemClock::elapsedRealtime,
) {
    /** A check-off that can be undone; [token] is null while it is being stored. */
    private class Step(val before: Task, val token: UndoToken?, val at: Long)

    /** The last step of each task. In memory only: without the app there is nothing to undo. */
    @Volatile
    private var steps = emptyMap<Long, Step>()

    private val tappedAt = mutableMapOf<Long, Long>()

    // One after the other, so that a second tap finds what the first has done.
    private val mutex = Mutex()

    /** The tasks done in the last seconds, as they were before. */
    val justDone: List<Task> get() = steps.values.filter { elapsed() - it.at < UNDO_MILLIS }.map { it.before }

    /** Null in [seenDue] for a task that the widget showed without a due date. */
    suspend fun done(taskId: Long, seenDue: Due?) = act(taskId) {
        val task = repository.task(taskId)?.takeIf { it.completedAt == null && it.due == seenDue } ?: return@act
        val earlier = steps[taskId]
        // Before it is stored: that draws the widgets, and the row is to stay.
        val at = elapsed()
        steps = steps + (taskId to Step(task, null, at))
        val token = repository.checkOff(taskId, seenDue)
        if (token == null) {
            steps = if (earlier == null) steps - taskId else steps + (taskId to earlier)
            return@act
        }
        val step = Step(task, token, at)
        steps = steps + (taskId to step)
        scope.launch {
            delay(UNDO_MILLIS)
            mutex.withLock { if (steps[taskId] === step) steps = steps - taskId }
            refresh()
        }
    }

    suspend fun undo(taskId: Long) = act(taskId) {
        val token = steps[taskId]?.token ?: return@act
        steps = steps - taskId
        repository.undo(token)
    }

    /** The row changes under the finger, so the second tap of two means the same as the first. */
    private suspend fun act(taskId: Long, step: suspend () -> Unit) {
        mutex.withLock {
            val tap = elapsed()
            val previous = tappedAt.put(taskId, tap)
            if (previous == null || tap - previous >= DOUBLE_TAP_MILLIS) step()
        }
        refresh()
    }
}
