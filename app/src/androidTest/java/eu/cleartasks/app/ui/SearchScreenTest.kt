package eu.cleartasks.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.App
import eu.cleartasks.app.MainActivity
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Task
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Instant
import java.util.UUID

/** In the real app, because the search is about the way there and back as well. */
@RunWith(AndroidJUnit4::class)
class SearchScreenTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = context.applicationContext as App

    /** In every title here and in nothing else the app holds. */
    private val word = "q${UUID.randomUUID().toString().take(6)}"
    private lateinit var lists: List<Long>
    private var first = 0L

    @Before
    fun setUp() = runBlocking {
        app.repository.ensureFirstList("Aufgaben")
        lists = listOf("Eins $word", "Zwei $word").map { app.repository.addList(it) }
        first = add(lists[0], "Milch $word")
        add(lists[1], "Einkaufen", "Brot\nKäse $word")
        app.repository.checkOff(add(lists[1], "Fertig $word"), null)
        Unit
    }

    @After
    fun tearDown() = runBlocking { lists.forEach { app.repository.deleteList(it) } }

    private suspend fun add(list: Long, title: String, note: String = ""): Long {
        val now = Instant.now()
        return app.repository.save(
            Task(
                uid = UUID.randomUUID().toString(), listId = list, title = title, note = note,
                createdAt = now, modifiedAt = now,
            ),
        )
    }

    private fun text(id: Int) = context.getString(id)

    private fun there(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun waitFor(text: String) = compose.waitUntil(5_000) { there(text) }

    private fun circle(title: String) = compose.onNode(isToggleable() and hasContentDescription(title))

    private fun task() = runBlocking { app.repository.task(first) }!!

    private fun search(test: (ActivityScenario<MainActivity>) -> Unit) =
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val today = isSelectable() and hasText(text(R.string.tab_today))
            compose.waitUntil(5_000) { compose.onAllNodes(today).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(today).performClick()
            compose.onNodeWithContentDescription(text(R.string.search)).performClick()
            compose.onNode(hasSetTextAction()).assertIsFocused().performTextInput(word)
            waitFor("Milch $word")
            test(scenario)
        }

    @Test
    fun hitsOfAllListsStayUpToDate() = search {
        waitFor("Einkaufen")
        // The line of the note with the hit, not the first one.
        waitFor("Käse $word")
        assertFalse(there("Brot"))
        waitFor(text(R.string.checked_off))
        waitFor("Fertig $word")
        waitFor("Eins $word")

        compose.onNodeWithText("Milch $word").performClick()
        waitFor(text(R.string.save))
        compose.onNode(hasSetTextAction() and hasText("Milch $word")).performTextReplacement("Butter $word")
        compose.onNodeWithText(text(R.string.save)).performClick()
        waitFor("Butter $word")
        assertFalse(there("Milch $word"))
        compose.onNode(hasSetTextAction() and hasText(word)).assertIsDisplayed()
    }

    @Test
    fun checkingOffCanBeUndoneHere() = search {
        circle("Milch $word").performClick()
        compose.waitUntil(5_000) { task().completedAt != null }
        waitFor(text(R.string.undo))
        compose.onNodeWithText(text(R.string.undo)).performClick()
        compose.waitUntil(5_000) { task().completedAt == null }
    }

    @Test
    fun theQuerySurvivesANewActivityAndBackLeadsToTheTabBefore() = search { scenario ->
        scenario.recreate()
        waitFor("Milch $word")
        compose.onNode(hasSetTextAction() and hasText(word)).assertIsDisplayed()

        compose.onNodeWithContentDescription(text(R.string.back)).performClick()
        compose.waitForIdle()
        compose.onNode(isSelectable() and hasText(text(R.string.tab_today))).assertIsSelected()

        compose.onNodeWithContentDescription(text(R.string.search)).performClick()
        compose.waitForIdle()
        assertFalse(there("Milch $word"))
        compose.onNode(hasSetTextAction() and hasText(word)).assertDoesNotExist()
    }

    @Test
    fun nothingFoundIsSaidAndTheFieldCanBeCleared() = search {
        compose.onNode(hasSetTextAction()).performTextInput("x")
        waitFor(text(R.string.nothing_found))
        compose.onNodeWithContentDescription(text(R.string.clear_search)).performClick()
        compose.waitUntil(5_000) { !there(text(R.string.nothing_found)) }
        compose.onNode(hasSetTextAction()).assertIsFocused()
    }
}
