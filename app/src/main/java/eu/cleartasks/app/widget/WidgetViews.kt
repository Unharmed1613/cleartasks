package eu.cleartasks.app.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.text.SpannableString
import android.text.style.StrikethroughSpan
import android.view.View
import android.widget.RemoteViews
import androidx.core.widget.RemoteViewsCompat
import eu.cleartasks.app.R
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.WidgetChoice
import eu.cleartasks.app.core.WidgetContent
import eu.cleartasks.app.core.WidgetRow
import eu.cleartasks.app.core.subtaskCount
import eu.cleartasks.app.quickadd.quickAddIntent
import eu.cleartasks.app.reminders.ACTION_DONE
import eu.cleartasks.app.reminders.ACTION_UNDO
import eu.cleartasks.app.reminders.EXTRA_TASK_ID
import eu.cleartasks.app.reminders.putSeenDue
import eu.cleartasks.app.ui.relativeDueText
import java.time.LocalDate

/** Longer titles are cut by the two lines anyway; all rows together have to fit in one message. */
private const val MAX_TITLE = 200

/** The row after the last task; no task has this id. */
private const val MORE_ID = 0L

/**
 * The whole widget; without [content] it asks for a list. Every text is set here: the home screen
 * would show those of the layout in the language of the device, not of the app. Colours come from
 * the layout, so that light and dark follow the home screen.
 */
internal fun widgetViews(context: Context, widgetId: Int, content: WidgetContent?, today: LocalDate): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget)
    val message = when {
        content == null -> R.string.choose_list
        content.rows.isNotEmpty() -> null
        content.list == null -> R.string.empty_today
        else -> R.string.widget_empty
    }
    views.show(R.id.widget_message, message != null)
    views.show(R.id.widget_list, message == null)
    if (message != null) views.setTextViewText(R.id.widget_message, context.getString(message))
    views.show(R.id.widget_header, content != null)
    if (content == null) {
        views.setOnClickPendingIntent(R.id.widget_message, chooseListIntent(context, widgetId))
        return views
    }

    views.setTextViewText(R.id.widget_title, content.list?.name ?: context.getString(R.string.today))
    views.dot(R.id.widget_dot, content.list?.color)
    views.setContentDescription(R.id.widget_add, context.getString(R.string.add_task))
    val choice = content.list?.let { WidgetChoice.OfList(it.id) } ?: WidgetChoice.Today
    val open = appIntent(context, widgetId, openTabIntent(context, choice))
    views.setOnClickPendingIntent(R.id.widget_heading, open)
    views.setOnClickPendingIntent(R.id.widget_message, open)
    views.setOnClickPendingIntent(R.id.widget_add, appIntent(context, widgetId, quickAddIntent(context, choice)))
    if (message != null) return views

    val items = RemoteViewsCompat.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(2)
    content.rows.forEach { row ->
        // A recurring task can be there twice: just done, and open at its next date.
        items.addItem(if (row.justDone) -row.task.id else row.task.id, rowViews(context, row, today))
    }
    if (content.more) {
        val more = RemoteViews(context.packageName, R.layout.widget_more)
        more.setTextViewText(R.id.row_more, context.getString(R.string.widget_more))
        more.setOnClickFillInIntent(R.id.row_more, Intent(ACTION_OPEN_TAB).putChoice(choice))
        items.addItem(MORE_ID, more)
    }
    views.setPendingIntentTemplate(R.id.widget_list, tapIntent(context, widgetId))
    RemoteViewsCompat.setRemoteAdapter(context, views, widgetId, R.id.widget_list, items.build())
    return views
}

internal fun rowViews(context: Context, row: WidgetRow, today: LocalDate): RemoteViews {
    val views = RemoteViews(context.packageName, R.layout.widget_row)
    val title = row.task.title.take(MAX_TITLE)
    if (row.justDone) {
        val struck = SpannableString(title).apply { setSpan(StrikethroughSpan(), 0, length, 0) }
        views.setTextViewText(R.id.row_title, struck)
        views.setImageViewResource(R.id.row_circle, R.drawable.widget_circle_done)
        views.setContentDescription(R.id.row_circle, context.getString(R.string.widget_undo, title))
        views.setTextViewText(R.id.row_due, context.getString(R.string.widget_done))
        views.setContentDescription(R.id.row_due, context.getString(R.string.widget_done))
        views.show(R.id.row_due, true)
        listOf(R.id.row_overdue, R.id.row_list_line, R.id.row_star).forEach { views.show(it, false) }
        val undo = Intent(ACTION_UNDO).putExtra(EXTRA_TASK_ID, row.task.id)
        listOf(R.id.row_circle, R.id.row_text).forEach { views.setOnClickFillInIntent(it, undo) }
        return views
    }
    views.setTextViewText(R.id.row_title, title)
    views.setImageViewResource(R.id.row_circle, R.drawable.widget_circle)
    views.setContentDescription(R.id.row_circle, context.getString(R.string.widget_check_off, title))

    val done = Intent(ACTION_DONE).putExtra(EXTRA_TASK_ID, row.task.id).putSeenDue(row.task.due)
    views.setOnClickFillInIntent(R.id.row_circle, done)
    views.setOnClickFillInIntent(R.id.row_text, Intent().putExtra(EXTRA_TASK_ID, row.task.id))

    // Two views for the two colours, one of which shows.
    views.show(R.id.row_overdue, row.overdue)
    val count = row.task.subtaskCount
    views.show(R.id.row_due, !row.overdue && (row.task.due != null || count != null))
    val written = listOfNotNull(
        context.getString(R.string.overdue).takeIf { row.overdue },
        row.task.due?.let { relativeDueText(context, it, today) },
    )
    val repeats = row.task.recurrence != null
    val id = if (row.overdue) R.id.row_overdue else R.id.row_due
    val shown = written + listOfNotNull("↻".takeIf { repeats }, count?.let { "${it.done}/${it.all}" })
    val spoken = listOfNotNull(
        written.joinToString(" · ").ifEmpty { null },
        context.getString(R.string.repeats).takeIf { repeats },
        count?.let { context.getString(R.string.subtasks_done, it.done, it.all) },
    )
    views.setTextViewText(id, shown.joinToString(" · "))
    views.setContentDescription(id, spoken.joinToString(", "))
    views.show(R.id.row_list_line, row.listName != null)
    views.setTextViewText(R.id.row_list, row.listName)
    views.dot(R.id.row_dot, row.listColor)
    views.show(R.id.row_star, row.task.important)
    views.setContentDescription(R.id.row_star, context.getString(R.string.important))
    return views
}

/** The action and the widget together make each intent one of its own. */
private fun appIntent(context: Context, widgetId: Int, intent: Intent): PendingIntent = PendingIntent.getActivity(
    context, widgetId, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)

/** The one intent of all rows. Mutable, because each row adds what it is about. */
private fun tapIntent(context: Context, widgetId: Int): PendingIntent {
    val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
    val intent = Intent(context, WidgetTapActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
    return PendingIntent.getActivity(context, widgetId, intent, PendingIntent.FLAG_UPDATE_CURRENT or mutable)
}

private fun RemoteViews.show(id: Int, shown: Boolean) =
    setViewVisibility(id, if (shown) View.VISIBLE else View.GONE)

private fun RemoteViews.dot(id: Int, color: ListColor?) {
    show(id, color != null)
    if (color != null) setInt(id, "setImageLevel", color.ordinal)
}
