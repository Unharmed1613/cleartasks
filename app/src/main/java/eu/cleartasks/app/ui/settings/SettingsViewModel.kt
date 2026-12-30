package eu.cleartasks.app.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleartasks.app.core.CleanUp
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.RemindAgain
import eu.cleartasks.app.core.SwipeAction
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.reminders.PermissionStates
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.LocalTime

/** Whether each is allowed; [exactAlarms] is null where the device leaves no choice about them. */
data class PermissionRows(val notifications: Boolean, val exactAlarms: Boolean?)

/** The [lists] a new task can go to, and the one [chosen] for it; null for the one opened last. */
data class DefaultList(val lists: List<TaskList>, val chosen: TaskList?)

class SettingsViewModel(
    private val repository: TaskRepository,
    private val settings: Settings,
    private val states: PermissionStates,
    private val refreshReminders: () -> Unit,
    /** Tells Android how the switch for assistants is set; null where there are none. */
    private val syncAssistant: (() -> Unit)? = null,
) : ViewModel() {
    val defaultReminderTime: Flow<LocalTime> = settings.defaultReminderTime
    val remindAgain: Flow<RemindAgain> = settings.remindAgain
    val swipeRight: Flow<SwipeAction> = settings.swipeRight
    val swipeLeft: Flow<SwipeAction> = settings.swipeLeft
    val cleanUp: Flow<CleanUp> = settings.cleanUp
    val assistantOffered: Boolean = syncAssistant != null
    val assistant: Flow<Boolean> = settings.assistant

    val defaultList: Flow<DefaultList> = combine(repository.lists, settings.defaultListId) { lists, id ->
        val forTasks = lists.filter { it.kind == ListKind.TASKS }
        DefaultList(forTasks, forTasks.firstOrNull { it.id == id })
    }

    /** The choice that waits for a yes, and how many tasks it would delete at once. */
    var cleanUpQuestion by mutableStateOf<Pair<CleanUp, Int>?>(null)
        private set

    var permissions by mutableStateOf(read())
        private set

    /** The user may come back from the system settings with other answers. */
    fun onReturn() {
        permissions = read()
        refreshReminders()
    }

    fun setDefaultReminderTime(time: LocalTime) {
        viewModelScope.launch { repository.setDefaultReminderTime(time) }
    }

    fun setRemindAgain(choice: RemindAgain) {
        viewModelScope.launch { repository.setRemindAgain(choice) }
    }

    fun setSwipeRight(action: SwipeAction) {
        viewModelScope.launch { settings.setSwipeRight(action) }
    }

    fun setSwipeLeft(action: SwipeAction) {
        viewModelScope.launch { settings.setSwipeLeft(action) }
    }

    fun setAssistant(on: Boolean) {
        viewModelScope.launch {
            settings.setAssistant(on)
            syncAssistant?.invoke()
        }
    }

    fun setDefaultList(id: Long?) {
        viewModelScope.launch { settings.setDefaultListId(id) }
    }

    /** Makes the list for tasks of this name the default one, and adds it if there is none. */
    fun useInbox(name: String) {
        viewModelScope.launch { settings.setDefaultListId(repository.listNamed(name)) }
    }

    fun chooseCleanUp(choice: CleanUp) {
        viewModelScope.launch {
            val count = repository.cleanUpCount(choice)
            if (count > 0) cleanUpQuestion = choice to count else repository.setCleanUp(choice)
        }
    }

    fun confirmCleanUp() {
        val (choice, _) = cleanUpQuestion ?: return
        cleanUpQuestion = null
        viewModelScope.launch { repository.setCleanUp(choice) }
    }

    fun cancelCleanUp() {
        cleanUpQuestion = null
    }

    private fun read() = PermissionRows(
        notifications = states.notificationsOn,
        exactAlarms = states.exactAlarmsOn.takeIf { states.exactAlarmsAreAChoice },
    )
}
