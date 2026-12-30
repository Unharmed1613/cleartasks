package eu.cleartasks.app.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings as SystemSettings
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.AndroidUriHandler
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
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
import androidx.compose.ui.test.performScrollToNode
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.Lifecycle
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.App
import eu.cleartasks.app.MainActivity
import eu.cleartasks.app.R
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.RemindAgain
import eu.cleartasks.app.core.SwipeAction
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import eu.cleartasks.app.info.Apache2
import eu.cleartasks.app.info.InfoScreen
import eu.cleartasks.app.info.ThisApp
import eu.cleartasks.app.quickadd.TileAnswer
import eu.cleartasks.app.reminders.ACTION_OPEN_TODAY
import eu.cleartasks.app.reminders.openExactAlarmSettings
import eu.cleartasks.app.reminders.openNotificationSettings
import eu.cleartasks.app.ui.settings.PermissionsScreen
import eu.cleartasks.app.ui.settings.SettingsScreen
import eu.cleartasks.app.ui.settings.SettingsViewModel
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
    private lateinit var repository: TaskRepository
    private lateinit var model: SettingsViewModel

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        repository = TaskRepository(db, settings, ZonedDateTime::now, onChanged = { changes++ })
        model = SettingsViewModel(repository, settings, states, refreshReminders = { refreshes++ })
    }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
        file.delete()
    }

    private fun show() {
        compose.setContent {
            ClearTasksTheme(darkTheme = false) { SettingsScreen(model, onBack = {}) }
        }
    }

    private fun showPermissions() {
        compose.setContent {
            ClearTasksTheme(darkTheme = false) { PermissionsScreen(model, onBack = {}) }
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
            ClearTasksTheme(darkTheme = false) { SettingsScreen(model, onBack = {}) }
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

    /** What the switch was when Android was told, each time. */
    private val told = mutableListOf<Boolean>()

    private fun showWithAssistant() {
        model = SettingsViewModel(
            repository, settings, states, refreshReminders = {},
            syncAssistant = { told += runBlocking { settings.assistant.first() } },
        )
        show()
        waitFor(text(R.string.assistant))
    }

    @Test
    fun theAssistantIsOffUntilTurnedOn() {
        showWithAssistant()
        compose.onNodeWithText(text(R.string.assistant)).performScrollTo().assertIsOff().performClick()
        compose.waitUntil(5_000) { told.isNotEmpty() }
        assertEquals(listOf(true), told)
        compose.waitForIdle()
        compose.onNodeWithText(text(R.string.assistant)).assertIsOn()
    }

    @Test
    fun turningItOffIsToldToAndroidToo() {
        runBlocking { settings.setAssistant(true) }
        showWithAssistant()
        compose.onNodeWithText(text(R.string.assistant)).performScrollTo().assertIsOn().performClick()
        compose.waitUntil(5_000) { told.isNotEmpty() }
        assertEquals(listOf(false), told)
    }

    @Test
    fun withoutSupportThereIsNoSwitch() {
        show()
        waitFor("9:00")
        compose.onNodeWithText(text(R.string.assistant)).assertDoesNotExist()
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
    fun remindingAgainStartsOffAndCanBeChosen() {
        show()
        waitFor(text(R.string.remind_again))
        swipeRow(R.string.remind_again, R.string.remind_again_off).assertExists()

        compose.onNodeWithText(text(R.string.remind_again)).performScrollTo().performClick()
        inDialog(text(R.string.remind_again_off)).assertIsSelected()
        inDialog(text(R.string.remind_again_10)).performClick()

        // Told last, after the database is done.
        compose.waitUntil(5_000) { changes == 1 }
        assertEquals(RemindAgain.TEN_MINUTES, runBlocking { settings.remindAgain.first() })
        waitFor(text(R.string.remind_again_10))
        swipeRow(R.string.remind_again, R.string.remind_again_10).assertExists()
    }

    @Test
    fun anUnknownIntervalCountsAsOff() = runBlocking {
        val store = PreferenceDataStoreFactory.create(scope = scope) {
            File(context.cacheDir, "again-${UUID.randomUUID()}.preferences_pb").also { it.deleteOnExit() }
        }
        store.edit { it[stringPreferencesKey("remind_again")] = "WEEKLY" }

        assertEquals(RemindAgain.OFF, Settings(store).remindAgain.first())
    }

    private fun defaultListRow(value: String) =
        compose.onNode(hasText(text(R.string.default_list)) and hasText(value))

    private fun inDialog(text: String) = compose.onNode(isSelectable() and hasText(text))

    private fun defaultList() = runBlocking { settings.defaultListId.first() }

    private fun openDefaultList() {
        waitFor(text(R.string.default_list_hint))
        compose.onNodeWithText(text(R.string.default_list)).performScrollTo().performClick()
        waitFor(text(R.string.cancel))
    }

    @Test
    fun theDefaultListIsShownAndCanBeChosen() {
        val work = runBlocking { repository.addList("Arbeit").also { repository.addList("Privat") } }
        show()
        waitFor(text(R.string.default_list_last))
        openDefaultList()
        inDialog(text(R.string.default_list_last)).assertIsSelected()

        inDialog("Arbeit").performClick()

        compose.waitUntil(5_000) { defaultList() == work }
        waitFor("Arbeit")
        defaultListRow("Arbeit").assertExists()

        openDefaultList()
        inDialog("Arbeit").assertIsSelected()
        inDialog(text(R.string.default_list_last)).performClick()
        compose.waitUntil(5_000) { defaultList() == null }
        waitFor(text(R.string.default_list_last))
    }

    @Test
    fun aDeletedDefaultListShowsTheLastOpened() {
        runBlocking {
            repository.addList("Privat")
            val work = repository.addList("Arbeit")
            settings.setDefaultListId(work)
            repository.deleteList(work)
        }
        show()
        waitFor(text(R.string.default_list_last))
        defaultListRow(text(R.string.default_list_last)).assertExists()
    }

    @Test
    fun theInboxIsMadeOnceAndChosen() {
        runBlocking { repository.addList("Privat") }
        val inbox = text(R.string.inbox)
        show()
        openDefaultList()
        inDialog(context.getString(R.string.default_list_new, inbox)).assertExists()

        compose.runOnUiThread {
            model.useInbox(inbox)
            model.useInbox(inbox)
        }

        compose.waitUntil(5_000) { defaultList() != null }
        compose.waitForIdle()
        Thread.sleep(500)
        val made = runBlocking { repository.lists.first() }.single { it.name == inbox }
        assertEquals(made.id, defaultList())
        inDialog(inbox).assertIsSelected()
        inDialog(context.getString(R.string.default_list_new, inbox)).assertDoesNotExist()
    }

    @Test
    fun aShoppingListIsNotOffered() {
        runBlocking {
            repository.addList("Privat")
            repository.addList("Markt", ListKind.SHOPPING)
        }
        show()
        openDefaultList()
        inDialog("Privat").assertExists()
        inDialog("Markt").assertDoesNotExist()
    }

    @Test
    fun theAnswerAboutTheTileIsSaid() {
        var answer = TileAnswer.ADDED
        compose.setContent {
            ClearTasksTheme(darkTheme = false) {
                SettingsScreen(model, onBack = {}, tile = { onAnswer -> onAnswer(answer) })
            }
        }
        for ((given, message) in listOf(
            TileAnswer.ADDED to R.string.tile_added,
            TileAnswer.ALREADY_THERE to R.string.tile_there,
            TileAnswer.NOT_ADDED to R.string.tile_not_added,
        )) {
            answer = given
            compose.onNodeWithText(text(R.string.add_tile)).performScrollTo().performClick()
            waitFor(text(message))
        }
    }

    @Test
    fun withoutAWayToAskThereIsNoTileToAdd() {
        compose.setContent {
            ClearTasksTheme(darkTheme = false) { SettingsScreen(model, onBack = {}, tile = null) }
        }
        waitFor(text(R.string.default_list))
        compose.onNodeWithText(text(R.string.add_tile)).assertDoesNotExist()
    }

    @Test
    fun theStatesAreReadAgainOnEveryReturn() {
        states.exactAlarmsOn = true
        showPermissions()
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
    fun onOldDevicesOnlyNotificationsAreListed() {
        states.notificationsAreAsked = false
        states.notificationsOn = true
        states.exactAlarmsAreAChoice = false

        showPermissions()

        compose.onNode(hasText(text(R.string.notifications)) and hasText(text(R.string.allowed)))
            .assertIsDisplayed()
        compose.onNodeWithText(text(R.string.exact_alarms)).assertDoesNotExist()
    }

    @Test
    fun notificationsSwitchedOffOnAnOldDeviceAreListed() {
        states.notificationsAreAsked = false
        states.exactAlarmsAreAChoice = false

        showPermissions()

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
    fun withoutABrowserTheLinksOfTheInfoDoNothing() {
        val device = BareDevice(context)
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides AndroidUriHandler(device)) {
                ClearTasksTheme { InfoScreen(ThisApp, onBack = {}) }
            }
        }

        compose.onNodeWithText(context.getString(R.string.info_page_source)).performScrollTo().performClick()
        compose.waitForIdle()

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

    private fun openPage(page: Int, shows: String) {
        compose.tapButton(text(R.string.more_options))
        compose.onNodeWithText(text(page)).performScrollTo().performClick()
        waitFor(shows)
        compose.waitForIdle()
    }

    private val version
        get() = text(R.string.info_page_version, context.packageManager.getPackageInfo(context.packageName, 0).versionName!!)

    private fun openInfo() {
        compose.tapButton(text(R.string.info_page_title))
        waitFor(version)
        compose.waitForIdle()
    }

    @Test
    fun toEveryPageAndBackToTheSamePlace() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Zeile 10")
            compose.onNode(hasScrollToIndexAction()).performScrollToNode(hasText("Zeile 35"))
            compose.waitForIdle()
            val top = compose.onNodeWithText("Zeile 35").fetchSemanticsNode().positionInRoot.y

            listOf(
                R.string.settings to text(R.string.reminder_time),
                R.string.permissions to text(R.string.notifications),
                R.string.data to text(R.string.export_data),
                null to "",
            ).forEach { (page, shows) ->
                if (page == null) openInfo() else openPage(page, shows)
                back(scenario)

                waitFor("Zeile 35")
                compose.onNode(isSelectable() and hasText(name)).assertIsSelected()
                assertEquals(top, compose.onNodeWithText("Zeile 35").fetchSemanticsNode().positionInRoot.y, 1f)
            }
        }
    }

    @Test
    fun theSettingsHoldNeitherPermissionsNorDataNorInfo() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Zeile 10")
            openPage(R.string.settings, text(R.string.reminder_time))

            listOf(R.string.notifications, R.string.exact_alarms, R.string.export_data, R.string.clean_up, R.string.info_page_title)
                .forEach { compose.onNodeWithText(text(it)).assertDoesNotExist() }
        }
    }

    @Test
    fun theInfoShowsTheVersionAndThePrivacyPolicy() {
        ActivityScenario.launch(MainActivity::class.java).use {
            waitFor("Zeile 10")
            openInfo()
            compose.onNodeWithText(version).assertIsDisplayed()
            compose.onNodeWithText(text(R.string.info_page_privacy)).performScrollTo().assertIsDisplayed()
        }
    }

    @Test
    fun todayOffersTheSettingsAndTheyComeBackToToday() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Zeile 10")
            compose.onNode(isSelectable() and hasText(text(R.string.tab_today))).performScrollTo().performClick()
            openPage(R.string.settings, text(R.string.reminder_time))

            compose.onNodeWithContentDescription(text(R.string.back)).performClick()

            compose.waitUntil(5_000) {
                compose.onAllNodes(hasContentDescription(text(R.string.add_task))).fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNode(isSelectable() and hasText(text(R.string.tab_today))).assertIsSelected()
        }
    }

    private val licenceLink = hasText(Apache2.name) and hasClickAction()
    private val licenceStart = hasText("Apache License", substring = true) and hasText("Version 2.0", substring = true)

    /** From the main screen through the info and the libraries, scrolled down on the way, into the licence. */
    private fun openLicense() {
        openInfo()
        // At the top each time the info is opened anew.
        compose.onNodeWithText(version).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.info_page_libraries)).performScrollTo().performClick()
        waitFor(text(R.string.info_page_license_texts))
        compose.onNode(licenceLink).performScrollTo().performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(licenceStart).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        compose.onNode(licenceStart).assertIsDisplayed()
        compose.onNodeWithText("END OF TERMS AND CONDITIONS", substring = true).performScrollTo()
        compose.onNode(licenceStart).assertIsNotDisplayed()
    }

    @Test
    fun theLicenceLeadsBackThroughTheInfoEvenAfterRecreating() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Zeile 10")
            openLicense()
            scenario.recreate()
            back(scenario)
            waitFor(text(R.string.info_page_license_texts))
            back(scenario)
            waitFor(version)

            back(scenario)

            waitFor("Zeile 10")
        }
    }

    @Test
    fun theInfoAndTheLicenceOpenedAgainStartAtTheTop() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Zeile 10")
            openLicense()
            back(scenario)
            back(scenario)
            back(scenario)
            waitFor("Zeile 10")

            openLicense()
        }
    }

    @Test
    fun leftThroughTheSummaryOfTheRemindersTheyStartAtTheTopToo() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            waitFor("Zeile 10")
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

            openLicense()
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
