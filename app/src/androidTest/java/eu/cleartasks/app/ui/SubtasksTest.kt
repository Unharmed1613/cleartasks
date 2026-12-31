package eu.cleartasks.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasImeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.withKeyDown
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import eu.cleartasks.app.ui.edit.EditSheet
import eu.cleartasks.app.ui.edit.EditViewModel
import eu.cleartasks.app.ui.home.HomeScreen
import eu.cleartasks.app.ui.home.HomeViewModel
import eu.cleartasks.app.ui.search.SearchScreen
import eu.cleartasks.app.ui.search.SearchViewModel
import eu.cleartasks.app.ui.theme.ClearTasksTheme
import java.io.File
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Subtasks in the rows and in the sheet. */
@RunWith(AndroidJUnit4::class)
class SubtasksTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val now = ZonedDateTime.parse("2026-12-22T12:00+01:00[Europe/Berlin]")

    private lateinit var db: TasksDb
    private lateinit var repository: TaskRepository
    private lateinit var home: HomeViewModel
    private lateinit var edit: EditViewModel
    private var list = 0L
    private var searching by mutableStateOf(false)

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        val settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        repository = TaskRepository(db, settings, { now }, onChanged = {})
        list = runBlocking { repository.addList("Privat") }
        home = HomeViewModel(repository, settings, { now }, "Aufgaben")
        edit = EditViewModel(repository, settings, { now }, SavedStateHandle(), language = { "de" })
        val search = SearchViewModel(repository, SavedStateHandle(mapOf("query" to "pass")))
        compose.setContent {
            WithoutKeyboard {
                ClearTasksTheme(darkTheme = false) {
                    if (searching) SearchScreen(search, home, edit::open, onBack = { searching = false })
                    else HomeScreen(home, onAddTask = {}, onOpenTask = edit::open)
                    EditSheet(edit, onDelete = {})
                }
            }
        }
    }

    @After
    fun tearDown() {
        // It would go on reading.
        compose.runOnUiThread { home.viewModelScope.cancel() }
        db.close()
        scope.cancel()
        file.delete()
    }

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private fun add(date: String? = null, vararg subtasks: String = arrayOf("Koffer holen", "Pass suchen")): Long {
        val at = now.toInstant()
        val id = runBlocking {
            repository.save(
                Task(
                    uid = UUID.randomUUID().toString(), listId = list, title = "Urlaub", createdAt = at, modifiedAt = at,
                    due = date?.let { Due(LocalDate.parse(it)) },
                    subtasks = subtasks.map { Subtask(it, it, null, at, at) },
                ),
            )
        }
        waitFor("Urlaub")
        return id
    }

    private fun stored(id: Long) = runBlocking { repository.task(id) }!!

    private fun waitFor(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty() }

    private fun there(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()

    private fun count(done: Int, all: Int) = compose.onNodeWithContentDescription(text(R.string.subtasks_done, done, all))

    private fun waitForDone(id: Long, vararg done: Boolean) =
        compose.waitUntil(5_000) { stored(id).subtasks.map { it.completedAt != null } == done.toList() }

    private fun toggle(title: String) = compose.onNode(isToggleable() and hasText(title)).performClick()

    private fun unfoldAndCheckOff(id: Long) {
        assertEquals(false, there("Pass suchen") && !searching)
        count(0, 2).performClick()
        waitFor("Koffer holen")
        assertNull(edit.editor)

        toggle("Pass suchen")
        waitForDone(id, false, true)
        // The second tap opens it again, at once and without a word at the bottom.
        toggle("Pass suchen")
        waitForDone(id, false, false)
        assertEquals(false, there(text(R.string.undo)))
        assertNull(stored(id).completedAt)

        count(0, 2).performClick()
        compose.waitForIdle()
        assertEquals(false, there("Koffer holen"))
    }

    @Test
    fun inAList() {
        val id = add()
        unfoldAndCheckOff(id)
        compose.onNodeWithText("Urlaub").performClick()
        waitFor(text(R.string.edit_task))
    }

    @Test
    fun inToday() {
        val id = add("2026-12-22")
        compose.onNode(isSelectable() and hasText(text(R.string.tab_today))).performClick()
        waitFor("Urlaub")
        unfoldAndCheckOff(id)
    }

    @Test
    fun inUpcoming() {
        val id = add("2026-12-24")
        compose.onNode(isSelectable() and hasText(text(R.string.tab_upcoming))).performClick()
        waitFor("Urlaub")
        unfoldAndCheckOff(id)
    }

    @Test
    fun inTheSearchWhichNamesTheSubtaskItFound() {
        val id = add()
        searching = true
        waitFor("Urlaub")
        waitFor("Pass suchen")
        unfoldAndCheckOff(id)
        assertTrue(there("Pass suchen"))
    }

    @Test
    fun theCountCanBeHitWithAFinger() {
        add()
        val size = count(0, 2).fetchSemanticsNode().size
        val least = with(compose.density) { 48.dp.roundToPx() }
        assertTrue("$size", size.height >= least && size.width >= least)
    }

    @Test
    fun theSubtasksOfADoneTaskAreOnlySeen() {
        val id = add()
        runBlocking { repository.checkOff(id, null) }
        val done = text(R.string.done_count, 1)
        waitFor(done)
        compose.onNodeWithText(done).performClick()
        waitFor("Urlaub")
        count(2, 2).performClick()
        waitFor("Pass suchen")
        compose.onNode(isToggleable() and hasText("Pass suchen")).assertIsNotEnabled()
    }

    // The sheet

    private fun fields() = compose.onAllNodes(hasSetTextAction() and hasImeAction(ImeAction.Next))

    private fun field(index: Int) = fields()[index]

    private fun drafts() = edit.editor!!.draft.subtasks.map { it.title }

    private fun open(id: Long) {
        compose.runOnUiThread { edit.open(id) }
        waitFor(text(R.string.edit_task))
        compose.waitForIdle()
    }

    private fun save() {
        compose.onNodeWithText(text(R.string.save)).performScrollTo().performClick()
        compose.waitUntil(5_000) { edit.editor == null && !edit.saving }
    }

    @Test
    fun enterGoesOnToTheNextOneAndAHalfTypedOneIsSaved() {
        val id = add(subtasks = emptyArray())
        open(id)
        compose.onNodeWithText(text(R.string.add_subtask)).performScrollTo().performClick()
        field(0).assertIsFocused().performTextInput("Koffer")
        field(0).performImeAction()
        field(1).assertIsFocused()
        // An empty one makes no further one.
        field(1).performImeAction()
        assertEquals(2, drafts().size)
        field(1).performTextInput("Pas")
        assertTrue(edit.editor!!.changed)
        save()
        assertEquals(listOf("Koffer", "Pas"), stored(id).subtasks.map { it.title })
    }

    @Test
    fun severalLinesBecomeSeveralSubtasks() {
        val id = add()
        open(id)
        field(1).performScrollTo().performTextInput("\n Hund \n\nPost")
        compose.waitForIdle()
        assertEquals(listOf("Koffer holen", "Pass suchen", "Hund", "Post"), drafts())
        field(3).assertIsFocused()

        compose.onNodeWithContentDescription(text(R.string.delete_subtask, "Hund")).performScrollTo().performClick()
        save()
        assertEquals(listOf("Koffer holen", "Pass suchen", "Post"), stored(id).subtasks.map { it.title })
    }

    @Test
    fun aRealKeyboardAddsAndPastesToo() {
        open(add())
        field(1).performScrollTo().performClick()
        field(1).performKeyInput { pressKey(Key.Enter) }
        compose.waitForIdle()
        assertEquals(listOf("Koffer holen", "Pass suchen", ""), drafts())

        compose.runOnUiThread {
            compose.activity.getSystemService(ClipboardManager::class.java)
                .setPrimaryClip(ClipData.newPlainText("", "Hund\nPost"))
        }
        field(2).assertIsFocused().performKeyInput { withKeyDown(Key.CtrlLeft) { pressKey(Key.V) } }
        compose.waitUntil(5_000) { drafts().size == 4 }
        assertEquals(listOf("Koffer holen", "Pass suchen", "Hund", "Post"), drafts())
    }

    @Test
    fun moreThanATaskCanHoldIsNotTaken() {
        val id = add(subtasks = Array(99) { "S$it" })
        open(id)
        field(0).performScrollTo().performTextInput("\na\nb")
        compose.waitForIdle()
        assertEquals(99, drafts().size)
        assertEquals("S0", drafts().first())
        assertTrue(there(text(R.string.subtasks_full, 100)))

        field(0).performTextInput("\na")
        compose.waitForIdle()
        assertEquals(100, drafts().size)
        assertEquals(false, there(text(R.string.subtasks_full, 100)))
        assertEquals(0, compose.onAllNodesWithText(text(R.string.add_subtask), substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun aFingerMovesASubtask() {
        val id = add(subtasks = arrayOf("A", "B", "C"))
        open(id)
        field(2).performScrollTo()
        val from = field(0).fetchSemanticsNode().boundsInRoot
        val row = field(1).fetchSemanticsNode().boundsInRoot.top - from.top
        // The handle stands before the field.
        val handle = Offset(-24 * compose.density.density, from.height / 2)
        field(0).performTouchInput { down(handle) }
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
        repeat(10) { field(0).performTouchInput { moveBy(Offset(0f, row * 0.2f), delayMillis = 32) } }
        compose.waitForIdle()
        assertEquals(listOf("A", "B", "C"), drafts())
        field(0).performTouchInput { up() }
        compose.waitUntil(5_000) { drafts() == listOf("B", "C", "A") }
        save()
        assertEquals(listOf("B", "C", "A"), stored(id).subtasks.map { it.title })
    }

    @Test
    fun aScreenReaderMovesASubtask() {
        val id = add(subtasks = arrayOf("A", "B"))
        open(id)
        fun actions(index: Int) = field(index).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf(text(R.string.move_down)), actions(0).map { it.label })
        compose.runOnUiThread { actions(1).single { it.label == text(R.string.move_up) }.action() }
        compose.waitForIdle()
        assertEquals(listOf("B", "A"), drafts())
    }
}
