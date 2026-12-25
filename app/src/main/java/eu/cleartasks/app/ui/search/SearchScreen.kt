package eu.cleartasks.app.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.matchingNoteLine
import eu.cleartasks.app.core.matchingSubtask
import eu.cleartasks.app.ui.edit.TagChips
import eu.cleartasks.app.ui.home.Announcement
import eu.cleartasks.app.ui.home.Hint
import eu.cleartasks.app.ui.home.HomeViewModel
import eu.cleartasks.app.ui.home.KeepPosition
import eu.cleartasks.app.ui.home.Rows
import eu.cleartasks.app.ui.home.SectionTitle
import eu.cleartasks.app.ui.home.rememberDueWriter
import eu.cleartasks.app.ui.home.taskItems
import eu.cleartasks.app.ui.theme.clearColors

/** Looks through all lists. What a row can do is up to [home], as on the main screen. */
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    home: HomeViewModel,
    onOpenTask: (taskId: Long) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val homeState by home.state.collectAsStateWithLifecycle()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(home, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { home.keepTime() }
    }
    val unfolded by home.unfolded.collectAsStateWithLifecycle()
    val search by viewModel.state.collectAsStateWithLifecycle()
    val write = rememberDueWriter(homeState.now)
    val snackbar = remember { SnackbarHostState() }
    Announcement(home, snackbar, write)
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(viewModel.query, TextRange(viewModel.query.length)))
    }
    val keyboard = LocalSoftwareKeyboardController.current

    Scaffold(
        topBar = {
            SearchBar(
                viewModel = viewModel,
                field = field,
                onType = {
                    field = it
                    viewModel.type(it.text)
                },
                onBack = onBack,
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        containerColor = clearColors.page,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { padding ->
        val hits = search.hits
        // Without the lists the rows would not know where they belong.
        if (homeState.tab == null) return@Scaffold
        val listState = rememberLazyListState()
        KeepPosition(listState, order = listOf(hits?.open.orEmpty(), hits?.done.orEmpty()), anew = search.query to search.chosen)
        val direction = LocalLayoutDirection.current
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            state = listState,
            contentPadding = PaddingValues(
                start = padding.calculateStartPadding(direction),
                end = padding.calculateEndPadding(direction),
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 8.dp,
            ),
        ) {
            if (search.offered.isNotEmpty()) {
                item(key = "tags") {
                    OfferedTags(viewModel, search.offered) { name ->
                        // The hits need the room.
                        keyboard?.hide()
                        viewModel.toggleTag(name)
                    }
                }
            }
            if (hits == null) return@LazyColumn
            if (hits.open.isEmpty() && hits.done.isEmpty()) {
                item(key = "empty") { Hint(R.string.nothing_found) }
                return@LazyColumn
            }
            val rows = Rows(homeState, write, home, onOpenTask, unfolded, onTag = { name ->
                field = TextFieldValue()
                keyboard?.hide()
                viewModel.showTag(name)
            })
            val lists = homeState.lists.associateBy { it.id }
            val noteLine = { task: Task ->
                matchingSubtask(task, search.query)?.title ?: matchingNoteLine(task, search.query)
            }
            taskItems(hits.open, rows, noteLine = noteLine) { lists[it.listId] }
            if (hits.done.isEmpty()) return@LazyColumn
            item(key = "done") { SectionTitle(stringResource(R.string.checked_off)) }
            taskItems(hits.done, rows, noteLine = noteLine) { lists[it.listId] }
        }
    }
}

@Composable
private fun SearchBar(
    viewModel: SearchViewModel,
    field: TextFieldValue,
    onType: (TextFieldValue) -> Unit,
    onBack: () -> Unit,
) {
    val chosen by viewModel.chosen.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    // Once: after turning the device the keyboard stays the way the user left it.
    var focused by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        // Opened with a tag, it shows the hits instead of the keyboard.
        if (!focused && chosen.isEmpty()) focus.requestFocus()
        focused = true
    }

    // Opaque, because the rows scroll on behind it.
    Column(
        Modifier
            .fillMaxWidth()
            .background(clearColors.page)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
    ) {
        SearchField(field, onType, focus, onBack)
        Box(Modifier.padding(horizontal = 16.dp)) { TagChips(chosen, viewModel::toggleTag) }
    }
}

@Composable
private fun SearchField(
    field: TextFieldValue,
    onType: (TextFieldValue) -> Unit,
    focus: FocusRequester,
    onBack: () -> Unit,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_back), stringResource(R.string.back), tint = clearColors.heading)
        }
        TextField(
            value = field,
            onValueChange = onType,
            modifier = Modifier.weight(1f).focusRequester(focus),
            textStyle = MaterialTheme.typography.bodyLarge,
            placeholder = { Text(stringResource(R.string.search)) },
            trailingIcon = if (field.text.isEmpty()) null else {
                {
                    IconButton(
                        onClick = {
                            onType(TextFieldValue())
                            focus.requestFocus()
                            keyboard?.show()
                        },
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_close),
                            contentDescription = stringResource(R.string.clear_search),
                            tint = clearColors.heading,
                        )
                    }
                }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            singleLine = true,
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedTextColor = clearColors.heading,
                unfocusedTextColor = clearColors.heading,
                focusedPlaceholderColor = clearColors.body,
                unfocusedPlaceholderColor = clearColors.body,
                focusedIndicatorColor = clearColors.mark,
                unfocusedIndicatorColor = clearColors.body,
                cursorColor = clearColors.mark,
            ),
        )
    }
}
