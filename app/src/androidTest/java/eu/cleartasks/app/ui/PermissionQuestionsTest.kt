package eu.cleartasks.app.ui

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.R
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.reminders.PermissionStates
import eu.cleartasks.app.ui.edit.PermissionQuestions
import eu.cleartasks.app.ui.edit.PermissionViewModel
import eu.cleartasks.app.ui.theme.ClearTasksTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/** What the system allows, as a test sets it. */
class FakePermissionStates(
    override var notificationsAreAsked: Boolean = true,
    override var notificationPermissionMissing: Boolean = true,
    override var notificationsOn: Boolean = false,
    override var exactAlarmsAreAChoice: Boolean = true,
    override var exactAlarmsOn: Boolean = false,
) : PermissionStates

/** The questions after a save, with the system's dialog replaced. */
@RunWith(AndroidJUnit4::class)
class PermissionQuestionsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
    private val states = FakePermissionStates()
    private val handle = SavedStateHandle()
    private var model = PermissionViewModel(settings, states, handle)
    private var answers = 0

    private var requests = 0
    private var requestCode = 0
    private val registry = object : ActivityResultRegistry() {
        override fun <I, O> onLaunch(
            requestCode: Int,
            contract: ActivityResultContract<I, O>,
            input: I,
            options: ActivityOptionsCompat?,
        ) {
            requests++
            this@PermissionQuestionsTest.requestCode = requestCode
        }
    }
    private val owner = object : ActivityResultRegistryOwner {
        override val activityResultRegistry = registry
    }
    private val restoration = StateRestorationTester(compose)

    @After
    fun tearDown() {
        scope.cancel()
        file.delete()
    }

    private fun show() {
        restoration.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
                ClearTasksTheme(darkTheme = false) {
                    PermissionQuestions(model, onAnswered = { answers++ })
                }
            }
        }
    }

    private fun start() = compose.runOnUiThread { model.start() }

    private fun answer(allowed: Boolean) {
        states.notificationPermissionMissing = !allowed
        states.notificationsOn = allowed
        compose.runOnUiThread { registry.dispatchResult(requestCode, allowed) }
    }

    private fun explanation() = compose.onNodeWithText(context.getString(R.string.exact_alarms_explanation))

    private fun waitForExplanation() = compose.waitUntil(5_000) {
        compose.onAllNodes(hasText(context.getString(R.string.exact_alarms_explanation)))
            .fetchSemanticsNodes().isNotEmpty()
    }

    private fun waitForRequest() = compose.waitUntil(5_000) { requests == 1 }

    private fun asked() = runBlocking { settings.notificationsAsked.first() }

    private fun explained() = runBlocking { settings.exactAlarmsExplained.first() }

    private fun nothingMore() {
        compose.waitForIdle()
        Thread.sleep(500)
        compose.waitForIdle()
        explanation().assertDoesNotExist()
    }

    @Test
    fun nothingIsAskedBeforeASave() {
        show()

        nothingMore()

        assertEquals(0, requests)
    }

    @Test
    fun allowedNotificationsAreFollowedByTheExplanationOnce() {
        show()
        start()
        waitForRequest()
        compose.waitUntil(5_000) { asked() }

        answer(true)

        waitForExplanation()
        compose.waitUntil(5_000) { explained() }
        compose.onNodeWithText(context.getString(R.string.later)).performClick()
        nothingMore()
        start()
        nothingMore()
        assertEquals(1, requests)
        assertEquals(1, answers)
    }

    @Test
    fun refusedNotificationsAreNotAskedAgain() {
        show()
        start()
        waitForRequest()

        answer(false)
        nothingMore()
        start()
        nothingMore()

        assertEquals(1, requests)
        assertEquals(false, explained())
    }

    @Test
    fun allowedLaterInTheSystemSettingsTheExplanationStillComes() {
        runBlocking { settings.setNotificationsAsked(true) }
        states.notificationPermissionMissing = false
        states.notificationsOn = true
        show()

        start()

        waitForExplanation()
        assertEquals(0, requests)
    }

    @Test
    fun belowAndroid13OnlyTheExplanationComes() {
        states.notificationsAreAsked = false
        states.notificationPermissionMissing = false
        show()

        start()

        waitForExplanation()
        assertEquals(0, requests)
    }

    @Test
    fun aBlockedChannelIsNotAskedAbout() {
        states.notificationPermissionMissing = false
        show()

        start()
        nothingMore()

        assertEquals(0, requests)
    }

    @Test
    fun aRotationDoesNotRepeatTheQuestion() {
        show()
        start()
        waitForRequest()

        restoration.emulateSavedInstanceStateRestore()
        compose.waitForIdle()

        assertEquals(1, requests)
        answer(true)
        waitForExplanation()
    }

    @Test
    fun theExplanationSurvivesTheProcess() {
        states.notificationPermissionMissing = false
        states.notificationsOn = true
        show()
        start()
        waitForExplanation()
        compose.waitUntil(5_000) { explained() }

        compose.runOnUiThread { model = PermissionViewModel(settings, states, handle) }
        restoration.emulateSavedInstanceStateRestore()

        waitForExplanation()
        explanation().assertIsDisplayed()
    }
}
