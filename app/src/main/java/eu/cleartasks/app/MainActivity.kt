package eu.cleartasks.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import eu.cleartasks.app.core.WidgetChoice
import eu.cleartasks.app.reminders.ACTION_OPEN_TODAY
import eu.cleartasks.app.reminders.EXTRA_TASK_ID
import eu.cleartasks.app.share.taskIdOf
import eu.cleartasks.app.ui.AppNavigation
import eu.cleartasks.app.ui.OutsideRequest
import eu.cleartasks.app.ui.theme.ClearTasksTheme
import eu.cleartasks.app.widget.ACTION_OPEN_TAB
import eu.cleartasks.app.widget.choice
import kotlinx.coroutines.launch

/** The action of the intent that starts [MainActivity] on the data page. */
const val ACTION_OPEN_DATA = "eu.cleartasks.app.OPEN_DATA"

class MainActivity : ComponentActivity() {
    /** What a reminder or a widget asked for, until it has been done. */
    private var request by mutableStateOf<OutsideRequest?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        leaveBackupMode()
        enableEdgeToEdge()
        // Recreated, after a rotation for one, the intent has been dealt with already.
        if (savedInstanceState == null) takeRequest(intent)
        setContent {
            ClearTasksTheme {
                AppNavigation(request, onRequestHandled = { request = null })
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        takeRequest(intent)
    }

    private fun takeRequest(intent: Intent) {
        // Reopened from the list of recent apps, the old intent comes again.
        if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return
        when {
            intent.action == ACTION_OPEN_TODAY -> request = OutsideRequest.OpenTab(WidgetChoice.Today)
            intent.action == ACTION_OPEN_DATA -> request = OutsideRequest.OpenData
            intent.action == ACTION_OPEN_TAB -> request = OutsideRequest.OpenTab(intent.choice)
            intent.action == Intent.ACTION_VIEW ->
                request = intent.data?.let(::taskIdOf)?.let { OutsideRequest.OpenTask(it) }
            intent.hasExtra(EXTRA_TASK_ID) ->
                request = OutsideRequest.OpenTask(intent.getLongExtra(EXTRA_TASK_ID, 0))
        }
    }

    // The process may live on for days, so its start alone is not every start of the app.
    override fun onStart() {
        super.onStart()
        val app = application as App
        app.scope.launch {
            app.refresh()
            app.backups.started()
        }
    }
}
