package eu.cleartasks.app.ui.edit

import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.ReadTitle
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.RecurrenceEnd
import eu.cleartasks.app.core.SubtaskDraft
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.cleanNote
import eu.cleartasks.app.core.cleanTitle
import eu.cleartasks.app.core.firstMatchingDate
import eu.cleartasks.app.core.mergeSubtasks
import eu.cleartasks.app.core.phrases.DatePhrase
import eu.cleartasks.app.core.phrases.titleWithout
import eu.cleartasks.app.core.reanchored
import eu.cleartasks.app.core.recurrenceFrom
import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.core.subtaskDrafts
import eu.cleartasks.app.core.tagKey
import eu.cleartasks.app.ui.home.HomeTab
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** What the edit sheet holds. [taskId] 0 is a task that is not stored yet. */
data class EditDraft(
    val taskId: Long = 0,
    val title: String = "",
    val listId: Long,
    val date: LocalDate? = null,
    val time: LocalTime? = null,
    val recurrence: Recurrence? = null,
    val remind: Boolean = true,
    /** The date came with the Today or the Upcoming tab, not from the user. */
    val datePreset: Boolean = false,
    val important: Boolean = false,
    val note: String = "",
    val subtasks: List<SubtaskDraft> = emptyList(),
    val tags: List<String> = emptyList(),
    /** Of an entry on a shopping list; null as long as the user has not chosen another one. */
    val department: Department? = null,
) {
    val canSave: Boolean get() = cleanTitle(title).isNotEmpty()

    /** Without a date there is no time and no recurrence. */
    fun withDate(date: LocalDate?): EditDraft = when (date) {
        this.date -> copy(datePreset = false)
        null -> copy(date = null, time = null, recurrence = null, datePreset = false)
        else -> copy(date = date, recurrence = recurrence?.reanchored(date), datePreset = false)
    }

    fun withTime(time: LocalTime?, today: LocalDate): EditDraft =
        if (time == null) copy(time = null) else withDate(date ?: today).copy(time = time)

    /** A null [frequency] stops the repeating. The day a rule counts from stays with the frequency. */
    fun withRecurrence(
        frequency: Frequency?,
        interval: Int,
        weekdays: Set<DayOfWeek>,
        today: LocalDate,
        end: RecurrenceEnd? = recurrence?.end,
        fromDone: Boolean = recurrence?.fromDone == true,
    ): EditDraft {
        if (frequency == null) return copy(recurrence = null)
        val date = date
            ?: if (frequency == Frequency.WEEKLY && weekdays.isNotEmpty()) {
                firstMatchingDate(weekdays, today)
            } else {
                today
            }
        val days = if (frequency == Frequency.WEEKLY) weekdays.ifEmpty { setOf(date.dayOfWeek) } else emptySet()
        val count = interval.coerceIn(1, 99)
        val rule = (recurrence?.takeIf { it.frequency == frequency } ?: recurrenceFrom(frequency, count, days, date))
            .copy(interval = count, weekdays = days, end = end, fromDone = fromDone && frequency != Frequency.WEEKLY)
        return copy(date = date, recurrence = rule, datePreset = false)
    }

    /** What saving stores while [phrase] is recognized in the title. */
    fun withPhrase(phrase: DatePhrase): EditDraft {
        val dated = withDate(phrase.date)
            .copy(title = phrase.titleWithout(title), time = phrase.time ?: time)
        val repeat = phrase.repeat ?: return dated
        return dated.withRecurrence(repeat.frequency, repeat.interval, repeat.weekdays, today = phrase.date)
    }

    /** What saving stores while [read] is what the title says. */
    fun withRead(read: ReadTitle): EditDraft = (read.phrase?.let(::withPhrase) ?: this)
        .copy(title = read.title, tags = (tags + read.tags.map { it.name }).distinctBy(::tagKey))

    /** Whether saving this would store something else than saving [other]. */
    fun differsFrom(other: EditDraft): Boolean = keepingDayOf(other).asStored() != other.asStored()

    /**
     * With date and frequency as in [other], saving keeps the day the stored rule counts from (see
     * [applyTo]), whatever a date changed and changed back has left in this draft.
     */
    private fun keepingDayOf(other: EditDraft): EditDraft {
        val rule = recurrence ?: return this
        val old = other.recurrence?.takeIf { date == other.date && it.frequency == rule.frequency }
            ?: return this
        return copy(recurrence = rule.copy(monthDay = old.monthDay, month = old.month))
    }

    private fun asStored() = copy(
        title = cleanTitle(title),
        remind = date != null && remind,
        datePreset = false,
        note = cleanNote(note),
        subtasks = subtasks.mapNotNull { row ->
            cleanTitle(row.title).takeIf { it.isNotEmpty() }?.let { SubtaskDraft(row.uid, it) }
        },
        tags = tags.map(::tagKey).sorted(),
    )

    /**
     * [stored], the task as it is now, with what this draft says. [original] is the draft the sheet
     * opened with: a due date or time the user has left alone does not undo one that has moved on
     * since, a rule keeps its day as long as neither date nor frequency was changed, and its
     * end as long as that was left alone.
     */
    fun applyTo(stored: Task, original: EditDraft, now: Instant): Task {
        val date = if (date != original.date) date else stored.due?.date
        val time = if (time != original.time) time else stored.due?.time
        val rule = recurrence?.let { rule ->
            val old = stored.recurrence
            val placed = when {
                date == null -> null
                this.date != original.date -> rule
                old?.frequency == rule.frequency -> rule.copy(monthDay = old.monthDay, month = old.month)
                else -> rule.reanchored(date)
            }
            // Checking off has counted down meanwhile.
            if (old != null && rule.end == original.recurrence?.end) placed?.copy(end = old.end) else placed
        }
        return stored.copy(
            listId = listId,
            title = cleanTitle(title),
            due = date?.let { Due(it, time) },
            recurrence = rule,
            remind = date != null && remind,
            important = important,
            note = cleanNote(note),
            subtasks = mergeSubtasks(stored.subtasks, subtasks, original.subtasks, now),
            tags = if (tags == original.tags) stored.tags else tags,
        )
    }
}

/** A task without a date has no choice about reminding stored, so its switch starts on. */
fun Task.toDraft() = EditDraft(
    taskId = id,
    title = title,
    listId = listId,
    date = due?.date,
    time = due?.time,
    recurrence = recurrence,
    remind = due == null || remind,
    important = important,
    note = note,
    subtasks = subtaskDrafts(),
    tags = tags,
)

/** What the time picker starts with for a task that has no time yet, seen at [now]. */
fun nextFullHour(now: LocalTime): LocalTime =
    // After 23:00 that would be the start of the same day, overdue at once.
    if (now.hour == 23) LocalTime.of(23, 59) else LocalTime.of(now.hour + 1, 0)

/** How many days from today the sheet for a new task presets; null presets no date. */
val HomeTab.presetDays: Int?
    get() = when (this) {
        HomeTab.Today -> 0
        HomeTab.Upcoming -> 1
        is HomeTab.OfList -> null
    }

/** The empty sheet for the open [tab]; from one that is no list the task goes to the last list. */
fun newDraft(tab: HomeTab, lastListId: Long, today: LocalDate): EditDraft =
    newDraft((tab as? HomeTab.OfList)?.listId ?: lastListId, tab.presetDays, today)

fun newDraft(listId: Long, presetDays: Int?, today: LocalDate): EditDraft =
    EditDraft(listId = listId, date = presetDays?.let { today.plusDays(it.toLong()) }, datePreset = presetDays != null)

/** The date picker counts in the milliseconds of UTC midnight, whatever the device's time zone. */
fun LocalDate.toPickerMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

fun pickerDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
