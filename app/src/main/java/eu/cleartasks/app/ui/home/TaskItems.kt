package eu.cleartasks.app.ui.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.SwipeAction
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.isOverdue
import eu.cleartasks.app.ui.DuePatterns
import eu.cleartasks.app.ui.DueWords
import eu.cleartasks.app.ui.dayText
import eu.cleartasks.app.ui.deviceDuePatterns
import eu.cleartasks.app.ui.dueText
import eu.cleartasks.app.ui.theme.clearColors
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Writes due dates the way the rows show them, seen on the day [today]. */
internal class DueWriter(
    private val today: LocalDate,
    private val locale: Locale,
    private val patterns: DuePatterns,
    private val words: DueWords,
) {
    fun due(due: Due): String = dueText(due, today, locale, patterns, words)

    /** Null without a time. */
    fun time(due: Due): String? = due.time?.let { DateTimeFormatter.ofPattern(patterns.time, locale).format(it) }

    fun day(date: LocalDate): String = dayText(date, today, locale, patterns, words)
}

@Composable
internal fun rememberDueWriter(now: LocalDateTime): DueWriter {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val words = DueWords(stringResource(R.string.today), stringResource(R.string.tomorrow))
    // With the time as a key, a changed 12 or 24 hour setting is picked up on the next return.
    val patterns = remember(locale, now) { deviceDuePatterns(context, locale) }
    return DueWriter(now.toLocalDate(), locale, patterns, words)
}

/** The snackbar after a check-off or after deleting. A newer one takes the place of the older. */
@Composable
internal fun Announcement(viewModel: HomeViewModel, snackbar: SnackbarHostState, write: DueWriter) {
    val undoable by viewModel.undoable.collectAsStateWithLifecycle()
    val shown = undoable ?: return
    val message = when (shown) {
        is CheckedOff -> shown.nextDue?.let { stringResource(R.string.next_time, write.due(it)) }
            ?: stringResource(R.string.checked_off)
        is Deleted -> stringResource(R.string.deleted)
    }
    val undo = stringResource(R.string.undo)
    LaunchedEffect(shown) {
        val result = snackbar.showSnackbar(message, actionLabel = undo, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) viewModel.undo(shown) else viewModel.dismiss(shown)
    }
}

/** What every task row needs. */
internal class Rows(
    val state: HomeState,
    val write: DueWriter,
    val viewModel: HomeViewModel,
    val onOpenTask: (Long) -> Unit,
)

/** [due] writes the due date of a row; null leaves it out. [noteLine] is that of [TaskRow]. */
internal fun LazyListScope.taskItems(
    tasks: List<Task>,
    rows: Rows,
    due: (Due) -> String? = rows.write::due,
    noteLine: (Task) -> String? = { null },
    list: (Task) -> TaskList? = { null },
) {
    items(tasks, key = { it.id }) { task ->
        val done = task.completedAt != null
        val toggle = { if (done) rows.viewModel.reopen(task) else rows.viewModel.checkOff(task) }
        val delete = { rows.viewModel.delete(task.id) }
        SwipeRow(
            right = rows.state.swipeRight,
            left = rows.state.swipeLeft,
            done = done,
            onAction = { action ->
                when (action) {
                    SwipeAction.DONE -> toggle()
                    SwipeAction.DELETE -> delete()
                    SwipeAction.NONE -> Unit
                }
            },
            modifier = Modifier.animateItem(),
        ) {
            TaskRow(
                task = task,
                due = task.due?.let(due),
                overdue = !done && task.due?.isOverdue(rows.state.now) == true,
                listName = list(task)?.name,
                listColor = list(task)?.color,
                onToggle = toggle,
                onOpen = { rows.onOpenTask(task.id) },
                onDelete = delete,
                noteLine = noteLine(task),
            )
        }
    }
}

/**
 * A lazy list follows its first visible row by key, so checking off the top one would take the
 * view along to where that task moves. Stays at the same position instead when the [order] of the
 * rows changes, and goes to the top when [anew] does.
 */
@Composable
internal fun KeepPosition(listState: LazyListState, order: List<List<Task>>, anew: Any?) {
    val ids = order.map { tasks -> tasks.map { it.id } }
    // Not state: it only tells the next change what was there before.
    val shown = remember { arrayOf(anew) }
    // In composition, so that it is done before the list measures the new rows.
    remember(ids, anew) {
        Snapshot.withoutReadObservation {
            if (shown[0] != anew) {
                listState.requestScrollToItem(0)
            } else {
                listState.requestScrollToItem(
                    listState.firstVisibleItemIndex,
                    listState.firstVisibleItemScrollOffset,
                )
            }
        }
        shown[0] = anew
        ids
    }
}

@Composable
internal fun SectionTitle(title: String, color: Color = clearColors.heading) {
    Text(
        text = title,
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)
            .semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = color,
    )
}

@Composable
internal fun Hint(text: Int) {
    Text(
        text = stringResource(text),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        style = MaterialTheme.typography.bodyLarge,
        color = clearColors.body,
        textAlign = TextAlign.Center,
    )
}
