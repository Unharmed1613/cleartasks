package eu.cleartasks.app.reminders

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.UndoToken
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZonedDateTime

/**
 * What the buttons of a reminder do. Each takes the due date the reminder was about; if the task
 * is done, gone, snoozed or due at another time by now, only the reminder disappears.
 */
class ReminderActions(
    private val repository: TaskRepository,
    private val settings: Settings,
    private val notifier: Notifier,
    private val clock: () -> ZonedDateTime,
) {
    /** The last step of each task. In memory only: without the app there is nothing to undo. */
    private val tokens = mutableMapOf<Long, UndoToken>()

    // One after the other, so that a second tap finds what the first has done.
    private val mutex = Mutex()

    suspend fun done(taskId: Long, seenDue: Due) = act(taskId) {
        repository.checkOff(taskId, seenDue)?.let { token ->
            val next = token.after.due.takeIf { token.after.completedAt == null }
            token to notifier.checkedOffText(next, clock().toLocalDate())
        }
    }

    suspend fun inAnHour(taskId: Long, seenDue: Due) = snooze(taskId, seenDue) { it.plusHours(1) }

    suspend fun tomorrow(taskId: Long, seenDue: Due) {
        val time = settings.defaultReminderTime.first()
        snooze(taskId, seenDue) { it.toLocalDate().plusDays(1).atTime(time).atZone(it.zone) }
    }

    /** Takes the last step back and shows the reminder again, without a sound. */
    suspend fun undo(taskId: Long): Unit = mutex.withLock {
        notifier.cancelUndo(taskId)
        val token = tokens.remove(taskId) ?: return
        repository.undo(token)
        val task = repository.task(taskId) ?: return
        if (task.completedAt != null || !task.remind || task.due != token.before.due) return
        val list = repository.lists.first().firstOrNull { it.id == task.listId } ?: return
        notifier.show(task, list.name, silent = true)
        notifier.showSummary()
    }

    private suspend fun snooze(taskId: Long, seenDue: Due, until: (ZonedDateTime) -> ZonedDateTime) =
        act(taskId) {
            val now = clock()
            val moment = until(now)
            repository.snooze(taskId, seenDue, moment.toInstant())?.let { token ->
                token to notifier.snoozedText(Due(moment.toLocalDate(), moment.toLocalTime()), now.toLocalDate())
            }
        }

    /** [step] returns how to undo it and what to say about it, or null if it changed nothing. */
    private suspend fun act(taskId: Long, step: suspend () -> Pair<UndoToken, String>?): Unit = mutex.withLock {
        // First, so that the planning that follows a change sees whether any reminder is left.
        notifier.cancelReminder(taskId)
        // Snoozed already: the tap was a second one on a reminder that was about to go. Acting on
        // it would leave the first step without a way back.
        val snoozedUntil = repository.task(taskId)?.snoozedUntil
        if (snoozedUntil != null && snoozedUntil > clock().toInstant()) return
        val (token, text) = step() ?: return
        tokens[taskId] = token
        notifier.showUndo(taskId, token.before.title, text)
    }
}
