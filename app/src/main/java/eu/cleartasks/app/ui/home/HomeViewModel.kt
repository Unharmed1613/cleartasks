package eu.cleartasks.app.ui.home

import android.os.SystemClock
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.TodaySections
import eu.cleartasks.app.core.cleanTitle
import eu.cleartasks.app.core.doneNewestFirst
import eu.cleartasks.app.core.sortedFor
import eu.cleartasks.app.core.todaySections
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.data.UndoToken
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.Collator
import java.time.LocalDateTime
import java.time.ZonedDateTime

sealed interface HomeTab {
    data object Today : HomeTab
    data class OfList(val listId: Long) : HomeTab
}

/**
 * What the main screen shows. [tab] is null until the stored data has been read. A list tab has
 * [open] and [done] tasks, the Today tab has [sections].
 */
data class HomeState(
    val lists: List<TaskList> = emptyList(),
    val tab: HomeTab? = null,
    val open: List<Task> = emptyList(),
    val sections: TodaySections = TodaySections(emptyList(), emptyList()),
    val done: List<Task> = emptyList(),
    val now: LocalDateTime = LocalDateTime.MIN,
)

/** A check-off that can still be undone; [nextDue] is set for a recurring task. */
data class CheckedOff(val token: UndoToken, val nextDue: Due?)

private const val DOUBLE_TAP_MILLIS = 600L

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val repository: TaskRepository,
    private val settings: Settings,
    private val clock: () -> ZonedDateTime,
    firstListName: String,
    /** Milliseconds that only ever go forward, for telling a double tap. */
    private val elapsed: () -> Long = SystemClock::elapsedRealtime,
) : ViewModel() {
    /** The tab the user chose; null means the one the app starts with. */
    private val selected = MutableStateFlow<HomeTab?>(null)
    private val now = MutableStateFlow(clock())

    private val lastCheckedOff = MutableStateFlow<CheckedOff?>(null)

    /** The check-off the screen still has to announce. */
    val checkedOff: StateFlow<CheckedOff?> = lastCheckedOff.asStateFlow()

    private val tappedAt = mutableMapOf<Long, Long>()

    val state: StateFlow<HomeState> =
        combine(repository.lists.filter { it.isNotEmpty() }, selected, settings.lastListId, ::resolve)
            .flatMapLatest { (lists, tab) ->
                val tasks = when (tab) {
                    HomeTab.Today -> repository.openWithDue
                    is HomeTab.OfList -> repository.tasks(tab.listId)
                }
                tasks.map { Triple(lists, tab, it) }
            }
            .combine(now) { (lists, tab, tasks), now ->
                stateOf(lists, tab, tasks, now.toLocalDateTime())
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    init {
        viewModelScope.launch { repository.ensureFirstList(firstListName) }
    }

    fun select(tab: HomeTab) {
        selected.value = tab
        if (tab is HomeTab.OfList) viewModelScope.launch { settings.setLastListId(tab.listId) }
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
            val nextDue = if (task.recurrence == null) null else repository.task(task.id)?.due
            lastCheckedOff.value = CheckedOff(token, nextDue)
        }
    }

    /** Takes [shown] back, unless a newer check-off has taken its place. */
    fun undo(shown: CheckedOff) {
        if (!lastCheckedOff.compareAndSet(shown, null)) return
        tappedAt.clear()
        viewModelScope.launch { repository.undo(shown.token) }
    }

    /** The screen is done announcing [shown]; a newer check-off stays. */
    fun dismiss(shown: CheckedOff) {
        lastCheckedOff.compareAndSet(shown, null)
    }

    fun reopen(task: Task) {
        viewModelScope.launch { repository.reopen(task.id) }
    }

    /** Deletes the done tasks of the selected list. */
    fun clearDone() {
        val tab = state.value.tab as? HomeTab.OfList ?: return
        viewModelScope.launch { repository.clearDone(tab.listId) }
    }

    /** Adds a list and opens it. */
    fun addList(name: String) {
        val clean = cleanTitle(name).ifEmpty { return }
        viewModelScope.launch {
            val id = repository.addList(clean)
            // Selected before the screen knows the list, another one would flash up.
            state.first { state -> state.lists.any { it.id == id } }
            select(HomeTab.OfList(id))
        }
    }

    /** Renames the open list. */
    fun renameList(name: String) {
        val id = openList() ?: return
        val clean = cleanTitle(name).ifEmpty { return }
        viewModelScope.launch { repository.renameList(id, clean) }
    }

    /** Deletes the open list with its tasks and opens the first one left; the last list stays. */
    fun deleteList() {
        val id = openList() ?: return
        val next = state.value.lists.firstOrNull { it.id != id } ?: return
        viewModelScope.launch {
            if (!repository.deleteList(id)) return@launch
            // There is nothing left to undo a check-off in.
            lastCheckedOff.update { shown -> shown?.takeUnless { it.token.before.listId == id } }
            select(HomeTab.OfList(next.id))
        }
    }

    /** Sorts the open list. */
    fun setSortOrder(order: SortOrder) {
        val id = openList() ?: return
        viewModelScope.launch { repository.setSortOrder(id, order) }
    }

    private fun openList(): Long? = (state.value.tab as? HomeTab.OfList)?.listId

    /** The chosen tab, or the last opened list, or the first one if that list is gone. */
    private fun resolve(lists: List<TaskList>, chosen: HomeTab?, lastListId: Long?): Pair<List<TaskList>, HomeTab> {
        fun exists(id: Long?) = lists.any { it.id == id }
        val tab = when {
            chosen == HomeTab.Today -> chosen
            chosen is HomeTab.OfList && exists(chosen.listId) -> chosen
            else -> HomeTab.OfList(lastListId?.takeIf(::exists) ?: lists.first().id)
        }
        return lists to tab
    }

    private fun stateOf(lists: List<TaskList>, tab: HomeTab, tasks: List<Task>, now: LocalDateTime) =
        when (tab) {
            HomeTab.Today -> HomeState(lists, tab, sections = todaySections(tasks, now), now = now)
            is HomeTab.OfList -> {
                val (done, open) = tasks.partition { it.completedAt != null }
                val order = lists.first { it.id == tab.listId }.sortOrder
                HomeState(
                    lists = lists,
                    tab = tab,
                    // Anew each time, so that alphabetical order follows the app's language.
                    open = open.sortedFor(order, Collator.getInstance()),
                    done = done.doneNewestFirst(),
                    now = now,
                )
            }
        }
}
