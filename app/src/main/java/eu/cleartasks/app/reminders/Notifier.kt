package eu.cleartasks.app.reminders

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import eu.cleartasks.app.MainActivity
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.ui.deviceDuePatterns
import java.time.format.DateTimeFormatter

/** The id of the task to open, as an extra of the intent that starts [MainActivity]. */
const val EXTRA_TASK_ID = "eu.cleartasks.app.TASK_ID"

/** The action of the intent that starts [MainActivity] on the Today tab. */
const val ACTION_OPEN_TODAY = "eu.cleartasks.app.OPEN_TODAY"

internal const val REMINDER_CHANNEL = "reminders"

/** Sets the reminders apart from notifications Android adds itself, such as the group summary. */
private const val TAG = "reminder"
private const val SUMMARY_TAG = "reminder-summary"
private const val GROUP = "reminders"
private const val EXTRA_DUE = "eu.cleartasks.app.DUE"

open class Notifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    // Lint does not know that areNotificationsEnabled() covers the permission.
    @SuppressLint("MissingPermission")
    open fun show(task: Task, listName: String) {
        val due = task.due ?: return
        if (!manager.areNotificationsEnabled()) return

        // Again each time, so that the name follows the language.
        manager.createNotificationChannel(
            NotificationChannel(
                REMINDER_CHANNEL,
                context.getString(R.string.reminders_channel),
                NotificationManager.IMPORTANCE_HIGH,
            ),
        )
        val notification = reminder()
            .setContentTitle(task.title)
            .setContentText(context.getString(R.string.reminder_text, listName, format(due)))
            .setContentIntent(open(task.id.toInt()) { putExtra(EXTRA_TASK_ID, task.id) })
            .setAutoCancel(true)
            .apply { extras.putString(EXTRA_DUE, due.toString()) }
            .build()
        manager.notify(TAG, task.id.toInt(), notification)
    }

    /**
     * What Android shows for the collapsed group of reminders; to be posted after them. A tap on a
     * summary Android makes itself would open the app without a task and dismiss every reminder.
     */
    open fun showSummary() {
        if (!manager.areNotificationsEnabled()) return
        val notification = reminder()
            .setContentTitle(context.getString(R.string.reminders_channel))
            .setContentText(context.getString(R.string.reminders_summary))
            // Request code 0, which no task has; the action keeps it apart from a task's intent.
            .setContentIntent(open(0) { setAction(ACTION_OPEN_TODAY) })
            .setGroupSummary(true)
            .setGroupAlertBehavior(Notification.GROUP_ALERT_CHILDREN)
            .build()
        manager.notify(SUMMARY_TAG, 0, notification)
    }

    /**
     * Removes the reminders that no longer fit one of [openTasks], which a snoozed one does not,
     * and the summary once none is left. [justShown] says that reminders have been posted just now.
     */
    fun cancelExcept(openTasks: List<Task>, justShown: Boolean) {
        val due = openTasks.filter { it.remind && it.snoozedUntil == null }.associate { it.id.toInt() to it.due.toString() }
        val active = manager.activeNotifications
        val (fitting, stale) = active.filter { it.tag == TAG }
            .partition { it.notification.extras.getString(EXTRA_DUE) == due[it.id] }
        stale.forEach { manager.cancel(TAG, it.id) }
        // Cancelling a summary cancels its group, and what was posted just now may not be listed
        // yet. A listed summary was posted after its reminders, so those are listed too.
        if (!justShown && fitting.isEmpty() && active.any { it.tag == SUMMARY_TAG }) {
            manager.cancel(SUMMARY_TAG, 0)
        }
    }

    private fun reminder() = Notification.Builder(context, REMINDER_CHANNEL)
        .setSmallIcon(R.drawable.ic_notification)
        .setCategory(Notification.CATEGORY_REMINDER)
        .setGroup(GROUP)

    private fun open(requestCode: Int, what: Intent.() -> Unit): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply(what),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Date and time the way the device writes them. */
    private fun format(due: Due): String {
        val locale = context.resources.configuration.locales[0]
        val patterns = deviceDuePatterns(context, locale)
        fun formatter(pattern: String) = DateTimeFormatter.ofPattern(pattern, locale)

        val date = formatter(patterns.withoutYear).format(due.date)
        val time = due.time ?: return date
        return "$date, ${formatter(patterns.time).format(time)}"
    }
}
