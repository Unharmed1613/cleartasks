package eu.cleartasks.app.ui.edit

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.RecurrenceEnd
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.SubtaskDraft
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.phrases.findDatePhrase
import eu.cleartasks.app.core.readTitle
import eu.cleartasks.app.ui.home.HomeTab
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditDraftTest {
    /** A Tuesday. */
    private val today = LocalDate.parse("2026-12-22")
    private val empty = EditDraft(listId = 1)

    private fun date(text: String) = LocalDate.parse(text)

    private fun monthly31(due: String = "2027-02-28", time: LocalTime? = null) = Task(
        id = 7,
        uid = "u",
        listId = 1,
        title = "Rent",
        due = Due(date(due), time),
        recurrence = Recurrence(Frequency.MONTHLY, monthDay = 31),
        remind = true,
        createdAt = Instant.EPOCH,
        modifiedAt = Instant.EPOCH,
    )

    @Test
    fun aTimeWithoutADateMeansToday() {
        val draft = empty.withTime(LocalTime.of(18, 0), today)

        assertEquals(today, draft.date)
        assertEquals(LocalTime.of(18, 0), draft.time)
    }

    @Test
    fun weeklyWithoutADateStartsOnTheNextChosenDay() {
        val draft = empty.withRecurrence(Frequency.WEEKLY, 1, setOf(DayOfWeek.MONDAY), today)

        assertEquals(date("2026-12-28"), draft.date)
    }

    @Test
    fun weeklyKeepsADateThatIsAlreadySet() {
        val draft = empty.withDate(date("2026-12-24"))
            .withRecurrence(Frequency.WEEKLY, 1, setOf(DayOfWeek.MONDAY), today)

        assertEquals(date("2026-12-24"), draft.date)
    }

    @Test
    fun removingTheDateRemovesTimeAndRecurrence() {
        val draft = empty.withTime(LocalTime.NOON, today)
            .withRecurrence(Frequency.DAILY, 1, emptySet(), today)
            .withDate(null)

        assertNull(draft.date)
        assertNull(draft.time)
        assertNull(draft.recurrence)
    }

    @Test
    fun theStarAndTheNoteAreStored() {
        val stored = monthly31()
        val original = stored.toDraft()

        val task = original.copy(important = true, note = " a\nb \n").applyTo(stored, original, noon)

        assertTrue(task.important)
        assertEquals("a\nb", task.note)
        assertEquals(true to "a\nb", task.toDraft().let { it.important to it.note })
    }

    @Test
    fun aNoteOfSpaceIsNoChange() {
        assertFalse(empty.copy(note = " \n ").differsFrom(empty))
        assertTrue(empty.copy(note = "a").differsFrom(empty))
        assertTrue(empty.copy(important = true).differsFrom(empty))
    }

    @Test
    fun onlyTheTodayTabPresetsADateAndAnyChoiceEndsThat() {
        val preset = newDraft(HomeTab.Today, lastListId = 1, today)

        assertTrue(preset.datePreset)
        assertFalse(newDraft(HomeTab.OfList(1), lastListId = 1, today).datePreset)
        assertFalse(preset.withDate(today).datePreset)
        assertFalse(preset.withDate(today.plusDays(1)).datePreset)
        assertFalse(preset.withDate(null).datePreset)
        assertFalse(preset.withRecurrence(Frequency.DAILY, 1, emptySet(), today).datePreset)
        assertFalse(preset.withDate(today).differsFrom(preset))
    }

    private fun recognized(draft: EditDraft) =
        draft.withPhrase(findDatePhrase(draft.title, "de", today.atTime(12, 0), draft.date)!!)

    @Test
    fun aPhraseSetsTitleDateAndRecurrence() {
        val draft = recognized(empty.copy(title = "Müll jeden Montag"))

        assertEquals("Müll", draft.title)
        assertEquals(date("2026-12-28"), draft.date)
        assertEquals(Recurrence(Frequency.WEEKLY, weekdays = setOf(DayOfWeek.MONDAY)), draft.recurrence)
        assertNull(draft.time)
    }

    @Test
    fun aPhraseWithoutATimeKeepsTheChosenOne() {
        val chosen = empty.copy(title = "Müll morgen").withTime(LocalTime.of(18, 0), today)

        val draft = recognized(chosen)

        assertEquals(today.plusDays(1), draft.date)
        assertEquals(LocalTime.of(18, 0), draft.time)
    }

    @Test
    fun aPhraseWithADayMovesAMonthlyRule() {
        val draft = recognized(empty.copy(title = "Miete jeden Monat 31.12."))

        assertEquals(Recurrence(Frequency.MONTHLY, monthDay = 31), draft.recurrence)
    }

    @Test
    fun anotherDateMovesTheMonthDay() {
        val draft = empty.withDate(date("2026-12-31"))
            .withRecurrence(Frequency.MONTHLY, 1, emptySet(), today)
            .withDate(date("2027-01-15"))

        assertEquals(15, draft.recurrence!!.monthDay)
    }

    @Test
    fun theSameDateOrAnotherIntervalKeepsTheMonthDay() {
        val opened = monthly31().toDraft()

        assertEquals(opened, opened.withDate(date("2027-02-28")))
        val wider = opened.withRecurrence(Frequency.MONTHLY, 2, emptySet(), today)
        assertEquals(Recurrence(Frequency.MONTHLY, interval = 2, monthDay = 31), wider.recurrence)
    }

    @Test
    fun anotherFrequencyTakesItsDayFromTheDate() {
        val draft = monthly31().toDraft().withRecurrence(Frequency.YEARLY, 1, emptySet(), today)

        assertEquals(Recurrence(Frequency.YEARLY, monthDay = 28, month = 2), draft.recurrence)
    }

    @Test
    fun weeklyWithoutWeekdaysTakesThatOfTheDate() {
        val draft = empty.withDate(date("2026-12-24"))
            .withRecurrence(Frequency.WEEKLY, 1, emptySet(), today)

        assertEquals(setOf(DayOfWeek.THURSDAY), draft.recurrence!!.weekdays)
    }

    @Test
    fun aTitleOfSpacesCannotBeSaved() {
        assertFalse(empty.copy(title = "  \n ").canSave)
        assertTrue(empty.copy(title = " a ").canSave)
    }

    @Test
    fun aDraftFromTodayGoesToTheLastListAndIsDueToday() {
        assertEquals(EditDraft(listId = 3, date = today, datePreset = true), newDraft(HomeTab.Today, 3, today))
        assertEquals(EditDraft(listId = 2), newDraft(HomeTab.OfList(2), 3, today))
    }

    @Test
    fun aDatedTaskKeepsItsReminderSwitchAndADatelessOneStartsWithItOn() {
        assertFalse(monthly31().copy(remind = false).toDraft().remind)
        assertTrue(monthly31().copy(due = null, recurrence = null, remind = false).toDraft().remind)
    }

    @Test
    fun aDraftHasChangesOnlyWhenWhatWouldBeStoredDiffers() {
        assertFalse(empty.copy(title = "  ").differsFrom(empty))
        // Without a date the switch is not on screen.
        assertFalse(empty.copy(remind = false).differsFrom(empty))
        assertTrue(empty.copy(title = "a").differsFrom(empty))
        assertTrue(empty.withDate(today).differsFrom(empty))
    }

    @Test
    fun aNewTitleKeepsTheMonthDayAndTheRestOfTheStoredTask() {
        val stored = monthly31()
        val original = stored.toDraft()

        val saved = original.copy(title = " New\ntitle ").applyTo(stored, original, noon)

        assertEquals(stored.copy(title = "New title"), saved)
    }

    @Test
    fun aDateChangedAndChangedBackKeepsTheMonthDay() {
        val stored = monthly31()
        val original = stored.toDraft()

        val saved = original.withDate(today).withDate(original.date).applyTo(stored, original, noon)

        assertEquals(31, saved.recurrence!!.monthDay)
    }

    @Test
    fun aDateChangedAndChangedBackIsNoChange() {
        val original = monthly31().toDraft()

        val back = original.withDate(today).withDate(original.date)

        assertFalse(back.differsFrom(original))
        assertTrue(back.copy(title = "New").differsFrom(original))
        assertTrue(original.withDate(today).differsFrom(original))
        assertTrue(back.withRecurrence(Frequency.MONTHLY, 2, emptySet(), today).differsFrom(original))
    }

    @Test
    fun theTimePickerStartsAtTheNextFullHourOfTheSameDay() {
        assertEquals(LocalTime.of(13, 0), nextFullHour(LocalTime.of(12, 59)))
        assertEquals(LocalTime.of(23, 0), nextFullHour(LocalTime.of(22, 0)))
        // 00:00 with today's date would be overdue at once.
        assertEquals(LocalTime.of(23, 59), nextFullHour(LocalTime.of(23, 0)))
        assertEquals(LocalTime.of(23, 59), nextFullHour(LocalTime.of(23, 30)))
    }

    @Test
    fun aDueDateThatMovedOnElsewhereStays() {
        val original = monthly31().toDraft()
        val moved = monthly31(due = "2027-03-31")

        val saved = original.copy(title = "New").applyTo(moved, original, noon)

        assertEquals(moved.copy(title = "New"), saved)
    }

    @Test
    fun aNewTimeGoesOntoTheDateThatMovedOn() {
        val original = monthly31().toDraft()
        val moved = monthly31(due = "2027-03-31")

        val saved = original.withTime(LocalTime.NOON, today).applyTo(moved, original, noon)

        assertEquals(Due(date("2027-03-31"), LocalTime.NOON), saved.due)
    }

    @Test
    fun aDateTheUserChangedWinsOverTheStoredOne() {
        val original = monthly31().toDraft()

        val saved = original.withDate(date("2027-03-15"))
            .applyTo(monthly31(due = "2027-03-31"), original, noon)

        assertEquals(Due(date("2027-03-15")), saved.due)
        assertEquals(15, saved.recurrence!!.monthDay)
    }

    @Test
    fun aNewFrequencyIsAnchoredOnTheStoredDate() {
        val original = monthly31().toDraft()

        val saved = original.withRecurrence(Frequency.YEARLY, 1, emptySet(), today)
            .applyTo(monthly31(due = "2027-03-31"), original, noon)

        assertEquals(Recurrence(Frequency.YEARLY, monthDay = 31, month = 3), saved.recurrence)
    }

    @Test
    fun aTaskWithoutADateIsNotRemindedOf() {
        val original = monthly31().toDraft()

        val saved = original.withDate(null).applyTo(monthly31(), original, noon)

        assertNull(saved.due)
        assertNull(saved.recurrence)
        assertFalse(saved.remind)
    }

    @Test
    fun thePickerDayIsTheSameDayInEveryTimeZone() {
        val before = TimeZone.getDefault()
        try {
            listOf("Pacific/Kiritimati", "Pacific/Pago_Pago", "Europe/Berlin").forEach {
                TimeZone.setDefault(TimeZone.getTimeZone(it))
                assertEquals(1_798_675_200_000, today.plusDays(9).toPickerMillis())
                assertEquals(date("2026-12-31"), pickerDate(1_798_675_200_000))
            }
        } finally {
            TimeZone.setDefault(before)
        }
    }

    @Test
    fun aDraftFromUpcomingGoesToTheLastListAndIsDueTomorrow() {
        assertEquals(
            EditDraft(listId = 3, date = today.plusDays(1), datePreset = true),
            newDraft(HomeTab.Upcoming, 3, today),
        )
    }

    private val noon = Instant.parse("2026-12-22T11:00:00Z")
    private val tenTimes = RecurrenceEnd.AfterCount(10)

    @Test
    fun theEndStaysUntilItIsChanged() {
        val ending = empty.withRecurrence(Frequency.WEEKLY, 1, setOf(DayOfWeek.MONDAY), today, tenTimes)
        assertEquals(tenTimes, ending.recurrence?.end)

        assertEquals(tenTimes, ending.withDate(today.plusDays(3)).recurrence?.end)
        assertEquals(tenTimes, ending.withRecurrence(Frequency.WEEKLY, 2, emptySet(), today).recurrence?.end)
        assertEquals(tenTimes, ending.withRecurrence(Frequency.DAILY, 1, emptySet(), today).recurrence?.end)
        assertNull(ending.withRecurrence(Frequency.WEEKLY, 1, emptySet(), today, end = null).recurrence?.end)
        assertNull(ending.withRecurrence(null, 1, emptySet(), today).recurrence)
    }

    @Test
    fun anotherEndIsAChange() {
        val original = monthly31().toDraft()
        val ending = original.withRecurrence(Frequency.MONTHLY, 1, emptySet(), today, tenTimes)

        assertTrue(ending.differsFrom(original))
        assertEquals(tenTimes, ending.applyTo(monthly31(), original, noon).recurrence?.end)
    }

    @Test
    fun aCountThatWentDownMeanwhileIsNotPutBack() {
        fun endingAfter(count: Int) = monthly31().let {
            it.copy(recurrence = it.recurrence!!.copy(end = RecurrenceEnd.AfterCount(count)))
        }
        val original = endingAfter(3).toDraft()

        val saved = original.copy(title = "Other").applyTo(endingAfter(2), original, noon)

        assertEquals(RecurrenceEnd.AfterCount(2), saved.recurrence?.end)
    }

    @Test
    fun subtasksAreCarriedIntoTheTaskAndBlankOnesAreNoChange() {
        val subtask = Subtask("a", "Passport", null, Instant.EPOCH, Instant.EPOCH)
        val stored = monthly31().copy(subtasks = listOf(subtask))
        val original = stored.toDraft()
        assertEquals(listOf(SubtaskDraft("a", "Passport")), original.subtasks)

        val blank = original.copy(subtasks = original.subtasks + SubtaskDraft("b", "  "))
        assertEquals(false, blank.differsFrom(original))

        val typed = original.copy(subtasks = original.subtasks + SubtaskDraft("b", " Bag"))
        assertTrue(typed.differsFrom(original))
        val now = Instant.parse("2026-12-22T11:00:00Z")
        assertEquals(
            listOf(subtask, Subtask("b", "Bag", null, now, now)), typed.applyTo(stored, original, now).subtasks,
        )
        assertTrue(original.copy(subtasks = emptyList()).differsFrom(original))
    }

    private fun read(title: String) = readTitle(title, "de", today.atTime(12, 0))

    @Test
    fun whatIsReadInTheTitleGoesIntoTheDraft() {
        val title = "Oma morgen anrufen #Familie #Oma"
        val draft = empty.copy(title = title, tags = listOf("Anruf", "oma"))

        val result = draft.withRead(read(title))

        assertEquals("Oma anrufen", result.title)
        assertEquals(today.plusDays(1), result.date)
        assertEquals(listOf("Anruf", "oma", "Familie"), result.tags)
        assertEquals(empty.copy(title = "Oma"), empty.copy(title = "Oma").withRead(read("Oma")))
    }

    @Test
    fun tagsLeftAloneStayAsTheyAreStoredNow() {
        val original = monthly31().copy(tags = listOf("Haus")).toDraft()
        val renamed = monthly31().copy(tags = listOf("Heim"))

        assertEquals(listOf("Heim"), original.copy(title = "x").applyTo(renamed, original, noon).tags)
        val more = original.copy(tags = original.tags + "neu")
        assertEquals(listOf("Haus", "neu"), more.applyTo(renamed, original, noon).tags)
        assertTrue(more.differsFrom(original))
        // Another order or spelling is none.
        assertEquals(false, more.copy(tags = listOf("neu", "haus")).differsFrom(more))
    }
}
