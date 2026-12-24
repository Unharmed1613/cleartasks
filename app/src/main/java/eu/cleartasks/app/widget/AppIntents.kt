package eu.cleartasks.app.widget

import android.content.Context
import android.content.Intent
import eu.cleartasks.app.MainActivity
import eu.cleartasks.app.core.WidgetChoice

/** Starts [MainActivity] from a widget. */
internal const val ACTION_OPEN_TAB = "eu.cleartasks.app.OPEN_TAB"

/** The shortcut of the app's icon; it is spelled out in shortcuts.xml. */
internal const val ACTION_QUICK_ADD = "eu.cleartasks.app.QUICK_ADD"

/** Missing for Today. */
private const val EXTRA_LIST_ID = "eu.cleartasks.app.LIST_ID"

internal fun Intent.putChoice(choice: WidgetChoice): Intent =
    if (choice is WidgetChoice.OfList) putExtra(EXTRA_LIST_ID, choice.listId) else this

internal val Intent.choice: WidgetChoice
    get() =
        if (hasExtra(EXTRA_LIST_ID)) WidgetChoice.OfList(getLongExtra(EXTRA_LIST_ID, 0)) else WidgetChoice.Today

internal fun openTabIntent(context: Context, choice: WidgetChoice): Intent =
    Intent(context, MainActivity::class.java)
        .setAction(ACTION_OPEN_TAB)
        .putChoice(choice)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
