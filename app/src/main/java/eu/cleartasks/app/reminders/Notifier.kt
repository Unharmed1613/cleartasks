package eu.cleartasks.app.reminders

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import eu.cleartasks.app.ACTION_OPEN_SETTINGS
import eu.cleartasks.app.MainActivity
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.ui.deviceDuePatterns
import eu.cleartasks.app.ui.relativeDueText
import java.time.LocalDate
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

/** The message after a button of a reminder; apart from the reminders, which it is none of. */
private const val UNDO_TAG = "reminder-undo"
private const val UNDO_GROUP = "reminder-undo"
private const val UNDO_MILLIS = 10_000L

/** What the user is told about backups; quieter than a reminder. */
private const val BACKUP_CHANNEL = "backup"
private const val BACKUP_TAG = "backup"

open class Notifier(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** [silent] for a reminder that has sounded before. */
    // Lint does not know that areNotificationsEnabled() covers the permission.
    @SuppressLint("MissingPermission")
    open fun show(task: Task, listName: String, silent: Boolean = false) {
        val due = task.due ?: return
        if (!manager.areNotificationsEnabled()) return

        createChannel()
        val notification = reminder()
            .setContentTitle(task.title)
            .setContentText(context.getString(R.string.reminder_text, listName, format(due)))
            .setContentIntent(open(task.id.toInt()) { putExtra(EXTRA_TASK_ID, task.id) })
            .setAutoCancel(true)
            .addAction(button(R.string.checked_off, ACTION_DONE, task.id, due))
            .addAction(button(R.string.in_an_hour, ACTION_IN_AN_HOUR, task.id, due))
            .addAction(button(R.string.tomorrow, ACTION_TOMORROW, task.id, due))
            .apply {
                extras.putString(EXTRA_DUE, due.toString())
                if (silent) mute()
            }
            .build()
        manager.notify(TAG, task.id.toInt(), notification)
    }

    /** Says for ten seconds, without a sound, what a button of the reminder has done. */
    @SuppressLint("MissingPermission")
    open fun showUndo(taskId: Long, title: String, text: String) {
        if (!manager.areNotificationsEnabled()) return
        createChannel()
        val notification = Notification.Builder(context, REMINDER_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .addAction(button(R.string.undo, ACTION_UNDO, taskId))
            .setGroup(UNDO_GROUP)
            .mute()
            .setTimeoutAfter(UNDO_MILLIS)
            .build()
        manager.notify(UNDO_TAG, taskId.toInt(), notification)
    }

    /** Says that backups have not worked for days; false when notifications are off. */
    @SuppressLint("MissingPermission")
    fun showBackupLate(): Boolean {
        if (!manager.areNotificationsEnabled()) return false
        manager.createNotificationChannel(
            NotificationChannel(
                BACKUP_CHANNEL, context.getString(R.string.backup), NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
        val notification = Notification.Builder(context, BACKUP_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.backup_late_title))
            .setContentText(context.getString(R.string.backup_late_text))
            .setContentIntent(open(0) { setAction(ACTION_OPEN_SETTINGS) })
            .setAutoCancel(true)
            .build()
        manager.notify(BACKUP_TAG, 0, notification)
        return true
    }

    fun cancelBackupLate() = manager.cancel(BACKUP_TAG, 0)

    fun cancelReminder(taskId: Long) = manager.cancel(TAG, taskId.toInt())

    fun cancelUndo(taskId: Long) = manager.cancel(UNDO_TAG, taskId.toInt())

    /** [next] is the new due date of a recurring task. */
    fun checkedOffText(next: Due?, today: LocalDate): String =
        next?.let { context.getString(R.string.next_time, relativeDueText(context, it, today)) }
            ?: context.getString(R.string.checked_off)

    fun snoozedText(until: Due, today: LocalDate): String =
        context.getString(R.string.next_reminder, relativeDueText(context, until, today))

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

    /** Again each time, so that the name follows the language. */
    private fun createChannel() = manager.createNotificationChannel(
        NotificationChannel(
            REMINDER_CHANNEL,
            context.getString(R.string.reminders_channel),
            NotificationManager.IMPORTANCE_HIGH,
        ),
    )

    /** Android has no switch for this: a member whose group leaves the sound to its summary has none. */
    private fun Notification.Builder.mute() = setGroupAlertBehavior(Notification.GROUP_ALERT_SUMMARY)

    /** The action and the task together make each intent one of its own. */
    private fun button(label: Int, action: String, taskId: Long, due: Due? = null): Notification.Action {
        val intent = Intent(context, ReminderActionReceiver::class.java)
            .setAction(action)
            .putExtra(EXTRA_TASK_ID, taskId)
            .putSeenDue(due)
        val pending = PendingIntent.getBroadcast(
            context,
            taskId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Action.Builder(null, context.getString(label), pending).build()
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
