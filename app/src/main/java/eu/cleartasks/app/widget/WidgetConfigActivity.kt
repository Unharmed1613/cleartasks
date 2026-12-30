package eu.cleartasks.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import eu.cleartasks.app.App
import eu.cleartasks.app.R
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.WidgetChoice
import eu.cleartasks.app.leaveBackupMode
import eu.cleartasks.app.ui.ColorDot
import eu.cleartasks.app.ui.settings.Subscreen
import eu.cleartasks.app.ui.theme.ClearTasksTheme
import eu.cleartasks.app.ui.theme.clearColors
import kotlinx.coroutines.launch

/** Where the home screen sends people when they place a widget or want another list in it. */
class WidgetConfigActivity : ComponentActivity() {
    private val app get() = application as App

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        leaveBackupMode()
        // Until something is chosen; the home screen then does not place the widget.
        setResult(RESULT_CANCELED)
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (!isOurs(widgetId)) {
            finish()
            return
        }
        // The widget may be placed before the app has ever been opened.
        app.scope.launch { app.repository.ensureFirstList(getString(R.string.first_list)) }
        val choice = app.settings.widgetChoice(widgetId)
        enableEdgeToEdge()
        setContent {
            ClearTasksTheme {
                val lists by app.repository.lists.collectAsStateWithLifecycle(emptyList())
                val current by choice.collectAsStateWithLifecycle(null)
                WidgetConfigScreen(lists, current, onChoose = { choose(widgetId, it) }, onBack = ::finish)
            }
        }
    }

    /** Any app can start this activity, with any number. */
    private fun isOurs(widgetId: Int): Boolean =
        getSystemService(AppWidgetManager::class.java)?.getAppWidgetInfo(widgetId)?.provider ==
            ComponentName(this, TaskWidget::class.java)

    private fun choose(widgetId: Int, choice: WidgetChoice) {
        lifecycleScope.launch {
            app.settings.setWidgetChoice(widgetId, choice)
            app.widgets.refresh()
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId))
            finish()
        }
    }
}

@Composable
internal fun WidgetConfigScreen(
    lists: List<TaskList>,
    current: WidgetChoice?,
    onChoose: (WidgetChoice) -> Unit,
    onBack: () -> Unit,
) = Subscreen(R.string.choose_list, onBack) { padding ->
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(padding).padding(vertical = 8.dp).selectableGroup(),
    ) {
        Choice(stringResource(R.string.tab_today), null, current == WidgetChoice.Today) { onChoose(WidgetChoice.Today) }
        lists.forEach { list ->
            val choice = WidgetChoice.OfList(list.id)
            Choice(list.name, list.color, current == choice) { onChoose(choice) }
        }
    }
}

@Composable
private fun Choice(name: String, color: ListColor?, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        if (color != null) ColorDot(color)
        Text(name, style = MaterialTheme.typography.bodyLarge, color = clearColors.heading)
    }
}

/** For a widget without a list. */
internal fun chooseListIntent(context: Context, widgetId: Int): PendingIntent = PendingIntent.getActivity(
    context,
    // Tells the intents of two widgets apart, which extras alone do not.
    widgetId,
    Intent(context, WidgetConfigActivity::class.java)
        .setAction(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        // Not the choice for another widget that was left open.
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
)
