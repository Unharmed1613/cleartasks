package eu.cleartasks.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import eu.cleartasks.app.core.CleanUp
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.RemindAgain
import eu.cleartasks.app.core.SwipeAction
import eu.cleartasks.app.core.WidgetChoice
import java.time.LocalTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** A settings file that cannot be read starts over; without this the app would crash at every start. */
val replaceDamagedSettings = ReplaceFileCorruptionHandler { emptyPreferences() }

class Settings(private val store: DataStore<Preferences>) {
    val defaultReminderTime: Flow<LocalTime> =
        read { prefs -> prefs[DEFAULT_REMINDER_TIME]?.let(LocalTime::parse) ?: LocalTime.of(9, 0) }
    val lastListId: Flow<Long?> = read { it[LAST_LIST_ID] }

    /** Up to version 1.3 there was no other kind of list. */
    val lastTaskListId: Flow<Long?> = read { it[LAST_TASK_LIST_ID] ?: it[LAST_LIST_ID] }

    /** The list the user has chosen for new tasks; null for the one opened last. It may be gone by now. */
    val defaultListId: Flow<Long?> = read { it[DEFAULT_LIST_ID] }
    val notificationsAsked: Flow<Boolean> = read { it[NOTIFICATIONS_ASKED] ?: false }
    val exactAlarmsExplained: Flow<Boolean> = read { it[EXACT_ALARMS_EXPLAINED] ?: false }
    val swipeRight: Flow<SwipeAction> = read { swipeAction(it[SWIPE_RIGHT]) ?: SwipeAction.DONE }
    val swipeLeft: Flow<SwipeAction> = read { swipeAction(it[SWIPE_LEFT]) ?: SwipeAction.DELETE }

    /** Off for a choice that cannot be read: nothing is deleted on a guess. */
    val cleanUp: Flow<CleanUp> =
        read { prefs -> CleanUp.entries.firstOrNull { it.name == prefs[CLEAN_UP] } ?: CleanUp.OFF }

    val remindAgain: Flow<RemindAgain> =
        read { prefs -> RemindAgain.entries.firstOrNull { it.name == prefs[REMIND_AGAIN] } ?: RemindAgain.OFF }

    /** Whether assistants may see and change the tasks. */
    val assistant: Flow<Boolean> = read { it[ASSISTANT] ?: false }

    suspend fun setDefaultReminderTime(time: LocalTime) = write(DEFAULT_REMINDER_TIME, time.toString())

    suspend fun setLastListId(id: Long, kind: ListKind = ListKind.TASKS) {
        if (kind == ListKind.TASKS) write(LAST_TASK_LIST_ID, id)
        write(LAST_LIST_ID, id)
    }

    suspend fun setDefaultListId(id: Long?) {
        store.edit { prefs -> if (id == null) prefs.remove(DEFAULT_LIST_ID) else prefs[DEFAULT_LIST_ID] = id }
    }

    suspend fun setNotificationsAsked(asked: Boolean) = write(NOTIFICATIONS_ASKED, asked)

    suspend fun setExactAlarmsExplained(explained: Boolean) = write(EXACT_ALARMS_EXPLAINED, explained)

    suspend fun setSwipeRight(action: SwipeAction) = write(SWIPE_RIGHT, action.name)

    suspend fun setSwipeLeft(action: SwipeAction) = write(SWIPE_LEFT, action.name)

    suspend fun setCleanUp(choice: CleanUp) = write(CLEAN_UP, choice.name)

    suspend fun setRemindAgain(choice: RemindAgain) = write(REMIND_AGAIN, choice.name)

    suspend fun setAssistant(on: Boolean) = write(ASSISTANT, on)

    /** Null for a widget without a choice, and for a choice that cannot be read. */
    fun widgetChoice(widgetId: Int): Flow<WidgetChoice?> = read { prefs ->
        val stored = prefs[widgetKey(widgetId)]
        if (stored == TODAY) WidgetChoice.Today
        else stored?.substringAfter(LIST, "")?.toLongOrNull()?.let { WidgetChoice.OfList(it) }
    }

    suspend fun setWidgetChoice(widgetId: Int, choice: WidgetChoice) = write(
        widgetKey(widgetId),
        when (choice) {
            WidgetChoice.Today -> TODAY
            is WidgetChoice.OfList -> "$LIST${choice.listId}"
        },
    )

    suspend fun removeWidgets(ids: IntArray) {
        store.edit { prefs -> ids.forEach { prefs.remove(widgetKey(it)) } }
    }

    /** After a move to a new phone: its widgets are others, it has not been asked for any permission, and its assistants are not allowed. */
    suspend fun forgetPhone() {
        store.edit { prefs ->
            prefs.asMap().keys.filter { it.name.startsWith(WIDGET) }.forEach { prefs.remove(it) }
            prefs.remove(NOTIFICATIONS_ASKED)
            prefs.remove(EXACT_ALARMS_EXPLAINED)
            prefs.remove(ASSISTANT)
        }
    }

    /** Null for none and for one that this version does not know. */
    private fun swipeAction(name: String?) = SwipeAction.entries.firstOrNull { it.name == name }

    private fun <T> read(value: (Preferences) -> T): Flow<T> =
        store.data.map(value).distinctUntilChanged()

    private suspend fun <T> write(key: Preferences.Key<T>, value: T) {
        store.edit { it[key] = value }
    }

    private companion object {
        val DEFAULT_REMINDER_TIME = stringPreferencesKey("default_reminder_time")
        val LAST_LIST_ID = longPreferencesKey("last_list_id")
        val LAST_TASK_LIST_ID = longPreferencesKey("last_task_list_id")
        val DEFAULT_LIST_ID = longPreferencesKey("default_list_id")
        val NOTIFICATIONS_ASKED = booleanPreferencesKey("notifications_asked")
        val EXACT_ALARMS_EXPLAINED = booleanPreferencesKey("exact_alarms_explained")
        val SWIPE_RIGHT = stringPreferencesKey("swipe_right")
        val SWIPE_LEFT = stringPreferencesKey("swipe_left")
        val REMIND_AGAIN = stringPreferencesKey("remind_again")
        val ASSISTANT = booleanPreferencesKey("assistant")
        val CLEAN_UP = stringPreferencesKey("clean_up")

        const val TODAY = "today"
        const val LIST = "list:"
        const val WIDGET = "widget_"

        fun widgetKey(widgetId: Int) = stringPreferencesKey("$WIDGET$widgetId")
    }
}
