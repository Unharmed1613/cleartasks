package eu.cleartasks.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.provider.Settings as SystemSettings
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.ScrollAxisRange
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.Lifecycle
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.App
import eu.cleartasks.app.BuildConfig
import eu.cleartasks.app.MainActivity
import eu.cleartasks.app.R
import eu.cleartasks.app.core.SwipeAction
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import eu.cleartasks.app.reminders.ACTION_OPEN_TODAY
import eu.cleartasks.app.reminders.openExactAlarmSettings
import eu.cleartasks.app.reminders.openNotificationSettings
import eu.cleartasks.app.ui.settings.BackupViewModel
import eu.cleartasks.app.ui.settings.DataViewModel
import eu.cleartasks.app.ui.settings.PRIVACY_URL
import eu.cleartasks.app.ui.settings.SOURCE_URL
import eu.cleartasks.app.ui.settings.SettingsScreen
import eu.cleartasks.app.ui.settings.SettingsViewModel
import eu.cleartasks.app.ui.settings.openPage
import eu.cleartasks.app.ui.theme.ClearTasksTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.UUID

/** The settings screen over fake system states. */
@RunWith(AndroidJUnit4::class)
class SettingsScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val states = FakePermissionStates()
    private var changes = 0
    private var refreshes = 0

    private lateinit var db: TasksDb
    private lateinit var settings: Settings
    private lateinit var model: SettingsViewModel
    private lateinit var backup: BackupViewModel
    private lateinit var data: DataViewModel

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        val repository = TaskRepository(db, settings, ZonedDateTime::now, onChanged = { changes++ })
        model = SettingsViewModel(repository, settings, states, refreshReminders = { refreshes++ })
        backup = BackupViewModel(fakeBackups(repository))
        data = DataViewModel(repository, FakeDocuments(), ZonedDateTime::now, "Import")
    }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
        file.delete()
    }

    private fun show() {
        compose.setContent {
            ClearTasksTheme(darkTheme = false) { SettingsScreen(model, data, backup, onBack = {}, onInfo = {}) }
        }
    }

    private fun text(id: Int) = context.getString(id)

    private fun waitFor(text: String) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun theReminderTimeStartsAtNineAndTheSameTimeChangesNothing() {
        show()
        waitFor("9:00")

        compose.onNodeWithText(text(R.string.reminder_time)).performClick()
        compose.onNodeWithText(text(R.string.ok)).performClick()
        compose.waitForIdle()
        Thread.sleep(500)

        assertEquals(LocalTime.of(9, 0), runBlocking { settings.defaultReminderTime.first() })
        assertEquals(0, changes)
    }

    @Test
    fun theReminderTimeCanBeTypedEvenAfterRestoring() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            ClearTasksTheme(darkTheme = false) { SettingsScreen(model, data, backup, onBack = {}, onInfo = {}) }
        }
        waitFor("9:00")
        compose.onNodeWithText(text(R.string.reminder_time)).performClick()
        compose.toTyping(context)

        restoration.emulateSavedInstanceStateRestore()
        compose.waitUntil(5_000) { compose.timeFields(context).fetchSemanticsNodes().size == 2 }
        compose.type1837(context)
        compose.onNodeWithText(text(R.string.ok)).performClick()

        // Told last, after the database is done.
        compose.waitUntil(5_000) { changes == 1 }
        assertEquals(LocalTime.of(18, 37), runBlocking { settings.defaultReminderTime.first() })
    }

    @Test
    fun aStoredTimeIsShownAndCanBeOpened() {
        runBlocking { settings.setDefaultReminderTime(LocalTime.of(7, 45)) }

        show()

        waitFor("7:45")
    }

    private fun swipeRow(direction: Int, action: Int) =
        compose.onNode(hasText(text(direction)) and hasText(text(action)))

    @Test
    fun whatSwipingDoesIsShownAndCanBeChosen() {
        show()
        waitFor(text(R.string.swipe_right))
        swipeRow(R.string.swipe_right, R.string.checked_off).assertExists()
        swipeRow(R.string.swipe_left, R.string.delete).assertExists()

        compose.onNodeWithText(text(R.string.swipe_left)).performClick()
        compose.onNodeWithText(text(R.string.nothing)).performClick()

        compose.waitUntil(5_000) { runBlocking { settings.swipeLeft.first() } == SwipeAction.NONE }
        waitFor(text(R.string.nothing))
        swipeRow(R.string.swipe_left, R.string.nothing).assertExists()
        assertEquals(SwipeAction.DONE, runBlocking { settings.swipeRight.first() })
    }

    @Test
    fun anUnknownSwipeActionCountsAsTheDefault() = runBlocking {
        val store = PreferenceDataStoreFactory.create(scope = scope) {
            File(context.cacheDir, "swipe-${UUID.randomUUID()}.preferences_pb").also { it.deleteOnExit() }
        }
        store.edit {
            it[stringPreferencesKey("swipe_right")] = "ARCHIVE"
            it[stringPreferencesKey("swipe_left")] = "ARCHIVE"
        }
        val settings = Settings(store)

        assertEquals(SwipeAction.DONE, settings.swipeRight.first())
        assertEquals(SwipeAction.DELETE, settings.swipeLeft.first())
    }

    @Test
    fun theStatesAreReadAgainOnEveryReturn() {
        states.exactAlarmsOn = true
        show()
        compose.onNode(hasText(text(R.string.notifications)) and hasText(text(R.string.not_allowed)))
            .assertIsDisplayed()
        compose.onNode(hasText(text(R.string.exact_alarms)) and hasText(text(R.string.allowed)))
            .assertIsDisplayed()
        val before = refreshes

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        states.notificationsOn = true
        states.exactAlarmsOn = false
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.waitForIdle()

        compose.onNode(hasText(text(R.string.notifications)) and hasText(text(R.string.allowed)))
            .assertIsDisplayed()
        compose.onNode(hasText(text(R.string.exact_alarms)) and hasText(text(R.string.not_allowed)))
            .assertIsDisplayed()
        assertEquals(before + 1, refreshes)
    }

    @Test
    fun onOldDevicesThereIsNothingToSet() {
        states.notificationsAreAsked = false
        states.notificationsOn = true
        states.exactAlarmsAreAChoice = false

        show()

        compose.onNodeWithText(text(R.string.permissions)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.notifications)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.exact_alarms)).assertDoesNotExist()
    }

    @Test
    fun notificationsSwitchedOffOnAnOldDeviceAreListed() {
        states.notificationsAreAsked = false
        states.exactAlarmsAreAChoice = false

        show()

        compose.onNode(hasText(text(R.string.notifications)) and hasText(text(R.string.not_allowed)))
            .assertIsDisplayed()
        compose.onNodeWithText(text(R.string.exact_alarms)).assertDoesNotExist()
    }

    /** A device that only knows the page of the app. */
    private class BareDevice(base: Context) : ContextWrapper(base) {
        val started = mutableListOf<String?>()

        override fun startActivity(intent: Intent) {
            started += intent.action
            if (intent.action != SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS) {
                throw ActivityNotFoundException()
            }
        }
    }

    @Test
    fun aMissingSettingsPageGivesThatOfTheApp() {
        val device = BareDevice(context)

        openExactAlarmSettings(device)
        openNotificationSettings(device)

        assertEquals(
            listOf(
                SystemSettings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
                SystemSettings.ACTION_APP_NOTIFICATION_SETTINGS,
                SystemSettings.ACTION_APPLICATION_DETAILS_SETTINGS,
            ),
            device.started,
        )
    }

    @Test
    fun withoutABrowserTheLinkDoesNothing() {
        val device = BareDevice(context)

        openPage(device, SOURCE_URL)

        assertEquals(listOf<String?>(Intent.ACTION_VIEW), device.started)
    }
}

/** The ways to the settings and back, in the app as a whole. */
@RunWith(AndroidJUnit4::class)
class SettingsNavigationTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = context.applicationContext as App
    private val name = "Liste ${UUID.randomUUID().toString().take(4)}"
    private var list = 0L

    @Before
    fun setUp() {
        list = runBlocking {
            app.repository.ensureFirstList("Aufgaben")
            val id = app.repository.addList(name)
            repeat(30) {
                val now = ZonedDateTime.now().toInstant().minusSeconds(it.toLong())
                app.repository.save(
                    Task(uid = "$id $it", listId = id, title = "Zeile ${it + 10}", createdAt = now, modifiedAt = now),
                )
            }
            app.settings.setLastListId(id)
            id
        }
    }

    @After
    fun tearDown() {
        runBlocking { app.repository.deleteList(list) }
    }

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private fun waitFor(text: String) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun back(scenario: ActivityScenario<MainActivity>) {
        compose.waitForIdle()
        scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    @Test
    fun toSettingsAndInfoAndBackToTheSamePlace() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Zeile 10")
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Zeile 35"))
            compose.waitForIdle()
            val top = compose.onNodeWithText("Zeile 35").fetchSemanticsNode().positionInRoot.y

            compose.onNodeWithContentDescription(text(R.string.more_options)).performClick()
            compose.onNodeWithText(text(R.string.settings)).performClick()
            waitFor(text(R.string.reminder_time))
            compose.onNodeWithText(text(R.string.info)).performScrollTo().performClick()
            waitFor(SOURCE_URL)
            compose.onNodeWithText(text(R.string.version, BuildConfig.VERSION_NAME)).assertIsDisplayed()
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(PRIVACY_URL, substring = true))
            compose.onNodeWithText(text(R.string.privacy_policy), substring = true).assertIsDisplayed()

            back(scenario)
            waitFor(text(R.string.reminder_time))
            back(scenario)

            waitFor("Zeile 35")
            compose.onNode(isSelectable() and hasText(name)).assertIsSelected()
            assertEquals(top, compose.onNodeWithText("Zeile 35").fetchSemanticsNode().positionInRoot.y, 1f)
        }
    }

    @Test
    fun todayOffersTheSettingsAndTheyComeBackToToday() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Zeile 10")
            compose.onNode(isSelectable() and hasText(text(R.string.tab_today))).performScrollTo().performClick()
            compose.onNodeWithContentDescription(text(R.string.more_options)).performClick()
            compose.onNodeWithText(text(R.string.settings)).performClick()
            waitFor(text(R.string.reminder_time))

            compose.onNodeWithContentDescription(text(R.string.back)).performClick()

            compose.waitUntil(5_000) {
                compose.onAllNodes(hasContentDescription(text(R.string.add_task))).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(isSelectable() and hasText(text(R.string.tab_today))).assertIsSelected()
        }
    }

    @Test
    fun theInfoLeadsBackToWhereItWasOpened() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Zeile 10")
            compose.onNodeWithContentDescription(text(R.string.more_options)).performClick()
            compose.onNodeWithText(text(R.string.info)).performClick()
            waitFor(SOURCE_URL)
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text(R.string.license_apache)))
            compose.onNodeWithText(text(R.string.license_apache)).performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodes(hasText("TERMS AND CONDITIONS", substring = true)).fetchSemanticsNodes().isNotEmpty()
            }
            scenario.recreate()
            back(scenario)
            waitFor(SOURCE_URL)

            back(scenario)

            waitFor("Zeile 10")
            openSettings()
            compose.onNodeWithText(text(R.string.info)).performScrollTo().performClick()
            waitFor(SOURCE_URL)
            scenario.recreate()
            waitFor(SOURCE_URL)
            back(scenario)
            waitFor(text(R.string.reminder_time))
        }
    }

    @Test
    fun theLicenceTextCanBeReadOffline() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Zeile 10")
            compose.onNodeWithContentDescription(text(R.string.more_options)).performClick()
            compose.onNodeWithText(text(R.string.settings)).performClick()
            waitFor(text(R.string.reminder_time))
            compose.onNodeWithText(text(R.string.info)).performScrollTo().performClick()
            waitFor(SOURCE_URL)

            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text(R.string.license_apache)))
            compose.onNodeWithText(text(R.string.license_apache)).performClick()
            compose.waitUntil(5_000) {
                compose.onAllNodes(hasText("TERMS AND CONDITIONS", substring = true)).fetchSemanticsNodes().isNotEmpty()
            }

            back(scenario)
            waitFor(SOURCE_URL)
        }
    }

    /** Sideways, so that the settings are taller than the window and can be scrolled. */
    private fun sideways(scenario: ActivityScenario<MainActivity>) {
        scenario.onActivity { it.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        compose.waitUntil(5_000) {
            var landscape = false
            scenario.onActivity {
                landscape = it.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            }
            landscape
        }
        waitFor("Zeile 10")
    }

    private fun settingsScroll(): ScrollAxisRange =
        compose.onNode(hasScrollAction()).fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]

    private fun openSettings() {
        compose.onNodeWithContentDescription(text(R.string.more_options)).performClick()
        compose.onNodeWithText(text(R.string.settings)).performClick()
        waitFor(text(R.string.reminder_time))
        compose.waitForIdle()
    }

    private val licenceStart = hasText("Apache License", substring = true) and hasText("Version 2.0", substring = true)

    /** From the main screen to the licence, scrolling the settings down on the way. */
    private fun openLicense() {
        openSettings()
        licenseFromSettings()
    }

    private fun licenseFromSettings() {
        compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
        compose.waitForIdle()
        settingsScroll().let { assertTrue("not scrolled: ${it.value()} of ${it.maxValue()}", it.value() > 0f) }
        compose.onNodeWithText(text(R.string.info)).performClick()
        waitFor(SOURCE_URL)
        compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text(R.string.license_apache)))
        compose.onNodeWithText(text(R.string.license_apache)).performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasScrollToIndexAction()).fetchSemanticsNodes().size == 1 &&
                compose.onAllNodes(hasText(SOURCE_URL)).fetchSemanticsNodes().isEmpty()
        }
        compose.waitForIdle()
        compose.onNode(licenceStart).assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(20)
        compose.onNode(licenceStart).assertIsNotDisplayed()
    }

    private fun assertAllAtTheTop() {
        openSettings()
        assertEquals(0f, settingsScroll().value())
        // Straight on: leaving by Back here would clear the states itself.
        licenseFromSettings()
    }

    @Test
    fun theSettingsOpenedAgainStartAtTheTop() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            sideways(scenario)
            openLicense()
            back(scenario)
            back(scenario)
            back(scenario)
            waitFor("Zeile 10")

            assertAllAtTheTop()
        }
    }

    @Test
    fun leftThroughTheSummaryOfTheRemindersTheyStartAtTheTopToo() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            sideways(scenario)
            openLicense()

            scenario.onActivity {
                InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(
                    it,
                    Intent(context, MainActivity::class.java).setAction(ACTION_OPEN_TODAY),
                )
            }
            compose.waitUntil(5_000) {
                compose.onAllNodes(hasContentDescription(text(R.string.add_task))).fetchSemanticsNodes().isNotEmpty()
            }

            assertAllAtTheTop()
        }
    }

    /** The internet is for the backup in Koofr alone (ADR 0006); a new permission needs a decision. */
    @Test
    fun theAppAsksForThesePermissionsOnly() {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)

        assertEquals(
            setOf(
                "INTERNET", "ACCESS_NETWORK_STATE", "POST_NOTIFICATIONS", "RECEIVE_BOOT_COMPLETED", "SCHEDULE_EXACT_ALARM",
            ).map { "android.permission.$it" }.toSet(),
            // Libraries add one of the app's own.
            info.requestedPermissions.orEmpty().filterNot { it.startsWith(context.packageName) }.toSet(),
        )
    }
}
