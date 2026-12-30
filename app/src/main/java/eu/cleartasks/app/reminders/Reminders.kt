package eu.cleartasks.app.reminders

import eu.cleartasks.app.core.planReminders
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZonedDateTime

/** Brings notifications and alarms in line with the stored tasks. */
class Reminders(
    private val repository: TaskRepository,
    private val settings: Settings,
    private val notifier: Notifier,
    private val alarms: AlarmSetter,
    private val clock: () -> ZonedDateTime,
) {
    // Both alarms go off at the same time; without this each of them would show the reminder.
    private val mutex = Mutex()

    /** Changes nothing that would call the repository's onChanged, which leads here. */
    suspend fun refresh(): Unit = mutex.withLock {
        val now = clock()
        repository.startCounting(now.toInstant())
        // Before the tasks: a new choice makes them count anew first and is stored after that.
        val again = settings.remindAgain.first()
        val plan = planReminders(
            repository.remindable(),
            settings.defaultReminderTime.first(),
            now,
            again,
        )
        // First, so that a failure further down does not leave the app without an alarm.
        alarms.set(plan.nextAt)
        if (plan.showNow.isNotEmpty()) {
            val listNames = repository.lists.first().associate { it.id to it.name }
            plan.showNow.forEach { notifier.show(it, listNames[it.listId].orEmpty()) }
            notifier.showSummary()
            repository.markReminded(plan.showNow, now.toInstant())
        }
        // Not remindable(): that leaves out most tasks whose reminder is showing.
        notifier.cancelExcept(repository.openWithDue.first(), justShown = plan.showNow.isNotEmpty())
    }
}
