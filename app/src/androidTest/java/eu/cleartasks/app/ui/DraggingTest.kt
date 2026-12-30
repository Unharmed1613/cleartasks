package eu.cleartasks.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.performClick
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.R
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.SwipeAction
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.sortedFor
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import eu.cleartasks.app.ui.home.HomeScreen
import eu.cleartasks.app.ui.home.HomeViewModel
import eu.cleartasks.app.ui.theme.ClearTasksTheme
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
import java.io.File
import java.text.Collator
import java.time.ZonedDateTime
import java.util.UUID

/** Moving tasks in the user's own order, by finger and by the actions for a screen reader. */
@RunWith(AndroidJUnit4::class)
class DraggingTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private val now = ZonedDateTime.parse("2026-12-22T12:00+01:00[Europe/Berlin]")
    private val opened = mutableListOf<Long>()

    private lateinit var db: TasksDb
    private lateinit var repository: TaskRepository
    private lateinit var settings: Settings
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
        compose.runOnUiThread { model.viewModelScope.cancel() }
        db.close()
        scope.cancel()
        file.delete()
    }

    /** The tasks in this order, those with a star important. */
    private fun show(vararg titles: String, order: SortOrder = SortOrder.MANUAL) {
        runBlocking {
            repository.setSortOrder(list, SortOrder.MANUAL)
            titles.reversed().forEach { add(it) }
            repository.setSortOrder(list, order)
        }
        model = HomeViewModel(repository, settings, { now }, "Aufgaben")
        compose.setContent {
            ClearTasksTheme(darkTheme = false) {
                // Of the same height on every device.
                Box(Modifier.requiredHeight(640.dp)) {
                    HomeScreen(model, onAddTask = {}, onOpenTask = { opened += it })
                }
            }
        }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(titles[0])).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
    }

    private suspend fun add(title: String) = repository.save(
        Task(
            uid = title, listId = list, title = title, createdAt = now.toInstant(), modifiedAt = now.toInstant(),
            important = title.endsWith("*"),
        ),
    )

    private fun tasks() = runBlocking { repository.tasks(list).first() }

    private fun stored(order: SortOrder = SortOrder.MANUAL) =
        tasks().filter { it.completedAt == null }.sortedFor(order, Collator.getInstance(), now.toLocalDateTime()).map { it.title }

    private fun id(title: String) = tasks().first { it.title == title }.id

    private fun middle(title: String) = compose.onNodeWithText(title).fetchSemanticsNode().boundsInRoot.center.y

    /** What stands on the screen from top to bottom. */
    private fun shown(vararg titles: String) = titles.sortedBy(::middle)

    /** On the list of tasks; the row of tabs scrolls sideways. */
    private val vertical = SemanticsMatcher("scrolls up and down") {
        it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null
    }

    private fun touch(block: TouchInjectionScope.() -> Unit) = compose.onNode(vertical).performTouchInput(block)

    private fun press(title: String) {
        val y = middle(title)
        touch { down(Offset(centerX, y)) }
        // The finger waits: only then does it move.
        compose.mainClock.advanceTimeBy(1_000)
        compose.waitForIdle()
    }

    private fun moveBy(y: Float) {
        repeat(10) { touch { moveBy(Offset(0f, y / 10), delayMillis = 32) } }
    }

    private fun release() {
        touch { up() }
        compose.waitForIdle()
    }

    private fun expect(vararg titles: String) {
        compose.waitUntil(5_000) { stored() == titles.toList() }
        compose.waitForIdle()
    }

    @Test
    fun aRowGoesWhereItIsDropped() {
        show("A", "B", "C", "D")
        val row = middle("B") - middle("A")

        press("A")
        moveBy(row * 2)
        assertEquals(listOf("B", "C", "A", "D"), shown("A", "B", "C", "D"))
        release()
        expect("B", "C", "A", "D")
        assertEquals(listOf("B", "C", "A", "D"), shown("A", "B", "C", "D"))

        press("D")
        moveBy(-row * 9)
        release()
        expect("D", "B", "C", "A")
        assertTrue(opened.isEmpty())
    }

    @Test
    fun theGroupIsTheLimit() {
        show("A*", "B*", "C", "D")
        val row = middle("B*") - middle("A*")

        press("A*")
        moveBy(row * 3)
        // It stays among the important ones, however far the finger goes.
        assertTrue(middle("A*") < middle("C"))
        release()
        expect("B*", "A*", "C", "D")

        press("D")
        moveBy(-row * 3)
        assertTrue(middle("D") > middle("A*"))
        release()
        expect("B*", "A*", "D", "C")
    }

    @Test
    fun aLongPressAloneNeitherOpensNorMoves() {
        show("A", "B")
        press("A")
        release()
        Thread.sleep(300)
        assertTrue(opened.isEmpty())
        assertEquals(listOf("A", "B"), stored())
    }

    @Test
    fun swipingAndTappingStillWork() {
        runBlocking { settings.setSwipeRight(SwipeAction.DELETE) }
        show("A", "B")
        val y = middle("A")
        touch { click(Offset(centerX, y)) }
        compose.waitUntil(5_000) { opened == listOf(id("A")) }
        touch { swipe(Offset(width * 0.1f, y), Offset(width * 0.95f, y), 300) }
        compose.waitUntil(5_000) { stored() == listOf("B") }
    }

    @Test
    fun aRowThatIsHeldIsNotSwipedAway() {
        runBlocking { settings.setSwipeRight(SwipeAction.DELETE) }
        show("A", "B")
        press("A")
        repeat(10) { touch { moveBy(Offset(width * 0.04f, 0f)) } }
        release()
        Thread.sleep(500)
        assertEquals(listOf("A", "B"), stored())
    }

    private fun order() = runBlocking { repository.lists.first() }.first { it.id == list }.sortOrder

    private fun waitForOrder(order: SortOrder) {
        compose.waitUntil(5_000) { order() == order }
        compose.waitForIdle()
    }

    @Test
    fun inAnotherOrderHoldingAloneChangesNothing() {
        show("C", "A", "B", order = SortOrder.TITLE)
        val row = middle("B") - middle("A")
        press("A")
        release()
        press("A")
        moveBy(row * 2)
        moveBy(-row * 2)
        release()
        Thread.sleep(300)
        assertEquals(SortOrder.TITLE, order())
        assertEquals(listOf("C", "A", "B"), stored())
    }

    @Test
    fun draggingInAnotherOrderMakesItTheOwnOneAsItWasShown() {
        show("C", "A", "D", "B", order = SortOrder.TITLE)
        val row = middle("B") - middle("A")
        press("A")
        moveBy(row * 2)
        assertEquals(listOf("B", "C", "A", "D"), shown("A", "B", "C", "D"))
        release()
        waitForOrder(SortOrder.MANUAL)
        expect("B", "C", "A", "D")
        assertEquals(listOf("B", "C", "A", "D"), shown("A", "B", "C", "D"))

        compose.onNodeWithText(context.getString(R.string.sort_manual)).assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.undo)).performClick()
        waitForOrder(SortOrder.TITLE)
        // The order the user had made before is back too.
        assertEquals(listOf("C", "A", "D", "B"), stored())
        assertEquals(listOf("A", "B", "C", "D"), shown("A", "B", "C", "D"))
    }

    @Test
    fun theHeadingsStayUntilTheRowIsDropped() {
        show("A", "B", "C")
        val today = context.getString(R.string.today)
        val none = context.getString(R.string.no_date)
        fun headings(title: String) = compose.onAllNodes(hasText(title) and isHeading()).fetchSemanticsNodes().size
        runBlocking {
            repository.save(tasks().first { it.title == "A" }.copy(due = Due(now.toLocalDate())))
            repository.setSortOrder(list, SortOrder.DUE)
        }
        compose.waitUntil(5_000) { headings(today) == 1 && headings(none) == 1 }
        compose.waitForIdle()
        val order = shown("B", "C")
        val before = middle(order[1])

        press("A")
        moveBy(before - middle("A"))
        assertEquals(1, headings(today))
        assertEquals(1, headings(none))
        assertEquals(order + "A", shown("A", "B", "C"))
        val dropped = middle("A")
        release()
        waitForOrder(SortOrder.MANUAL)
        expect(order[0], order[1], "A")
        compose.waitUntil(5_000) { headings(today) + headings(none) == 0 }
        assertEquals(order + "A", shown("A", "B", "C"))
        assertTrue(middle("A") <= dropped)
    }

    @Test
    fun afterTheSwitchTheRowIsWhereItWasDropped() {
        val titles = (10..40).map { "T$it" }
        show(*titles.toTypedArray(), order = SortOrder.TITLE)
        compose.onNode(vertical).performScrollToNode(hasText("T30"))
        val row = middle("T36") - middle("T35")
        press("T35")
        moveBy(row)
        val dropped = middle("T35")
        release()
        waitForOrder(SortOrder.MANUAL)
        compose.waitUntil(5_000) { stored().indexOf("T35") == 26 }
        compose.waitForIdle()
        assertEquals(dropped, middle("T35"), row / 2)
    }

    @Test
    fun atTheEdgeTheListScrollsAlong() {
        val titles = (10..40).map { "T$it" }
        show(*titles.toTypedArray())
        press("T10")
        val y = middle("T10")
        touch { moveTo(Offset(centerX, height - 100.dp.toPx())) }
        compose.waitUntil(20_000) { compose.onAllNodes(hasText("T40")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_000)
        release()
        compose.waitUntil(5_000) { stored().last() == "T10" }
        assertEquals(titles.drop(1), stored().dropLast(1))

        press("T10")
        touch { moveTo(Offset(centerX, y)) }
        compose.waitUntil(20_000) { compose.onAllNodes(hasText("T11")).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(1_000)
        release()
        expect(*titles.toTypedArray())
    }

    @Test
    fun aTaskThatGoesWhileItIsHeldEndsTheDrag() {
        show("A", "B", "C")
        val row = middle("B") - middle("A")
        press("A")
        moveBy(row)
        runBlocking { repository.checkOff(id("A"), null) }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("A")).fetchSemanticsNodes().isEmpty() }
        moveBy(row)
        release()
        Thread.sleep(300)
        assertEquals(listOf("B", "C"), stored())
        runBlocking { repository.reopen(id("A")) }
        expect("A", "B", "C")
    }

    @Test
    fun aTaskThatComesWhileOneIsHeldStaysOnTop() {
        show("A", "B", "C")
        val row = middle("B") - middle("A")
        press("A")
        moveBy(row)
        runBlocking { add("N") }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("N")).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        // The others have moved down, the row that is held has not: it is with the finger.
        assertEquals(listOf("N", "A", "B", "C"), shown("A", "B", "C", "N"))
        release()
        expect("N", "A", "B", "C")
        assertEquals(stored(), shown("A", "B", "C", "N"))
    }

    @Test
    fun aTaskThatComesDoesNotUndoTheRestOfTheWay() {
        show("A", "B", "C")
        val row = middle("B") - middle("A")
        press("A")
        moveBy(row)
        runBlocking { add("N") }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("N")).fetchSemanticsNodes().isNotEmpty() }
        compose.waitForIdle()
        moveBy(row * 3)
        release()
        expect("N", "B", "C", "A")
    }

    @Test
    fun aRowThatAScreenReaderMovesStaysOnTheScreen() {
        val titles = (10..40).map { "T$it" }
        show(*titles.toTypedArray())
        val up = context.getString(R.string.move_up)
        val down = context.getString(R.string.move_down)
        fun step(label: String) {
            val before = stored()
            compose.runOnUiThread { actions("T20").first { it.label == label }.action() }
            compose.waitUntil(5_000) { stored() != before }
            compose.waitForIdle()
            compose.onNodeWithText("T20").assertIsDisplayed()
        }
        compose.onNode(vertical).performScrollToNode(hasText("T20"))
        repeat(10) { step(up) }
        assertEquals("T20", stored().first())
        repeat(20) { step(down) }
        assertEquals(20, stored().indexOf("T20"))
    }

    private fun actions(title: String) =
        compose.onNodeWithText(title).fetchSemanticsNode().config[SemanticsActions.CustomActions]

    private fun labels(title: String) = actions(title).map { it.label }

    @Test
    fun aScreenReaderMovesByOnePlaceWhereItCan() {
        show("A*", "B", "C", "D")
        val up = context.getString(R.string.move_up)
        val down = context.getString(R.string.move_down)
        val delete = context.getString(R.string.delete)
        assertEquals(listOf(delete), labels("A*"))
        assertEquals(listOf(down, delete), labels("B"))
        assertEquals(listOf(up, down, delete), labels("C"))
        assertEquals(listOf(up, delete), labels("D"))

        compose.runOnUiThread { actions("D").first { it.label == up }.action() }
        expect("A*", "B", "D", "C")
        compose.runOnUiThread { actions("B").first { it.label == down }.action() }
        expect("A*", "D", "B", "C")
    }

    @Test
    fun switchingToTheOwnOrderSaysHowToMoveOnce() {
        show("A", "B", order = SortOrder.TITLE)
        assertEquals(listOf(context.getString(R.string.move_up), context.getString(R.string.delete)), labels("B"))
        val hint = context.getString(R.string.sort_manual_hint)
        compose.runOnUiThread { model.setSortOrder(list, SortOrder.MANUAL) }
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(hint)).fetchSemanticsNodes().isNotEmpty() }
        compose.runOnUiThread { model.delete(id("A")) }
        val deleted = context.getString(R.string.deleted)
        compose.waitUntil(5_000) { compose.onAllNodes(hasText(deleted)).fetchSemanticsNodes().isNotEmpty() }
        assertTrue(compose.onAllNodes(hasText(hint)).fetchSemanticsNodes().isEmpty())
    }
}
