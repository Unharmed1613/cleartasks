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

internal const val REMINDER_CHANNEL = "reminders"

/** Sets the reminders apart from notifications Android adds itself, such as the group summary. */
private const val TAG = "reminder"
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
        val open = PendingIntent.getActivity(
            context,
            task.id.toInt(),
            Intent(context, MainActivity::class.java)
                .putExtra(EXTRA_TASK_ID, task.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(context, REMINDER_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(task.title)
            .setContentText(context.getString(R.string.reminder_text, listName, format(due)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .apply { extras.putString(EXTRA_DUE, due.toString()) }
            .build()
        manager.notify(TAG, task.id.toInt(), notification)
    }

    /** Removes the reminders that no longer fit one of [openTasks]. */
    fun cancelExcept(openTasks: List<Task>) {
        val fitting = openTasks.filter { it.remind }.associate { it.id.toInt() to it.due.toString() }
        manager.activeNotifications
            .filter { it.tag == TAG && it.notification.extras.getString(EXTRA_DUE) != fitting[it.id] }
            .forEach { manager.cancel(TAG, it.id) }
    }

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
