package eu.cleartasks.app.reminders

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import eu.cleartasks.app.App
import kotlinx.coroutines.launch

/** An alarm has gone off. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = refreshReminders(context)
}

/**
 * The alarms are gone or wrong: after a restart or an app update, when the time or the time zone
 * changed, and when exact alarms have just been allowed.
 */
// Not exported, so nobody but the system can send it anything.
@SuppressLint("UnsafeProtectedBroadcastReceiver")
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = refreshReminders(context)
}

/** Keeps the process alive until the reminders are planned. */
private fun BroadcastReceiver.refreshReminders(context: Context) {
    val app = context.applicationContext as App
    val pending = goAsync()
    app.scope.launch {
        try {
            app.reminders.refresh()
        } finally {
            pending.finish()
        }
    }
}
