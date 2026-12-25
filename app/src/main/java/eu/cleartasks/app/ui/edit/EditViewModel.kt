package eu.cleartasks.app.ui.edit

import android.os.Bundle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleartasks.app.core.MAX_SUBTASKS
import eu.cleartasks.app.core.MAX_TAGS
import eu.cleartasks.app.core.ReadTitle
import eu.cleartasks.app.core.SubtaskDraft
import eu.cleartasks.app.core.TagCount
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.cleanNote
import eu.cleartasks.app.core.cleanTitle
import eu.cleartasks.app.core.findTags
import eu.cleartasks.app.core.phrases.DatePhrase
import eu.cleartasks.app.core.phrases.phraseTexts
import eu.cleartasks.app.core.phrases.texts
import eu.cleartasks.app.core.readTitle
import eu.cleartasks.app.core.splitLines
import eu.cleartasks.app.core.tagKey
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.ui.home.HomeTab
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val KEY = "editor"
private const val REMINDER_KEY = "reminderSaved"

/**
 * The open sheet. [original] is what it opened with, [presetDays] how many days from today it presets
 * for a new task, null for none, and [next] the task to open once the user has agreed to discard the changes.
 * [ignored] holds date texts that stay in the title: those the user took back, and those that were
 * in a stored title already; [ignoredTags] does so for the keys of tags. [noteOpen] says whether the field for the note is there.
 */
data class Editor(
    val draft: EditDraft,
    val original: EditDraft = draft,
    val presetDays: Int? = null,
    val askingDiscard: Boolean = false,
    val next: Long? = null,
    val ignored: Set<String> = emptySet(),
    val noteOpen: Boolean = draft.note.isNotEmpty(),
    val ignoredTags: Set<String> = emptySet(),
) {
    val isNew: Boolean get() = draft.taskId == 0L
    val changed: Boolean get() = draft.differsFrom(original)
}

class EditViewModel(
    private val repository: TaskRepository,
    private val settings: Settings,
    private val clock: () -> ZonedDateTime,
    private val saved: SavedStateHandle,
    private val language: () -> String = { Locale.getDefault().language },
    /** Whether enter in the title of a new task saves it and is done, rather than on to the next. */
    private val closesOnEnter: Boolean = false,
) : ViewModel() {
    // Compose state rather than a flow: a text field must see its own input at once.
    private var state by mutableStateOf(saved.get<Bundle>(KEY)?.toEditor())

    /** Null while no sheet is open. */
    var editor: Editor?
        get() = state
        private set(value) {
            state = value
            saved[KEY] = value?.toBundle()
        }

    private var reminder by mutableStateOf(saved[REMINDER_KEY] ?: false)

    /** A task to be reminded of has been stored from the sheet: the permissions are due. */
    var reminderSaved: Boolean
        get() = reminder
        private set(value) {
            reminder = value
            saved[REMINDER_KEY] = value
        }

    /** Something from the sheet is being stored. */
    var saving by mutableStateOf(false)
        private set

    /** The name of the list the last task has gone to, until that has been said. */
    var savedIn by mutableStateOf<String?>(null)
        private set

    val lists: Flow<List<TaskList>> = repository.lists

    /** One time for all that the sheet shows and saves, so that both agree over midnight. */
    private var now by mutableStateOf(clock())

    /** What is recognized in the title of the open sheet right now. */
    val read: ReadTitle? by derivedStateOf {
        editor?.let { editor ->
            readTitle(
                title = editor.draft.title,
                language = language(),
                now = now.toLocalDateTime(),
                chosen = editor.draft.date.takeUnless { editor.draft.datePreset },
                ignored = editor.ignored,
                // A preset may be from before midnight.
                earliest = maxOf(editor.draft.date?.takeIf { editor.draft.datePreset } ?: today(), today()),
                ignoredTags = editor.ignoredTags,
                chosenTags = editor.draft.tags,
            )
        }
    }

    val phrase: DatePhrase? get() = read?.phrase

    /** The draft with date phrase and tags applied: what the chips show and saving stores. */
    val result: EditDraft?
        get() = editor?.draft?.let { draft -> read?.let(draft::withRead) ?: draft }

    fun today(): LocalDate = now.toLocalDate()

    fun timeNow(): LocalTime = now.toLocalTime()

    /** Keeps the time current, at once and then at each new minute, until cancelled. */
    suspend fun keepTime() {
        while (true) {
            now = clock()
            delay(60_000L - now.second * 1_000L - now.nano / 1_000_000)
        }
    }

    /** The empty sheet for [tab], which is null while the main screen is still loading. */
    fun add(tab: HomeTab?) {
        if (tab != null) viewModelScope.launch { showNew(tab) { editor == null } }
    }

    /** Like [add], but takes the place of an open sheet that nothing has been typed into. */
    suspend fun addAnew(tab: HomeTab) = showNew(tab) { editor?.changed != true }

    private suspend fun showNew(tab: HomeTab, free: () -> Boolean) {
        val lists = repository.lists.first()
        val last = settings.lastListId.first()
        val lastListId = lists.firstOrNull { it.id == last }?.id ?: lists.firstOrNull()?.id
        if (!free() || lastListId == null) return
        now = clock()
        editor = Editor(newDraft(tab, lastListId, today()), presetDays = tab.presetDays)
    }

    /** The sheet for a stored task; nothing happens for one that is done or gone. */
    fun open(taskId: Long) {
        viewModelScope.launch {
            val task = repository.task(taskId)
            if (task == null || task.completedAt != null) return@launch
            val current = editor
            now = clock()
            editor = when {
                current == null || !current.changed ->
                    Editor(
                        draft = task.toDraft(),
                        ignored = phraseTexts(task.title, language(), now.toLocalDateTime()),
                        ignoredTags = findTags(task.title).map { tagKey(it.name) }.toSet(),
                    )
                current.draft.taskId == taskId -> current
                else -> current.copy(askingDiscard = true, next = taskId)
            }
        }
    }

    fun change(change: (EditDraft) -> EditDraft) {
        editor = editor?.let { it.copy(draft = change(it.draft)) }
    }

    /** Shows the field for the note, or takes it away again as long as nothing is in it. */
    fun toggleNote() {
        editor = editor?.let { it.copy(noteOpen = !it.noteOpen || cleanNote(it.draft.note).isNotEmpty()) }
    }

    /** All tags there are, the most used first. */
    val tags: Flow<List<TagCount>> = repository.tags

    /** Does nothing for a task that has all the tags it can have. */
    fun addTag(name: String) {
        val now = result?.tags ?: return
        if (now.size < MAX_TAGS && now.none { tagKey(it) == tagKey(name) }) change { it.copy(tags = it.tags + name) }
    }

    /** A tag in the title becomes text there. */
    fun removeTag(name: String) {
        val key = tagKey(name)
        editor = editor?.let { editor ->
            val typed = read?.tags.orEmpty().any { tagKey(it.name) == key }
            editor.copy(
                draft = editor.draft.copy(tags = editor.draft.tags.filter { tagKey(it) != key }),
                ignoredTags = if (typed) editor.ignoredTags + key else editor.ignoredTags,
            )
        }
    }

    /** What has just been typed or pasted would have been more subtasks than a task can hold. */
    var tooManySubtasks by mutableStateOf(false)
        private set

    private fun changeSubtasks(change: (List<SubtaskDraft>) -> List<SubtaskDraft>) {
        tooManySubtasks = false
        change { it.copy(subtasks = change(it.subtasks)) }
    }

    /**
     * Adds an empty subtask below that of [after], or at the end. Returns its uid; null if the task
     * is full or the one above is still empty.
     */
    fun addSubtask(after: String? = null): String? {
        val rows = editor?.draft?.subtasks ?: return null
        val above = if (after == null) rows.lastIndex else rows.indexOfFirst { it.uid == after }
        if (rows.size >= MAX_SUBTASKS || after != null && rows.getOrNull(above)?.title.isNullOrBlank()) return null
        // An empty one that is there already will do.
        rows.lastOrNull()?.takeIf { after == null && it.title.isBlank() }?.let { return it.uid }
        val row = SubtaskDraft(UUID.randomUUID().toString(), "")
        changeSubtasks { it.take(above + 1) + row + it.drop(above + 1) }
        return row.uid
    }

    /**
     * What is in the field of a subtask now. Several lines become several subtasks, all or none.
     * Returns the uid of the one the cursor belongs in; null if nothing was taken.
     */
    fun typeSubtask(uid: String, text: String): String? {
        val rows = editor?.draft?.subtasks ?: return null
        val at = rows.indexOfFirst { it.uid == uid }.takeIf { it >= 0 } ?: return null
        val lines = if (text.any { it == '\n' || it == '\r' }) splitLines(text).ifEmpty { listOf("") } else listOf(text)
        if (rows.size - 1 + lines.size > MAX_SUBTASKS) {
            tooManySubtasks = true
            return null
        }
        val added = lines.drop(1).map { SubtaskDraft(UUID.randomUUID().toString(), it) }
        changeSubtasks { it.take(at) + it[at].copy(title = lines.first()) + added + it.drop(at + 1) }
        return added.lastOrNull()?.uid ?: uid
    }

    fun deleteSubtask(uid: String) = changeSubtasks { rows -> rows.filter { it.uid != uid } }

    fun moveSubtask(from: Int, to: Int) =
        changeSubtasks { rows -> rows.toMutableList().apply { add(to, removeAt(from)) } }

    /**
     * For date, time and recurrence: takes the date phrase over first. What is left of the title
     * must not overrule the change, so nothing in it is recognized any more.
     */
    fun changeDue(change: (EditDraft) -> EditDraft) {
        // The tags stay in the title.
        val draft = editor?.draft?.let { draft -> phrase?.let(draft::withPhrase) ?: draft } ?: return
        val left = if (phrase == null) emptySet() else phraseTexts(draft.title, language(), now.toLocalDateTime())
        editor = editor?.let { it.copy(draft = change(draft), ignored = it.ignored + left) }
    }

    /** The recognized text stays in the title and is no date in this sheet. */
    fun rejectPhrase() {
        val texts = phrase?.texts(editor?.draft?.title ?: return) ?: return
        editor = editor?.let { it.copy(ignored = it.ignored + texts) }
    }

    /** Enter in the title: a new task is saved and makes way for the next one, unless [closesOnEnter]. */
    fun enter() {
        val current = toStore() ?: return
        if (current.isNew && !closesOnEnter) {
            now = clock()
            val next = newDraft(current.draft.listId, current.presetDays, today())
            editor = Editor(next, presetDays = current.presetDays)
        } else {
            editor = null
        }
        store(current)
    }

    fun save() {
        val current = toStore() ?: return
        editor = null
        store(current)
    }

    /** The open sheet with the date phrase applied; null while there is nothing to save. */
    private fun toStore(): Editor? = result?.takeIf { it.canSave }?.let { editor?.copy(draft = it) }

    /** The user wants the sheet gone; with changes that needs their yes first. */
    fun close() {
        editor = editor?.let { if (it.changed) it.copy(askingDiscard = true) else null }
    }

    /** Something else is wanted from outside: the sheet goes, but changes not without a yes. */
    fun leave() {
        editor = editor?.let {
            if (it.changed) it.copy(askingDiscard = true, next = null) else null
        }
    }

    fun discard() {
        val next = editor?.next
        editor = null
        if (next != null) open(next)
    }

    fun keepEditing() {
        editor = editor?.copy(askingDiscard = false, next = null)
    }

    /** Closes the sheet and returns the task to delete; null for one that was never stored. */
    fun delete(): Long? {
        val id = editor?.takeUnless { it.isNew }?.draft?.taskId ?: return null
        editor = null
        return id
    }

    fun reminderHandled() {
        reminderSaved = false
    }

    fun savedInShown() {
        savedIn = null
    }

    private fun store(editor: Editor) {
        saving = true
        viewModelScope.launch {
            // The sheet is gone already, so what it held must get through.
            val list = withContext(NonCancellable) { write(editor.draft, editor.original) }
            savedIn = list?.name
            if (list != null && editor.draft.date != null && editor.draft.remind) reminderSaved = true
            saving = false
        }
    }

    /**
     * Writes onto the task as it is now and returns its list; null for a task that was deleted or
     * checked off, which stays as it is.
     */
    private suspend fun write(draft: EditDraft, original: EditDraft): TaskList? {
        val now = clock().toInstant()
        val task = if (draft.taskId == 0L) {
            val blank = Task(
                uid = UUID.randomUUID().toString(),
                listId = draft.listId,
                title = cleanTitle(draft.title),
                createdAt = now,
                modifiedAt = now,
            )
            draft.applyTo(blank, original = EditDraft(listId = draft.listId), now)
        } else {
            val stored = repository.task(draft.taskId)
            if (stored == null || stored.completedAt != null) return null
            draft.applyTo(stored, original, now)
        }
        val lists = repository.lists.first()
        // A restored draft may name a list that is gone by now.
        val list = lists.firstOrNull { it.id == task.listId } ?: lists.first()
        repository.save(task.copy(listId = list.id))
        return list
    }
}
