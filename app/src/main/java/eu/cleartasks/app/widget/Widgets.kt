package eu.cleartasks.app.widget

import android.util.Log
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.WidgetContent
import eu.cleartasks.app.core.alarmInstant
import eu.cleartasks.app.core.nextWidgetChange
import eu.cleartasks.app.core.widgetContent
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.reminders.AlarmSetter
import java.text.Collator
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The widgets on the home screen; tests bring their own. */
interface WidgetHost {
    fun widgetIds(): Set<Int>

    /** [content] is null while a widget has no list to show. */
    fun show(widgetId: Int, content: WidgetContent?, today: LocalDate)
}

/** Brings the widgets in line with the stored tasks and the time. */
class Widgets(
    private val repository: TaskRepository,
    private val settings: Settings,
    private val host: WidgetHost,
    private val alarm: AlarmSetter,
    private val clock: () -> ZonedDateTime,
    /** The tasks just done in a widget, as they were before. */
    private val justDone: () -> List<Task> = { emptyList() },
) {
    // Without it, an older state could overtake a newer one.
    private val mutex = Mutex()

    /** Never fails: whoever changed a task has done so, whatever becomes of the widgets. */
    suspend fun refresh(): Unit = mutex.withLock {
        try {
            draw()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("Widgets", "Cannot draw the widgets", e)
        }
    }

    private suspend fun draw() {
        val ids = host.widgetIds()
        if (ids.isEmpty()) {
            alarm.set(null)
            return
        }
        val now = clock()
        val time = now.toLocalDateTime()
        val lists = repository.lists.first()
        val open = repository.allTasks.first().filter { it.completedAt == null }
        val done = justDone()
        // First, so that a failure further down does not leave the widgets as they are for good.
        alarm.set(alarmInstant(nextWidgetChange(open, time), now))
        ids.forEach { id ->
            val content = settings.widgetChoice(id).first()?.let {
                widgetContent(it, lists, open, done, time, Collator.getInstance(), Locale.getDefault().language)
            }
            host.show(id, content, now.toLocalDate())
        }
    }
}
