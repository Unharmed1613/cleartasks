package eu.cleartasks.app

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Process
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import eu.cleartasks.app.assistant.AssistantAccess
import eu.cleartasks.app.assistant.AssistantTasks
import eu.cleartasks.app.assistant.DeletionNotice
import eu.cleartasks.app.assistant.TaskFunctionService
import eu.cleartasks.app.assistant.systemFunctionStates
import eu.cleartasks.app.backup.Backups
import eu.cleartasks.app.backup.BrowserSignIn
import eu.cleartasks.app.backup.GoogleBackup
import eu.cleartasks.app.backup.KeystoreSealer
import eu.cleartasks.app.backup.LinkStore
import eu.cleartasks.app.backup.PlayGoogleAccess
import eu.cleartasks.app.backup.Registration
import eu.cleartasks.app.backup.ServiceTransport
import eu.cleartasks.app.backup.SystemBackups
import eu.cleartasks.app.backup.SystemFolders
import eu.cleartasks.app.backup.installId
import eu.cleartasks.app.backup.linkFile
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import eu.cleartasks.app.data.replaceDamagedSettings
import eu.cleartasks.app.reminders.Notifier
import eu.cleartasks.app.reminders.ReminderActions
import eu.cleartasks.app.reminders.ReminderAlarms
import eu.cleartasks.app.reminders.Reminders
import eu.cleartasks.app.share.tasksUri
import eu.cleartasks.app.widget.SystemWidgetHost
import eu.cleartasks.app.widget.WidgetActions
import eu.cleartasks.app.widget.WidgetAlarm
import eu.cleartasks.app.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

private val Context.settingsStore by preferencesDataStore(
    "settings",
    corruptionHandler = replaceDamagedSettings,
)

class App : Application() {
    /** For work that no screen and no receiver owns. */
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val settings by lazy { Settings(settingsStore) }

    val repository: TaskRepository by lazy {
        val db = Room.databaseBuilder(this, TasksDb::class.java, "tasks.db").build()
        TaskRepository(db, settings, ::now, onChanged = ::changed)
    }

    val backups: Backups by lazy {
        val signIn = BrowserSignIn(Registration.OWN, packageName, ServiceTransport, System::currentTimeMillis)
        Backups(
            LinkStore(linkFile(this), KeystoreSealer), Registration.OWN, signIn, PlayGoogleAccess(this),
            SystemFolders(this), ServiceTransport,
            { installId(this) },
            repository::exportIcs, ::now, SystemBackups(this, notifier),
        )
    }

    private val notifier by lazy { Notifier(this) }

    val reminders: Reminders by lazy {
        Reminders(repository, settings, notifier, ReminderAlarms(this), ::now)
    }

    /** One for the whole process, because it remembers what can be undone. */
    val reminderActions: ReminderActions by lazy {
        ReminderActions(repository, settings, notifier, ::now)
    }

    val widgets: Widgets by lazy {
        Widgets(repository, settings, SystemWidgetHost(this), WidgetAlarm(this), ::now) { widgetActions.justDone }
    }

    /** One for the whole process, because it remembers what can be undone. */
    val widgetActions: WidgetActions by lazy { WidgetActions(repository, scope, refresh = { widgets.refresh() }) }

    val assistantTasks: AssistantTasks by lazy {
        AssistantTasks(repository, settings, { getString(R.string.first_list) }, ::now, DeletionNotice(this))
    }

    /** Null where Android has no functions for assistants. */
    val assistantAccess: AssistantAccess? by lazy {
        systemFunctionStates(this)?.let { states ->
            val functions = listOf(
                TaskFunctionService.FUNCTION_ID_GET_LISTS,
                TaskFunctionService.FUNCTION_ID_FIND_TASKS,
                TaskFunctionService.FUNCTION_ID_CREATE_TASK,
                TaskFunctionService.FUNCTION_ID_ADD_TO_SHOPPING_LIST,
                TaskFunctionService.FUNCTION_ID_CHECK_OFF_TASK,
                TaskFunctionService.FUNCTION_ID_DELETE_TASK,
            )
            AssistantAccess({ settings.assistant.first() }, states, functions)
        }
    }

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            val google = GoogleBackup(this@App)
            if (google.restored) {
                settings.forgetPhone()
                google.restored = false
            }
            // By itself, so that nothing waits for it; after a move to a new phone has turned the switch off.
            launch { assistantAccess?.syncUntilDone() }
            refresh()
        }
    }

    private suspend fun changed() {
        try {
            contentResolver.notifyChange(tasksUri(this), null)
            refresh()
        } finally {
            backups.changed()
        }
    }

    /** Brings everything outside of the app in line with the stored tasks and the time, and cleans up. */
    suspend fun refresh() {
        try {
            reminders.refresh()
        } finally {
            widgets.refresh()
            repository.cleanUp()
        }
    }

    // Read anew each time, so that a new time zone counts at once.
    private fun now(): ZonedDateTime = ZonedDateTime.now()
}

/**
 * While Android makes its own backup, the process runs without [App], and nothing of the app works in it.
 * An activity opened just then starts over in a new one; the backup is made another time.
 */
fun Activity.leaveBackupMode() {
    if (application is App) return
    startActivity(intent)
    finish()
    Process.killProcess(Process.myPid())
}
