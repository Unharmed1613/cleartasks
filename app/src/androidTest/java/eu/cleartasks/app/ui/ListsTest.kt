package eu.cleartasks.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import eu.cleartasks.app.ui.home.HomeScreen
import eu.cleartasks.app.ui.home.HomeTab
import eu.cleartasks.app.ui.home.HomeViewModel
import eu.cleartasks.app.ui.theme.ClearTasksTheme
import java.io.File
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Managing and sorting lists on the main screen, over a database in memory. */
@RunWith(AndroidJUnit4::class)
class ListsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val now = ZonedDateTime.of(LocalDateTime.parse("2026-12-22T12:00"), ZoneId.of("Europe/Berlin"))

    private lateinit var db: TasksDb
    private lateinit var settings: Settings
    private lateinit var repository: TaskRepository
    private lateinit var model: HomeViewModel
    private var list = 0L

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        repository = TaskRepository(db, settings, { now }, onChanged = {})
        list = runBlocking { repository.addList("Privat") }
    }

    @After
    fun tearDown() {
        // It would go on reading.
        compose.runOnUiThread { models.forEach { it.viewModelScope.cancel() } }
        db.close()
        scope.cancel()
        file.delete()
    }

    private val models = mutableListOf<HomeViewModel>()

    private fun viewModel() = HomeViewModel(repository, settings, { now }, "Aufgaben")
        .also { models += it }

    private fun show() {
        model = viewModel()
        compose.setContent {
            ClearTasksTheme(darkTheme = false) { HomeScreen(model, onAddTask = {}, onOpenTask = {}) }
        }
        waitFor("Privat")
    }

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private fun question(name: String, count: Int) =
        context.resources.getQuantityString(R.plurals.delete_list_text, count, name, count)

    private fun lists(): List<TaskList> = runBlocking { repository.lists.first() }

    private fun addList(name: String) = runBlocking { repository.addList(name) }

    /** [age] in seconds, so that newest and oldest are not by chance. */
    private fun add(title: String, listId: Long = list, age: Long = 0) = runBlocking {
        repository.save(
            Task(
                uid = "$listId $title",
                listId = listId,
                title = title,
                createdAt = now.toInstant().minusSeconds(age),
                modifiedAt = now.toInstant(),
            ),
        )
    }

    private fun waitFor(text: String) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun tab(name: String) = compose.onNode(isSelectable() and hasText(name))

    private fun openMenu() {
        compose.tapButton(text(R.string.more_options))
    }

    private fun choose(entry: Int) {
        openMenu()
        compose.onNodeWithText(text(entry)).performClick()
    }

    private fun nameField() = compose.onNode(hasSetTextAction())

    private fun save() = compose.onNodeWithText(text(R.string.save))

    private fun waitForSelected(name: String) = compose.waitUntil(5_000) {
        compose.onAllNodes(isSelectable() and hasText(name) and isSelected())
            .fetchSemanticsNodes().isNotEmpty()
    }

    private fun top(title: String) = compose.onNodeWithText(title).fetchSemanticsNode().positionInRoot.y

    private fun sortBy(order: Int) {
        choose(R.string.sort)
        compose.onNodeWithText(text(order)).performClick()
        compose.waitForIdle()
    }

    @Test
    fun aNewListIsSelected() {
        show()

        choose(R.string.new_list)
        nameField().performTextInput("  Arbeit ")
        save().performClick()

        waitForSelected("Arbeit")
        assertEquals(listOf("Privat", "Arbeit"), lists().map { it.name })
    }

    @Test
    fun anEmptyNameCannotBeSaved() {
        show()
        choose(R.string.new_list)
        save().assertIsNotEnabled()

        nameField().performTextInput("   ")
        save().assertIsNotEnabled()
        nameField().performImeAction()
        compose.waitForIdle()

        nameField().assertIsDisplayed()
        assertEquals(1, lists().size)
    }

    @Test
    fun enterRenamesTheOpenList() {
        show()
        choose(R.string.rename_list)
        nameField().assert(hasText("Privat"))
        nameField().assert(hasText(text(R.string.list_name)))
        save().assertIsEnabled()

        nameField().performTextReplacement(" Daheim ")
        nameField().performImeAction()

        waitFor("Daheim")
        compose.onNode(hasSetTextAction()).assertDoesNotExist()
        assertEquals(listOf("Daheim"), lists().map { it.name })
    }

    @Test
    fun twoListsKeepTheirOwnSortOrder() {
        val work = addList("Arbeit")
        add("Birne", age = 1)
        add("Apfel", age = 2)
        add("Zug", work, age = 2)
        add("Auto", work, age = 1)
        show()
        waitFor("Apfel")

        sortBy(R.string.sort_title)
        compose.waitUntil(5_000) { top("Apfel") < top("Birne") }
        tab("Arbeit").performClick()
        waitFor("Zug")
        sortBy(R.string.sort_oldest)
        compose.waitUntil(5_000) { top("Zug") < top("Auto") }
        tab("Privat").performClick()
        waitFor("Apfel")

        assertTrue(top("Apfel") < top("Birne"))
        assertEquals(listOf(SortOrder.TITLE, SortOrder.OLDEST), lists().map { it.sortOrder })
        choose(R.string.sort)
        compose.onNode(isSelectable() and hasText(text(R.string.sort_title))).assertIsSelected()
    }

    @Test
    fun aNewSortOrderStartsAtTheTop() {
        // Newest first by default, so "Task 10" is the first one there and near the top by title.
        repeat(40) { add("Task ${it + 10}", age = it.toLong()) }
        show()
        waitFor("Task 10")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(25)

        sortBy(R.string.sort_oldest)

        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Task 49")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Task 49").assertIsDisplayed()
    }

    @Test
    fun deletingAsksWithAllTasksAndThenSelectsTheFirstList() {
        val work = addList("Arbeit")
        add("Offen", work)
        val done = add("Fertig", work)
        runBlocking { repository.checkOff(done, null) }
        show()
        tab("Arbeit").performClick()
        waitFor("Offen")

        choose(R.string.delete_list)
        compose.onNodeWithText(question("Arbeit", 2)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.cancel)).performClick()
        assertEquals(2, lists().size)
        choose(R.string.delete_list)
        compose.onNodeWithText(text(R.string.delete)).performClick()

        waitForSelected("Privat")
        assertEquals(listOf("Privat"), lists().map { it.name })
        compose.waitUntil(5_000) { runBlocking { settings.lastListId.first() } == list }
    }

    @Test
    fun anEmptyListIsAskedAboutWithoutANumber() {
        addList("Arbeit")
        show()
        waitFor("Arbeit")

        choose(R.string.delete_list)

        compose.onNodeWithText(text(R.string.delete_list_empty, "Privat")).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.delete)).performClick()
        waitForSelected("Arbeit")
    }

    @Test
    fun theLastListCannotBeDeleted() {
        show()

        openMenu()

        compose.onNodeWithText(text(R.string.delete_list)).assertIsNotEnabled()
    }

    private fun top(id: Int) = compose.onNodeWithText(text(id)).fetchSemanticsNode().positionInRoot.y

    private fun assertOrder(vararg ids: Int) = ids.toList().zipWithNext { above, below ->
        assertTrue("${text(above)} above ${text(below)}", top(above) < top(below))
    }

    @Test
    fun thePagesOfTheAppFollowTheListsInListsAndToday() {
        show()
        openMenu()
        assertOrder(R.string.new_list, R.string.settings, R.string.permissions, R.string.data)
        compose.onNodeWithText(text(R.string.data)).performClick()

        tab(text(R.string.tab_today)).performClick()
        waitFor(text(R.string.empty_today))
        openMenu()
        assertOrder(R.string.new_list, R.string.settings, R.string.permissions, R.string.data)
    }

    @Test
    fun theTitleIsNotTheNameOfTheApp() {
        show()

        compose.onNodeWithText(text(R.string.home_title)).assertIsDisplayed()
        compose.onNodeWithText(text(R.string.app_name)).assertDoesNotExist()
    }

    @Test
    fun todayOffersNoActionsOnAList() {
        show()
        tab(text(R.string.tab_today)).performClick()
        waitFor(text(R.string.empty_today))

        openMenu()

        compose.onNodeWithText(text(R.string.new_list)).assertIsDisplayed()
        listOf(R.string.sort, R.string.rename_list, R.string.delete_list).forEach {
            compose.onNodeWithText(text(it)).assertDoesNotExist()
        }
    }

    @Test
    fun aDeletedLastListGivesTheFirstOne() {
        runBlocking {
            val work = repository.addList("Arbeit")
            settings.setLastListId(work)
            repository.deleteList(work)
        }

        show()

        waitForSelected("Privat")
    }

    @Test
    fun theUndoOfATaskGoesWithItsDeletedList() {
        val work = addList("Arbeit")
        add("Weg", work)
        show()
        tab("Arbeit").performClick()
        waitFor("Weg")
        compose.onNode(isToggleable() and hasContentDescription("Weg")).performClick()
        waitFor(text(R.string.undo))

        choose(R.string.delete_list)
        compose.onNodeWithText(text(R.string.delete)).performClick()

        waitForSelected("Privat")
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(text(R.string.undo))).fetchSemanticsNodes().isEmpty()
        }
        assertEquals(1, lists().size)
        assertEquals(emptyList<Task>(), runBlocking { repository.tasks(work).first() })
    }

    @Test
    fun theUndoOfADeletedTaskGoesWithItsDeletedList() {
        val work = addList("Arbeit")
        val id = add("Weg", work)
        show()
        tab("Arbeit").performClick()
        waitFor("Weg")
        compose.runOnUiThread { model.delete(id) }
        waitFor(text(R.string.undo))

        choose(R.string.delete_list)
        compose.onNodeWithText(text(R.string.delete)).performClick()

        waitForSelected("Privat")
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(text(R.string.undo))).fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun theTypedNameSurvivesRestoring() {
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            ClearTasksTheme {
                val restored = remember { viewModel() }
                HomeScreen(restored, onAddTask = {}, onOpenTask = {})
            }
        }
        waitFor("Privat")
        choose(R.string.rename_list)
        nameField().performTextReplacement("Halb")

        restoration.emulateSavedInstanceStateRestore()

        waitFor("Halb")
        nameField().assert(hasText("Halb"))
    }

    @Test
    fun aDialogAboutAListGoesWhenAnotherOneOpens() {
        val work = addList("Arbeit")
        show()
        waitFor("Arbeit")
        choose(R.string.delete_list)

        compose.runOnUiThread { model.select(HomeTab.OfList(work)) }

        waitForSelected("Arbeit")
        compose.onAllNodes(hasText(text(R.string.delete))).assertCountEquals(0)
    }

    @Test
    fun theQuestionAboutDoneTasksGoesWhenAnotherListOpens() {
        val work = addList("Arbeit")
        val mine = add("Meins")
        val theirs = add("Deins", work)
        runBlocking {
            repository.checkOff(mine, null)
            repository.checkOff(theirs, null)
        }
        show()
        waitFor(text(R.string.done_count, 1))
        compose.onNodeWithText(text(R.string.done_count, 1)).performClick()
        compose.onNodeWithText(text(R.string.clear_done)).performClick()

        compose.runOnUiThread { model.select(HomeTab.OfList(work)) }

        waitForSelected("Arbeit")
        compose.onAllNodes(hasText(text(R.string.clear_done_title))).assertCountEquals(0)
        compose.runOnUiThread { model.select(HomeTab.OfList(list)) }
        waitForSelected("Privat")
        compose.onAllNodes(hasText(text(R.string.clear_done_title))).assertCountEquals(0)
    }

    @Test
    fun whatADialogDoesIsAboutItsOwnListNotTheOpenOne() {
        val work = addList("Arbeit")
        val spare = addList("Ablage")
        val mine = add("Meins")
        val theirs = add("Deins", work)
        runBlocking {
            repository.checkOff(mine, null)
            repository.checkOff(theirs, null)
        }
        show()
        waitForSelected("Privat")

        compose.runOnUiThread {
            model.clearDone(work)
            model.renameList(work, "Buero")
            model.setSortOrder(work, SortOrder.TITLE)
            model.setListColor(work, ListColor.RED)
            model.deleteList(spare)
        }

        compose.waitUntil(5_000) {
            lists().map { Triple(it.name, it.sortOrder, it.color) } ==
                listOf(Triple("Privat", SortOrder.DUE, null), Triple("Buero", SortOrder.TITLE, ListColor.RED))
        }
        compose.waitUntil(5_000) { runBlocking { repository.tasks(work).first() }.isEmpty() }
        assertEquals(1, runBlocking { repository.tasks(list).first() }.size)
    }

    private fun dots(color: ListColor) =
        compose.onAllNodes(hasTestTag(colorDotTag(color)), useUnmergedTree = true).fetchSemanticsNodes().size

    @Test
    fun aColourShowsInTheTabAndInTodayUntilItIsTakenAway() {
        val work = addList("Arbeit")
        runBlocking {
            repository.save(
                Task(
                    uid = "due", listId = work, title = "Bericht", due = Due(now.toLocalDate()),
                    createdAt = now.toInstant(), modifiedAt = now.toInstant(),
                ),
            )
        }
        show()
        tab("Arbeit").performClick()
        waitForSelected("Arbeit")

        choose(R.string.list_color)
        compose.onNode(isSelectable() and hasText(text(R.string.color_none))).assertIsSelected()
        compose.onNodeWithContentDescription(text(R.string.color_green)).performClick()

        compose.waitUntil(5_000) { dots(ListColor.GREEN) == 1 }
        assertEquals(listOf(null, ListColor.GREEN), lists().map { it.color })
        tab(text(R.string.tab_today)).performClick()
        waitFor("Bericht")
        assertEquals(2, dots(ListColor.GREEN))

        tab("Arbeit").performClick()
        waitForSelected("Arbeit")
        choose(R.string.list_color)
        compose.onNode(isSelectable() and hasContentDescription(text(R.string.color_green))).assertIsSelected()
        compose.onNodeWithText(text(R.string.color_none)).performClick()
        compose.waitUntil(5_000) { dots(ListColor.GREEN) == 0 }
        assertEquals(listOf(null, null), lists().map { it.color })
    }
}
