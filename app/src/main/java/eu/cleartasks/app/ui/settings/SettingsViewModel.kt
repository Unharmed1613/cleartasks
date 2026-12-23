package eu.cleartasks.app.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import eu.cleartasks.app.core.SwipeAction
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.reminders.PermissionStates
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.time.LocalTime

/**
 * The rows of the permissions: null where there is nothing to set on this device, otherwise
 * whether it is allowed.
 */
data class PermissionRows(val notifications: Boolean?, val exactAlarms: Boolean?)

class SettingsViewModel(
    private val repository: TaskRepository,
    private val settings: Settings,
    private val states: PermissionStates,
    private val refreshReminders: () -> Unit,
) : ViewModel() {
    val defaultReminderTime: Flow<LocalTime> = settings.defaultReminderTime
    val swipeRight: Flow<SwipeAction> = settings.swipeRight
    val swipeLeft: Flow<SwipeAction> = settings.swipeLeft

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

    fun setSwipeRight(action: SwipeAction) {
        viewModelScope.launch { settings.setSwipeRight(action) }
    }

    fun setSwipeLeft(action: SwipeAction) {
        viewModelScope.launch { settings.setSwipeLeft(action) }
    }

    private fun read(): PermissionRows {
        val notifications = states.notificationsOn
        return PermissionRows(
            // Below Android 13 they are on unless the user has switched them off.
            notifications = notifications.takeIf { states.notificationsAreAsked || !it },
            exactAlarms = states.exactAlarmsOn.takeIf { states.exactAlarmsAreAChoice },
        )
    }
}
