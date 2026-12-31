package eu.cleartasks.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.R
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import eu.cleartasks.app.ui.edit.EditSheet
import eu.cleartasks.app.ui.edit.EditViewModel
import eu.cleartasks.app.ui.home.HomeScreen
import eu.cleartasks.app.ui.home.HomeTab
import eu.cleartasks.app.ui.home.HomeViewModel
import eu.cleartasks.app.ui.theme.ClearTasksTheme
import java.io.File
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Shopping lists on the main screen and in the sheet. */
@RunWith(AndroidJUnit4::class)
class ShoppingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private var now = ZonedDateTime.parse("2026-12-22T12:00+01:00[Europe/Berlin]")

    private lateinit var db: TasksDb
    private lateinit var settings: Settings
    private lateinit var repository: TaskRepository
    private lateinit var home: HomeViewModel
    private lateinit var edit: EditViewModel
    private val handle = SavedStateHandle()
    private var list = 0L

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        // Each change at a time of its own, as in life.
        repository = TaskRepository(db, settings, { now = now.plusSeconds(1); now }, language = { "de" }, onChanged = {})
        list = runBlocking { repository.addList("Privat") }
        home = HomeViewModel(repository, settings, { now }, "Aufgaben")
        edit = EditViewModel(repository, settings, { now }, handle, language = { "de" })
        compose.setContent {
            WithoutKeyboard {
                ClearTasksTheme(darkTheme = false) {
                    HomeScreen(home, onAddTask = { edit.add(home.state.value.tab) }, onOpenTask = edit::open)
                    EditSheet(edit, onDelete = home::delete)
                    LaunchedEffect(edit.merged, edit.editor == null) {
                        if (edit.editor != null) return@LaunchedEffect
                        edit.merged?.let(home::announce)
                        edit.mergedShown()
                    }
                }
            }
        }
        waitFor("Privat")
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
    private fun there(text: String) = compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    private fun waitFor(text: String) = compose.waitUntil(5_000) { there(text) }
    private fun waitUntilGone(text: String) = compose.waitUntil(5_000) { !there(text) }
    private fun entries(list: Long) = runBlocking { repository.tasks(list).first() }
    private fun open(list: Long) = entries(list).filter { it.completedAt == null }.map { it.title }
    private fun waitForOpen(list: Long, vararg titles: String) = compose.waitUntil(5_000) { open(list) == titles.toList() }
    private fun field() = compose.onNode(hasSetTextAction())
    private fun menu(id: Int) {
        compose.tapButton(text(R.string.more_options))
        compose.onNodeWithText(text(id)).performClick()
    }

    /** A shopping list that is open on the screen. */
    private fun shop(name: String = "Rewe", vararg goods: String): Long {
        val id = runBlocking {
            repository.addList(name, ListKind.SHOPPING).also { repository.addGoods(it, goods.toList()) }
        }
        waitFor(name)
        compose.runOnUiThread { home.select(HomeTab.OfList(id)) }
        goods.lastOrNull()?.let(::waitFor)
        return id
    }

    /** A row that may be out of sight or below what is said at the bottom. */
    private fun tapRow(row: SemanticsMatcher) {
        compose.waitUntil(5_000) {
            runCatching { compose.onNode(hasScrollToNodeAction()).performScrollToNode(row) }.isSuccess
        }
        compose.onNode(row).performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun plus() {
        compose.tapButton(text(R.string.add_goods))
        waitFor(text(R.string.goods_hint))
    }

    /** From top to bottom, without what is not named. */
    private fun order(vararg texts: String) = texts.sortedBy {
        compose.onNodeWithText(it).fetchSemanticsNode().boundsInRoot.top
    }

    @Test
    fun aWholeShoppingTrip() {
        menu(R.string.new_list)
        field().performTextInput("Rewe")
        compose.onNode(isSelectable() and hasText(text(R.string.kind_shopping))).performClick()
        compose.onNodeWithText(text(R.string.save)).performClick()
        waitFor(text(R.string.empty_shopping))
        val shop = runBlocking { repository.lists.first() }.single { it.kind == ListKind.SHOPPING }.id
        compose.onNode(isSelectable() and hasContentDescription(text(R.string.shopping_list))).assertExists()

        plus()
        field().performTextInput(
            "Milch\n6 Äpfel\nBrot\nButter\nSpülmittel\nNudeln\nBananen\nPapageienschaukel\nSaft\nPizza",
        )
        compose.onNodeWithText(text(R.string.save)).performScrollTo().performClick()
        compose.waitUntil(5_000) { open(shop).size == 10 }
        val produce = text(R.string.department_produce)
        waitFor(produce)
        assertEquals(
            listOf(produce, "6 Äpfel", "Bananen", text(R.string.department_bakery), "Brot"),
            order("Brot", "Bananen", produce, text(R.string.department_bakery), "6 Äpfel"),
        )

        val apples = isToggleable() and hasContentDescription("6 Äpfel")
        compose.onNode(apples).performClick()
        tapRow(hasText(text(R.string.done_count, 1)))
        tapRow(apples)
        compose.waitUntil(5_000) { open(shop).size == 10 }

        runBlocking { entries(shop).forEach { repository.checkOff(it.id, null) } }
        tapRow(hasText(text(R.string.clear_done)))
        compose.onNodeWithText(text(R.string.delete)).performClick()
        compose.waitUntil(5_000) { entries(shop).isEmpty() }

        plus()
        field().performTextInput("ban")
        waitFor("Bananen")
        compose.onNodeWithText("Bananen").performClick()
        waitForOpen(shop, "Bananen")
    }

    @Test
    fun enterMakesRoomForTheNextAndAQuantityStaysBeforeASuggestion() {
        val shop = shop(goods = arrayOf("Milch", "Mehl"))
        runBlocking { entries(shop).forEach { repository.delete(it.id) } }
        plus()
        assertFalse(there(text(R.string.list_choice, "Rewe")))
        field().performTextInput("Tee morgen #bio")
        field().performImeAction()
        waitForOpen(shop, "Tee morgen #bio")
        assertEquals("", edit.editor!!.draft.title)
        assertNull(entries(shop).single().due)
        assertEquals(emptyList<String>(), entries(shop).single().tags)

        field().performTextInput("2 l mi")
        waitFor("Milch")
        compose.onNode(hasText("Milch") and hasClickAction() and !hasSetTextAction()).performClick()
        waitForOpen(shop, "Tee morgen #bio", "2 l Milch")
        assertEquals("", edit.editor!!.draft.title)
        assertFalse(edit.editor!!.changed)
        // With nothing in the field it only closes.
        compose.onNodeWithText(text(R.string.save)).performClick()
        compose.waitUntil(5_000) { edit.editor == null }
    }

    @Test
    fun aForgottenGoodIsNotSuggested() {
        shop(goods = arrayOf("Milch"))
        plus()
        field().performTextInput("mil")
        val chip = hasText("Milch") and hasClickAction() and !hasSetTextAction() and !isToggleable() and
            SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick)
        compose.waitUntil(5_000) { compose.onAllNodes(chip).fetchSemanticsNodes().isNotEmpty() }
        val actions = compose.onNode(chip).fetchSemanticsNode().config[SemanticsActions.CustomActions]
        assertEquals(listOf(text(R.string.forget)), actions.map { it.label })
        compose.onNode(chip).performTouchInput { longClick() }
        compose.onNodeWithText(text(R.string.forget)).performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(chip).fetchSemanticsNodes().isEmpty() }
        assertTrue(runBlocking { repository.goods.first() }.single().forgotten)
    }

    @Test
    fun whatIsThereAlreadyIsSaidAndCanBeTakenBack() {
        val shop = shop(goods = arrayOf("Milch"))
        plus()
        field().performTextInput("2 l Milch")
        field().performImeAction()
        val notice = text(R.string.goods_merged, "2 l Milch")
        waitFor(notice)
        waitForOpen(shop, "2 l Milch")
        compose.onNodeWithText(text(R.string.undo)).performClick()
        waitForOpen(shop, "Milch")
        waitUntilGone(notice)

        // Saved with the button, it stands at the bottom of the screen.
        field().performTextInput("3 l Milch")
        compose.onNodeWithText(text(R.string.save)).performClick()
        waitFor(text(R.string.goods_merged, "3 l Milch"))
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        compose.onNodeWithText(text(R.string.undo)).performClick()
        waitForOpen(shop, "Milch")
    }

    @Test
    fun tooManyLinesAreNotTaken() {
        shop()
        plus()
        field().performTextInput((1..101).joinToString("\n") { "Ware $it" })
        waitFor(text(R.string.lines_full, 100))
        assertEquals("", edit.editor!!.draft.title)
    }

    @Test
    fun anEntryGetsAnotherDepartmentAndList() {
        val shop = shop(goods = arrayOf("Milch"))
        val other = runBlocking { repository.addList("Markt", ListKind.SHOPPING) }
        compose.onNodeWithText("Milch").performClick()
        waitFor(text(R.string.edit_goods))
        val chilled = text(R.string.department_chilled)
        compose.onNodeWithText(text(R.string.department_choice, chilled)).performClick()
        compose.onNode(isSelectable() and hasText(text(R.string.department_drinks))).performScrollTo().performClick()
        waitFor(text(R.string.department_choice, text(R.string.department_drinks)))
        compose.onNodeWithText(text(R.string.list_choice, "Rewe")).performClick()
        // Only lists of its kind.
        assertEquals(0, compose.onAllNodes(hasText("Privat") and !isSelectable()).fetchSemanticsNodes().size)
        compose.onNode(hasText("Markt") and !isSelectable()).performClick()
        compose.onNodeWithText(text(R.string.save)).performClick()
        waitForOpen(other, "Milch")
        assertEquals(emptyList<Task>(), entries(shop))
        assertEquals(Department.DRINKS, entries(other).single().department)
        assertEquals(Department.DRINKS, runBlocking { repository.goods.first() }.single().department)
    }

    @Test
    fun theDepartmentsArePutInOrder() {
        val shop = shop(goods = arrayOf("Brot", "Äpfel"))
        val (produce, bakery) = text(R.string.department_produce) to text(R.string.department_bakery)
        assertEquals(listOf(produce, bakery), order(bakery, produce))
        compose.tapButton(text(R.string.more_options))
        compose.onAllNodes(hasText(text(R.string.sort))).assertCountEquals(0)
        compose.onNodeWithText(text(R.string.order_departments)).performClick()
        waitFor(text(R.string.department_other))

        val row = compose.onNode(
            hasText(bakery) and SemanticsMatcher.keyIsDefined(SemanticsActions.CustomActions),
        ).fetchSemanticsNode()
        val up = row.config[SemanticsActions.CustomActions].single { it.label == text(R.string.move_up) }
        compose.runOnUiThread { up.action() }
        compose.waitUntil(5_000) {
            runBlocking { repository.lists.first() }.single { it.id == shop }.departments.first() == Department.BAKERY
        }
        compose.onNodeWithText(text(R.string.ok)).performClick()
        waitUntilGone(text(R.string.department_other))
        assertEquals(listOf(bakery, produce), order(bakery, produce))
    }

    @Test
    fun theLastListForTasksCannotBeDeleted() {
        val shop = shop()
        compose.tapButton(text(R.string.more_options))
        compose.onNodeWithText(text(R.string.delete_list)).assertIsEnabled().performClick()
        compose.onNodeWithText(text(R.string.delete)).performClick()
        compose.waitUntil(5_000) { runBlocking { repository.lists.first() }.none { it.id == shop } }
        compose.waitUntil(5_000) { home.state.value.tab == HomeTab.OfList(list) }

        shop("Markt")
        compose.runOnUiThread { home.select(HomeTab.OfList(list)) }
        compose.waitForIdle()
        compose.tapButton(text(R.string.more_options))
        compose.onNodeWithText(text(R.string.delete_list)).assertIsNotEnabled()
    }

    @Test
    fun todayAndItsNewTasksAreNotAboutShopping() {
        shop(goods = arrayOf("Milch"))
        compose.runOnUiThread { home.select(HomeTab.Today) }
        waitFor(text(R.string.empty_today))
        assertFalse(there("Milch"))
        compose.tapButton(text(R.string.add_task))
        waitFor(text(R.string.title_hint))
        assertEquals(list, edit.editor!!.draft.listId)
        compose.onNodeWithText(text(R.string.list_choice, "Privat")).performScrollTo().performClick()
        assertEquals(0, compose.onAllNodes(hasText("Rewe") and !isSelectable()).fetchSemanticsNodes().size)
    }

    @Test
    fun whatWasTypedForAListThatIsGoneIsKept() {
        val shop = shop()
        val other = runBlocking { repository.addList("Markt", ListKind.SHOPPING) }
        plus()
        field().performTextInput("Milch")
        runBlocking { repository.deleteList(shop) }
        field().performImeAction()
        waitForOpen(other, "Milch")
        // The sheet hears of it only after the database.
        compose.waitUntil(5_000) { edit.editor!!.draft.listId == other }

        runBlocking { repository.deleteList(other) }
        field().performTextInput("Käse\nBrot")
        compose.onNodeWithText(text(R.string.save)).performClick()
        waitForOpen(list, "Käse", "Brot")
    }

    @Test
    fun theSheetSurvivesBeingPacked() {
        val shop = shop(goods = arrayOf("Milch"))
        compose.runOnUiThread { edit.open(entries(shop).single().id) }
        waitFor(text(R.string.edit_goods))
        compose.runOnUiThread {
            edit.typeTitle("2 Milch")
            edit.change { it.copy(department = Department.PANTRY) }
        }
        val restored = EditViewModel(
            repository, settings, { now }, SavedStateHandle(handle.keys().associateWith { parcelled(handle.get<Any>(it)!!) }),
        )
        assertEquals(edit.editor, restored.editor)
        assertEquals(ListKind.SHOPPING, restored.editor!!.kind)
        assertEquals(Department.PANTRY, restored.editor!!.draft.department)
    }
}
