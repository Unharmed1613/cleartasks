package eu.cleartasks.app.widget

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Bundle
import eu.cleartasks.app.MainActivity
import eu.cleartasks.app.quickadd.quickAddIntent
import eu.cleartasks.app.reminders.ACTION_DONE
import eu.cleartasks.app.reminders.ACTION_UNDO
import eu.cleartasks.app.reminders.EXTRA_TASK_ID
import eu.cleartasks.app.reminders.seenDue
import eu.cleartasks.app.reminders.work

/**
 * Where every tap on a row goes: all rows of a widget share one intent, and only an activity may
 * open the app. The shortcut of the app's icon comes here too. It shows nothing and passes the tap on.
 */
class WidgetTapActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        when (intent.action) {
            ACTION_DONE, ACTION_UNDO -> sendBroadcast(
                Intent(this, WidgetReceiver::class.java)
                    .setAction(intent.action)
                    .putExtras(intent)
                    .addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
            )
            ACTION_QUICK_ADD -> startActivity(quickAddIntent(this))
            else -> startActivity(
                Intent(this, MainActivity::class.java)
                    .setAction(intent.action)
                    .putExtras(intent)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            )
        }
        finish()
    }
}

/** A circle has been tapped. */
class WidgetReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(EXTRA_TASK_ID, 0)
        val due = intent.seenDue
        work(context) { app ->
            when (intent.action) {
                ACTION_DONE -> app.widgetActions.done(taskId, due)
                ACTION_UNDO -> app.widgetActions.undo(taskId)
            }
        }
    }
}
