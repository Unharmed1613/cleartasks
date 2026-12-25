package eu.cleartasks.app.ui.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import eu.cleartasks.app.R
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.cleanTitle
import eu.cleartasks.app.ui.ChoiceDialog
import eu.cleartasks.app.ui.ColorDot
import kotlinx.coroutines.flow.first

/** What the menu of the main screen offers to do with lists. */
enum class ListAction { SORT, DEPARTMENTS, RENAME, COLOR, DELETE, NEW }

/** The open dialog. [listId] is the list it is about, null for a new one. */
data class ListDialog(val action: ListAction, val listId: Long?)

/** Saved by name and number, which every version can read; an unknown action is no dialog. */
val ListDialogSaver = Saver<ListDialog?, ArrayList<Any?>>(
    save = { dialog -> dialog?.let { arrayListOf(it.action.name, it.listId) } },
    restore = { (name, listId) ->
        ListAction.entries.firstOrNull { it.name == name }?.let { ListDialog(it, listId as Long?) }
    },
)

/** The dialog for a new list or tag, or another name of one, which is only taken if it is [valid]. */
@Composable
fun NameDialog(
    title: Int,
    initial: String,
    onConfirm: (String) -> Unit,
    onCancel: () -> Unit,
    valid: (String) -> Boolean = { cleanTitle(it).isNotEmpty() },
    below: @Composable () -> Unit = {},
) {
    var field by rememberSaveable(stateSaver = TextFieldValue.Saver) {
        mutableStateOf(TextFieldValue(initial, TextRange(initial.length)))
    }
    val ready = valid(field.text)
    val confirm = { if (ready) onConfirm(field.text) }
    val focus = remember { FocusRequester() }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(title)) },
        text = {
            // The window of the dialog: the keyboard only opens once that one has the focus.
            val window = LocalWindowInfo.current
            val keyboard = LocalSoftwareKeyboardController.current
            LaunchedEffect(Unit) {
                snapshotFlow { window.isWindowFocused }.first { it }
                focus.requestFocus()
                keyboard?.show()
            }
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = field,
                    onValueChange = { field = it },
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    label = { Text(stringResource(R.string.list_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { confirm() }),
                )
                below()
            }
        },
        confirmButton = {
            TextButton(onClick = confirm, enabled = ready) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Asks for the name and the kind of a new list. The kind stays as it is from then on. */
@Composable
fun NewListDialog(onConfirm: (String, ListKind) -> Unit, onCancel: () -> Unit) {
    // By name, like all that is saved here.
    var kindName by rememberSaveable { mutableStateOf(ListKind.TASKS.name) }
    val kind = ListKind.entries.firstOrNull { it.name == kindName } ?: ListKind.TASKS
    NameDialog(R.string.new_list, initial = "", onConfirm = { onConfirm(it, kind) }, onCancel = onCancel, below = {
        Column(Modifier.padding(top = 8.dp).selectableGroup()) {
            listOf(ListKind.TASKS to R.string.first_list, ListKind.SHOPPING to R.string.kind_shopping).forEach { (it, label) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected = it == kind, role = Role.RadioButton) { kindName = it.name }
                        .heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = it == kind, onClick = null)
                    Text(stringResource(label), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    })
}

/** The five orders, with [current] marked; choosing one closes the dialog. */
@Composable
fun SortDialog(current: SortOrder, onChoose: (SortOrder) -> Unit, onCancel: () -> Unit) {
    ChoiceDialog(R.string.sort, SortOrder.entries, current, label = { stringResource(it.label) }, onChoose, onCancel)
}

private val SortOrder.label: Int
    get() = when (this) {
        SortOrder.DUE -> R.string.sort_due
        SortOrder.NEWEST -> R.string.sort_newest
        SortOrder.OLDEST -> R.string.sort_oldest
        SortOrder.TITLE -> R.string.sort_title
        SortOrder.MANUAL -> R.string.sort_manual
    }

/** No colour and the eight there are, with [current] marked; choosing one closes the dialog. */
@Composable
fun ColorDialog(current: ListColor?, onChoose: (ListColor?) -> Unit, onCancel: () -> Unit) {
    ChoiceDialog(
        title = R.string.list_color,
        options = listOf(null) + ListColor.entries,
        current = current,
        label = { stringResource(it?.label ?: R.string.color_none) },
        onChoose = onChoose,
        onCancel = onCancel,
        leading = { if (it != null) ColorDot(it, size = 16.dp) else Spacer(Modifier.size(16.dp)) },
    )
}

private val ListColor.label: Int
    get() = when (this) {
        ListColor.RED -> R.string.color_red
        ListColor.ORANGE -> R.string.color_orange
        ListColor.YELLOW -> R.string.color_yellow
        ListColor.GREEN -> R.string.color_green
        ListColor.TEAL -> R.string.color_teal
        ListColor.BLUE -> R.string.color_blue
        ListColor.PURPLE -> R.string.color_purple
        ListColor.PINK -> R.string.color_pink
    }

/** Asks before the list [name] goes, with its [count] open and done tasks. */
@Composable
fun DeleteListDialog(name: String, count: Int, onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        text = {
            Text(
                text = if (count == 0) {
                    stringResource(R.string.delete_list_empty, name)
                } else {
                    pluralStringResource(R.plurals.delete_list_text, count, name, count)
                },
                // A long name must not push the buttons off the screen.
                modifier = Modifier.verticalScroll(rememberScrollState()),
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.delete)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}
