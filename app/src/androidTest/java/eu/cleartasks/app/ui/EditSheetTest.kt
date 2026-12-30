package eu.cleartasks.app.ui

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.SavedStateHandle
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import eu.cleartasks.app.App
import eu.cleartasks.app.MainActivity
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.RecurrenceEnd
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.TasksDb
import eu.cleartasks.app.reminders.EXTRA_TASK_ID
import eu.cleartasks.app.ui.edit.EditDraft
import eu.cleartasks.app.ui.edit.EditSheet
import eu.cleartasks.app.ui.edit.EditViewModel
import eu.cleartasks.app.ui.home.HomeTab
import eu.cleartasks.app.ui.theme.ClearTasksTheme
import java.io.File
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
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The sheet on its own, over a database in memory and a clock that stands still. */
@RunWith(AndroidJUnit4::class)
class EditSheetTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private val file = File(context.cacheDir, "test-${UUID.randomUUID()}.preferences_pb")
    private var now = ZonedDateTime.of(LocalDateTime.parse("2026-12-22T12:00"), ZoneId.of("Europe/Berlin"))
    private val today = now.toLocalDate()

    private lateinit var db: TasksDb
    private lateinit var settings: Settings
    private lateinit var repository: TaskRepository
    private lateinit var model: EditViewModel
    private val handle = SavedStateHandle()
    private val deleted = mutableListOf<Long>()
    private var list = 0L

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(context, TasksDb::class.java).build()
        settings = Settings(PreferenceDataStoreFactory.create(scope = scope) { file })
        repository = TaskRepository(db, settings, { now }, onChanged = {})
        list = runBlocking { repository.addList("Privat") }
        model = EditViewModel(repository, settings, { now }, handle, language = { "de" })
        compose.setContent { ClearTasksTheme(darkTheme = false) { EditSheet(model, onDelete = { deleted += it }) } }
    }

    @After
    fun tearDown() {
        db.close()
        scope.cancel()
        file.delete()
    }

    private fun text(id: Int, vararg args: Any) = context.getString(id, *args)

    private fun tasks(listId: Long = list): List<Task> = runBlocking { repository.tasks(listId).first() }

    private fun titleField() = compose.onNode(hasSetTextAction())

    private fun waitFor(text: String) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun add(tab: HomeTab = HomeTab.OfList(list)) {
        compose.runOnUiThread { model.add(tab) }
        waitFor(text(R.string.add_task))
    }

    private fun open(id: Long) {
        compose.runOnUiThread { model.open(id) }
        waitFor(text(R.string.edit_task))
        compose.waitForIdle()
    }

    private fun click(id: Int) {
        compose.onNodeWithText(text(id)).performScrollTo().performClick()
    }

    private fun sheetIsGone() {
        compose.waitUntil(5_000) {
            compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty()
        }
        assertNull(model.editor)
    }

    private fun stored(
        due: Due? = null,
        recurrence: Recurrence? = null,
        title: String = "Miete",
    ): Task = runBlocking {
        val id = repository.save(
            Task(
                uid = title,
                listId = list,
                title = title,
                due = due,
                recurrence = recurrence,
                remind = due != null,
                createdAt = now.toInstant().minusSeconds(1000),
                modifiedAt = now.toInstant(),
            ),
        )
        repository.task(id)!!
    }

    private fun monthly31() =
        stored(Due(LocalDate.parse("2027-02-28")), Recurrence(Frequency.MONTHLY, monthDay = 31))

    @Test
    fun twoTasksInARowWithEnter() {
        add()

        titleField().performTextInput("Brief")
        titleField().performImeAction()
        titleField().performTextInput("Paket")
        titleField().performImeAction()

        compose.waitUntil(5_000) { tasks().size == 2 }
        assertEquals(setOf("Brief", "Paket"), tasks().map { it.title }.toSet())
        assertNull(tasks().first().due)
        assertEquals(false, tasks().first().remind)
        compose.onNodeWithText(text(R.string.add_task)).assertIsDisplayed()
    }

    @Test
    fun enterWithoutATitleDoesNothingAndASecondEnterAddsNothing() {
        add()
        titleField().performImeAction()
        titleField().performTextInput("Brief")

        titleField().performImeAction()
        titleField().performImeAction()
        compose.waitForIdle()
        Thread.sleep(500)

        assertEquals(1, tasks().size)
    }

    @Test
    fun fromUpcomingATimeMeansTomorrowAndTheNextTaskIsDueTomorrowAgain() {
        now = ZonedDateTime.of(LocalDateTime.parse("2026-12-22T10:00"), ZoneId.of("Europe/Berlin"))
        add(HomeTab.Upcoming)
        compose.onNode(isSelectable() and hasText(text(R.string.tomorrow))).assertIsSelected()

        titleField().performTextInput("Zahnarzt 15 Uhr")
        titleField().performImeAction()

        compose.waitUntil(5_000) { tasks().size == 1 }
        assertEquals("Zahnarzt", tasks().single().title)
        assertEquals(Due(today.plusDays(1), LocalTime.of(15, 0)), tasks().single().due)
        compose.onNode(isSelectable() and hasText(text(R.string.tomorrow))).assertIsSelected()
        assertEquals(EditDraft(listId = list, date = today.plusDays(1), datePreset = true), model.editor!!.draft)
    }

    @Test
    fun fromTodayTheNextTaskIsDueTodayAgainAndRemindedOf() {
        add(HomeTab.Today)
        compose.onNode(isToggleable()).assertIsOn()

        titleField().performTextInput("Brief")
        titleField().performImeAction()

        compose.waitUntil(5_000) { tasks().size == 1 }
        assertEquals(Due(today), tasks().single().due)
        assertEquals(true, tasks().single().remind)
        compose.onNode(isSelectable() and hasText(text(R.string.today))).assertIsSelected()
    }

    @Test
    fun fromTodayTheTaskGoesToTheDefaultList() {
        val inbox = runBlocking {
            settings.setLastListId(list)
            repository.addList("Eingang").also { settings.setDefaultListId(it) }
        }
        add(HomeTab.Today)
        assertEquals(inbox to today, model.editor!!.draft.run { listId to date })
    }

    @Test
    fun fromAListTheTaskGoesThereAndNotToTheDefaultList() {
        runBlocking { settings.setDefaultListId(repository.addList("Eingang")) }
        add(HomeTab.OfList(list))
        assertEquals(list to null, model.editor!!.draft.run { listId to date })
    }

    @Test
    fun saveStoresAndCloses() {
        add()
        compose.onNodeWithText(text(R.string.save)).assertIsNotEnabled()
        titleField().performTextInput("Brief")
        click(R.string.tomorrow)

        click(R.string.save)

        sheetIsGone()
        compose.waitUntil(5_000) { tasks().size == 1 }
        assertEquals(Due(today.plusDays(1)), tasks().single().due)
    }

    @Test
    fun aChangeKeepsUidCreationAndTheMonthDay() {
        val task = monthly31()
        open(task.id)
        // Picking the date it has is no change.
        compose.onNode(isSelectable() and hasText("28", substring = true)).performClick()
        compose.onNodeWithText(text(R.string.ok)).performClick()

        titleField().performTextReplacement("Neue Miete")
        click(R.string.save)

        sheetIsGone()
        compose.waitUntil(5_000) { tasks().single().title == "Neue Miete" }
        assertEquals(task.copy(title = "Neue Miete"), tasks().single())
    }

    @Test
    fun aTaskCheckedOffMeanwhileIsNotWritten() {
        val task = stored()
        open(task.id)
        titleField().performTextReplacement("Neu")
        runBlocking { repository.checkOff(task.id, task.due) }

        click(R.string.save)

        sheetIsGone()
        Thread.sleep(500)
        assertEquals("Miete", tasks().single().title)
    }

    @Test
    fun aTaskDeletedMeanwhileStaysDeleted() {
        val task = stored()
        open(task.id)
        titleField().performTextReplacement("Neu")
        runBlocking { repository.delete(task.id) }

        click(R.string.save)

        sheetIsGone()
        Thread.sleep(500)
        assertEquals(emptyList<Task>(), tasks())
    }

    @Test
    fun aListThatIsGoneGivesTheTaskToTheFirstOne() {
        val gone = runBlocking { repository.addList("Arbeit") }
        add(HomeTab.OfList(gone))
        titleField().performTextInput("Brief")
        runBlocking { repository.deleteList(gone) }

        click(R.string.save)

        compose.waitUntil(5_000) { tasks().size == 1 }
    }

    @Test
    fun withoutChangesBackClosesAtOnce() {
        open(stored().id)

        pressBackUntil { compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty() }

        assertNull(model.editor)
    }

    @Test
    fun withChangesBackAsksFirst() {
        open(stored().id)
        titleField().performTextReplacement("Neu")
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        hideKeyboard()

        val question = hasText(text(R.string.discard_title))
        pressBackUntil { compose.onAllNodes(question).fetchSemanticsNodes().isNotEmpty() }

        asksThenDiscards()
    }

    @Test
    fun withChangesASwipeDownAsksFirst() {
        open(stored().id)
        titleField().performTextReplacement("Neu")
        hideKeyboard()

        compose.onNodeWithText(text(R.string.edit_task)).performTouchInput {
            swipeDown(endY = 2000f, durationMillis = 100)
        }

        asksThenDiscards()
    }

    @Test
    fun withChangesATapBesideTheSheetAsksFirst() {
        open(stored().id)
        titleField().performTextReplacement("Neu")
        hideKeyboard()

        compose.onAllNodes(isRoot()).onLast().performTouchInput { click(Offset(20f, 150f)) }

        asksThenDiscards()
    }

    /** Cancelling keeps the sheet and what was typed; discarding drops both. */
    private fun asksThenDiscards() {
        waitFor(text(R.string.discard_title))
        compose.onNodeWithText(text(R.string.cancel)).performClick()
        titleField().assertIsDisplayed()
        assertEquals("Neu", model.editor!!.draft.title)

        compose.runOnUiThread { model.close() }
        compose.onNodeWithText(text(R.string.discard)).performClick()

        sheetIsGone()
        assertEquals("Miete", tasks().single().title)
    }

    @Test
    fun theTitleFieldKeepsItsNameOnceTextIsTyped() {
        add()

        titleField().performTextInput("Brief")

        compose.onNode(hasSetTextAction() and hasText(text(R.string.title_hint))).assertExists()
    }

    @Test
    fun theListChoiceStartsWhereTheOtherRowsDo() {
        open(stored(Due(today)).id)
        fun left(label: String) =
            compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode().positionInRoot.x

        assertEquals(left(text(R.string.remind)), left(text(R.string.list_choice, "Privat")), 1f)
        compose.onNodeWithText(text(R.string.list_choice, "Privat"))
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun theTimeCanBeTyped() {
        open(stored(Due(today)).id)
        click(R.string.pick_time)
        compose.typingToggle(context).assertExists()
        compose.timeFields(context).assertCountEquals(0)

        compose.toTyping(context)
        compose.timeFields(context).assertCountEquals(2)
        compose.type1837(context)
        compose.onNodeWithText(text(R.string.ok)).performClick()

        assertEquals(LocalTime.of(18, 37), model.result!!.time)
    }

    @Test
    fun switchingToTheClockAndBackKeepsTheTime() {
        open(stored(Due(today)).id)
        click(R.string.pick_time)
        compose.toTyping(context)
        compose.type1837(context)

        compose.clockToggle(context).performClick()
        compose.waitForIdle()
        compose.timeFields(context).assertCountEquals(0)
        compose.toTyping(context)
        compose.timeFields(context)[1].assertTextContains("37")
        compose.onNodeWithText(text(R.string.ok)).performClick()

        assertEquals(LocalTime.of(18, 37), model.result!!.time)
    }

    @Test
    fun deletingClosesTheSheetWithoutAsking() {
        val id = stored().id
        open(id)
        titleField().performTextReplacement("Geändert")

        click(R.string.delete)

        sheetIsGone()
        assertEquals(listOf(id), deleted)
    }

    private fun phraseChip() = compose.onNodeWithContentDescription(text(R.string.undo_recognition))

    private fun oneTask(): Task {
        compose.waitUntil(5_000) { tasks().size == 1 }
        return tasks().single()
    }

    private fun chip(id: Int) = compose.onNode(isSelectable() and hasText(text(id)))

    @Test
    fun aDatePhraseIsStoredAndLeavesTheTitle() {
        add()
        titleField().performTextInput("Müll morgen 18 Uhr")
        phraseChip().assertExists()
        chip(R.string.tomorrow).assertIsSelected()

        titleField().performImeAction()

        val task = oneTask()
        assertEquals("Müll", task.title)
        assertEquals(Due(today.plusDays(1), LocalTime.of(18, 0)), task.due)
        assertEquals(true, task.remind)
        assertEquals("", model.editor!!.draft.title)
        phraseChip().assertDoesNotExist()
    }

    @Test
    fun tappingTheChipKeepsTheTextAndAnotherPhraseStillCounts() {
        add()
        titleField().performTextInput("Müll morgen 18 Uhr")

        phraseChip().performClick()
        phraseChip().assertDoesNotExist()
        assertNull(model.result!!.date)
        assertEquals("Müll morgen 18 Uhr", model.result!!.title)

        titleField().performTextReplacement("Müll morgen 18 Uhr Freitag")
        phraseChip().assertExists()
        assertEquals(LocalDate.parse("2026-12-25"), model.result!!.date)
        assertEquals("Müll morgen 18 Uhr", model.result!!.title)

        phraseChip().performClick()
        click(R.string.save)
        assertEquals("Müll morgen 18 Uhr Freitag", oneTask().title)
        assertNull(oneTask().due)
    }

    @Test
    fun aChipOfTheSheetTakesThePhraseOver() {
        add()
        titleField().performTextInput("Müll morgen 18 Uhr")

        click(R.string.today)

        assertEquals("Müll", model.editor!!.draft.title)
        assertEquals(today, model.editor!!.draft.date)
        assertEquals(LocalTime.of(18, 0), model.editor!!.draft.time)
        phraseChip().assertDoesNotExist()
        chip(R.string.today).assertIsSelected()
    }

    @Test
    fun whatIsLeftOfTheTitleDoesNotOverruleTheChip() {
        add()
        titleField().performTextInput("Montag Bericht Dienstag")

        click(R.string.today)

        assertEquals("Montag Bericht", model.result!!.title)
        assertEquals(today, model.result!!.date)
    }

    @Test
    fun aTimeThatHasPassedMeansTomorrowFromTheTodayTabToo() {
        add(HomeTab.Today)
        titleField().performTextInput("Müll 8 Uhr")

        click(R.string.save)

        assertEquals(Due(today.plusDays(1), LocalTime.of(8, 0)), oneTask().due)
    }

    @Test
    fun aStoredTitleIsNotRecognizedAnew() {
        open(stored(title = "Montag Bericht").id)

        titleField().performTextReplacement("Montag Berichte")
        phraseChip().assertDoesNotExist()
        titleField().performTextReplacement("Montag Berichte morgen")
        phraseChip().assertExists()
        click(R.string.save)

        sheetIsGone()
        compose.waitUntil(5_000) { tasks().single().due != null }
        assertEquals("Montag Berichte", tasks().single().title)
        assertEquals(Due(today.plusDays(1)), tasks().single().due)
    }

    @Test
    fun overMidnightTheDateOfTheChipIsStored() {
        now = now.with(LocalTime.of(23, 59, 50))
        add()
        titleField().performTextInput("Müll Mittwoch")
        now = now.plusSeconds(30)

        val shown = model.result!!.date
        click(R.string.save)
        assertEquals(shown, oneTask().due!!.date)

        // The next minute has come: the 23rd is a Wednesday, so another one is meant.
        add()
        titleField().performTextInput("Brief Mittwoch")
        assertEquals(LocalDate.parse("2026-12-30"), model.result!!.date)
    }

    private fun noteField() = compose.onNode(hasSetTextAction() and hasText(text(R.string.note)))

    private fun titleBesideNote() = compose.onNode(hasSetTextAction() and hasText(text(R.string.title_hint)))

    /** Its chip, not the label of the field. */
    private fun noteChip() = compose.onNode(isSelectable() and hasText(text(R.string.note)))

    @Test
    fun theStarAndANoteOfTwoLinesAreThereAgain() {
        add()
        titleField().performTextInput("Brief")
        click(R.string.important)
        noteField().assertDoesNotExist()
        noteChip().performScrollTo().performClick()
        noteField().assertIsFocused().performTextInput("Umschlag\nMarke")
        // With text in it, the field stays.
        noteChip().performScrollTo().performClick()
        noteField().assertExists()
        click(R.string.save)

        val task = oneTask()
        assertEquals(true, task.important)
        assertEquals("Umschlag\nMarke", task.note)

        open(task.id)
        noteField().assertIsNotFocused().assert(hasText("Umschlag\nMarke"))
        compose.onNode(isSelectable() and hasText(text(R.string.important))).assertIsSelected()
    }

    @Test
    fun aNoteThatIsTooLongIsCut() {
        add()
        titleField().performTextInput("Brief")
        noteChip().performScrollTo().performClick()
        noteField().performTextReplacement("x".repeat(12_000))
        click(R.string.save)

        assertEquals(10_000, oneTask().note.length)
    }

    @Test
    fun afterEnterTheNextTaskStartsWithoutStarAndNote() {
        add()
        titleField().performTextInput("Brief")
        click(R.string.important)
        noteChip().performScrollTo().performClick()
        noteField().performTextInput("Marke")

        titleBesideNote().performScrollTo().performImeAction()

        assertEquals("Marke", oneTask().note)
        noteField().assertDoesNotExist()
        assertEquals(false, model.editor!!.draft.important)
    }

    @Test
    fun aSavedReminderCallsForThePermissions() {
        add(HomeTab.Today)
        titleField().performTextInput("Brief")
        titleField().performImeAction()
        titleField().performTextInput("Pak")

        compose.waitUntil(5_000) { model.reminderSaved }
        // The next task is being typed while the question comes.
        assertEquals("Pak", model.editor!!.draft.title)
        compose.runOnUiThread { model.reminderHandled() }
        assertEquals(false, model.reminderSaved)
    }

    @Test
    fun aTaskWithoutAReminderCallsForNothing() {
        add()
        titleField().performTextInput("Brief")

        click(R.string.save)

        compose.waitUntil(5_000) { tasks().size == 1 }
        compose.waitForIdle()
        assertEquals(false, model.reminderSaved)
    }

    @Test
    fun theDraftSurvivesBeingPacked() {
        add(HomeTab.Today)
        titleField().performTextInput("Brief morgen")
        phraseChip().performClick()
        compose.runOnUiThread {
            model.change { it.withRecurrence(Frequency.WEEKLY, 2, setOf(today.dayOfWeek), today) }
        }
        val written = model.editor
        assertEquals(setOf("morgen"), written!!.ignored)

        val restored = EditViewModel(
            repository,
            settings,
            { now },
            SavedStateHandle(handle.keys().associateWith { parcelled(handle.get<Any>(it)!!) }),
        )

        assertEquals(written, restored.editor)
    }

    @Test
    fun savedStateThisVersionCannotReadOpensNoSheet() {
        add(HomeTab.Today)
        titleField().performTextInput("Brief")
        compose.runOnUiThread { model.change { it.withRecurrence(Frequency.DAILY, 1, emptySet(), today) } }
        val state = parcelled(handle.get<Any>("editor")!!) as Bundle
        state.getBundle("draft")!!.putString("frequency", "HOURLY")

        val restored = EditViewModel(repository, settings, { now }, SavedStateHandle(mapOf("editor" to state)))

        assertNull(restored.editor)
    }

    private fun pickEnd(kind: Int) {
        add(HomeTab.Today)
        titleField().performTextInput("Tablette")
        click(R.string.repeat)
        compose.onNodeWithText(text(R.string.daily)).performClick()
        compose.onNodeWithText(text(kind)).performScrollTo().performClick()
    }

    @Test
    fun aRecurrenceEndsAfterANumberOfTimes() {
        pickEnd(R.string.ends_after_count)
        val count = compose.onNode(hasSetTextAction() and hasText(text(R.string.ends_count)))
        count.performScrollTo().performTextReplacement("0")
        compose.onNodeWithText(text(R.string.ok)).assertIsNotEnabled()
        count.performTextReplacement("3")
        compose.onNodeWithText(text(R.string.ok)).performClick()
        click(R.string.save)

        assertEquals(Recurrence(Frequency.DAILY, end = RecurrenceEnd.AfterCount(3)), oneTask().recurrence)
    }

    @Test
    fun aRecurrenceEndsOnADate() {
        pickEnd(R.string.ends_on_date)
        compose.onNodeWithText(text(R.string.ok)).performClick()
        click(R.string.save)

        assertEquals(Recurrence(Frequency.DAILY, end = RecurrenceEnd.OnDate(today)), oneTask().recurrence)
    }

    @Test
    fun aRecurrenceCountsFromTheCheckOffButNotWithWeekdays() {
        add(HomeTab.Today)
        titleField().performTextInput("Filter")
        click(R.string.repeat)
        compose.onNodeWithText(text(R.string.weekly)).performClick()
        compose.onNodeWithText(text(R.string.repeat_from_done)).assertDoesNotExist()
        compose.onNodeWithText(text(R.string.monthly)).performClick()
        compose.onNodeWithText(text(R.string.repeat_from_due)).performScrollTo().assertIsSelected()
        compose.onNodeWithText(text(R.string.repeat_from_done)).performScrollTo().performClick()
        compose.onNodeWithText(text(R.string.ok)).performClick()
        compose.onNode(hasText(text(R.string.repeat_after_done), substring = true)).assertExists()

        val restored = EditViewModel(
            repository, settings, { now },
            SavedStateHandle(handle.keys().associateWith { parcelled(handle.get<Any>(it)!!) }),
        )
        assertEquals(true, restored.editor!!.draft.recurrence!!.fromDone)
        click(R.string.save)
        assertEquals(Recurrence(Frequency.MONTHLY, monthDay = today.dayOfMonth, fromDone = true), oneTask().recurrence)
    }

    @Test
    fun theEndSurvivesBeingPacked() {
        add(HomeTab.Today)
        for (end in listOf(RecurrenceEnd.OnDate(today), RecurrenceEnd.AfterCount(7), null)) {
            compose.runOnUiThread { model.change { it.withRecurrence(Frequency.DAILY, 1, emptySet(), today, end) } }
            val restored = EditViewModel(
                repository, settings, { now },
                SavedStateHandle(handle.keys().associateWith { parcelled(handle.get<Any>(it)!!) }),
            )
            assertEquals(end, restored.editor!!.draft.recurrence!!.end)
        }
    }

    @Test
    fun aHalfTypedSubtaskSurvivesBeingPacked() {
        add()
        titleField().performTextInput("Urlaub")
        compose.runOnUiThread { model.typeSubtask(model.addSubtask()!!, "Pas") }
        val written = model.editor

        val restored = EditViewModel(
            repository, settings, { now },
            SavedStateHandle(handle.keys().associateWith { parcelled(handle.get<Any>(it)!!) }),
        )

        assertEquals("Pas", restored.editor!!.draft.subtasks.single().title)
        assertEquals(written, restored.editor)
    }

    private fun chip(tag: String) = compose.onNode(hasText("#$tag") and hasClickAction() and !hasSetTextAction())

    @Test
    fun aTagInTheTitleIsRecognizedAndSaved() {
        add()
        titleField().performTextInput("Oma anrufen #Familie")
        chip("Familie").assertIsDisplayed()

        click(R.string.save)

        compose.waitUntil(5_000) { tasks().size == 1 }
        assertEquals("Oma anrufen", tasks().single().title)
        assertEquals(listOf("Familie"), tasks().single().tags)
    }

    @Test
    fun aTapOnTheChipLeavesTheTagInTheTitle() {
        add()
        titleField().performTextInput("Oma #Familie")
        chip("Familie").performClick()
        compose.waitForIdle()
        chip("Familie").assertDoesNotExist()

        click(R.string.save)

        compose.waitUntil(5_000) { tasks().size == 1 }
        assertEquals("Oma #Familie", tasks().single().title)
        assertEquals(emptyList<String>(), tasks().single().tags)
    }

    @Test
    fun hashesInAStoredTitleStay() {
        open(stored(title = "Oma #Familie").id)
        chip("Familie").assertDoesNotExist()
        titleField().performTextReplacement("Oma #Familie #neu")
        chip("neu").assertIsDisplayed()
        chip("Familie").assertDoesNotExist()
    }

    private fun withTags(vararg tags: String) = runBlocking {
        val task = stored(title = "Alt")
        repository.save(task.copy(tags = tags.toList()))
        Unit
    }

    @Test
    fun knownTagsAreOfferedWhileOneIsTyped() {
        withTags("Familie", "Farbe", "Haus")
        add()
        titleField().performTextInput("Oma #fa")
        chip("Haus").assertDoesNotExist()
        chip("Farbe").assertIsDisplayed()
        chip("Familie").performClick()
        compose.waitForIdle()
        assertEquals("Oma #Familie ", model.editor!!.draft.title)
        // The cursor stands behind it.
        titleField().performTextInput("anrufen")
        assertEquals("Oma #Familie anrufen", model.editor!!.draft.title)
        assertEquals(listOf("Familie"), model.result!!.tags)
    }

    @Test
    fun tagsAreChosenAndMadeInTheDialog() {
        withTags("Familie", "Haus")
        add()
        titleField().performTextInput("Oma")
        click(R.string.tags)
        waitFor("#Familie")
        compose.onNode(isToggleable() and hasText("#Familie")).performClick()
        val new = compose.onNode(hasSetTextAction() and hasText(text(R.string.new_tag)))
        new.performTextInput("!")
        compose.onNodeWithContentDescription(text(R.string.new_tag)).assertIsNotEnabled()
        new.performTextReplacement("Bald mal")
        compose.onNodeWithText(text(R.string.ok)).performClick()
        compose.waitForIdle()
        assertEquals(listOf("Familie", "Bald_mal"), model.result!!.tags)

        chip("Familie").performClick()
        click(R.string.save)
        compose.waitUntil(5_000) { tasks().any { it.title == "Oma" } }
        assertEquals(listOf("Bald_mal"), tasks().single { it.title == "Oma" }.tags)
    }

    @Test
    fun withTenTagsNoMoreCanBeChosen() {
        withTags("elf")
        add()
        titleField().performTextInput("Oma " + (1..10).joinToString(" ") { "#t$it" })
        click(R.string.tags)
        waitFor("#elf")
        compose.onNode(isToggleable() and hasText("#elf")).performScrollTo().assertIsNotEnabled()
    }

    @Test
    fun tagsSurviveBeingPacked() {
        add()
        titleField().performTextInput("Oma #Familie #Haus")
        compose.runOnUiThread {
            model.removeTag("Familie")
            model.addTag("Bald")
        }
        val written = model.editor

        val restored = EditViewModel(
            repository, settings, { now },
            SavedStateHandle(handle.keys().associateWith { parcelled(handle.get<Any>(it)!!) }),
        )

        assertEquals(written, restored.editor)
        assertEquals(listOf("Bald", "Haus"), restored.result!!.tags)
    }

    private fun waitForTitles(vararg titles: String) = compose.waitUntil(5_000) { tasks().map { it.title } == titles.toList() }

    @Test
    fun severalLinesBecomeSeveralTasks() {
        add()
        titleField().performTextInput("- Oma morgen #Familie\n- Post\n\n- Bad")
        waitFor(text(R.string.lines_pasted, 3))
        compose.onNodeWithText(context.resources.getQuantityString(R.plurals.import_new, 3, 3)).assertIsSelected()
        compose.onNodeWithText("Oma").performScrollTo().assertIsDisplayed()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        click(R.string.important)
        compose.runOnUiThread { model.addTag("Haus") }
        click(R.string.save)

        waitForTitles("Oma", "Post", "Bad")
        val (oma, post) = tasks()
        assertEquals(today.plusDays(1), oma.due?.date)
        assertEquals(listOf("Haus", "Familie"), oma.tags)
        assertEquals(null, post.due)
        assertEquals(listOf("Haus"), post.tags)
        assertEquals(true, tasks().all { it.important })
        assertEquals(3, model.added!!.entered.count)
        assertEquals(true, model.reminderSaved)
    }

    @Test
    fun aLineWithADateOfItsOwnGoesBeforeThatOfTheSheet() {
        add(HomeTab.Today)
        titleField().performTextInput("A\nB morgen")
        click(R.string.save)
        waitForTitles("A", "B")
        assertEquals(listOf(today, today.plusDays(1)), tasks().map { it.due?.date })
    }

    @Test
    fun severalLinesCanBeOneTask() {
        add()
        compose.runOnUiThread {
            model.change { it.copy(note = "Notiz") }
            model.toggleNote()
            model.typeSubtask(model.addSubtask()!!, "Schritt")
        }
        titleField(0).performTextInput("- Oma\n- Post")
        waitFor(text(R.string.lines_pasted, 2))
        // Neither note nor subtasks for several.
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
        click(R.string.one_task)
        compose.waitForIdle()
        titleField(0).assert(hasText("- Oma - Post"))
        click(R.string.save)
        waitForTitles("- Oma - Post")
        assertEquals("Notiz", tasks().single().note)
        assertEquals("Schritt", tasks().single().subtasks.single().title)
        assertNull(model.added)
    }

    @Test
    fun severalLinesAreGoneOnceTheirOneTaskIsEdited() {
        add()
        titleField().performTextInput("Milch kaufen\nZahnarzt anrufen morgen\nMüll")
        waitFor(text(R.string.lines_pasted, 3))
        // To and fro without an edit changes nothing.
        compose.runOnUiThread { model.chooseOneTask(true) }
        compose.runOnUiThread { model.chooseOneTask(false) }
        assertEquals(listOf("Milch kaufen", "Zahnarzt anrufen", "Müll"), model.lineDrafts!!.map { it.title })

        compose.runOnUiThread {
            model.chooseOneTask(true)
            model.typeTitle("Mi")
            model.chooseOneTask(false)
        }
        compose.waitForIdle()
        assertNull(model.lineDrafts)
        click(R.string.save)
        waitForTitles("Mi")
    }

    @Test
    fun bulletsArePastedIntoSubtasksWithoutTheirSigns() {
        add()
        compose.runOnUiThread { model.typeSubtask(model.addSubtask()!!, "- Koffer\n- Pass") }
        assertEquals(listOf("Koffer", "Pass"), model.editor!!.draft.subtasks.map { it.title })
    }

    private fun titleField(index: Int) = compose.onAllNodes(hasSetTextAction())[index]

    @Test
    fun tooManyLinesAreNotTaken() {
        add()
        titleField().performTextInput("Oma")
        titleField().performTextInput((1..101).joinToString("\n") { "Z$it" })
        waitFor(text(R.string.lines_full, 100))
        titleField().assert(hasText("Oma"))
        titleField().performTextInput((1..99).joinToString("") { "\nZ$it" })
        waitFor(text(R.string.lines_pasted, 100))
    }

    @Test
    fun aStoredTaskStaysOneTask() {
        val task = stored(title = "Oma")
        open(task.id)
        titleField().performTextInput("\nPost")
        click(R.string.save)
        waitForTitles("Oma Post")
    }

    @Test
    fun linesSurviveBeingPacked() {
        add()
        titleField().performTextInput("Oma\nPost")
        waitFor(text(R.string.lines_pasted, 2))
        click(R.string.one_task)
        compose.waitForIdle()
        val restored = EditViewModel(
            repository, settings, { now },
            SavedStateHandle(handle.keys().associateWith { parcelled(handle.get<Any>(it)!!) }),
        )
        assertEquals(model.editor, restored.editor)
        assertEquals(listOf("Oma", "Post"), restored.editor!!.lines)
        assertEquals(true, restored.editor!!.asOne)
    }

    private fun pressBack() {
        compose.waitForIdle()
        // A key goes to the window with the focus, which the sheet only gets a moment after it is drawn.
        compose.waitUntil(5_000) { WindowInspector.getGlobalWindowViews().last().hasWindowFocus() }
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
    }

    /** A keyboard on its way out still takes the key now and then: then once more. */
    private fun pressBackUntil(done: () -> Boolean) {
        repeat(3) {
            pressBack()
            if (runCatching { compose.waitUntil(1_500, done) }.isSuccess) return
        }
        throw AssertionError("Back did nothing")
    }

    /** With the keyboard open, back and gestures would only close that. */
    private fun hideKeyboard() {
        compose.waitForIdle()
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        compose.waitUntil(5_000) {
            val shown = automation.executeShellCommand("dumpsys input_method")
                .use { android.os.ParcelFileDescriptor.AutoCloseInputStream(it).bufferedReader().readText() }
                .contains("mInputShown=true")
            if (shown) pressBack()
            !shown
        }
        Thread.sleep(500)
    }
}

/** The app as a whole, with its real storage; what a test adds it takes away again. */
@RunWith(AndroidJUnit4::class)
class EditFromOutsideTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app = context.applicationContext as App
    private var list = 0L

    @Before
    fun setUp() {
        list = runBlocking {
            // A list of its own beside the first one, so that it can be deleted again.
            app.repository.ensureFirstList("Aufgaben")
            app.repository.addList("Testliste ${UUID.randomUUID().toString().take(4)}")
        }
    }

    @After
    fun tearDown() {
        runBlocking { app.repository.deleteList(list) }
    }

    private fun name() = runBlocking { app.repository.lists.first().first { it.id == list }.name }

    private fun addTask(title: String): Long = runBlocking {
        app.repository.save(
            Task(uid = UUID.randomUUID().toString(), listId = list, title = title, createdAt = ZonedDateTime.now().toInstant(), modifiedAt = ZonedDateTime.now().toInstant()),
        )
    }

    private fun launch(taskId: Long? = null): ActivityScenario<MainActivity> = ActivityScenario.launch(
        Intent(context, MainActivity::class.java).apply { taskId?.let { putExtra(EXTRA_TASK_ID, it) } },
    )

    private fun waitFor(text: String) = compose.waitUntil(5_000) {
        compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }

    @Test
    fun theDraftSurvivesRecreation() {
        launch().use { scenario ->
            val add = context.getString(R.string.add_task)
            compose.waitUntil(5_000) {
                compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(add)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.tapButton(add)
            waitFor(add)
            compose.onNode(hasSetTextAction()).performTextInput("Halb fertig")

            scenario.recreate()

            waitFor("Halb fertig")
        }
    }

    @Test
    fun aPhraseTakenBackStaysThatThroughRecreation() {
        launch().use { scenario ->
            val add = context.getString(R.string.add_task)
            val undo = context.getString(R.string.undo_recognition)
            compose.waitUntil(5_000) {
                compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(add)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.tapButton(add)
            waitFor(add)
            compose.onNode(hasSetTextAction()).performTextInput("Trash tomorrow")
            compose.onNodeWithContentDescription(undo).performClick()

            scenario.recreate()

            waitFor("Trash tomorrow")
            compose.onNodeWithContentDescription(undo).assertDoesNotExist()
        }
    }

    @Test
    fun aKnownTaskOpensWithItsListOnceOnly() {
        val id = addTask("Von aussen")
        launch(id).use { scenario ->
            waitFor(context.getString(R.string.edit_task))
            compose.onNode(isSelectable() and hasText(name())).assertExists()
            compose.onNode(isSelectable() and hasText(name())).assertIsSelected()
            compose.onNodeWithText(context.getString(R.string.delete)).assertExists()

            compose.onNodeWithText(context.getString(R.string.save)).performScrollTo().performClick()
            compose.waitForIdle()
            scenario.recreate()

            waitFor("Von aussen")
            Thread.sleep(500)
            compose.onNodeWithText(context.getString(R.string.edit_task)).assertDoesNotExist()
        }
    }

    @Test
    fun aTaskDeletedInTheSheetCanBeBroughtBack() {
        val id = addTask("Aus Versehen")
        val before = runBlocking { app.repository.task(id) }
        launch(id).use {
            waitFor(context.getString(R.string.edit_task))
            compose.waitForIdle()
            compose.onNodeWithText(context.getString(R.string.delete)).performScrollTo().performClick()

            waitFor(context.getString(R.string.deleted))
            compose.onNodeWithText("Aus Versehen").assertDoesNotExist()
            compose.onNodeWithText(context.getString(R.string.undo)).performClick()

            waitFor("Aus Versehen")
            assertEquals(before, runBlocking { app.repository.task(id) })
        }
    }

    /** What a tap on the collapsed group of reminders starts the app with. */
    private fun todayIntent() = Intent(context, MainActivity::class.java).setAction("eu.cleartasks.app.OPEN_TODAY")

    private fun tapSummary(scenario: ActivityScenario<MainActivity>) {
        compose.waitForIdle()
        scenario.onActivity {
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, todayIntent())
        }
        compose.waitForIdle()
    }

    private fun todayTab() = compose.onNode(isSelectable() and hasText(context.getString(R.string.tab_today)))

    private fun listTab() = compose.onNode(isSelectable() and hasText(name()))

    /** The app with a list of the test open, so that Today is another tab. */
    private fun openOnList(intent: Intent = Intent(context, MainActivity::class.java)): ActivityScenario<MainActivity> {
        runBlocking { app.settings.setLastListId(list) }
        return ActivityScenario.launch(intent)
    }

    @Test
    fun theSummaryStartsTheAppOnTodayAndARotationStaysWhereTheUserWent() {
        openOnList(todayIntent()).use { scenario ->
            compose.waitUntil(5_000) {
                compose.onAllNodes(hasText(name())).fetchSemanticsNodes().isNotEmpty()
            }
            compose.waitForIdle()
            todayTab().assertIsSelected()
            listTab().performScrollTo().performClick()
            compose.waitForIdle()

            scenario.recreate()
            compose.waitForIdle()
            Thread.sleep(500)

            listTab().assertIsSelected()
        }
    }

    @Test
    fun theSummaryOpensTodayInTheRunningAppAndClosesAnUnchangedSheet() {
        val id = addTask("Unberuehrt")
        openOnList().use { scenario ->
            waitFor("Unberuehrt")
            compose.onNodeWithText("Unberuehrt").performClick()
            waitFor(context.getString(R.string.edit_task))

            tapSummary(scenario)

            todayTab().assertIsSelected()
            compose.onNodeWithText(context.getString(R.string.edit_task)).assertDoesNotExist()
        }
    }

    @Test
    fun theSummaryAsksBeforeAChangedDraftGoes() {
        openOnList().use { scenario ->
            val add = context.getString(R.string.add_task)
            compose.waitUntil(5_000) {
                compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(add)).fetchSemanticsNodes().isNotEmpty()
            }
            compose.tapButton(add)
            waitFor(add)
            compose.onNode(hasSetTextAction()).performTextInput("Entwurf")

            tapSummary(scenario)

            waitFor(context.getString(R.string.discard_title))
            compose.onNodeWithText(context.getString(R.string.cancel)).performClick()
            compose.waitForIdle()
            compose.onNodeWithText("Entwurf").assertExists()

            tapSummary(scenario)
            waitFor(context.getString(R.string.discard_title))
            compose.onNodeWithText(context.getString(R.string.discard)).performClick()
            compose.waitForIdle()
            compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
            todayTab().assertIsSelected()
        }
    }

    @Test
    fun anUnknownTaskOpensOnlyTheApp() {
        showsNoSheet(launch(Long.MAX_VALUE))
    }

    @Test
    fun aDoneTaskOpensOnlyTheApp() {
        val id = addTask("Fertig")
        runBlocking { app.repository.checkOff(id, null) }
        showsNoSheet(launch(id))
    }

    private fun showsNoSheet(scenario: ActivityScenario<MainActivity>) = scenario.use {
        val add = context.getString(R.string.add_task)
        compose.waitUntil(5_000) {
            compose.onAllNodes(androidx.compose.ui.test.hasContentDescription(add)).fetchSemanticsNodes().isNotEmpty()
        }
        Thread.sleep(1_000)
        compose.waitForIdle()
        compose.onAllNodes(hasSetTextAction()).assertCountEquals(0)
    }
}
