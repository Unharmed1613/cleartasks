package eu.cleartasks.app.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import eu.cleartasks.app.R
import eu.cleartasks.app.core.DueSection
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.ui.ColorDot
import eu.cleartasks.app.ui.chevronRotation
import eu.cleartasks.app.ui.lists.ColorDialog
import eu.cleartasks.app.ui.lists.DeleteListDialog
import eu.cleartasks.app.ui.lists.DepartmentsDialog
import eu.cleartasks.app.ui.lists.ListAction
import eu.cleartasks.app.ui.lists.ListDialog
import eu.cleartasks.app.ui.lists.ListDialogSaver
import eu.cleartasks.app.ui.lists.NameDialog
import eu.cleartasks.app.ui.lists.NewListDialog
import eu.cleartasks.app.ui.lists.SortDialog
import eu.cleartasks.app.ui.theme.clearColors
import eu.cleartasks.app.ui.title

/** Room below the last row, so that it can be scrolled above the plus button. */
private val BUTTON_SPACE = 88.dp

private const val TODAY_KEY = "today"
private const val UPCOMING_KEY = "upcoming"

@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onAddTask: () -> Unit,
    onOpenTask: (taskId: Long) -> Unit,
    onOpenPage: (AppPage) -> Unit = {},
    onInfo: () -> Unit = {},
    onSearch: () -> Unit = {},
    onTag: (String) -> Unit = {},
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.keepTime() }
    }

    val write = rememberDueWriter(state.now)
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
            Header(state, viewModel::select, onSearch, onOpenPage, onInfo) { action ->
                val listId = (state.tab as? HomeTab.OfList)?.listId
                dialog = ListDialog(action, listId.takeIf { action != ListAction.NEW })
            }
        },
        floatingActionButton = {
            FloatingActionButton(onClick = onAddTask) {
                val label = if (state.list?.kind == ListKind.SHOPPING) R.string.add_goods else R.string.add_task
                Icon(painterResource(R.drawable.ic_add), stringResource(label))
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = clearColors.page,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        // Empty until the data is there, so that no hint flashes up at the start.
        val tab = state.tab ?: return@Scaffold
        // A saved state can only be kept under a key that fits in a Bundle.
        val key: Any = when (tab) {
            HomeTab.Today -> TODAY_KEY
            HomeTab.Upcoming -> UPCOMING_KEY
            is HomeTab.OfList -> tab.listId
        }
        tabStates.SaveableStateProvider(key) {
            key(key) {
                val listState = rememberLazyListState()
                // Read here, not inside the list: the list must not see new rows before
                // KeepPosition has.
                val sortOrder = state.list?.takeIf { it.kind == ListKind.TASKS }?.sortOrder
                val dragging = rememberDragging(
                    listState, state.open, switches = sortOrder != SortOrder.MANUAL, viewModel::move,
                ).takeIf { sortOrder != null }
                val current = if (dragging == null) state else state.copy(
                    open = dragging.arranged(state.open),
                    dueSections = dragging.arrangedSections(state.dueSections),
                )
                KeepPosition(
                    listState,
                    order = listOf(current.open, current.sections.overdue, current.sections.today, current.done) +
                        current.upcoming.map { it.tasks },
                    anew = sortOrder,
                    follow = { dragging?.takeStepped() },
                    keep = { dragging?.takeSwitching() },
                )
                val shownBelow by viewModel.unfolded.collectAsStateWithLifecycle()
                var unfolded by rememberSaveable { mutableStateOf(false) }
                val direction = LocalLayoutDirection.current
                LazyColumn(
                    modifier = Modifier.fillMaxSize()
                        .then(if (dragging == null) Modifier else Modifier.dragsTasks(dragging)),
                    state = listState,
                    contentPadding = PaddingValues(
                        start = padding.calculateStartPadding(direction),
                        end = padding.calculateEndPadding(direction),
                        top = padding.calculateTopPadding() + 8.dp,
                        bottom = padding.calculateBottomPadding() + BUTTON_SPACE,
                    ),
                ) {
                    val rows = Rows(current, write, viewModel, onOpenTask, shownBelow, onTag)
                    when (tab) {
                        HomeTab.Today -> todayItems(rows)
                        HomeTab.Upcoming -> upcomingItems(rows)
                        is HomeTab.OfList -> listItems(
                            rows, dragging, unfolded, onUnfold = { unfolded = it }, onClearDone = { clearing = tab.listId },
                        )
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
        NewListDialog(
            onConfirm = { name, kind ->
                onClose()
                viewModel.addList(name, kind)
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
        ListAction.DEPARTMENTS -> DepartmentsDialog(
            order = list.departments,
            onOrder = { viewModel.setDepartments(list.id, it) },
            onClose = onClose,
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

@Composable
private fun Header(
    state: HomeState,
    onSelect: (HomeTab) -> Unit,
    onSearch: () -> Unit,
    onPage: (AppPage) -> Unit,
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
                IconButton(onClick = onSearch) {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = stringResource(R.string.search),
                        tint = clearColors.heading,
                    )
                }
                IconButton(onClick = onInfo) {
                    Icon(
                        painter = painterResource(R.drawable.info_page_info),
                        contentDescription = stringResource(R.string.info_page_title),
                        tint = clearColors.heading,
                    )
                }
                HomeMenu(
                    onList = state.tab is HomeTab.OfList,
                    shopping = state.list?.kind == ListKind.SHOPPING,
                    canDelete = state.list?.kind == ListKind.SHOPPING || state.lists.count { it.kind == ListKind.TASKS } > 1,
                    onAction = onAction,
                    onPage = onPage,
                )
            }
        }
        val tab = state.tab ?: return@Column
        val tabs = listOf(HomeTab.Today, HomeTab.Upcoming) + state.lists.map { HomeTab.OfList(it.id) }
        val names = listOf(stringResource(R.string.tab_today), stringResource(R.string.tab_upcoming)) +
            state.lists.map { it.name }
        val colors = listOf(null, null) + state.lists.map { it.color }
        val shopping = listOf(false, false) + state.lists.map { it.kind == ListKind.SHOPPING }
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
                            if (shopping[index]) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_cart),
                                    contentDescription = stringResource(R.string.shopping_list),
                                    modifier = Modifier.padding(end = 6.dp).size(18.dp),
                                )
                            }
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
            item(key = "section $title") {
                SectionTitle(
                    title = stringResource(title),
                    color = if (title == R.string.overdue) clearColors.error else clearColors.heading,
                )
            }
            taskItems(tasks, rows) { lists[it.listId] }
        }
}

private fun LazyListScope.upcomingItems(rows: Rows) {
    if (rows.state.upcoming.isEmpty()) {
        item(key = "empty") { Hint(R.string.empty_upcoming) }
        return
    }
    val lists = rows.state.lists.associateBy { it.id }
    rows.state.upcoming.forEach { (date, tasks) ->
        item(key = "day $date") { SectionTitle(rows.write.day(date)) }
        // The heading says the day already.
        taskItems(tasks, rows, due = rows.write::time) { lists[it.listId] }
    }
}

private val DueSection.title: Int
    get() = when (this) {
        DueSection.IMPORTANT -> R.string.important
        DueSection.OVERDUE -> R.string.overdue
        DueSection.TODAY -> R.string.today
        DueSection.TOMORROW -> R.string.tomorrow
        DueSection.THIS_WEEK -> R.string.this_week
        DueSection.LATER -> R.string.due_later
        DueSection.NO_DATE -> R.string.no_date
    }

private fun LazyListScope.listItems(
    rows: Rows,
    dragging: Dragging?,
    unfolded: Boolean,
    onUnfold: (Boolean) -> Unit,
    onClearDone: () -> Unit,
) {
    val state = rows.state
    if (state.open.isEmpty()) {
        val shopping = state.list?.kind == ListKind.SHOPPING
        item(key = "empty") { Hint(if (shopping) R.string.empty_shopping else R.string.empty_list) }
    }
    state.departments.forEach { (department, tasks) ->
        item(key = "department $department") { SectionTitle(stringResource(department.title)) }
        taskItems(tasks, rows)
    }
    if (state.dueSections.isEmpty() && state.departments.isEmpty()) taskItems(state.open, rows, dragging = dragging)
    state.dueSections.forEach { (section, tasks) ->
        item(key = "due $section") {
            SectionTitle(
                title = stringResource(section.title),
                color = if (section == DueSection.OVERDUE) clearColors.error else clearColors.heading,
            )
        }
        taskItems(tasks, rows, dragging = dragging)
    }
    if (state.done.isEmpty()) return

    item(key = "done") { DoneHeader(state.done.size, unfolded, onUnfold) }
    if (!unfolded) return
    taskItems(state.done, rows, within = CardPlace(first = false, last = false))
    item(key = "clear done") {
        Box(
            Modifier
                .fillMaxWidth()
                .padding(CARD_MARGIN)
                .background(clearColors.card, CardPlace(first = false).shape())
                .padding(start = 8.dp, end = 8.dp, bottom = 4.dp),
        ) {
            TextButton(onClick = onClearDone) { Text(stringResource(R.string.clear_done)) }
        }
    }
}

@Composable
private fun DoneHeader(count: Int, unfolded: Boolean, onUnfold: (Boolean) -> Unit) {
    val folding = stringResource(if (unfolded) R.string.unfolded else R.string.folded)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .padding(CARD_MARGIN)
            .clip(CardPlace(last = !unfolded).shape())
            .background(clearColors.card)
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
            .heightIn(min = 56.dp)
            .padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.done_count, count),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
            color = clearColors.body,
        )
        Icon(
            painter = painterResource(R.drawable.ic_chevron),
            contentDescription = null,
            modifier = Modifier.rotate(chevronRotation(unfolded, LocalLayoutDirection.current)),
            tint = clearColors.body,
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
