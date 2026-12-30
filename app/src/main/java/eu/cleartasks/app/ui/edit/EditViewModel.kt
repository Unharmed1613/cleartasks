package eu.cleartasks.app.ui.edit

import android.os.Bundle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.MAX_LINES
import eu.cleartasks.app.core.MAX_SUBTASKS
import eu.cleartasks.app.core.MAX_TAGS
import eu.cleartasks.app.core.ReadTitle
import eu.cleartasks.app.core.SharedText
import eu.cleartasks.app.core.SubtaskDraft
import eu.cleartasks.app.core.TagCount
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.cleanNote
import eu.cleartasks.app.core.cleanTitle
import eu.cleartasks.app.core.findTags
import eu.cleartasks.app.core.listForNewTask
import eu.cleartasks.app.core.phrases.DatePhrase
import eu.cleartasks.app.core.phrases.phraseTexts
import eu.cleartasks.app.core.phrases.texts
import eu.cleartasks.app.core.readTitle
import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.core.shopping.Good
import eu.cleartasks.app.core.shopping.splitQuantity
import eu.cleartasks.app.core.shopping.suggestGoods
import eu.cleartasks.app.core.tagKey
import eu.cleartasks.app.core.taskLines
import eu.cleartasks.app.data.GoodsEntered
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.ui.home.GoodsMerged
import eu.cleartasks.app.ui.home.HomeTab
import eu.cleartasks.app.ui.home.TasksAdded
import java.time.Instant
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
 * [lines] are the several lines pasted into the title of a new task, null where there were none;
 * each becomes a task unless the user wants them [asOne].
 * [kind] is that of the chosen list. For a shopping list only title, list and department count; the rest
 * waits in the draft. [sortedInto] is the department that the stored entry has.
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
    val lines: List<String>? = null,
    val asOne: Boolean = false,
    val kind: ListKind = ListKind.TASKS,
    val sortedInto: Department? = null,
) {
    val isNew: Boolean get() = draft.taskId == 0L
    val severalTasks: Boolean get() = kind == ListKind.TASKS && lines != null && !asOne
    val changed: Boolean
        get() = if (isNew && kind == ListKind.SHOPPING) draft.canSave else draft.differsFrom(original)
}

class EditViewModel(
    private val repository: TaskRepository,
    private val settings: Settings,
    private val clock: () -> ZonedDateTime,
    private val saved: SavedStateHandle,
    private val language: () -> String = { Locale.getDefault().language },
    /** Whether enter in the title of a new task saves it and is done, rather than on to the next. */
    private val closesOnEnter: Boolean = false,
    /** Whether a new task can become an entry of a shopping list and the other way round. */
    private val anyList: Boolean = false,
) : ViewModel() {
    // Compose state rather than a flow: a text field must see its own input at once.
    private var state by mutableStateOf(saved.get<Bundle>(KEY)?.toEditor())

    /** Null while no sheet is open. */
    var editor: Editor?
        get() = state
        private set(value) {
            state = value
            if (value == null) merged = null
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

    private var storing by mutableStateOf(0)

    /** Something from the sheet is being stored. */
    val saving: Boolean get() = storing > 0

    /** The name of the list the last task has gone to, until that has been said. */
    var savedIn by mutableStateOf<String?>(null)
        private set

    /** The tasks that several lines have become, until that has been said. */
    var added by mutableStateOf<TasksAdded?>(null)
        private set

    /** The goods entered last that were on the list already, until the sheet closes or that has been said. */
    var merged by mutableStateOf<GoodsMerged?>(null)
        private set

    val lists: Flow<List<TaskList>> = repository.lists

    /** All goods ever entered. */
    val goods: Flow<List<Good>> = repository.goods

    /** One time for all that the sheet shows and saves, so that both agree over midnight. */
    private var now by mutableStateOf(clock())

    /** What is recognized in the title of the open sheet right now. */
    val read: ReadTitle? by derivedStateOf {
        editor?.takeUnless { it.severalTasks || it.kind == ListKind.SHOPPING }?.let { editor ->
            read(editor.draft.title, editor.draft, editor.ignored, editor.ignoredTags)
        }
    }

    private fun read(
        title: String, draft: EditDraft, ignored: Set<String> = emptySet(), ignoredTags: Set<String> = emptySet(),
    ): ReadTitle = readTitle(
        title = title,
        language = language(),
        now = now.toLocalDateTime(),
        chosen = draft.date.takeUnless { draft.datePreset },
        ignored = ignored,
        // A preset may be from before midnight.
        earliest = maxOf(draft.date?.takeIf { draft.datePreset } ?: today(), today()),
        ignoredTags = ignoredTags,
        chosenTags = draft.tags,
    )

    /** What each of the pasted lines will be saved as; null while there is one task only. */
    val lineDrafts: List<EditDraft>? by derivedStateOf {
        editor?.takeIf { it.severalTasks }?.let { editor ->
            val shared = editor.draft.copy(note = "", subtasks = emptyList())
            editor.lines?.map { line -> shared.copy(title = line).withRead(read(line, shared)) }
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

    /**
     * The sheet for a task made of what another app has [shared]. Those words were not written for this
     * app, so no date and no tag is recognized in them.
     */
    suspend fun addShared(shared: SharedText) {
        val list = listForNewTask(
            repository.lists.first(), settings.defaultListId.first(), settings.lastTaskListId.first(),
        ) ?: return
        now = clock()
        val blank = newDraft(list.id, presetDays = null, today())
        editor = Editor(
            draft = blank.copy(title = shared.title, note = shared.note),
            original = blank,
            ignored = phraseTexts(shared.title, language(), now.toLocalDateTime()),
            ignoredTags = findTags(shared.title).map { tagKey(it.name) }.toSet(),
        )
    }

    private suspend fun showNew(tab: HomeTab, free: () -> Boolean) {
        val lists = repository.lists.first()
        val list = listForNewTask(lists, settings.defaultListId.first(), settings.lastTaskListId.first())
        if (!free() || list == null) return
        now = clock()
        val draft = newDraft(tab, list.id, today())
        editor = Editor(draft, presetDays = tab.presetDays, kind = lists.kindOf(draft.listId))
    }

    /** The sheet for a stored task; nothing happens for one that is done or gone. */
    fun open(taskId: Long) {
        viewModelScope.launch {
            val task = repository.task(taskId)
            if (task == null || task.completedAt != null) return@launch
            val kind = repository.lists.first().kindOf(task.listId)
            val current = editor
            now = clock()
            editor = when {
                current == null || !current.changed ->
                    Editor(
                        draft = task.toDraft(),
                        ignored = phraseTexts(task.title, language(), now.toLocalDateTime()),
                        ignoredTags = findTags(task.title).map { tagKey(it.name) }.toSet(),
                        kind = kind,
                        sortedInto = task.department,
                    )
                current.draft.taskId == taskId -> current
                else -> current.copy(askingDiscard = true, next = taskId)
            }
        }
    }

    fun change(change: (EditDraft) -> EditDraft) {
        editor = editor?.let { it.copy(draft = change(it.draft)) }
    }

    private fun List<TaskList>.kindOf(id: Long) = firstOrNull { it.id == id }?.kind ?: ListKind.TASKS

    /** Those of [lists] that the task can go to. */
    fun choicesOf(lists: List<TaskList>): List<TaskList> {
        val editor = editor ?: return emptyList()
        return if (anyList && editor.isNew) lists else lists.filter { it.kind == editor.kind }
    }

    /** The text stays, in a list of the other kind too. */
    fun chooseList(list: TaskList) {
        val before = editor ?: return
        val lines = before.lines.takeIf { before.severalTasks }
        val chosen = before.copy(draft = before.draft.copy(listId = list.id), kind = list.kind)
        merged = null
        editor = when {
            list.kind == before.kind -> chosen
            lines != null -> chosen.copy(draft = chosen.draft.copy(title = lines.joinToString("\n")), lines = null)
            else -> chosen
        }
        // Several goods are several tasks there.
        if (list.kind != before.kind) editor?.draft?.title?.let(::typeTitle)
    }

    /** Pasted into the title were more lines than are taken at once. */
    var tooManyLines by mutableStateOf(false)
        private set

    /** What is in the field of the title now; false if it was not taken. */
    fun typeTitle(text: String): Boolean {
        val lines = if (editor?.isNew == true && text.any { it == '\n' || it == '\r' }) taskLines(text) else emptyList()
        tooManyLines = lines.size > MAX_LINES
        if (tooManyLines) return false
        if (editor?.kind == ListKind.SHOPPING) {
            // Several lines stay lines in the field.
            change { it.copy(title = text) }
            return true
        }
        editor = editor?.let { editor ->
            val changed = editor.copy(draft = editor.draft.copy(title = text))
            when {
                lines.size > 1 ->
                    changed.copy(draft = changed.draft.copy(title = cleanTitle(text)), lines = lines, asOne = false)
                // The lines do not know what is typed into their one task, so there is nothing left to choose about.
                text != editor.draft.title -> changed.copy(lines = null, asOne = false)
                else -> changed
            }
        }
        return true
    }

    fun chooseOneTask(asOne: Boolean) {
        editor = editor?.copy(asOne = asOne)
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
        val lines = if (text.any { it == '\n' || it == '\r' }) taskLines(text).ifEmpty { listOf("") } else listOf(text)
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
        if (editor?.kind == ListKind.SHOPPING) return storeGoods(close = editor?.isNew != true)
        val current = toStore() ?: return
        if (current.isNew && !closesOnEnter) {
            now = clock()
            val next = newDraft(current.draft.listId, current.presetDays, today())
            editor = Editor(next, presetDays = current.presetDays, kind = current.kind)
        } else {
            editor = null
        }
        store(current)
    }

    fun save() {
        if (editor?.kind == ListKind.SHOPPING) return storeGoods(close = true)
        val current = toStore() ?: return
        val lines = lineDrafts
        editor = null
        if (lines == null) store(current) else store(lines)
    }

    /** The [goods] that what is being typed may become. */
    fun suggestions(goods: List<Good>): List<Good> =
        editor?.takeIf { it.isNew && it.kind == ListKind.SHOPPING }
            ?.let { suggestGoods(goods, it.draft.title, language()) }.orEmpty()

    /** Enters a good that was suggested, with the quantity that has been typed. */
    fun take(good: Good) {
        val quantity = splitQuantity(editor?.draft?.title ?: return, language()).quantity
        storeGoods(close = false, text = listOfNotNull(quantity, good.name).joinToString(" "))
    }

    fun forget(good: Good) {
        viewModelScope.launch { repository.forgetGood(good.key) }
    }

    fun undoMerged() {
        val goods = merged?.goods ?: return
        merged = null
        viewModelScope.launch { repository.undoEntered(goods.entered) }
    }

    fun mergedShown() {
        merged = null
    }

    /** Puts [text] on the shopping list; unless it is to [close], the sheet makes room for the next good. */
    private fun storeGoods(close: Boolean, text: String? = editor?.draft?.title) {
        val current = editor ?: return
        val blank = text.isNullOrBlank()
        if (blank && !(close && current.isNew)) return
        editor = if (close) null
            else current.copy(draft = current.draft.copy(title = ""), lines = null, asOne = false)
        merged = null
        if (text == null || blank) return
        storing++
        viewModelScope.launch {
            val (list, goods) = withContext(NonCancellable) { writeGoods(current.draft, text) }
            if (goods != null && goods.merged.isNotEmpty()) merged = GoodsMerged(goods, list.id)
            else if (close) savedIn = list.name
            // The list was gone: the next good goes where this one went.
            editor?.takeIf { it.isNew && it.draft.listId == current.draft.listId && list.id != it.draft.listId }
                ?.let { chooseList(list) }
            storing--
        }
    }

    /** What was typed for a list that is gone goes to another shopping list, or else to one for tasks. */
    private suspend fun writeGoods(draft: EditDraft, text: String): Pair<TaskList, GoodsEntered?> {
        val lists = repository.lists.first()
        val named = lists.firstOrNull { it.id == draft.listId && it.kind == ListKind.SHOPPING }
        if (draft.taskId != 0L) {
            return (named ?: lists.first()) to repository.saveGoods(draft.taskId, draft.listId, text, draft.department)
        }
        val lines = taskLines(text)
        val list = named ?: lists.firstOrNull { it.kind == ListKind.SHOPPING }
        if (list != null) repository.addGoods(list.id, lines)?.let { return list to it }
        val home = lists.first { it.kind == ListKind.TASKS }
        val now = clock().toInstant()
        repository.addTasks(lines.map { newTask(EditDraft(title = it, listId = home.id), now) })
        return home to null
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

    fun addedShown() {
        added = null
    }

    fun savedInShown() {
        savedIn = null
    }

    private fun store(editor: Editor) {
        storing++
        viewModelScope.launch {
            // The sheet is gone already, so what it held must get through.
            val list = withContext(NonCancellable) { write(editor.draft, editor.original) }
            savedIn = list?.name
            if (list != null && editor.draft.date != null && editor.draft.remind) reminderSaved = true
            storing--
        }
    }

    private fun store(drafts: List<EditDraft>) {
        storing++
        viewModelScope.launch {
            added = withContext(NonCancellable) {
                val now = clock().toInstant()
                val list = listWith(drafts.first().listId)
                TasksAdded(repository.addTasks(drafts.map { newTask(it, now).copy(listId = list.id) }), list.id)
            }
            if (drafts.any { it.date != null && it.remind }) reminderSaved = true
            storing--
        }
    }

    /** A restored draft may name a list that is gone by now. */
    private suspend fun listWith(id: Long): TaskList =
        repository.lists.first().filter { it.kind == ListKind.TASKS }
            .let { lists -> lists.firstOrNull { it.id == id } ?: lists.first() }

    private fun newTask(draft: EditDraft, now: Instant): Task {
        val blank = Task(
            uid = UUID.randomUUID().toString(),
            listId = draft.listId,
            title = cleanTitle(draft.title),
            createdAt = now,
            modifiedAt = now,
        )
        return draft.applyTo(blank, original = EditDraft(listId = draft.listId), now)
    }

    /**
     * Writes onto the task as it is now and returns its list; null for a task that was deleted or
     * checked off, which stays as it is.
     */
    private suspend fun write(draft: EditDraft, original: EditDraft): TaskList? {
        val now = clock().toInstant()
        val task = if (draft.taskId == 0L) {
            newTask(draft, now)
        } else {
            val stored = repository.task(draft.taskId)
            if (stored == null || stored.completedAt != null) return null
            draft.applyTo(stored, original, now)
        }
        val list = listWith(task.listId)
        repository.save(task.copy(listId = list.id))
        return list
    }
}
