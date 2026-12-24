package eu.cleartasks.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import eu.cleartasks.app.core.WidgetContent
import eu.cleartasks.app.reminders.AlarmSetter
import eu.cleartasks.app.reminders.work
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** The widget with the open tasks of a list or of today. What it shows comes from [Widgets]. */
class TaskWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) =
        work(context) { it.widgets.refresh() }

    override fun onDeleted(context: Context, ids: IntArray) = work(context) { app ->
        app.settings.removeWidgets(ids)
        app.widgets.refresh()
    }
}

/** Something has become overdue, or a new day has begun. As the app runs now anyway, it cleans up too. */
class WidgetAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work(context) { app ->
        app.widgets.refresh()
        app.repository.cleanUp()
    }
}

class SystemWidgetHost(private val context: Context) : WidgetHost {
    /** Null on devices that have no widgets. */
    private val manager: AppWidgetManager? = context.getSystemService(AppWidgetManager::class.java)

    override fun widgetIds(): Set<Int> =
        manager?.getAppWidgetIds(ComponentName(context, TaskWidget::class.java))?.toSet().orEmpty()

    override fun show(widgetId: Int, content: WidgetContent?, today: LocalDate) {
        manager?.updateAppWidget(widgetId, widgetViews(context, widgetId, content, today))
    }
}

/**
 * Up to ten minutes late, because exact alarms are for reminders. It does not wake the device:
 * nobody sees the widget before that wakes up, and then the alarm comes at once.
 */
class WidgetAlarm(private val context: Context) : AlarmSetter {
    private val manager = context.getSystemService(AlarmManager::class.java)

    override fun set(at: Instant?) {
        val change = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, WidgetAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (at == null) manager.cancel(change)
        else manager.setWindow(AlarmManager.RTC, at.toEpochMilli(), WINDOW.toMillis(), change)
    }

    private companion object {
        val WINDOW: Duration = Duration.ofMinutes(10)
    }
}
