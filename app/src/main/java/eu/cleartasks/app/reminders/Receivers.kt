package eu.cleartasks.app.reminders

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import eu.cleartasks.app.App
import eu.cleartasks.app.core.Due
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

/** An alarm has gone off. As the app runs now anyway, it cleans up too. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work(context) { app ->
        app.reminders.refresh()
        app.repository.cleanUp()
    }
}

/**
 * The alarms are gone or wrong: after a restart or an app update, when the time or the time zone
 * changed, and when exact alarms have just been allowed. The widgets are too, and in another
 * language they have other words.
 */
// Not exported, so nobody but the system can send it anything.
@SuppressLint("UnsafeProtectedBroadcastReceiver")
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work(context) { it.refresh() }
}

internal const val ACTION_DONE = "eu.cleartasks.app.DONE"
internal const val ACTION_IN_AN_HOUR = "eu.cleartasks.app.IN_AN_HOUR"
internal const val ACTION_TOMORROW = "eu.cleartasks.app.TOMORROW"
internal const val ACTION_UNDO = "eu.cleartasks.app.UNDO"

private const val EXTRA_DUE_DATE = "eu.cleartasks.app.DUE_DATE"
private const val EXTRA_DUE_TIME = "eu.cleartasks.app.DUE_TIME"

/** The due date the user saw, as ISO texts; what the task does not have is missing. */
internal fun Intent.putSeenDue(due: Due?): Intent =
    putExtra(EXTRA_DUE_DATE, due?.date?.toString()).putExtra(EXTRA_DUE_TIME, due?.time?.toString())

internal val Intent.seenDue: Due?
    get() = getStringExtra(EXTRA_DUE_DATE)?.let { date ->
        Due(LocalDate.parse(date), getStringExtra(EXTRA_DUE_TIME)?.let(LocalTime::parse))
    }

/** A button of a reminder, or of the message that follows it, has been tapped. */
class ReminderActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, 0)
        val due = intent.seenDue
        work(context) { app ->
            val actions = app.reminderActions
            when (intent.action) {
                ACTION_UNDO -> actions.undo(taskId)
                ACTION_DONE -> due?.let { actions.done(taskId, it) }
                ACTION_IN_AN_HOUR -> due?.let { actions.inAnHour(taskId, it) }
                ACTION_TOMORROW -> due?.let { actions.tomorrow(taskId, it) }
            }
        }
    }
}

/** Keeps the process alive until [work] is done. */
internal fun BroadcastReceiver.work(context: Context, work: suspend (App) -> Unit) {
    val app = context.applicationContext as App
    val pending = goAsync()
    app.scope.launch {
        try {
            work(app)
        } finally {
            pending.finish()
        }
    }
}
