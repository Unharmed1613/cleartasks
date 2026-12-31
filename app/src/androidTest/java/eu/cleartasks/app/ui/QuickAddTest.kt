package eu.cleartasks.app.ui

import android.Manifest
import android.content.Intent
import android.content.pm.ShortcutManager
import android.os.Build
import android.view.KeyEvent
import android.view.WindowInsets
import android.view.inspector.WindowInspector
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.App
import eu.cleartasks.app.R
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.WidgetChoice
import eu.cleartasks.app.quickadd.QuickAddActivity
import eu.cleartasks.app.quickadd.quickAddIntent
import eu.cleartasks.app.reminders.SystemPermissions
import eu.cleartasks.app.widget.ACTION_QUICK_ADD
import eu.cleartasks.app.widget.WidgetTapActivity
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The sheet for a new task over other apps, as the tile, the shortcut and the widget open it. */
@RunWith(AndroidJUnit4::class)
class QuickAddTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val app = context.applicationContext as App
    private val mark = UUID.randomUUID().toString().take(4)
    private val name = "Liste $mark"
    private val last = "Zuletzt $mark"
    private var list = 0L
    private var lastList = 0L

    @Before
    fun setUp() = runBlocking {
        app.repository.ensureFirstList("Aufgaben")
        list = app.repository.addList(name)
        lastList = app.repository.addList(last)
        app.settings.setLastListId(lastList)
        app.settings.setDefaultListId(null)
        // Asked about by one test only.
        app.settings.setNotificationsAsked(true)
        app.settings.setExactAlarmsExplained(true)
    }

    @After
    fun tearDown() = runBlocking {
        app.settings.setDefaultListId(null)
        listOf(list, lastList).forEach { app.repository.deleteList(it) }
    }

    private fun text(id: Int) = context.getString(id)

    private fun there(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(text: String) = compose.waitUntil(5_000) { there(text) }

    private fun launch(preset: WidgetChoice? = null, test: (ActivityScenario<QuickAddActivity>) -> Unit) =
        ActivityScenario.launch<QuickAddActivity>(quickAddIntent(context, preset)).use {
            waitForSheet()
            test(it)
        }

    private fun waitForSheet() {
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        waitForKeyboard()
    }

    /**
     * Compose does not wait for the keyboard: on its way it moves the sheet, and a tap lands on
     * something else. Without one, as with keys attached, the test goes on after a while.
     */
    private fun waitForKeyboard() {
        fun height() = compose.runOnIdle {
            WindowInspector.getGlobalWindowViews().last().rootWindowInsets?.getInsets(WindowInsets.Type.ime())?.bottom ?: 0
        }
        runCatching { compose.waitUntil(2_000) { height() > 0 } }
        fun top() = compose.onAllNodes(hasSetTextAction()).onFirst().fetchSemanticsNode().positionInWindow.y
        compose.waitUntil(5_000) {
            val before = top()
            Thread.sleep(150)
            top() == before
        }
    }

    private fun ActivityScenario<QuickAddActivity>.ask(intent: Intent) {
        compose.waitForIdle()
        onActivity { instrumentation.callActivityOnNewIntent(it, intent) }
        compose.waitForIdle()
    }

    private fun back() {
        compose.waitForIdle()
        instrumentation.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        compose.waitForIdle()
    }

    private fun ActivityScenario<QuickAddActivity>.waitForEnd() =
        compose.waitUntil(5_000) { state == Lifecycle.State.DESTROYED }

    private fun type(title: String) = compose.onNode(hasSetTextAction()).performTextInput(title)

    private fun find(title: String): Task? =
        runBlocking { app.repository.allTasks.first() }.firstOrNull { it.title == title }

    /** With the keyboard open, a task with a date leaves no room for the button. */
    private fun save() = compose.onNodeWithText(text(R.string.save)).performScrollTo().performClick()

    /** The list that the sheet names. */
    private fun assertChosen(name: String) = waitFor(context.getString(R.string.list_choice, name))

    @Test
    fun savingEndsItAndTheTaskIsInTheListThatWasOpenLast() = launch { scenario ->
        assertChosen(last)
        type("Neu $mark")
        save()
        scenario.waitForEnd()
        val task = find("Neu $mark")!!
        assertEquals(lastList, task.listId)
        assertNull(task.due)
    }

    @Test
    fun enterSavesAndEndsItToo() = launch { scenario ->
        type("Enter $mark")
        compose.onNode(hasSetTextAction()).performImeAction()
        scenario.waitForEnd()
        assertEquals(lastList, find("Enter $mark")!!.listId)
    }

    @Test
    fun thePresetsOfAWidgetHold() {
        launch(WidgetChoice.OfList(list)) { scenario ->
            type("Liste $mark!")
            save()
            scenario.waitForEnd()
        }
        assertEquals(list, find("Liste $mark!")!!.listId)
        assertNull(find("Liste $mark!")!!.due)
        launch(WidgetChoice.Today) { scenario ->
            type("Anruf $mark")
            save()
            scenario.waitForEnd()
        }
        assertEquals(LocalDate.now(), find("Anruf $mark")!!.due?.date)
    }

    @Test
    fun forAListThatIsGoneItIsTheLastOne() = launch(WidgetChoice.OfList(Long.MAX_VALUE)) { assertChosen(last) }

    private fun setDefault(id: Long) = runBlocking { app.settings.setDefaultListId(id) }

    @Test
    fun theDefaultListComesBeforeTheOneOpenLast() {
        setDefault(list)
        launch { assertChosen(name) }
        launch(WidgetChoice.Today) { assertChosen(name) }
    }

    @Test
    fun theListOfAWidgetComesBeforeTheDefaultList() {
        setDefault(list)
        launch(WidgetChoice.OfList(lastList)) { assertChosen(last) }
    }

    @Test
    fun aDeletedDefaultListLeavesItToTheOneOpenLast() {
        setDefault(Long.MAX_VALUE)
        launch { assertChosen(last) }
    }

    @Test
    fun backEndsItAndAsksFirstIfSomethingIsTyped() {
        launch { scenario ->
            back()
            if (scenario.state != Lifecycle.State.DESTROYED) runCatching { back() }
            scenario.waitForEnd()
        }
        launch { scenario ->
            type("Weg $mark")
            // The first one only closes the keyboard, if there is one.
            back()
            if (!there(text(R.string.discard_title))) back()
            waitFor(text(R.string.discard_title))
            compose.onNodeWithText(text(R.string.discard)).performClick()
            scenario.waitForEnd()
        }
        assertNull(find("Weg $mark"))
    }

    @Test
    fun aNewTapLeavesADraftAloneButNotAnUntouchedSheet() = launch { scenario ->
        scenario.ask(quickAddIntent(context, WidgetChoice.OfList(list)))
        waitForSheet()
        assertChosen(name)

        type("Entwurf")
        scenario.ask(quickAddIntent(context))
        compose.onNode(hasSetTextAction() and hasText("Entwurf")).assertExists()
        assertChosen(name)
        assertFalse(there(text(R.string.discard_title)))
    }

    @Test
    fun aDraftOutlivesTurningThePhone() = launch(WidgetChoice.OfList(list)) { scenario ->
        type("Entwurf")
        scenario.recreate()
        waitForSheet()
        compose.onNode(hasSetTextAction() and hasText("Entwurf")).assertExists()
        assertChosen(name)
    }

    @Test
    fun thePermissionsAreAskedForBeforeItEnds() {
        assumeFalse(SystemPermissions(app).exactAlarmsOn)
        // Where notifications are off, exact alarms are not worth a question.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            instrumentation.uiAutomation.grantRuntimePermission(
                context.packageName, Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        runBlocking { app.settings.setExactAlarmsExplained(false) }
        launch(WidgetChoice.Today) { scenario ->
            type("Termin $mark")
            save()
            waitFor(text(R.string.exact_alarms_explanation))
            assertTrue(scenario.state.isAtLeast(Lifecycle.State.STARTED))
            compose.onNodeWithText(text(R.string.later)).performClick()
            scenario.waitForEnd()
        }
    }

    @Test
    fun theShortcutLeadsToTheSheet() {
        val shortcut = context.getSystemService(ShortcutManager::class.java).manifestShortcuts.single()
        assertEquals(text(R.string.add_task), shortcut.shortLabel)
        val component = shortcut.activity!!
        assertEquals(context.packageName, component.packageName)

        val monitor = instrumentation.addMonitor(QuickAddActivity::class.java.name, null, false)
        context.startActivity(
            Intent(ACTION_QUICK_ADD).setClass(context, WidgetTapActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
        val activity = monitor.waitForActivityWithTimeout(5_000)!!
        waitForSheet()
        assertChosen(last)
        instrumentation.runOnMainSync { activity.finish() }
        instrumentation.removeMonitor(monitor)
    }

    @Test
    fun severalLinesAreSavedAndEndIt() = launch { scenario ->
        type("Eins $mark\nZwei $mark")
        waitFor(context.getString(R.string.lines_pasted, 2))
        save()
        scenario.waitForEnd()
        assertEquals(listOf(lastList, lastList), listOf("Eins $mark", "Zwei $mark").map { find(it)!!.listId })
    }

    private fun share(text: String, subject: String? = null) = Intent(Intent.ACTION_SEND).setType("text/plain")
        .setClass(context, QuickAddActivity::class.java)
        .putExtra(Intent.EXTRA_TEXT, text).putExtra(Intent.EXTRA_SUBJECT, subject)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    private fun shown(text: String) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasSetTextAction() and hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun otherAppsCanShareTextWithIt() {
        val found = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_SEND).setType("text/plain").setPackage(context.packageName), 0,
        )
        assertEquals(listOf(QuickAddActivity::class.java.name), found.map { it.activityInfo.name })
    }

    @Test
    fun whatIsSharedBecomesATaskAsItIsWritten() {
        ActivityScenario.launch<QuickAddActivity>(share("https://example.org/$mark", "Morgen #neu $mark")).use {
            shown("Morgen #neu $mark")
            shown("https://example.org/$mark")
            assertNull(find("Morgen #neu $mark"))
            save()
            it.waitForEnd()
        }
        val task = find("Morgen #neu $mark")!!
        assertEquals("https://example.org/$mark", task.note)
        assertEquals(emptyList<String>(), task.tags)
        assertNull(task.due)
        assertEquals(lastList, task.listId)
    }

    @Test
    fun withoutATextThereIsNothingToAdd() {
        val file = share("").apply { removeExtra(Intent.EXTRA_TEXT) }
        ActivityScenario.launch<QuickAddActivity>(file).use { it.waitForEnd() }
    }

    @Test
    fun sharingOverADraftAsksFirst() = launch { scenario ->
        type("Entwurf")
        scenario.ask(share("Geteilt $mark"))
        waitFor(text(R.string.discard_title))
        compose.onNodeWithText(text(R.string.cancel)).performClick()
        shown("Entwurf")
        scenario.ask(share("Geteilt $mark"))
        waitFor(text(R.string.discard_title))
        compose.onNodeWithText(text(R.string.discard)).performClick()
        shown("Geteilt $mark")
        // The scenario knows its activity by the intent that it was launched with.
        scenario.onActivity { it.intent = quickAddIntent(context) }
    }

    private fun shop() = runBlocking { app.repository.addList("Markt $mark", ListKind.SHOPPING) }

    private fun choose(from: String, to: String) {
        compose.onNodeWithText(context.getString(R.string.list_choice, from)).performScrollTo().performClick()
        compose.onNodeWithText(to).performScrollTo().performClick()
        assertChosen(to)
    }

    @Test
    fun severalGoodsOneAfterTheOther() {
        val shop = shop()
        try {
            launch(WidgetChoice.OfList(shop)) { scenario ->
                waitFor(text(R.string.goods_hint))
                type("Milch $mark")
                compose.onNode(hasSetTextAction()).performImeAction()
                type("Brot $mark")
                compose.onNode(hasSetTextAction()).performImeAction()
                compose.waitUntil(5_000) { find("Brot $mark") != null }
                assertTrue(scenario.state.isAtLeast(Lifecycle.State.STARTED))
                type("Tee $mark")
                save()
                scenario.waitForEnd()
            }
            assertEquals(
                listOf(shop, shop, shop), listOf("Milch", "Brot", "Tee").map { find("$it $mark")!!.listId },
            )
        } finally {
            runBlocking { app.repository.deleteList(shop) }
        }
    }

    @Test
    fun whatIsChosenRestsWhileTheListIsAShoppingList() {
        // Dates are recognized in the language of the app.
        val tomorrow = text(R.string.tomorrow).lowercase()
        val shop = shop()
        try {
            launch(WidgetChoice.OfList(list)) { scenario ->
                type("Kuchen $mark $tomorrow")
                compose.onNodeWithText(text(R.string.important)).performClick()
                choose(name, "Markt $mark")
                waitFor(text(R.string.goods_hint))
                compose.onNode(hasSetTextAction() and hasText("Kuchen $mark $tomorrow")).assertExists()
                compose.onAllNodes(hasText(text(R.string.important))).assertCountEquals(0)
                scenario.recreate()
                waitFor(text(R.string.goods_hint))
                choose("Markt $mark", name)
                save()
                scenario.waitForEnd()
            }
            val task = find("Kuchen $mark")!!
            assertTrue(task.important)
            assertEquals(LocalDate.now().plusDays(1), task.due?.date)
        } finally {
            runBlocking { app.repository.deleteList(shop) }
        }
    }
}
