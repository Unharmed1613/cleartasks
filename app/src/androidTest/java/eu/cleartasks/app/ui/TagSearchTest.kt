package eu.cleartasks.app.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.App
import eu.cleartasks.app.MainActivity
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Task
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** In the real app, because a tag leads from the main screen to the search. */
@RunWith(AndroidJUnit4::class)
class TagSearchTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = context.applicationContext as App

    /** In the names of all lists, tasks and tags here and in nothing else the app holds. */
    private val word = "q${UUID.randomUUID().toString().take(6)}"
    private val family = "Fam$word"
    private val travel = "Rei$word"
    private var list = 0L
    private val ids = mutableListOf<Long>()

    @Before
    fun setUp() = runBlocking {
        app.repository.ensureFirstList("Aufgaben")
        list = app.repository.addList("L$word")
        add("Oma $word", family, travel)
        add("Zoo $word", family)
        add("Ohne $word")
    }

    @After
    fun tearDown() = runBlocking { app.repository.deleteList(list); Unit }

    private suspend fun add(title: String, vararg tags: String) {
        val now = Instant.now()
        ids += app.repository.save(
            Task(
                uid = UUID.randomUUID().toString(), listId = list, title = title, tags = tags.toList(),
                createdAt = now, modifiedAt = now,
            ),
        )
    }

    private fun tags() = runBlocking { ids.map { app.repository.task(it)!!.tags } }
    private fun text(id: Int) = context.getString(id)
    private fun nodes(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes()
    private fun there(text: String) = nodes(text).isNotEmpty()
    private fun waitFor(text: String) = compose.waitUntil(5_000) { there(text) }
    private fun waitUntilGone(text: String) = compose.waitUntil(5_000) { !there(text) }
    private fun tap(id: Int) = compose.onNodeWithText(text(id)).performClick()
    private fun chosen(tag: String) = compose.onNode(hasText("#$tag") and hasClickAction() and hasContentDescription(text(R.string.remove_tag)))

    private fun inApp(test: (ActivityScenario<MainActivity>) -> Unit) =
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val tab = isSelectable() and hasText("L$word")
            compose.waitUntil(5_000) { compose.onAllNodes(tab).fetchSemanticsNodes().isNotEmpty() }
            compose.onNode(tab).performScrollTo().performClick()
            waitFor("Zoo $word")
            test(scenario)
        }

    private fun inSearch(test: (ActivityScenario<MainActivity>) -> Unit) = inApp { scenario ->
        compose.onNodeWithContentDescription(text(R.string.search)).performClick()
        waitFor("#$family")
        test(scenario)
    }

    @Test
    fun aTagOfARowOpensTheSearchWithIt() = inApp { scenario ->
        compose.onNodeWithText("#$travel").performClick()
        waitUntilGone("Zoo $word")
        compose.onNodeWithText("Oma $word").assertIsDisplayed()
        chosen(travel).assertIsDisplayed()

        scenario.recreate()
        waitFor("Oma $word")
        chosen(travel).assertIsDisplayed()

        // From within the search only the new one counts, and nothing that was typed.
        compose.onNode(hasSetTextAction()).performTextInput("Oma")
        waitFor("Oma $word")
        compose.onNode(hasText("#$family") and hasClickAction()).performClick()
        waitFor("Zoo $word")
        chosen(travel).assertDoesNotExist()
        compose.onNode(hasSetTextAction() and hasText("Oma")).assertDoesNotExist()

        // The next search starts empty.
        compose.onNodeWithContentDescription(text(R.string.back)).performClick()
        waitFor("Ohne $word")
        compose.onNodeWithContentDescription(text(R.string.search)).performClick()
        waitFor("#$family")
        chosen(family).assertDoesNotExist()
    }

    @Test
    fun tagsAndWordsNarrowTheSearch() = inSearch {
        compose.onNodeWithText("#$family").performClick()
        waitFor("Zoo $word")
        assertTrue(there("Oma $word"))
        assertFalse(there("Ohne $word"))
        compose.onNode(hasSetTextAction()).performTextInput("oma")
        waitUntilGone("Zoo $word")
        compose.onNode(hasSetTextAction()).performTextReplacement("")
        waitFor("Zoo $word")
        chosen(family).performClick()
        waitUntilGone("Zoo $word")
        compose.onNodeWithText("#$family").assertIsDisplayed()
    }

    private fun menu(tag: String) {
        compose.onNodeWithText("#$tag").performTouchInput { longClick() }
        waitFor(text(R.string.rename))
    }

    @Test
    fun aTagIsRenamed() = inSearch {
        menu(family)
        tap(R.string.rename)
        val name = compose.onNode(hasSetTextAction() and hasText(family))
        name.performTextReplacement("!!")
        compose.onNodeWithText(text(R.string.save)).assertIsNotEnabled()
        compose.onNode(hasSetTextAction() and hasText("!!")).performTextReplacement("Neu$word")
        tap(R.string.save)
        waitFor("#Neu$word")
        assertEquals(listOf(listOf("Neu$word", travel), listOf("Neu$word"), emptyList()), tags())
    }

    @Test
    fun joiningTagsAsksFirst() = inSearch {
        menu(travel)
        tap(R.string.rename)
        compose.onNode(hasSetTextAction() and hasText(travel)).performTextReplacement(family.lowercase())
        tap(R.string.save)
        waitFor(context.getString(R.string.merge_tags_text, "#$travel", "#$family", 1))
        assertEquals(listOf(family, travel), tags().first())
        tap(R.string.merge)
        compose.waitUntil(5_000) { tags() == listOf(listOf(family), listOf(family), emptyList<String>()) }
    }

    @Test
    fun deletingATagAsksFirst() = inSearch {
        menu(family)
        tap(R.string.delete)
        val question = context.getString(R.string.delete_tag_text, "#$family", 2)
        waitFor(question)
        tap(R.string.cancel)
        waitUntilGone(question)
        assertEquals(listOf(family), tags()[1])

        menu(family)
        tap(R.string.delete)
        waitFor(question)
        tap(R.string.delete)
        waitUntilGone("#$family")
        assertEquals(listOf(listOf(travel), emptyList(), emptyList()), tags())
    }

    @Test
    fun aScreenReaderFindsTheActions() = inSearch {
        val node = compose.onNodeWithText("#$family").fetchSemanticsNode()
        assertEquals(
            listOf(text(R.string.rename), text(R.string.delete)),
            node.config[SemanticsActions.CustomActions].map { it.label },
        )
    }
}
