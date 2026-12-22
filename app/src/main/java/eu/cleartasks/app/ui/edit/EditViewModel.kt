package eu.cleartasks.app.ui.edit

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.cleanTitle
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.ui.home.HomeTab
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.util.UUID

private const val KEY = "editor"
private const val REMINDER_KEY = "reminderSaved"

/**
 * The open sheet. [original] is what it opened with, [fromToday] whether it was opened from the
 * Today tab, and [next] the task to open once the user has agreed to discard the changes.
 */
data class Editor(
    val draft: EditDraft,
    val original: EditDraft = draft,
    val fromToday: Boolean = false,
    val askingDiscard: Boolean = false,
    val askingDelete: Boolean = false,
    val next: Long? = null,
) {
    val isNew: Boolean get() = draft.taskId == 0L
    val changed: Boolean get() = draft.differsFrom(original)
}

class EditViewModel(
    private val repository: TaskRepository,
    private val settings: Settings,
    private val clock: () -> ZonedDateTime,
    private val saved: SavedStateHandle,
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

    val lists: Flow<List<TaskList>> = repository.lists

    fun today(): LocalDate = clock().toLocalDate()

    fun timeNow(): LocalTime = clock().toLocalTime()

    /** The empty sheet for [tab], which is null while the main screen is still loading. */
    fun add(tab: HomeTab?) {
        if (tab == null) return
        viewModelScope.launch {
            val lists = repository.lists.first()
            val last = settings.lastListId.first()
            val lastListId = lists.firstOrNull { it.id == last }?.id ?: lists.firstOrNull()?.id
            if (editor != null || lastListId == null) return@launch
            editor = Editor(newDraft(tab, lastListId, today()), fromToday = tab == HomeTab.Today)
        }
    }

    /** The sheet for a stored task; nothing happens for one that is done or gone. */
    fun open(taskId: Long) {
        viewModelScope.launch {
            val task = repository.task(taskId)
            if (task == null || task.completedAt != null) return@launch
            val current = editor
            editor = when {
                current == null || !current.changed -> Editor(task.toDraft())
                current.draft.taskId == taskId -> current
                else -> current.copy(askingDiscard = true, next = taskId)
            }
        }
    }

    fun change(change: (EditDraft) -> EditDraft) {
        editor = editor?.let { it.copy(draft = change(it.draft)) }
    }

    /** Enter in the title: a new task is saved and makes way for the next one. */
    fun enter() {
        val current = editor?.takeIf { it.draft.canSave } ?: return
        if (current.isNew) {
            val date = today().takeIf { current.fromToday }
            editor = Editor(EditDraft(listId = current.draft.listId, date = date), fromToday = current.fromToday)
        } else {
            editor = null
        }
        store(current)
    }

    fun save() {
        val current = editor?.takeIf { it.draft.canSave } ?: return
        editor = null
        store(current)
    }

    /** The user wants the sheet gone; with changes that needs their yes first. */
    fun close() {
        editor = editor?.let { if (it.changed) it.copy(askingDiscard = true) else null }
    }

    /** Something else is wanted from outside: the sheet goes, but changes not without a yes. */
    fun leave() {
        editor = editor?.let {
            if (it.changed) it.copy(askingDiscard = true, askingDelete = false, next = null) else null
        }
    }

    fun discard() {
        val next = editor?.next
        editor = null
        if (next != null) open(next)
    }

    fun keepEditing() {
        editor = editor?.copy(askingDiscard = false, askingDelete = false, next = null)
    }

    fun askDelete() {
        editor = editor?.copy(askingDelete = true)
    }

    fun delete() {
        val id = editor?.takeUnless { it.isNew }?.draft?.taskId ?: return
        editor = null
        viewModelScope.launch { repository.delete(id) }
    }

    fun reminderHandled() {
        reminderSaved = false
    }

    private fun store(editor: Editor) {
        viewModelScope.launch {
            // The sheet is gone already, so what it held must get through.
            val stored = withContext(NonCancellable) { write(editor.draft, editor.original) }
            if (stored && editor.draft.date != null && editor.draft.remind) reminderSaved = true
        }
    }

    /** Writes onto the task as it is now; a task that was deleted or checked off stays as it is. */
    private suspend fun write(draft: EditDraft, original: EditDraft): Boolean {
        val task = if (draft.taskId == 0L) {
            val now = clock().toInstant()
            val blank = Task(
                uid = UUID.randomUUID().toString(),
                listId = draft.listId,
                title = cleanTitle(draft.title),
                createdAt = now,
                modifiedAt = now,
            )
            draft.applyTo(blank, original = EditDraft(listId = draft.listId))
        } else {
            val stored = repository.task(draft.taskId)
            if (stored == null || stored.completedAt != null) return false
            draft.applyTo(stored, original)
        }
        val lists = repository.lists.first()
        // A restored draft may name a list that is gone by now.
        val listId = task.listId.takeIf { id -> lists.any { it.id == id } } ?: lists.first().id
        repository.save(task.copy(listId = listId))
        return true
    }
}
