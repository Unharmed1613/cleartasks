package eu.cleartasks.app

import android.app.Application
import android.content.Context
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.Room
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import java.time.ZonedDateTime

private val Context.settingsStore by preferencesDataStore("settings")

class App : Application() {
    val settings by lazy { Settings(settingsStore) }

    val repository by lazy {
        val db = Room.databaseBuilder(this, TasksDb::class.java, "tasks.db").build()
        // The reminders will be planned anew here once they exist.
        TaskRepository(db, settings, clock = { ZonedDateTime.now() }, onChanged = {})
    }
}
