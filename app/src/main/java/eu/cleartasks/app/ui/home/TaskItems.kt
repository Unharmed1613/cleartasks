package eu.cleartasks.app.ui.home

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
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

/** The snackbar after a check-off, after deleting, or with a hint. A newer one takes the place of the older. */
@Composable
internal fun Announcement(viewModel: HomeViewModel, snackbar: SnackbarHostState, write: DueWriter) {
    val announced by viewModel.announced.collectAsStateWithLifecycle()
    val shown = announced ?: return
    val message = when (shown) {
        is CheckedOff -> shown.nextDue?.let { stringResource(R.string.next_time, write.due(it)) }
            ?: stringResource(R.string.checked_off)
        is Deleted -> stringResource(R.string.deleted)
        is GoodsMerged -> stringResource(R.string.goods_merged, shown.goods.merged.joinToString(", "))
        is TasksAdded -> shown.entered.count.let { pluralStringResource(R.plurals.import_new, it, it) }
        is OrderSwitched -> stringResource(R.string.sort_manual)
        is OrderHint -> stringResource(R.string.sort_manual_hint)
    }
    val undo = if (shown is Undoable) stringResource(R.string.undo) else null
    LaunchedEffect(shown) {
        val result = snackbar.showSnackbar(message, actionLabel = undo, duration = SnackbarDuration.Long)
        if (shown is Undoable && result == SnackbarResult.ActionPerformed) viewModel.undo(shown) else viewModel.dismiss(shown)
    }
}

/** What every task row needs. */
internal class Rows(
    val state: HomeState,
    val write: DueWriter,
    val viewModel: HomeViewModel,
    val onOpenTask: (Long) -> Unit,
    /** The tasks whose subtasks show. */
    val unfolded: Set<Long>,
    val onTag: (String) -> Unit,
)

/**
 * [due] writes the due date of a row; null leaves it out. [noteLine] is that of [TaskRow].
 * With [dragging] the rows can be moved. The rows share a card, which [within] says more about
 * where something else lies on it too.
 */
internal fun LazyListScope.taskItems(
    tasks: List<Task>,
    rows: Rows,
    due: (Due) -> String? = rows.write::due,
    noteLine: (Task) -> String? = { null },
    dragging: Dragging? = null,
    within: CardPlace = CardPlace(),
    list: (Task) -> TaskList? = { null },
) {
    itemsIndexed(tasks, key = { _, task -> task.id }) { index, task ->
        val place = CardPlace(
            first = index == 0 && within.first,
            last = index == tasks.lastIndex && within.last,
        )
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
            // The row that is held follows the finger, not its place in the list.
            modifier = (if (dragging?.held == task.id) Modifier.animateItem(placementSpec = null) else Modifier.animateItem())
                .then(if (dragging == null) Modifier else Modifier.movedBy(dragging, task.id)),
            place = place,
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
                lifted = dragging?.held == task.id,
                place = place,
                onMoveUp = dragging?.neighbour(task, below = false)?.let { { dragging.step(task, below = false) } },
                onMoveDown = dragging?.neighbour(task, below = true)?.let { { dragging.step(task, below = true) } },
                unfolded = task.id in rows.unfolded,
                onUnfold = { rows.viewModel.toggleUnfolded(task.id) },
                onToggleSubtask = { rows.viewModel.toggleSubtask(task, it) },
                onTag = rows.onTag,
            )
        }
    }
}

private fun Modifier.movedBy(dragging: Dragging, id: Long): Modifier =
    zIndex(if (dragging.held == id) 1f else 0f).graphicsLayer { translationY = dragging.shift(id) }

/**
 * A lazy list follows its first visible row by key, so checking off the top one would take the
 * view along to where that task moves. Stays at the same position instead when the [order] of the
 * rows changes, and goes to the top when [anew] does. A task that [follow] names is the exception:
 * the screen reader is on it, so it must not leave the screen. If a move is what changed [anew],
 * the row that [keep] names stays where it is.
 */
@Composable
internal fun KeepPosition(
    listState: LazyListState, order: List<List<Task>>, anew: Any?, follow: () -> Long? = { null },
    keep: () -> Pair<Long, Int>? = { null },
) {
    val ids = order.map { tasks -> tasks.map { it.id } }
    // Not state: it only tells the next change what was there before.
    val shown = remember { arrayOf(anew) }
    // In composition, so that it is done before the list measures the new rows.
    remember(ids, anew) {
        Snapshot.withoutReadObservation {
            if (shown[0] != anew) {
                val (row, offset) = keep() ?: (null to 0)
                val index = ids.first().indexOf(row)
                if (index >= 0) listState.requestScrollToItem(index, -offset) else listState.requestScrollToItem(0)
            } else {
                val first = listState.firstVisibleItemIndex
                val offset = listState.firstVisibleItemScrollOffset
                // Only in a list of its own order, which starts with the open tasks.
                val to = follow()?.let(ids.first()::indexOf)?.takeIf { it >= 0 }
                val lastWhole = listState.layoutInfo.run {
                    visibleItemsInfo.lastOrNull { it.offset + it.size <= viewportEndOffset - afterContentPadding }?.index
                }
                when {
                    to == null || lastWhole == null -> listState.requestScrollToItem(first, offset)
                    to < first -> listState.requestScrollToItem(to, offset)
                    to == first -> listState.requestScrollToItem(first)
                    to > lastWhole -> listState.requestScrollToItem(first + 1, offset)
                    else -> listState.requestScrollToItem(first, offset)
                }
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
            .padding(start = 28.dp, end = 28.dp, top = 16.dp, bottom = 8.dp)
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
