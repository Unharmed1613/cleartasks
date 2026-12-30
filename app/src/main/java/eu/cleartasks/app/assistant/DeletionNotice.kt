package eu.cleartasks.app.assistant

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import eu.cleartasks.app.R
import eu.cleartasks.app.data.DeletedTask
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.reminders.work

private const val CHANNEL = "assistant"
private const val TAG = "assistant-undo"
private const val EXTRA_TASK = "eu.cleartasks.app.DELETED_TASK"

/** Android drops what an app posts beyond 50 notifications. Reminders need room too. */
private const val MAX_NOTICES = 25

/**
 * Tells the user what an assistant has deleted, with the only way to bring it back. It stays until the
 * user is done with it, and holds the task itself, as the app may be gone by then.
 */
open class DeletionNotice(private val context: Context) {
    private val manager = context.getSystemService(NotificationManager::class.java)

    /** Whether the user would see the notice. */
    open val possible: Boolean
        get() {
            createChannel()
            return manager.areNotificationsEnabled() &&
                manager.getNotificationChannel(CHANNEL).importance != NotificationManager.IMPORTANCE_NONE &&
                manager.activeNotifications.size < MAX_NOTICES
        }

    // Lint does not know that areNotificationsEnabled() covers the permission.
    @SuppressLint("MissingPermission")
    open fun show(deleted: DeletedTask) {
        createChannel()
        val id = deleted.task.id.toInt()
        val undo = PendingIntent.getBroadcast(
            context, id, undoIntent(deleted), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(context.getString(R.string.assistant_deleted, deleted.task.title))
            .addAction(Notification.Action.Builder(null, context.getString(R.string.undo), undo).build())
            // Of its own, so that Android does not put it away with others in one group.
            .setGroup("$TAG-$id")
            .build()
        manager.notify(TAG, id, notification)
    }

    fun cancel(taskId: Long) = manager.cancel(TAG, taskId.toInt())

    internal fun undoIntent(deleted: DeletedTask): Intent =
        Intent(context, UndoDeletionReceiver::class.java).putExtra(EXTRA_TASK, deleted.toText())

    /** Again each time, so that the name follows the language. */
    private fun createChannel() = manager.createNotificationChannel(
        NotificationChannel(CHANNEL, context.getString(R.string.assistant), NotificationManager.IMPORTANCE_LOW),
    )
}

/** Brings back the task that [intent] of a [notice] holds. */
internal suspend fun undoDeletion(intent: Intent, repository: TaskRepository, notice: DeletionNotice) {
    val deleted = intent.getStringExtra(EXTRA_TASK)?.let(DeletedTask::fromText) ?: return
    repository.undoDelete(deleted)
    notice.cancel(deleted.task.id)
}

class UndoDeletionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) =
        work(context) { undoDeletion(intent, it.repository, DeletionNotice(it)) }
}
