package eu.cleartasks.app.ui.home

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleartasks.app.core.DaySection
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.SectionOfTasks
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.SwipeAction
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.TodaySections
import eu.cleartasks.app.core.cleanTitle
import eu.cleartasks.app.core.doneNewestFirst
import eu.cleartasks.app.core.dueSections
import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.core.shopping.byDepartment
import eu.cleartasks.app.core.shownIn
import eu.cleartasks.app.core.todaySections
import eu.cleartasks.app.core.upcomingSections
import eu.cleartasks.app.data.DeletedTask
import eu.cleartasks.app.data.Entered
import eu.cleartasks.app.data.GoodsEntered
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.SwitchedOrder
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.UndoToken
import java.text.Collator
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.temporal.WeekFields
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface HomeTab {
    data object Today : HomeTab
    data object Upcoming : HomeTab
    data class OfList(val listId: Long) : HomeTab
}

/**
 * What the main screen shows. [tab] is null until the stored data has been read. A list tab has
 * [open] and [done] tasks, the open ones also in [dueSections] where they have headings, or in
 * [departments] if it is a shopping list. The Today
 * tab has [sections], the Upcoming tab [upcoming].
 */
data class HomeState(
    val lists: List<TaskList> = emptyList(),
    val tab: HomeTab? = null,
    val open: List<Task> = emptyList(),
    val dueSections: List<SectionOfTasks> = emptyList(),
    val departments: List<Pair<Department, List<Task>>> = emptyList(),
    val sections: TodaySections = TodaySections(emptyList(), emptyList()),
    val upcoming: List<DaySection> = emptyList(),
    val done: List<Task> = emptyList(),
    val now: LocalDateTime = LocalDateTime.MIN,
    val swipeRight: SwipeAction = SwipeAction.NONE,
    val swipeLeft: SwipeAction = SwipeAction.NONE,
) {
    /** The list whose tab is open. */
    val list: TaskList? get() = lists.firstOrNull { tab == HomeTab.OfList(it.id) }
}

/** What the screen says at its bottom; it goes with the list it is about. */
sealed interface Announced {
    val listId: Long
}

/** How to use the user's own order, which the list has just been given. */
data class OrderHint(override val listId: Long) : Announced

/** What can still be undone. */
sealed interface Undoable : Announced

/** A check-off; [nextDue] is set for a recurring task. */
data class CheckedOff(val token: UndoToken, val nextDue: Due?) : Undoable {
    override val listId get() = token.before.listId
}

data class Deleted(val task: DeletedTask) : Undoable {
    override val listId get() = task.task.listId
}

/** Dragging a task has made the order of its list the user's own. */
data class OrderSwitched(val switched: SwitchedOrder) : Undoable {
    override val listId get() = switched.listId
}

/** Goods that were on the shopping list already. */
data class GoodsMerged(val goods: GoodsEntered, override val listId: Long) : Undoable

/** Several tasks at once. */
data class TasksAdded(val entered: Entered, override val listId: Long) : Undoable

private const val DOUBLE_TAP_MILLIS = 600L

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val repository: TaskRepository,
    private val settings: Settings,
    private val clock: () -> ZonedDateTime,
    firstListName: String,
    private val weekStart: () -> DayOfWeek = { WeekFields.of(Locale.getDefault()).firstDayOfWeek },
    /** Milliseconds that only ever go forward, for telling a double tap. */
    private val elapsed: () -> Long = SystemClock::elapsedRealtime,
) : ViewModel() {
    /** The tab the user chose; null means the one the app starts with. */
    private val selected = MutableStateFlow<HomeTab?>(null)
    private val now = MutableStateFlow(clock())

    private val last = MutableStateFlow<Announced?>(null)

    /** What the screen still has to announce. */
    val announced: StateFlow<Announced?> = last.asStateFlow()

    private val shownBelow = MutableStateFlow(emptySet<Long>())

    /** The tasks whose subtasks show, in every tab and in the search, until the app is closed. */
    val unfolded: StateFlow<Set<Long>> = shownBelow.asStateFlow()

    private val tappedAt = mutableMapOf<Long, Long>()

    val state: StateFlow<HomeState> =
        combine(repository.lists.filter { it.isNotEmpty() }, selected, settings.lastListId, ::resolve)
            .flatMapLatest { (lists, tab) ->
                val tasks = when (tab) {
                    HomeTab.Today, HomeTab.Upcoming -> repository.openWithDue
                    is HomeTab.OfList -> repository.tasks(tab.listId)
                }
                tasks.map { Triple(lists, tab, it) }
            }
            .combine(now) { (lists, tab, tasks), now ->
                stateOf(lists, tab, tasks, now.toLocalDateTime())
            }
            // Sorting a long list with many subtasks takes longer than a frame. Right before stateIn
            // this would change the state from another thread too.
            .flowOn(Dispatchers.Default)
            .combine(settings.swipeRight) { state, action -> state.copy(swipeRight = action) }
            .combine(settings.swipeLeft) { state, action -> state.copy(swipeLeft = action) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    init {
        viewModelScope.launch { repository.ensureFirstList(firstListName) }
    }

    fun select(tab: HomeTab) {
        selected.value = tab
        if (tab is HomeTab.OfList) viewModelScope.launch {
            repository.lists.first().firstOrNull { it.id == tab.listId }?.let { settings.setLastListId(it.id, it.kind) }
        }
    }

    /** Keeps the time current, at once and then at each new minute, until cancelled. */
    suspend fun keepTime() {
        while (true) {
            val time = clock()
            now.value = time
            delay(60_000L - time.second * 1_000L - time.nano / 1_000_000)
        }
    }

    fun checkOff(task: Task) {
        val tap = elapsed()
        val previous = tappedAt[task.id]
        if (previous != null && tap - previous < DOUBLE_TAP_MILLIS) return
        tappedAt[task.id] = tap

        viewModelScope.launch {
            val token = repository.checkOff(task.id, task.due) ?: return@launch
            val nextDue = if (task.recurrence == null) null
                // The last time leaves it done, with the date it had.
                else repository.task(task.id)?.takeIf { it.completedAt == null }?.due
            last.value = CheckedOff(token, nextDue)
        }
    }

    fun toggleUnfolded(taskId: Long) = shownBelow.update { if (taskId in it) it - taskId else it + taskId }

    fun toggleSubtask(task: Task, subtask: Subtask) {
        viewModelScope.launch { repository.setSubtaskDone(task.id, subtask.uid, subtask.completedAt == null) }
    }

    fun delete(taskId: Long) {
        viewModelScope.launch {
            last.value = Deleted(repository.delete(taskId) ?: return@launch)
        }
    }

    /** Something was done elsewhere that is to be announced here. */
    fun announce(done: Undoable) {
        last.value = done
    }

    /** Takes [shown] back, unless something newer has taken its place. */
    fun undo(shown: Undoable) {
        if (!last.compareAndSet(shown, null)) return
        tappedAt.clear()
        viewModelScope.launch {
            when (shown) {
                is CheckedOff -> repository.undo(shown.token)
                is Deleted -> repository.undoDelete(shown.task)
                is OrderSwitched -> repository.undoSwitch(shown.switched)
                is TasksAdded -> repository.undoEntered(shown.entered)
                is GoodsMerged -> repository.undoEntered(shown.goods.entered)
            }
        }
    }

    /** The screen is done announcing [shown]; something newer stays. */
    fun dismiss(shown: Announced) {
        last.compareAndSet(shown, null)
    }

    fun reopen(task: Task) {
        viewModelScope.launch { repository.reopen(task.id) }
    }

    fun clearDone(listId: Long) {
        viewModelScope.launch { repository.clearDone(listId) }
    }

    /** Adds a list and opens it. */
    fun addList(name: String, kind: ListKind = ListKind.TASKS) {
        val clean = cleanTitle(name).ifEmpty { return }
        viewModelScope.launch {
            val id = repository.addList(clean, kind)
            // Selected before the screen knows the list, another one would flash up.
            state.first { state -> state.lists.any { it.id == id } }
            select(HomeTab.OfList(id))
        }
    }

    // These take the list a dialog was opened for: by now another one may be open.

    fun renameList(id: Long, name: String) {
        val clean = cleanTitle(name).ifEmpty { return }
        viewModelScope.launch { repository.renameList(id, clean) }
    }

    /** Deletes the list with its tasks and opens the first one left; the last list for tasks stays. */
    fun deleteList(id: Long) {
        val next = state.value.lists.firstOrNull { it.id != id } ?: return
        viewModelScope.launch {
            if (!repository.deleteList(id)) return@launch
            // There is nothing left to undo anything in.
            last.update { shown -> shown?.takeUnless { it.listId == id } }
            select(HomeTab.OfList(next.id))
        }
    }

    fun setSortOrder(id: Long, order: SortOrder) {
        val before = state.value.lists.firstOrNull { it.id == id }?.sortOrder
        viewModelScope.launch {
            repository.setSortOrder(id, order)
            if (order == SortOrder.MANUAL && before != order) last.value = OrderHint(id)
        }
    }

    fun setDepartments(id: Long, order: List<Department>) {
        viewModelScope.launch { repository.setDepartments(id, order) }
    }

    /** Puts a task next to its [neighbour] in the user's own order. */
    fun move(id: Long, neighbour: Long, below: Boolean) {
        viewModelScope.launch {
            repository.moveTask(id, neighbour, below)?.switched?.let { last.value = OrderSwitched(it) }
        }
    }

    fun setListColor(id: Long, color: ListColor?) {
        viewModelScope.launch { repository.setListColor(id, color) }
    }

    /** The chosen tab, or the last opened list, or the first one if that list is gone. */
    private fun resolve(lists: List<TaskList>, chosen: HomeTab?, lastListId: Long?): Pair<List<TaskList>, HomeTab> {
        fun exists(id: Long?) = lists.any { it.id == id }
        val tab = when {
            chosen == HomeTab.Today || chosen == HomeTab.Upcoming -> chosen
            chosen is HomeTab.OfList && exists(chosen.listId) -> chosen
            else -> HomeTab.OfList(lastListId?.takeIf(::exists) ?: lists.first().id)
        }
        return lists to tab
    }

    private fun stateOf(lists: List<TaskList>, tab: HomeTab, tasks: List<Task>, now: LocalDateTime) =
        when (tab) {
            HomeTab.Today -> HomeState(lists, tab, sections = todaySections(tasks, now), now = now)
            HomeTab.Upcoming ->
                HomeState(lists, tab, upcoming = upcomingSections(tasks, now.toLocalDate()), now = now)
            is HomeTab.OfList -> {
                val (done, open) = tasks.partition { it.completedAt != null }
                val list = lists.first { it.id == tab.listId }
                // Anew each time, so that alphabetical order follows the app's language.
                val collator = Collator.getInstance()
                val language = Locale.getDefault().language
                HomeState(
                    lists = lists,
                    tab = tab,
                    open = open.shownIn(list, collator, now, language),
                    dueSections = if (list.kind == ListKind.TASKS && list.sortOrder == SortOrder.DUE) {
                        dueSections(open, now, weekStart())
                    } else {
                        emptyList()
                    },
                    departments = if (list.kind == ListKind.SHOPPING) {
                        open.byDepartment(list.departments, collator, language)
                    } else {
                        emptyList()
                    },
                    done = done.doneNewestFirst(),
                    now = now,
                )
            }
        }
}
