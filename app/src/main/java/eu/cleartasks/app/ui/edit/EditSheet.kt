package eu.cleartasks.app.ui.edit

import android.text.format.DateFormat
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDialog
import androidx.compose.material3.TimePickerDialogDefaults
import androidx.compose.material3.TimePickerDisplayMode
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.MAX_LINES
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.limitNote
import eu.cleartasks.app.ui.DueWords
import eu.cleartasks.app.ui.chevronRotation
import eu.cleartasks.app.ui.deviceDuePatterns
import eu.cleartasks.app.ui.dueText
import eu.cleartasks.app.ui.theme.clearColors
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.first

private enum class Picker { DATE, TIME, RECURRENCE, TAGS }

/**
 * The sheet for a new or a stored task, shown while the view model has one open. Deleting is left
 * to [onDelete], because the main screen offers to undo it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditSheet(viewModel: EditViewModel, onDelete: (taskId: Long) -> Unit) {
    val editor = viewModel.editor ?: return
    val result = viewModel.result ?: return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(viewModel, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.keepTime() }
    }
    val lists by viewModel.lists.collectAsStateWithLifecycle(emptyList())

    // Another task gets a sheet of its own.
    key(editor.draft.taskId) {
        // By name, like all that is saved here.
        var pickerName by rememberSaveable { mutableStateOf<String?>(null) }
        val picker = Picker.entries.firstOrNull { it.name == pickerName }
        // A swipe and a tap beside the sheet ask here before it goes.
        val sheet = rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            confirmValueChange = { value ->
                val keep = value == SheetValue.Hidden && viewModel.editor?.changed == true
                if (keep) viewModel.close()
                !keep
            },
        )
        // Sideways, with the keyboard open, the handle would take most of what is left.
        val low = isLowWindow()
        ModalBottomSheet(
            onDismissRequest = viewModel::close,
            sheetState = sheet,
            dragHandle = if (low) null else ({ BottomSheetDefaults.DragHandle() }),
            // Its own handling of back would leave a changed sheet without the question.
            properties = ModalBottomSheetProperties(shouldDismissOnBackPress = false),
        ) {
            BackHandler(onBack = viewModel::close)
            if (editor.kind == ListKind.SHOPPING) {
                GoodsContent(
                    viewModel,
                    editor,
                    lists,
                    onDelete = { viewModel.delete()?.let(onDelete) },
                    modifier = Modifier.padding(top = if (low) 8.dp else 0.dp),
                )
            } else SheetContent(
                viewModel,
                editor,
                result,
                lists,
                onPick = { pickerName = it.name },
                onDelete = { viewModel.delete()?.let(onDelete) },
                // Takes the place of the handle's space.
                modifier = Modifier.padding(top = if (low) 8.dp else 0.dp),
            )
        }

        val close = { pickerName = null }
        when (picker) {
            Picker.DATE -> DateDialog(viewModel, result, close)
            Picker.TIME -> TimeDialog(viewModel, result, close)
            Picker.RECURRENCE -> RecurrenceDialog(
                current = result.recurrence,
                due = result.date ?: viewModel.today(),
                onConfirm = { frequency, interval, weekdays, end, fromDone ->
                    viewModel.changeDue {
                        it.withRecurrence(frequency, interval, weekdays, viewModel.today(), end, fromDone)
                    }
                    close()
                },
                onCancel = close,
            )
            Picker.TAGS -> TagDialog(viewModel, close)
            null -> Unit
        }
        if (editor.askingDiscard) {
            Question(
                title = R.string.discard_title,
                confirm = R.string.discard,
                onConfirm = viewModel::discard,
                onCancel = viewModel::keepEditing,
            )
        }
    }
}

/** A window such as that of a phone held sideways. */
@Composable
internal fun isLowWindow(): Boolean =
    with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 500.dp

@Composable
private fun SheetContent(
    viewModel: EditViewModel,
    editor: Editor,
    draft: EditDraft,
    lists: List<TaskList>,
    onPick: (Picker) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scroll = rememberScrollState()
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(scroll)
            .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(if (editor.isNew) R.string.add_task else R.string.edit_task),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = clearColors.heading,
        )
        val drafts = viewModel.lineDrafts
        editor.lines?.let { LinesChoice(it.size, editor.asOne, viewModel::chooseOneTask) }
        if (drafts == null) TitleField(viewModel, editor)
        else LinesPreview(drafts, rememberDueWriter(viewModel.today()))
        PhraseChip(viewModel, draft)
        TagChips(draft.tags, viewModel::removeTag)
        DueChips(viewModel, draft, onPick)
        MoreChoices(viewModel, editor, draft.tags.isNotEmpty(), onTags = { onPick(Picker.TAGS) })
        if (drafts == null) SubtaskFields(viewModel, draft.subtasks, scroll)
        if (draft.date != null) {
            RemindSwitch(draft.remind) { on -> viewModel.change { it.copy(remind = on) } }
        }
        ListChoice(viewModel.choicesOf(lists), draft.listId, viewModel::chooseList)
        LastRow(editor.isNew, canSave = draft.canSave, viewModel::save, onDelete)
    }
}

@Composable
internal fun LastRow(isNew: Boolean, canSave: Boolean, onSave: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (!isNew) {
            TextButton(onClick = onDelete) {
                Text(stringResource(R.string.delete), color = clearColors.error)
            }
        }
        Spacer(Modifier.weight(1f))
        Button(onClick = onSave, enabled = canSave) {
            Text(stringResource(R.string.save))
        }
    }
}

/** What has been recognized in the title; a tap takes that back. */
@Composable
private fun PhraseChip(viewModel: EditViewModel, result: EditDraft) {
    val phrase = viewModel.phrase ?: return
    val date = result.date ?: return
    val due = rememberDueWriter(viewModel.today())(Due(date, result.time))
    val rule = result.recurrence?.takeIf { phrase.repeat != null }?.let { recurrenceText(it) }
    InputChip(
        selected = false,
        onClick = viewModel::rejectPhrase,
        label = { Text(listOfNotNull(due, rule).joinToString(" · ")) },
        trailingIcon = {
            Icon(painterResource(R.drawable.ic_close), stringResource(R.string.undo_recognition), Modifier.size(18.dp))
        },
    )
}

/** Writes due dates as this device does. */
@Composable
private fun rememberDueWriter(today: LocalDate): (Due) -> String {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val patterns = remember(locale) { deviceDuePatterns(context, locale) }
    val words = DueWords(stringResource(R.string.today), stringResource(R.string.tomorrow))
    return { due -> dueText(due, today, locale, patterns, words) }
}

/** Puts [color] behind [parts] of the text. */
// What replaces it only works with the text field that holds its own state.
@Suppress("DEPRECATION")
private class Highlight(val parts: List<IntRange>, val color: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val marked = buildAnnotatedString {
            append(text)
            parts.filter { it.last < text.length }
                .forEach { addStyle(SpanStyle(background = color), it.first, it.last + 1) }
        }
        return TransformedText(marked, OffsetMapping.Identity)
    }

    override fun equals(other: Any?) = other is Highlight && other.parts == parts && other.color == color

    override fun hashCode() = 31 * parts.hashCode() + color.hashCode()
}

@Composable
private fun TitleField(viewModel: EditViewModel, editor: Editor) {
    val title = editor.draft.title
    // Holds the cursor; a stored title starts with it at the end.
    var field by remember { mutableStateOf(TextFieldValue(title, TextRange(title.length))) }
    val focus = remember { FocusRequester() }
    if (editor.isNew) FocusAtOnce(focus)
    OutlinedTextField(
        value = field.copy(text = title),
        onValueChange = { typed ->
            if (viewModel.typeTitle(typed.text)) field = typed
        },
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        // A label, not a placeholder: it still names the field to a screen reader once text is typed.
        label = { Text(stringResource(R.string.title_hint)) },
        singleLine = true,
        visualTransformation = Highlight(
            parts = viewModel.read?.let { read -> read.phrase?.parts.orEmpty() + read.tags.map { it.range } }.orEmpty(),
            color = clearColors.tint,
        ),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
        ),
        // Of its own, so that the keyboard stays for the next task.
        keyboardActions = KeyboardActions(onDone = { viewModel.enter() }),
    )
    if (viewModel.tooManyLines) TooManyLines()
    if (field.selection.collapsed) {
        OfferedTags(viewModel, title, field.selection.end) { text, cursor ->
            field = TextFieldValue(text, TextRange(cursor))
            viewModel.change { it.copy(title = text) }
        }
    }
}

/** Opens the keyboard for a field of the sheet. */
@Composable
internal fun FocusAtOnce(focus: FocusRequester) {
    // The window of the sheet: asked for later, as after a rotation, the keyboard only opens once
    // that one has the focus.
    val window = LocalWindowInfo.current
    val keyboard = LocalSoftwareKeyboardController.current
    val view = LocalView.current
    LaunchedEffect(Unit) {
        // Unless the window asks for the keyboard and the field has the focus by the time the window
        // gets it, Android first hides the keyboard, and showing it has to wait for that.
        (view.parent as? DialogWindowProvider)?.window?.run {
            val adjust = attributes.softInputMode and WindowManager.LayoutParams.SOFT_INPUT_MASK_ADJUST
            setSoftInputMode(adjust or WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        }
        focus.requestFocus()
        snapshotFlow { window.isWindowFocused }.first { it }
        keyboard?.show()
    }
}

@Composable
internal fun TooManyLines() {
    Text(
        text = stringResource(R.string.lines_full, MAX_LINES),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = clearColors.error,
    )
}

@Composable
private fun DueChips(viewModel: EditViewModel, draft: EditDraft, onPick: (Picker) -> Unit) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val patterns = remember(locale) { deviceDuePatterns(context, locale) }
    val today = viewModel.today()
    val write = rememberDueWriter(today)
    val tomorrow = today.plusDays(1)
    // Today and tomorrow have chips of their own.
    val otherDate = draft.date?.takeIf { it != today && it != tomorrow }

    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice(stringResource(R.string.today), draft.date == today) { viewModel.changeDue { it.withDate(today) } }
        Choice(stringResource(R.string.tomorrow), draft.date == tomorrow) { viewModel.changeDue { it.withDate(tomorrow) } }
        Choice(
            text = otherDate?.let { write(Due(it)) }
                ?: stringResource(R.string.pick_date),
            selected = otherDate != null,
        ) { onPick(Picker.DATE) }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice(
            text = draft.time?.let { DateTimeFormatter.ofPattern(patterns.time, locale).format(it) }
                ?: stringResource(R.string.pick_time),
            selected = draft.time != null,
        ) { onPick(Picker.TIME) }
        Choice(
            text = draft.recurrence?.let { recurrenceText(it) } ?: stringResource(R.string.repeat),
            selected = draft.recurrence != null,
        ) { onPick(Picker.RECURRENCE) }
    }
}

@Composable
private fun MoreChoices(viewModel: EditViewModel, editor: Editor, hasTags: Boolean, onTags: () -> Unit) {
    val draft = editor.draft
    // Only after a tap: a stored note opens without the keyboard.
    var focusNote by remember { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Choice(
            text = stringResource(R.string.important),
            selected = draft.important,
            icon = if (draft.important) R.drawable.ic_star else R.drawable.ic_star_outline,
        ) { viewModel.change { it.copy(important = !it.important) } }
        if (!editor.severalTasks) {
            Choice(stringResource(R.string.note), editor.noteOpen) {
                viewModel.toggleNote()
                focusNote = viewModel.editor?.noteOpen == true
            }
        }
        Choice(stringResource(R.string.tags), hasTags, onClick = onTags)
    }
    if (!editor.noteOpen || editor.severalTasks) return

    val focus = remember { FocusRequester() }
    LaunchedEffect(focusNote) {
        if (focusNote) focus.requestFocus()
        focusNote = false
    }
    OutlinedTextField(
        value = draft.note,
        onValueChange = { typed -> viewModel.change { it.copy(note = limitNote(typed)) } },
        modifier = Modifier.fillMaxWidth().focusRequester(focus),
        label = { Text(stringResource(R.string.note)) },
        maxLines = 6,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
}

@Composable
private fun Choice(text: String, selected: Boolean, icon: Int? = null, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text) },
        leadingIcon = icon?.let { { Icon(painterResource(it), null, Modifier.size(18.dp)) } },
    )
}

@Composable
private fun RemindSwitch(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.remind),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
        )
        Switch(checked = on, onCheckedChange = null)
    }
}

@Composable
internal fun ListChoice(lists: List<TaskList>, selected: Long, onSelect: (TaskList) -> Unit) {
    var open by remember { mutableStateOf(false) }
    // A list that is gone shows as the first one, which is where saving puts the task.
    val list = lists.firstOrNull { it.id == selected } ?: lists.firstOrNull() ?: return
    Box {
        // Its text starts where that of the other rows does.
        TextButton(
            onClick = { open = true },
            modifier = Modifier.heightIn(min = 48.dp),
            contentPadding = PaddingValues(top = 8.dp, end = 12.dp, bottom = 8.dp),
            // The round ends of the usual shape would cut into a name over two lines.
            shape = MaterialTheme.shapes.extraSmall,
        ) {
            Text(stringResource(R.string.list_choice, list.name), Modifier.weight(1f, fill = false))
            ListChevron(Modifier.padding(start = 4.dp))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            lists.forEach {
                DropdownMenuItem(
                    text = { Text(it.name) },
                    onClick = {
                        open = false
                        onSelect(it)
                    },
                )
            }
        }
    }
}

/** The arrow that says the list can be chosen. */
@Composable
internal fun ListChevron(modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(R.drawable.ic_chevron),
        contentDescription = null,
        modifier = modifier.rotate(chevronRotation(unfolded = true, LocalLayoutDirection.current)),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DateDialog(viewModel: EditViewModel, draft: EditDraft, onClose: () -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = (draft.date ?: viewModel.today()).toPickerMillis(),
        // A low window shows hardly a week of the calendar.
        initialDisplayMode = if (isLowWindow()) DisplayMode.Input else DisplayMode.Picker,
    )
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { millis ->
                        viewModel.changeDue { it.withDate(pickerDate(millis)) }
                    }
                    onClose()
                },
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = {
            // The slot stacks what it is given, and large text needs a second line.
            FlowRow(horizontalArrangement = Arrangement.End) {
                if (draft.date != null) {
                    TextButton(
                        onClick = {
                            viewModel.changeDue { it.withDate(null) }
                            onClose()
                        },
                    ) { Text(stringResource(R.string.remove_date)) }
                }
                TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
            }
        },
    ) {
        DatePicker(state, Modifier.verticalScroll(rememberScrollState()))
    }
}

@Composable
private fun TimeDialog(viewModel: EditViewModel, draft: EditDraft, onClose: () -> Unit) {
    ClockDialog(
        title = R.string.pick_time,
        start = draft.time ?: nextFullHour(viewModel.timeNow()),
        onConfirm = { time -> viewModel.changeDue { it.withTime(time, viewModel.today()) } },
        onClose = onClose,
        onRemove = draft.time?.let { { viewModel.changeDue { it.withTime(null, viewModel.today()) } } },
    )
}

/**
 * Picks a time of day, in the 12 or 24 hour form of the device. [onClose] is called after
 * [onConfirm] and [onRemove] too; without [onRemove] the time cannot be taken away. It opens with
 * the clock face, and a button switches to typing and back.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ClockDialog(
    title: Int,
    start: LocalTime,
    onConfirm: (LocalTime) -> Unit,
    onClose: () -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    val state = rememberTimePickerState(
        initialHour = start.hour,
        initialMinute = start.minute,
        is24Hour = DateFormat.is24HourFormat(LocalContext.current),
    )
    // The clock face fits neither into a low window, such as a phone held sideways, nor large text.
    val onlyTyped = isLowWindow() || LocalDensity.current.fontScale > 1.3f
    var typing by rememberSaveable { mutableStateOf(false) }
    val typed = onlyTyped || typing
    TimePickerDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title), Modifier.padding(bottom = 16.dp)) },
        confirmButton = {
            TextButton(
                onClick = {
                    onConfirm(LocalTime.of(state.hour, state.minute))
                    onClose()
                },
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) }
        },
        modeToggleButton = {
            if (!onlyTyped) {
                TimePickerDialogDefaults.DisplayModeToggle(
                    onDisplayModeChange = { typing = !typing },
                    displayMode = if (typed) TimePickerDisplayMode.Input else TimePickerDisplayMode.Picker,
                )
            }
        },
    ) {
        // Wide enough for the buttons below the narrow fields of typed input.
        Column(Modifier.widthIn(min = 280.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (typed) TimeInput(state) else TimePicker(state)
            // Here, not with the buttons: those of this dialog share one line.
            if (onRemove != null) {
                TextButton(
                    onClick = {
                        onRemove()
                        onClose()
                    },
                ) { Text(stringResource(R.string.remove_time)) }
            }
        }
    }
}

@Composable
private fun Question(title: Int, confirm: Int, onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(title)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(confirm)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}
