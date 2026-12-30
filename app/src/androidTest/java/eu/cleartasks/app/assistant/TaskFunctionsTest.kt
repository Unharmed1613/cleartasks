package eu.cleartasks.app.assistant

import android.Manifest
import android.app.NotificationManager
import android.os.Build
import androidx.appfunctions.AppFunctionData
import androidx.appfunctions.AppFunctionDisabledException
import androidx.appfunctions.AppFunctionManager
import androidx.appfunctions.AppFunctionSearchSpec
import androidx.appfunctions.ExecuteAppFunctionRequest
import androidx.appfunctions.ExecuteAppFunctionResponse
import androidx.appfunctions.metadata.AppFunctionObjectTypeMetadata
import androidx.appfunctions.metadata.AppFunctionReferenceTypeMetadata
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.App
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.ListKind
import java.time.LocalDate
import java.util.UUID
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The functions as Android runs them, in the installed app with its own data. */
@RunWith(AndroidJUnit4::class)
@SdkSuppress(minSdkVersion = 36)
class TaskFunctionsTest {
    private val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as App
    private val manager = AppFunctionManager.getInstance(app)!!
    private var before = false

    @Before
    fun turnOn() = runBlocking {
        before = app.settings.assistant.first()
        // One wait is enough to know.
        assumeFalse(turnedOff)
        app.settings.setAssistant(true)
        // Android looks for the functions some time after the app has been installed.
        app.assistantAccess!!.syncUntilDone(List(12) { 3.seconds })
        // Google can turn the functions off on Android 16, and has on its emulator. From Android 17 on they are there.
        if (Build.VERSION.SDK_INT < 37) {
            turnedOff = !app.assistantAccess!!.sync()
            assumeFalse(turnedOff)
        }
    }

    @After
    fun putBack() = runBlocking {
        app.settings.setAssistant(before)
        app.assistantAccess!!.sync()
        Unit
    }

    private companion object {
        var turnedOff = false
    }

    private suspend fun run(id: String, parameters: AppFunctionData = AppFunctionData.EMPTY) =
        manager.executeAppFunction(ExecuteAppFunctionRequest(app.packageName, id, parameters))

    /** Calls the function as an assistant would: with what Android says about its parameters. */
    private suspend fun call(id: String, vararg values: Pair<String, Any>): AppFunctionData {
        val function = manager.searchAppFunctions(AppFunctionSearchSpec(setOf(app.packageName))).single { it.id == id }
        val parameters = AppFunctionData.Builder(function.parameters, function.components)
        for ((name, value) in values) {
            when (value) {
                is Long -> parameters.setLong(name, value)
                is Boolean -> parameters.setBoolean(name, value)
                is String -> parameters.setString(name, value)
                is LocalDate -> {
                    val type = function.parameters.single { it.name == name }.dataType as AppFunctionReferenceTypeMetadata
                    val date = function.components.dataTypes.getValue(type.referenceDataType) as AppFunctionObjectTypeMetadata
                    parameters.setAppFunctionData(
                        name,
                        AppFunctionData.Builder(date, function.components)
                            .setInt("year", value.year).setInt("month", value.monthValue).setInt("dayOfMonth", value.dayOfMonth)
                            .build(),
                    )
                }
                is List<*> -> parameters.setStringList(name, value.map { it as String })
                else -> error("$value")
            }
        }
        val answer = run(id, parameters.build())
        assertTrue("$id ${(answer as? ExecuteAppFunctionResponse.Error)?.error}", answer is ExecuteAppFunctionResponse.Success)
        return (answer as ExecuteAppFunctionResponse.Success).returnValue
            .getAppFunctionData(ExecuteAppFunctionResponse.Success.PROPERTY_RETURN_VALUE)!!
    }

    @Test
    fun allSixWorkThroughAndroid() = runBlocking {
        InstrumentationRegistry.getInstrumentation().uiAutomation
            .grantRuntimePermission(app.packageName, Manifest.permission.POST_NOTIFICATIONS)
        // The only list for tasks cannot be deleted, so there has to be another one.
        app.repository.ensureFirstList(app.getString(R.string.first_list))
        val mark = UUID.randomUUID().toString().take(8)
        val tasks = app.repository.addList("Tasks $mark")
        val shop = app.repository.addList("Shop $mark", ListKind.SHOPPING)
        val day = LocalDate.parse("2030-01-31")
        try {
            val new = call(
                TaskFunctionService.FUNCTION_ID_CREATE_TASK,
                "title" to "Call $mark", "date" to day, "isImportant" to true, "listName" to "Tasks $mark",
            )
            val id = new.getLong("id")
            assertEquals(Due(day), app.repository.task(id)!!.due)

            call(TaskFunctionService.FUNCTION_ID_ADD_TO_SHOPPING_LIST, "items" to listOf("Test ware"), "listName" to "Shop $mark")
            val ware = app.repository.tasks(shop).first().single()

            val found = call(TaskFunctionService.FUNCTION_ID_FIND_TASKS, "titleWords" to mark, "from" to day, "to" to day)
            assertEquals(1, found.getInt("totalCount"))
            val task = found.getAppFunctionDataList("tasks")!!.single()
            assertEquals(id, task.getLong("id"))
            assertEquals(31, task.getAppFunctionData("date")!!.getInt("dayOfMonth"))

            call(TaskFunctionService.FUNCTION_ID_CHECK_OFF_TASK, "id" to ware.id)
            assertNotNull(app.repository.task(ware.id)!!.completedAt)

            val before = app.repository.task(id)
            call(TaskFunctionService.FUNCTION_ID_DELETE_TASK, "id" to id, "date" to day)
            assertNull(app.repository.task(id))
            // The button of the real notification, handled by the real receiver.
            val notifications = app.getSystemService(NotificationManager::class.java)
            withTimeout(10.seconds) {
                while (notifications.activeNotifications.none { it.tag == "assistant-undo" && it.id == id.toInt() }) delay(100)
            }
            notifications.activeNotifications.single { it.tag == "assistant-undo" && it.id == id.toInt() }
                .notification.actions.single().actionIntent.send()
            withTimeout(10.seconds) { while (app.repository.task(id) == null) delay(100) }
            assertEquals(before!!.copy(position = null), app.repository.task(id)!!.copy(position = null))
        } finally {
            app.repository.deleteList(tasks)
            app.repository.deleteList(shop)
        }
    }

    @Test
    fun androidRunsTheFunction() = runBlocking {
        val answer = run(TaskFunctionService.FUNCTION_ID_GET_LISTS)
        assertTrue("$answer ${(answer as? ExecuteAppFunctionResponse.Error)?.error}", answer is ExecuteAppFunctionResponse.Success)
    }

    @Test
    fun theSwitchCountsEvenIfAndroidIsBehind() = runBlocking {
        app.settings.setAssistant(false)
        val answer = run(TaskFunctionService.FUNCTION_ID_GET_LISTS)
        val error = (answer as ExecuteAppFunctionResponse.Error).error
        assertTrue("$error", error is AppFunctionDisabledException)
    }
}
