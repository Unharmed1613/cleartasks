package eu.cleartasks.app.assistant

import android.os.Build
import androidx.appfunctions.AppFunctionData
import androidx.appfunctions.AppFunctionDisabledException
import androidx.appfunctions.AppFunctionManager
import androidx.appfunctions.ExecuteAppFunctionRequest
import androidx.appfunctions.ExecuteAppFunctionResponse
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.App
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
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
        app.settings.setAssistant(true)
        // Android looks for the functions some time after the app has been installed.
        app.assistantAccess!!.syncUntilDone(List(12) { 3.seconds })
        // Google can turn the functions off on Android 16, and has on its emulator. From Android 17 on they are there.
        if (Build.VERSION.SDK_INT < 37) assumeTrue(app.assistantAccess!!.sync())
    }

    @After
    fun putBack() = runBlocking {
        app.settings.setAssistant(before)
        app.assistantAccess!!.syncUntilDone()
    }

    private suspend fun run(id: String, parameters: AppFunctionData = AppFunctionData.EMPTY) =
        manager.executeAppFunction(ExecuteAppFunctionRequest(app.packageName, id, parameters))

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
