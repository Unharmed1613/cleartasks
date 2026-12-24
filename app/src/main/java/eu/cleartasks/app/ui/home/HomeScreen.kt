package eu.cleartasks.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.SwipeAction
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.isOverdue
import eu.cleartasks.app.ui.ColorDot
import eu.cleartasks.app.ui.DueWords
import eu.cleartasks.app.ui.chevronRotation
import eu.cleartasks.app.ui.deviceDuePatterns
import eu.cleartasks.app.ui.dueText
import eu.cleartasks.app.ui.lists.ColorDialog
import eu.cleartasks.app.ui.lists.DeleteListDialog
import eu.cleartasks.app.ui.lists.ListAction
import eu.cleartasks.app.ui.lists.ListDialog
import eu.cleartasks.app.ui.lists.ListDialogSaver
import eu.cleartasks.app.ui.lists.NameDialog
import eu.cleartasks.app.ui.lists.SortDialog
import eu.cleartasks.app.ui.theme.clearColors

/** Room below the last row, so that it can be scrolled above the plus button. */
private val BUTTON_SPACE = 88.dp

private const val TODAY_KEY = "today"

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onAddTask: () -> Unit,
    onOpenTask: (taskId: Long) -> Unit,
    onOpenSettings: () -> Unit = {},
    onOpenInfo: () -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.keepTime() }
    }

    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val words = DueWords(stringResource(R.string.today), stringResource(R.string.tomorrow))
    // With the time as a key, a changed 12 or 24 hour setting is picked up on the next return.
    val patterns = remember(locale, state.now) { deviceDuePatterns(context, locale) }
    val write = { due: Due -> dueText(due, state.now.toLocalDate(), locale, patterns, words) }

    val snackbar = remember { SnackbarHostState() }
    Announcement(viewModel, snackbar, write)

    // What each tab has of its own: its scroll position and whether "Done" is unfolded.
    val tabStates = rememberSaveableStateHolder()
    // The list whose done tasks are about to be deleted.
    var clearing by rememberSaveable { mutableStateOf<Long?>(null) }
    ClearDoneQuestion(clearing, state, viewModel, onClose = { clearing = null })

    var dialog by rememberSaveable(stateSaver = ListDialogSaver) { mutableStateOf<ListDialog?>(null) }
    ListDialogs(dialog, state, viewModel, onClose = { dialog = null })

    Scaffold(
        topBar = {
            Header(state, viewModel::select, onOpenSettings, onOpenInfo) { action ->
                val listId = (state.tab as? HomeTab.OfList)?.listId
                dialog = ListDialog(action, listId.takeIf { action != ListAction.NEW })
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddTask) {
                Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_task))
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = clearColors.page,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        // Empty until the data is there, so that no hint flashes up at the start.
        val tab = state.tab ?: return@Scaffold
        // A saved state can only be kept under a key that fits in a Bundle.
        val key = (tab as? HomeTab.OfList)?.listId ?: TODAY_KEY
        tabStates.SaveableStateProvider(key) {
            key(key) {
                val listState = rememberLazyListState()
                // Read here, not inside the list: the list must not see new rows before
                // KeepPosition has.
                val current = state
                KeepPosition(listState, current)
                var unfolded by rememberSaveable { mutableStateOf(false) }
                val direction = LocalLayoutDirection.current
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    contentPadding = PaddingValues(
                        start = padding.calculateStartPadding(direction),
                        end = padding.calculateEndPadding(direction),
                        top = padding.calculateTopPadding() + 8.dp,
                        bottom = padding.calculateBottomPadding() + BUTTON_SPACE,
                    ),
                ) {
                    val rows = Rows(current, write, viewModel, onOpenTask)
                    if (tab == HomeTab.Today) {
                        todayItems(rows)
                    } else {
                        listItems(rows, unfolded, onUnfold = { unfolded = it }, onClearDone = { clearing = (tab as? HomeTab.OfList)?.listId })
                    }
                }
            }
        }
    }
}

@Composable
private fun ClearDoneQuestion(listId: Long?, state: HomeState, viewModel: HomeViewModel, onClose: () -> Unit) {
    // Restored after the process was killed, it has to wait for the tasks it counts.
    if (listId == null || state.tab == null) return
    if (state.tab != HomeTab.OfList(listId) || state.done.isEmpty()) {
        // Another tab has opened, after a reminder for one, or there is nothing left to delete.
        SideEffect(onClose)
        return
    }
    ClearDoneDialog(
        count = state.done.size,
        onConfirm = {
            onClose()
            viewModel.clearDone(listId)
        },
        onCancel = onClose,
    )
}

/** The dialog the menu has opened. */
@Composable
private fun ListDialogs(dialog: ListDialog?, state: HomeState, viewModel: HomeViewModel, onClose: () -> Unit) {
    // Restored after the process was killed, it has to wait for the lists.
    if (dialog == null || state.tab == null) return
    if (dialog.action == ListAction.NEW) {
        NameDialog(
            title = R.string.new_list,
            initial = "",
            onConfirm = {
                onClose()
                viewModel.addList(it)
            },
            onCancel = onClose,
        )
        return
    }
    val list = state.lists.firstOrNull { it.id == dialog.listId }
    if (list == null || state.tab != HomeTab.OfList(list.id)) {
        // Another tab has opened, after a reminder for one: the dialog was not about that.
        SideEffect(onClose)
        return
    }
    when (dialog.action) {
        ListAction.SORT -> SortDialog(
            current = list.sortOrder,
            onChoose = {
                onClose()
                viewModel.setSortOrder(list.id, it)
            },
            onCancel = onClose,
        )
        ListAction.RENAME -> NameDialog(
            title = R.string.rename_list,
            initial = list.name,
            onConfirm = {
                onClose()
                viewModel.renameList(list.id, it)
            },
            onCancel = onClose,
        )
        ListAction.COLOR -> ColorDialog(
            current = list.color,
            onChoose = {
                onClose()
                viewModel.setListColor(list.id, it)
            },
            onCancel = onClose,
        )
        ListAction.DELETE -> DeleteListDialog(
            name = list.name,
            count = state.open.size + state.done.size,
            onConfirm = {
                onClose()
                viewModel.deleteList(list.id)
            },
            onCancel = onClose,
        )
        ListAction.NEW -> Unit
    }
}

/**
 * A lazy list follows its first visible row by key, so checking off the top one would take the
 * view along to where that task moves. Stays at the same position instead when the rows change,
 * and goes to the top when the list is sorted anew.
 */
@Composable
private fun KeepPosition(listState: LazyListState, state: HomeState) {
    val order = listOf(state.open, state.sections.overdue, state.sections.today, state.done)
        .map { tasks -> tasks.map { it.id } }
    val sortOrder = state.lists.firstOrNull { state.tab == HomeTab.OfList(it.id) }?.sortOrder
    // Not state: it only tells the next change what was there before.
    val shown = remember { arrayOf(sortOrder) }
    // In composition, so that it is done before the list measures the new rows.
    remember(order, sortOrder) {
        Snapshot.withoutReadObservation {
            if (shown[0] != sortOrder) {
                listState.requestScrollToItem(0)
            } else {
                listState.requestScrollToItem(
                    listState.firstVisibleItemIndex,
                    listState.firstVisibleItemScrollOffset,
                )
            }
        }
        shown[0] = sortOrder
        order
    }
}

/** The snackbar after a check-off or after deleting. A newer one takes the place of the older. */
@Composable
private fun Announcement(viewModel: HomeViewModel, snackbar: SnackbarHostState, write: (Due) -> String) {
    val undoable by viewModel.undoable.collectAsStateWithLifecycle()
    val shown = undoable ?: return
    val message = when (shown) {
        is CheckedOff -> shown.nextDue?.let { stringResource(R.string.next_time, write(it)) }
            ?: stringResource(R.string.checked_off)
        is Deleted -> stringResource(R.string.deleted)
    }
    val undo = stringResource(R.string.undo)
    LaunchedEffect(shown) {
        val result = snackbar.showSnackbar(message, actionLabel = undo, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) viewModel.undo(shown) else viewModel.dismiss(shown)
    }
}

@Composable
private fun Header(
    state: HomeState,
    onSelect: (HomeTab) -> Unit,
    onSettings: () -> Unit,
    onInfo: () -> Unit,
    onAction: (ListAction) -> Unit,
) {
    // Opaque, because the rows scroll on behind it.
    Column(
        Modifier.background(clearColors.page).windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        ),
    ) {
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.home_title),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).wrapContentHeight().semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                color = clearColors.heading,
            )
            if (state.tab != null) {
                HomeMenu(
                    onList = state.tab is HomeTab.OfList,
                    canDelete = state.lists.size > 1,
                    onAction = onAction,
                    onSettings = onSettings,
                    onInfo = onInfo,
                )
            }
        }
        val tab = state.tab ?: return@Column
        val tabs = listOf<HomeTab>(HomeTab.Today) + state.lists.map { HomeTab.OfList(it.id) }
        val names = listOf(stringResource(R.string.tab_today)) + state.lists.map { it.name }
        val colors = listOf(null) + state.lists.map { it.color }
        val selected = tabs.indexOf(tab).coerceAtLeast(0)
        PrimaryScrollableTabRow(
            selectedTabIndex = selected,
            containerColor = clearColors.page,
            contentColor = clearColors.mark,
            edgePadding = 8.dp,
            indicator = {
                TabRowDefaults.PrimaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(selected, matchContentSize = true),
                    width = Dp.Unspecified,
                    color = clearColors.mark,
                )
            },
            divider = {},
            minTabWidth = 48.dp,
        ) {
            tabs.forEachIndexed { index, item ->
                Tab(
                    selected = index == selected,
                    onClick = { onSelect(item) },
                    modifier = Modifier.heightIn(min = 48.dp),
                    selectedContentColor = clearColors.mark,
                    unselectedContentColor = clearColors.body,
                    text = {
                        // A very long name leaves its neighbours in sight.
                        Row(Modifier.widthIn(max = 240.dp), verticalAlignment = Alignment.CenterVertically) {
                            colors[index]?.let { ColorDot(it, Modifier.padding(end = 6.dp)) }
                            Text(
                                text = names[index],
                                overflow = TextOverflow.Ellipsis,
                                maxLines = 1,
                                style = MaterialTheme.typography.titleSmall,
                            )
                        }
                    },
                )
            }
        }
    }
}

/** What every task row of the screen needs. */
private class Rows(
    val state: HomeState,
    val write: (Due) -> String,
    val viewModel: HomeViewModel,
    val onOpenTask: (Long) -> Unit,
)

private fun LazyListScope.todayItems(rows: Rows) {
    val (overdue, today) = rows.state.sections
    if (overdue.isEmpty() && today.isEmpty()) {
        item(key = "empty") { Hint(R.string.empty_today) }
        return
    }
    val lists = rows.state.lists.associateBy { it.id }
    listOf(R.string.overdue to overdue, R.string.today to today)
        .filter { (_, tasks) -> tasks.isNotEmpty() }
        .forEach { (title, tasks) ->
            item(key = "section $title") { SectionTitle(title) }
            taskItems(tasks, rows) { lists[it.listId] }
        }
}

private fun LazyListScope.listItems(
    rows: Rows,
    unfolded: Boolean,
    onUnfold: (Boolean) -> Unit,
    onClearDone: () -> Unit,
) {
    val state = rows.state
    if (state.open.isEmpty()) item(key = "empty") { Hint(R.string.empty_list) }
    taskItems(state.open, rows)
    if (state.done.isEmpty()) return

    item(key = "done") { DoneHeader(state.done.size, unfolded, onUnfold) }
    if (!unfolded) return
    taskItems(state.done, rows)
    item(key = "clear done") {
        TextButton(onClick = onClearDone, modifier = Modifier.padding(horizontal = 8.dp)) {
            Text(stringResource(R.string.clear_done))
        }
    }
}

private fun LazyListScope.taskItems(
    tasks: List<Task>,
    rows: Rows,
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
                due = task.due?.let(rows.write),
                overdue = !done && task.due?.isOverdue(rows.state.now) == true,
                listName = list(task)?.name,
                listColor = list(task)?.color,
                onToggle = toggle,
                onOpen = { rows.onOpenTask(task.id) },
                onDelete = delete,
            )
        }
    }
}

@Composable
private fun DoneHeader(count: Int, unfolded: Boolean, onUnfold: (Boolean) -> Unit) {
    val folding = stringResource(if (unfolded) R.string.unfolded else R.string.folded)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .clickable(role = Role.Button) { onUnfold(!unfolded) }
            .semantics {
                heading()
                stateDescription = folding
                if (unfolded) {
                    collapse { onUnfold(false); true }
                } else {
                    expand { onUnfold(true); true }
                }
            }
            .heightIn(min = 48.dp)
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_chevron),
            contentDescription = null,
            modifier = Modifier.rotate(chevronRotation(unfolded, LocalLayoutDirection.current)),
            tint = clearColors.body,
        )
        Text(
            text = stringResource(R.string.done_count, count),
            style = MaterialTheme.typography.titleSmall,
            color = clearColors.body,
        )
    }
}

@Composable
private fun ClearDoneDialog(count: Int, onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.clear_done_title)) },
        text = { Text(pluralStringResource(R.plurals.clear_done_text, count, count)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun SectionTitle(title: Int) {
    Text(
        text = stringResource(title),
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)
            .semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = if (title == R.string.overdue) clearColors.error else clearColors.heading,
    )
}

@Composable
private fun Hint(text: Int) {
    Text(
        text = stringResource(text),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 48.dp),
        style = MaterialTheme.typography.bodyLarge,
        color = clearColors.body,
        textAlign = TextAlign.Center,
    )
}
