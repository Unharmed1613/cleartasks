package eu.cleartasks.app.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalTime
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class DamagedSettingsTest {
    @Test
    fun aDamagedFileGivesTheDefaultsAndTakesNewValues() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + Job())
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val file = File(context.cacheDir, "damaged-${UUID.randomUUID()}.preferences_pb")
        try {
            file.writeText("not a settings file")
            val settings = Settings(
                PreferenceDataStoreFactory.create(corruptionHandler = replaceDamagedSettings, scope = scope) { file },
            )

            assertEquals(LocalTime.of(9, 0), settings.defaultReminderTime.first())
            settings.setDefaultReminderTime(LocalTime.of(7, 30))
            assertEquals(LocalTime.of(7, 30), settings.defaultReminderTime.first())
        } finally {
            scope.cancel()
            file.delete()
        }
    }
}
