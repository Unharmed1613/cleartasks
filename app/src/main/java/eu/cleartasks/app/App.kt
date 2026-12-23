package eu.cleartasks.app

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import eu.cleartasks.app.data.replaceDamagedSettings
import eu.cleartasks.app.reminders.Notifier
import eu.cleartasks.app.reminders.ReminderActions
import eu.cleartasks.app.reminders.ReminderAlarms
import eu.cleartasks.app.reminders.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
        TaskRepository(db, settings, ::now, onChanged = { reminders.refresh() })
    }

    private val notifier by lazy { Notifier(this) }

    val reminders: Reminders by lazy {
        Reminders(repository, settings, notifier, ReminderAlarms(this), ::now)
    }

    /** One for the whole process, because it remembers what can be undone. */
    val reminderActions: ReminderActions by lazy {
        ReminderActions(repository, settings, notifier, ::now)
    }

    override fun onCreate() {
        super.onCreate()
        scope.launch { reminders.refresh() }
    }

    // Read anew each time, so that a new time zone counts at once.
    private fun now(): ZonedDateTime = ZonedDateTime.now()
}
