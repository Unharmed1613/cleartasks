package eu.cleartasks.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.LayoutDirection
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.RecurrenceEnd
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.SwipeAction
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import eu.cleartasks.app.ui.home.HomeScreen
import eu.cleartasks.app.ui.home.HomeViewModel
import eu.cleartasks.app.ui.home.TasksAdded
import eu.cleartasks.app.ui.home.Undoable
import eu.cleartasks.app.ui.theme.ClearTasksTheme
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class HomeScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private var now = ZonedDateTime.of(LocalDateTime.parse("2026-12-22T12:00"), ZoneId.of("Europe/Berlin"))

    /** Stands still unless a test moves it, so "within 600 ms" does not depend on the machine. */
    private var elapsed = 10_000L

    private lateinit var db: TasksDb
    private lateinit var settings: Settings
    private lateinit var repository: TaskRepository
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

    private fun viewModel() = HomeViewModel(repository, settings, { now }, "Aufgaben") { elapsed }
        .also { models += it }

    private var shown by mutableStateOf<HomeViewModel?>(null)

    private fun show() {
        shown = viewModel()
        compose.setContent {
            ClearTasksTheme(darkTheme = false) {
                val current = shown!!
                key(current) { HomeScreen(current, onAddTask = {}, onOpenTask = {}) }
            }
        }
    }

    private fun addTrash(): Long = runBlocking {
        repository.save(
            Task(
                uid = "trash",
                listId = list,
                title = "Müll",
                due = Due(LocalDate.parse("2026-12-28")),
                recurrence = Recurrence(Frequency.WEEKLY, weekdays = setOf(DayOfWeek.MONDAY)),
                createdAt = now.toInstant(),
                modifiedAt = now.toInstant(),
            ),
        )
    }

    private fun add(title: String, due: String? = null): Long = runBlocking {
        repository.save(
            Task(
                uid = title,
                listId = list,
                title = title,
                due = due?.let { Due(LocalDate.parse(it)) },
                createdAt = now.toInstant(),
                modifiedAt = now.toInstant(),
            ),
        )
    }

    private fun tasks(): List<Task> = runBlocking { repository.tasks(list).first() }

    private fun circle(title: String) = compose.onNode(isToggleable() and hasContentDescription(title))

    /** Not just by its text: a row of a task due today says "Today" too. */
    private fun todayTab() =
        compose.onNode(isSelectable() and hasText(context.getString(R.string.tab_today)))

    private fun waitFor(text: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun aSecondTapOnTheCircleChecksOffOnlyOnce() {
        val id = addTrash()
        show()
        waitFor("Müll")

        circle("Müll").performClick()
        // The row already shows the next date, so only the time guard can stop the second tap.
        waitFor("2027")
        circle("Müll").performClick()
        compose.waitForIdle()
        Thread.sleep(500)

        assertEquals(LocalDate.parse("2027-01-04"), runBlocking { repository.task(id) }!!.due!!.date)
        assertEquals(1, tasks().count { it.completedAt != null })
    }

    @Test
    fun aTapAfterTheGuardTimeChecksOffAgain() {
        val id = addTrash()
        show()
        waitFor("Müll")
        circle("Müll").performClick()
        waitFor("2027")

        elapsed += 600
        circle("Müll").performClick()

        compose.waitUntil(5_000) {
            runBlocking { repository.task(id) }!!.due!!.date == LocalDate.parse("2027-01-11")
        }
    }

    @Test
    fun undoBringsTheTaskBackAsItWas() {
        val id = addTrash()
        val before = runBlocking { repository.task(id) }
        show()
        waitFor("Müll")

        circle("Müll").performClick()
        val undo = context.getString(R.string.undo)
        waitFor(undo)
        compose.onNodeWithText(undo).performClick()

        compose.waitUntil(5_000) { tasks().size == 1 }
        assertEquals(before, runBlocking { repository.task(id) })
    }

    @Test
    fun afterTodayTheAppStartsWithTheLastOpenedList() {
        runBlocking { repository.addList("Arbeit") }
        show()
        waitFor("Arbeit")
        compose.onNodeWithText("Arbeit").performClick()
        compose.waitForIdle()
        todayTab().performClick()
        waitFor(context.getString(R.string.empty_today))

        shown = viewModel()

        waitFor(context.getString(R.string.empty_list))
        compose.onNodeWithText("Arbeit").assertIsSelected()
    }

    @Test
    fun aFirstStartShowsTheListForTasks() {
        runBlocking { db.clearAllTables() }

        show()

        waitFor("Aufgaben")
        compose.onNodeWithText("Aufgaben").assertIsSelected()
        compose.onNodeWithText(context.getString(R.string.empty_list)).assertExists()
        compose.onNodeWithContentDescription(context.getString(R.string.add_task)).assertExists()
    }

    @Test
    fun doneTasksAreFoldedAwayAndDeletedOnlyAfterAsking() {
        val id = addTrash()
        runBlocking {
            repository.save(repository.task(id)!!.copy(recurrence = null))
            repository.checkOff(id, repository.task(id)!!.due)
        }
        show()
        waitFor(context.getString(R.string.done_count, 1))
        compose.onNodeWithText("Müll").assertDoesNotExist()

        compose.onNodeWithText(context.getString(R.string.done_count, 1)).performClick()
        compose.onNodeWithText("Müll").assertExists()
        compose.onNodeWithText(context.getString(R.string.clear_done)).performClick()
        assertEquals(1, tasks().size)
        compose.onNodeWithText(context.getString(R.string.delete)).performClick()

        compose.waitUntil(5_000) { tasks().isEmpty() }
    }

    @Test
    fun theCircleOfADoneTaskOpensItAgain() {
        val id = addTrash()
        runBlocking {
            repository.save(repository.task(id)!!.copy(recurrence = null))
            repository.checkOff(id, repository.task(id)!!.due)
        }
        show()
        waitFor(context.getString(R.string.done_count, 1))
        compose.onNodeWithText(context.getString(R.string.done_count, 1)).performClick()

        circle("Müll").performClick()

        compose.waitUntil(5_000) { runBlocking { repository.task(id) }!!.completedAt == null }
        assertNull(runBlocking { repository.task(id) }!!.completedAt)
    }

    @Test
    fun undoBelongsToTheLastCheckOff() {
        val first = add("Brief")
        val second = add("Paket")
        show()
        waitFor("Paket")

        circle("Brief").performClick()
        waitFor(context.getString(R.string.done_count, 1))
        circle("Paket").performClick()
        waitFor(context.getString(R.string.done_count, 2))
        val undo = context.getString(R.string.undo)
        waitFor(undo)
        compose.onAllNodes(hasText(undo)).assertCountEquals(1)
        compose.onNodeWithText(undo).performClick()

        compose.waitUntil(5_000) { runBlocking { repository.task(second) }!!.completedAt == null }
        assertNotNull(runBlocking { repository.task(first) }!!.completedAt)
    }

    @Test
    fun todayListsWhatIsOverdueAndWhatIsDueWithItsList() {
        add("Gestern", due = "2026-12-21")
        add("Nachher", due = "2026-12-22")
        add("Morgen erst", due = "2026-12-23")
        show()
        waitFor("Nachher")

        todayTab().performClick()

        val overdue = context.getString(R.string.overdue)
        waitFor(overdue)
        // The section title, and the word in the row below it.
        compose.onAllNodes(hasText(overdue, substring = true)).assertCountEquals(2)
        compose.onNode(hasText("Gestern") and hasText("Privat", substring = true)).assertExists()
        compose.onNode(hasText("Nachher") and hasText("Privat", substring = true)).assertExists()
        compose.onNodeWithText("Morgen erst").assertDoesNotExist()
    }

    private fun change(id: Long, change: (Task) -> Task) = runBlocking {
        repository.save(change(repository.task(id)!!))
    }

    private fun top(title: String) = compose.onNodeWithText(title).fetchSemanticsNode().positionInRoot.y

    @Test
    fun anImportantTaskStandsAtTheTopOfItsListAndItsSection() {
        add("Alt", due = "2026-12-20")
        val star = add("Stern", due = "2026-12-21")
        add("Heute faellig", due = "2026-12-22")
        show()
        waitFor("Stern")
        assertTrue(top("Alt") < top("Stern"))

        change(star) { it.copy(important = true) }

        compose.waitUntil(5_000) { top("Stern") < top("Alt") }
        compose.onNode(hasText("Stern") and hasContentDescription(context.getString(R.string.important))).assertExists()
        compose.onNode(hasText("Alt") and hasContentDescription(context.getString(R.string.important))).assertDoesNotExist()
        todayTab().performClick()
        waitFor(context.getString(R.string.overdue))
        assertTrue(top("Stern") < top("Alt"))
        assertTrue(top("Alt") < top("Heute faellig"))
    }

    @Test
    fun aRowShowsTheFirstLineOfTheNote() {
        change(add("Brief")) { it.copy(note = "Umschlag\nMarke") }
        show()
        waitFor("Brief")

        compose.onNode(hasText("Brief") and hasText("Umschlag")).assertExists()
        compose.onNodeWithText("Marke", substring = true).assertDoesNotExist()
    }

    @Test
    fun aRecurringTaskSaysThatItRepeats() {
        addTrash()
        show()
        waitFor("Müll")

        compose.onNode(hasText("Müll") and hasContentDescription(context.getString(R.string.repeats)))
            .assertHasClickAction()
    }

    /** Enough rows to scroll, in this order from the top: none has a date, the newest is first. */
    private fun fill(listId: Long, name: String) = runBlocking {
        repeat(30) {
            repository.save(
                Task(
                    uid = "$name$it",
                    listId = listId,
                    title = "$name $it",
                    createdAt = now.toInstant().minusSeconds(it.toLong()),
                    modifiedAt = now.toInstant(),
                ),
            )
        }
    }

    private fun scrollTo(index: Int) = compose.onNode(hasScrollToIndexAction()).performScrollToIndex(index)

    @Test
    fun anotherTabStartsAtItsFirstRow() {
        val work = runBlocking { repository.addList("Arbeit") }
        fill(list, "Privat")
        fill(work, "Buero")
        show()
        waitFor("Privat 0")
        scrollTo(20)

        compose.onNodeWithText("Arbeit").performClick()

        waitFor("Buero")
        compose.onNodeWithText("Buero 0").assertIsDisplayed()
    }

    @Test
    fun aTaskThatMovesDownDoesNotTakeTheViewAlong() {
        runBlocking {
            repeat(30) {
                repository.save(
                    Task(
                        uid = "later$it",
                        listId = list,
                        title = "Later $it",
                        due = Due(LocalDate.parse("2026-12-24")),
                        createdAt = now.toInstant(),
                        modifiedAt = now.toInstant(),
                    ),
                )
            }
        }
        val id = addTrash()
        runBlocking {
            repository.save(repository.task(id)!!.copy(due = Due(LocalDate.parse("2026-12-21"))))
        }
        show()
        waitFor("Müll")

        circle("Müll").performClick()

        compose.waitUntil(5_000) {
            runBlocking { repository.task(id) }!!.due!!.date == LocalDate.parse("2026-12-28")
        }
        waitFor(context.getString(R.string.undo))
        compose.onNodeWithText("Later 0").assertIsDisplayed()
    }

    @Test
    fun theUndoOfAnOlderCheckOffDoesNothing() {
        val first = add("Brief")
        val second = add("Paket")
        val model = viewModel()
        fun done(id: Long) = runBlocking { repository.task(id) }!!.completedAt != null

        compose.runOnUiThread { model.checkOff(runBlocking { repository.task(first) }!!) }
        compose.waitUntil(5_000) { model.announced.value != null }
        val older = model.announced.value as Undoable
        compose.runOnUiThread { model.checkOff(runBlocking { repository.task(second) }!!) }
        compose.waitUntil(5_000) { model.announced.value != older }
        val newer = model.announced.value as Undoable

        compose.runOnUiThread { model.undo(older) }
        Thread.sleep(500)
        assertTrue(done(first))
        assertTrue(done(second))

        compose.runOnUiThread { model.undo(newer) }
        compose.waitUntil(5_000) { !done(second) }
        assertTrue(done(first))
    }

    @Test
    fun undoAfterDeletingBringsBackOnlyTheDeletedTask() {
        val done = add("Brief")
        val gone = add("Paket")
        val before = runBlocking { repository.task(gone) }
        show()
        waitFor("Brief")
        circle("Brief").performClick()
        waitFor(context.getString(R.string.checked_off))

        compose.runOnUiThread { shown!!.delete(gone) }
        waitFor(context.getString(R.string.deleted))
        assertNull(runBlocking { repository.task(gone) })
        compose.onNodeWithText(context.getString(R.string.undo)).performClick()

        compose.waitUntil(5_000) { runBlocking { repository.task(gone) } != null }
        assertEquals(before, runBlocking { repository.task(gone) })
        assertTrue(runBlocking { repository.task(done) }!!.completedAt != null)
    }

    @Test
    fun deletingATaskThatIsGoneOffersNothing() {
        val model = viewModel()

        compose.runOnUiThread { model.delete(4711) }
        Thread.sleep(500)

        assertNull(model.announced.value)
    }

    private fun row(title: String) = compose.onNodeWithText(title)

    private fun left(title: String) = row(title).fetchSemanticsNode().positionInRoot.x

    /** Drags by [share] of the row's width without any speed left at the end. */
    private fun dragSlowly(title: String, share: Float, release: Boolean = true) {
        row(title).performTouchInput {
            down(center)
            repeat(20) {
                advanceEventTime(50)
                moveBy(Offset(width * share / 20, 0f))
            }
            advanceEventTime(500)
            if (release) up()
        }
        compose.waitForIdle()
    }

    private fun waitForTask(id: Long, condition: (Task?) -> Boolean) =
        compose.waitUntil(5_000) { condition(runBlocking { repository.task(id) }) }

    @Test
    fun swipingRightChecksOffAndSwipingLeftDeletes() {
        val done = add("Brief")
        val gone = add("Paket")
        show()
        waitFor("Paket")

        row("Brief").performTouchInput { swipeRight() }
        waitForTask(done) { it?.completedAt != null }
        waitFor(context.getString(R.string.checked_off))

        row("Paket").performTouchInput { swipeLeft() }
        waitForTask(gone) { it == null }
        waitFor(context.getString(R.string.deleted))
    }

    @Test
    fun theSettingsSayWhatEachDirectionDoes() {
        val gone = add("Brief")
        val done = add("Paket")
        runBlocking {
            settings.setSwipeRight(SwipeAction.DELETE)
            settings.setSwipeLeft(SwipeAction.DONE)
        }
        show()
        waitFor("Paket")

        row("Brief").performTouchInput { swipeRight() }
        waitForTask(gone) { it == null }
        row("Paket").performTouchInput { swipeLeft() }
        waitForTask(done) { it?.completedAt != null }
    }

    @Test
    fun aRowDoesNotMoveInADirectionWithoutAnAction() {
        val id = add("Brief")
        runBlocking { settings.setSwipeLeft(SwipeAction.NONE) }
        show()
        waitFor("Brief")
        val start = left("Brief")

        dragSlowly("Brief", -0.8f, release = false)
        assertEquals(start, left("Brief"), 1f)
        row("Brief").performTouchInput { up() }

        dragSlowly("Brief", 0.3f, release = false)
        assertTrue(left("Brief") > start + 10)
        row("Brief").performTouchInput { up() }
        compose.waitForIdle()
        assertNull(runBlocking { repository.task(id) }!!.completedAt)
    }

    @Test
    fun lettingGoAfterAThirdDoesNothing() {
        val id = add("Brief")
        val before = runBlocking { repository.task(id) }
        show()
        waitFor("Brief")
        val start = left("Brief")

        dragSlowly("Brief", 0.33f)
        dragSlowly("Brief", -0.33f)
        Thread.sleep(500)

        assertEquals(before, runBlocking { repository.task(id) })
        assertEquals(start, left("Brief"), 1f)
    }

    @Test
    fun aRecurringTaskSlidesBackAndCanBeSwipedAgain() {
        val id = addTrash()
        show()
        waitFor("Müll")
        val start = left("Müll")

        row("Müll").performTouchInput { swipeRight() }
        waitForTask(id) { it!!.due!!.date == LocalDate.parse("2027-01-04") }
        compose.waitUntil(5_000) { left("Müll") == start }

        elapsed += 1_000
        row("Müll").performTouchInput { swipeRight() }
        waitForTask(id) { it!!.due!!.date == LocalDate.parse("2027-01-11") }
        compose.waitUntil(5_000) { left("Müll") == start }
    }

    @Test
    fun aSwipedAwayTaskComesBackInItsPlace() {
        val id = add("Brief")
        show()
        waitFor("Brief")
        val start = left("Brief")

        row("Brief").performTouchInput { swipeLeft() }
        waitForTask(id) { it == null }
        waitFor(context.getString(R.string.undo))
        compose.onNodeWithText(context.getString(R.string.undo)).performClick()

        waitFor("Brief")
        compose.waitForIdle()
        row("Brief").assertIsDisplayed()
        assertEquals(start, left("Brief"), 1f)
    }

    @Test
    fun swipingADoneTaskRightOpensItAgain() {
        val id = add("Brief")
        runBlocking { repository.checkOff(id, null) }
        show()
        waitFor(context.getString(R.string.done_count, 1))
        compose.onNodeWithText(context.getString(R.string.done_count, 1)).performClick()
        waitFor("Brief")

        row("Brief").performTouchInput { swipeRight() }

        waitForTask(id) { it!!.completedAt == null }
    }

    @Test
    fun rightIsRightInRightToLeftLayoutsToo() {
        val done = add("Brief")
        val gone = add("Paket")
        val model = viewModel()
        compose.setContent {
            ClearTasksTheme(darkTheme = false) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    HomeScreen(model, onAddTask = {}, onOpenTask = {})
                }
            }
        }
        waitFor("Paket")

        row("Brief").performTouchInput { swipeRight() }
        waitForTask(done) { it?.completedAt != null }
        row("Paket").performTouchInput { swipeLeft() }
        waitForTask(gone) { it == null }
    }

    @Test
    fun aScreenReaderCanDeleteWithoutSwiping() {
        val id = add("Brief")
        show()
        waitFor("Brief")

        val action = row("Brief").fetchSemanticsNode().config[SemanticsActions.CustomActions]
            .single { it.label == context.getString(R.string.delete) }
        compose.runOnUiThread { action.action() }

        waitForTask(id) { it == null }
        waitFor(context.getString(R.string.deleted))
    }

    @Test
    fun onlyTheTextOfAnOpenTaskOpensIt() {
        val open = add("Offen")
        val done = add("Fertig")
        runBlocking { repository.checkOff(done, null) }
        val opened = mutableListOf<Long>()
        val model = viewModel()
        compose.setContent {
            ClearTasksTheme(darkTheme = false) {
                HomeScreen(model, onAddTask = {}, onOpenTask = { opened += it })
            }
        }
        waitFor("Offen")
        compose.onNodeWithText(context.getString(R.string.done_count, 1)).performClick()

        compose.onNodeWithText("Offen").assertHasClickAction().performClick()
        compose.onNodeWithText("Fertig").assertHasNoClickAction()

        assertEquals(listOf(open), opened)
    }

    @Test
    fun theDoneHeaderIsAButtonThatSaysWhetherItIsUnfolded() {
        checkOffOnce()
        show()
        val title = context.getString(R.string.done_count, 1)
        waitFor(title)

        fun header() = compose.onNodeWithText(title)
        fun state(text: Int) = SemanticsMatcher.expectValue(
            SemanticsProperties.StateDescription,
            context.getString(text),
        )
        header().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        header().assert(state(R.string.folded))
        header().performClick()
        header().assert(state(R.string.unfolded))
    }

    @Test
    fun aListNamedLikeTheOverdueWordLeavesThatWordRed() {
        val overdue = context.getString(R.string.overdue)
        runBlocking { repository.renameList(list, overdue) }
        add("Gestern", due = "2026-12-21")
        show()
        waitFor("Gestern")
        todayTab().performClick()
        waitFor("Gestern")

        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNode(hasText("$overdue ·"), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }

        // The error colour of the light theme.
        assertEquals(Color(0xFFA4161A), layouts.single().layoutInput.style.color)
    }

    @Test
    fun afterTheProcessWasKilledDoneStaysUnfoldedAndTheDialogCounts() {
        checkOffOnce()
        val restoration = StateRestorationTester(compose)
        restoration.setContent {
            ClearTasksTheme {
                // Not saved, so restoring makes a new one that has yet to read the data.
                val model = remember { viewModel() }
                HomeScreen(model, onAddTask = {}, onOpenTask = {})
            }
        }
        val title = context.getString(R.string.done_count, 1)
        waitFor(title)
        compose.onNodeWithText(title).performClick()
        compose.onNodeWithText(context.getString(R.string.clear_done)).performClick()
        val question = context.resources.getQuantityString(R.plurals.clear_done_text, 1, 1)
        compose.onNodeWithText(question).assertExists()

        restoration.emulateSavedInstanceStateRestore()

        waitFor(question)
        compose.onNodeWithText("Müll").assertExists()
    }

    @Test
    fun aMissingLastListGivesTheFirstOne() {
        runBlocking {
            repository.addList("Arbeit")
            settings.setLastListId(999)
        }

        show()

        waitFor("Arbeit")
        compose.onNodeWithText("Privat").assertIsSelected()
    }

    /** "Müll" without its recurrence, checked off. */
    private fun checkOffOnce() {
        val id = addTrash()
        runBlocking {
            repository.save(repository.task(id)!!.copy(recurrence = null))
            repository.checkOff(id, repository.task(id)!!.due)
        }
    }

    private fun upcomingTab() =
        compose.onNode(isSelectable() and hasText(context.getString(R.string.tab_upcoming)))

    @Test
    fun upcomingChecksOffAndDeletesWithAWayBack() {
        val milk = add("Milch", "2026-12-23")
        val report = add("Bericht", "2026-12-24")
        add("Heutiges", "2026-12-22")
        val undo = context.getString(R.string.undo)
        show()
        waitFor("Milch")
        upcomingTab().performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText("Heutiges")).fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText(context.getString(R.string.tomorrow) + ",", substring = true).assertExists()

        circle("Milch").performClick()
        waitForTask(milk) { it?.completedAt != null }
        waitFor(undo)
        compose.onNodeWithText(undo).performClick()
        waitForTask(milk) { it?.completedAt == null }

        waitFor("Bericht")
        row("Bericht").performTouchInput { swipeLeft() }
        waitForTask(report) { it == null }
        waitFor(undo)
        compose.onNodeWithText(undo).performClick()
        waitForTask(report) { it != null }
        waitFor("Bericht")
    }

    @Test
    fun atMidnightTomorrowBecomesToday() {
        now = ZonedDateTime.of(LocalDateTime.parse("2026-12-22T23:59:57"), ZoneId.of("Europe/Berlin"))
        add("Milch", "2026-12-23")
        show()
        waitFor("Milch")
        upcomingTab().performClick()
        waitFor(context.getString(R.string.tomorrow))

        now = now.plusSeconds(3)
        // The screen waits by the clock of the test.
        compose.mainClock.advanceTimeBy(60_000)

        waitFor(context.getString(R.string.empty_upcoming))
        compose.onNodeWithText("Milch").assertDoesNotExist()
        todayTab().performClick()
        waitFor("Milch")
    }

    @Test
    fun theLastTimeSaysDoneWithoutADate() {
        runBlocking {
            repository.save(
                Task(
                    uid = "pill", listId = list, title = "Tablette", due = Due(now.toLocalDate()),
                    recurrence = Recurrence(Frequency.DAILY, end = RecurrenceEnd.AfterCount(1)),
                    createdAt = now.toInstant(), modifiedAt = now.toInstant(),
                ),
            )
        }
        show()
        compose.waitUntil(5_000) { compose.onAllNodes(hasText("Tablette")).fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Tablette").performClick()

        compose.waitUntil(5_000) {
            compose.onAllNodes(hasText(context.getString(R.string.checked_off))).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun addDue(title: String, date: String?, time: String? = null) = runBlocking {
        repository.save(
            Task(
                uid = title, listId = list, title = title,
                due = date?.let { Due(LocalDate.parse(it), time?.let(LocalTime::parse)) },
                createdAt = now.toInstant(), modifiedAt = now.toInstant(),
            ),
        )
    }

    private fun heading(id: Int) =
        compose.onAllNodes(isHeading() and hasText(context.getString(id))).fetchSemanticsNodes().size

    @Test
    fun aListByDueDateHasHeadings() {
        addDue("Ohne", null)
        show()
        waitFor("Ohne")
        assertEquals(0, heading(R.string.no_date))

        addDue("Bald", "2026-12-23")
        waitFor("Bald")
        assertEquals(1, heading(R.string.tomorrow))
        assertEquals(1, heading(R.string.no_date))
        assertEquals(0, heading(R.string.today))

        runBlocking { repository.setSortOrder(list, SortOrder.TITLE) }
        compose.waitUntil(5_000) { heading(R.string.tomorrow) == 0 }
    }

    @Test
    fun theHeadingsFollowTheClock() {
        now = ZonedDateTime.of(LocalDateTime.parse("2026-12-22T17:59:57"), ZoneId.of("Europe/Berlin"))
        addDue("Kino", "2026-12-22", "18:00")
        show()
        waitFor("Kino")
        assertEquals(1, heading(R.string.today))

        now = now.plusSeconds(3)
        // The screen waits by the clock of the test.
        compose.mainClock.advanceTimeBy(60_000)
        compose.waitUntil(5_000) { heading(R.string.overdue) == 1 }
        assertEquals(0, heading(R.string.today))
    }

    @Test
    fun tasksFromSeveralLinesAreTakenBackTogether() {
        show()
        val now = Instant.now()
        val entered = runBlocking {
            repository.addTasks(
                listOf("Eins", "Zwei").map { Task(uid = it, listId = list, title = it, createdAt = now, modifiedAt = now) },
            )
        }
        compose.runOnUiThread { shown!!.announce(TasksAdded(entered, list)) }
        waitFor(context.resources.getQuantityString(R.plurals.import_new, 2, 2))
        compose.onNodeWithText(context.getString(R.string.undo)).performClick()
        compose.waitUntil(5_000) { tasks().isEmpty() }
    }
}
