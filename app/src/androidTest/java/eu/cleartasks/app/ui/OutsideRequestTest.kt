package eu.cleartasks.app.ui

import android.content.Intent
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.App
import eu.cleartasks.app.MainActivity
import eu.cleartasks.app.R
import eu.cleartasks.app.core.WidgetChoice
import eu.cleartasks.app.widget.newTaskIntent
import eu.cleartasks.app.widget.openTabIntent
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.util.UUID

/** What a widget starts the app with. */
@RunWith(AndroidJUnit4::class)
class OutsideRequestTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val app = context.applicationContext as App
    private val name = "Liste ${UUID.randomUUID().toString().take(4)}"
    private val other = "Andere ${UUID.randomUUID().toString().take(4)}"
    private var list = 0L
    private var otherList = 0L

    @Before
    fun setUp() = runBlocking {
        app.repository.ensureFirstList("Aufgaben")
        list = app.repository.addList(name)
        otherList = app.repository.addList(other)
        app.settings.setLastListId(otherList)
    }

    @After
    fun tearDown() = runBlocking {
        listOf(list, otherList).forEach { app.repository.deleteList(it) }
    }

    private fun text(id: Int) = context.getString(id)

    private fun there(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(text: String) = compose.waitUntil(5_000) { there(text) }

    /** The sheet has chips named like the tabs, so it must be closed. */
    private fun tab(name: String): SemanticsNodeInteraction = compose.onNode(isSelectable() and hasText(name))

    private fun launch(intent: Intent, test: (ActivityScenario<MainActivity>) -> Unit) =
        ActivityScenario.launch<MainActivity>(intent).use {
            waitFor(name)
            compose.waitForIdle()
            test(it)
        }

    private fun open(test: (ActivityScenario<MainActivity>) -> Unit) =
        launch(Intent(context, MainActivity::class.java), test)

    private fun ActivityScenario<MainActivity>.ask(intent: Intent) {
        compose.waitForIdle()
        onActivity { instrumentation.callActivityOnNewIntent(it, intent) }
        compose.waitForIdle()
    }

    private fun waitForSheet() = compose.waitUntil(5_000) {
        compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
    }

    private fun save(title: String) = runBlocking {
        compose.onNode(hasSetTextAction()).performTextInput(title)
        compose.onNodeWithText(text(R.string.save)).performClick()
        compose.waitUntil(5_000) { runBlocking { app.repository.allTasks.first() }.any { it.title == title } }
        app.repository.allTasks.first().first { it.title == title }
    }

    private val toList = WidgetChoice.OfList(0)

    @Test
    fun theHeadingOpensItsTabFromEverywhere() = launch(openTabIntent(context, toList.copy(list))) { scenario ->
        tab(name).assertIsSelected()

        compose.onNodeWithContentDescription(text(R.string.search)).performClick()
        waitForSheet()
        scenario.ask(openTabIntent(context, WidgetChoice.Today))
        tab(text(R.string.tab_today)).assertIsSelected()

        compose.onNodeWithContentDescription(text(R.string.more_options)).performClick()
        compose.onNodeWithText(text(R.string.settings)).performClick()
        waitFor(text(R.string.export_data))
        scenario.ask(openTabIntent(context, toList.copy(otherList)))
        tab(other).assertIsSelected()
    }

    @Test
    fun theHeadingAsksBeforeAChangedDraftGoes() = open { scenario ->
        compose.onNodeWithContentDescription(text(R.string.add_task)).performClick()
        waitForSheet()
        compose.onNode(hasSetTextAction()).performTextInput("Entwurf")
        scenario.ask(openTabIntent(context, toList.copy(list)))
        waitFor(text(R.string.discard_title))
    }

    @Test
    fun plusOpensAnEmptySheetForTheList() = launch(newTaskIntent(context, toList.copy(list))) {
        waitForSheet()
        val task = save("Neu $name")
        assertEquals(list, task.listId)
        assertEquals(null, task.due)
        compose.waitForIdle()
        tab(name).assertIsSelected()
    }

    @Test
    fun plusOnTodayPresetsTheDateOnce() = launch(newTaskIntent(context, WidgetChoice.Today)) { scenario ->
        waitForSheet()
        assertEquals(LocalDate.now(), save("Paket $name").due?.date)
        compose.waitForIdle()
        scenario.recreate()
        Thread.sleep(500)
        compose.waitForIdle()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
    }

    @Test
    fun plusLeavesADraftAloneButNotAnUntouchedSheet() = open { scenario ->
        compose.onNodeWithContentDescription(text(R.string.add_task)).performClick()
        waitForSheet()
        // Untouched: it makes way for the one of the list.
        scenario.ask(newTaskIntent(context, toList.copy(list)))
        waitForSheet()
        compose.onAllNodes(isSelectable() and hasText(name)).onLast().assertIsSelected()

        compose.onNode(hasSetTextAction()).performTextInput("Entwurf")
        scenario.ask(newTaskIntent(context, WidgetChoice.Today))
        compose.onNode(hasSetTextAction() and hasText("Entwurf")).assertExists()
        assertEquals(false, there(text(R.string.discard_title)))
    }

    @Test
    fun aDeletedListOpensOnlyTheApp() = launch(newTaskIntent(context, toList.copy(Long.MAX_VALUE))) { scenario ->
        Thread.sleep(500)
        compose.waitForIdle()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        scenario.ask(openTabIntent(context, toList.copy(Long.MAX_VALUE)))
        tab(other).assertIsSelected()
    }
}
