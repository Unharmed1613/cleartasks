package eu.cleartasks.app.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleartasks.app.R
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.ui.ChoiceDialog
import eu.cleartasks.app.ui.HoldChip
import eu.cleartasks.app.ui.theme.clearColors
import eu.cleartasks.app.ui.title

/** The sheet for goods to buy, new ones or a stored entry. */
@Composable
internal fun GoodsContent(
    viewModel: EditViewModel,
    editor: Editor,
    lists: List<TaskList>,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(if (editor.isNew) R.string.add_goods else R.string.edit_goods),
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleLarge,
            color = clearColors.heading,
        )
        GoodsField(viewModel, editor)
        if (viewModel.tooManyLines) TooManyLines()
        Suggestions(viewModel)
        MergedNotice(viewModel)
        if (!editor.isNew) {
            DepartmentChoice(editor.draft.department ?: editor.sortedInto ?: Department.OTHER) { chosen ->
                viewModel.change { it.copy(department = chosen) }
            }
        }
        val choices = viewModel.choicesOf(lists)
        // In the app a new entry goes to the list that is open.
        if (!editor.isNew || choices.any { it.kind != editor.kind }) {
            ListChoice(choices, editor.draft.listId, viewModel::chooseList)
        }
        // With nothing in the field, saving only closes.
        LastRow(editor.isNew, canSave = editor.isNew || editor.draft.canSave, viewModel::save, onDelete)
    }
}

@Composable
private fun GoodsField(viewModel: EditViewModel, editor: Editor) {
    val title = editor.draft.title
    var field by remember { mutableStateOf(TextFieldValue(title, TextRange(title.length))) }
    val focus = remember { FocusRequester() }
    if (editor.isNew) FocusAtOnce(focus)
    OutlinedTextField(
        value = field.copy(text = title),
        onValueChange = { typed ->
            // Some keyboards send a line break for the enter key.
            if (typed.text == "$title\n") viewModel.enter() else if (viewModel.typeTitle(typed.text)) field = typed
        },
        modifier = Modifier.fillMaxWidth().focusRequester(focus).onPreviewKeyEvent { event ->
            (event.key == Key.Enter || event.key == Key.NumPadEnter)
                .also { if (it && event.type == KeyEventType.KeyDown) viewModel.enter() }
        },
        label = { Text(stringResource(R.string.goods_hint)) },
        maxLines = 6,
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = ImeAction.Done,
        ),
        // Of its own, so that the keyboard stays for the next good.
        keyboardActions = KeyboardActions(onDone = { viewModel.enter() }),
    )
}

@Composable
private fun Suggestions(viewModel: EditViewModel) {
    val goods by viewModel.goods.collectAsStateWithLifecycle(emptyList())
    val suggested = viewModel.suggestions(goods)
    if (suggested.isEmpty()) return
    val forget = stringResource(R.string.forget)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        suggested.forEach { good ->
            HoldChip(good.name, listOf(forget to { viewModel.forget(good) })) { viewModel.take(good) }
        }
    }
}

/** Says which goods were on the list already. */
@Composable
private fun MergedNotice(viewModel: EditViewModel) {
    val merged = viewModel.merged ?: return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.goods_merged, merged.goods.merged.joinToString(", ")),
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = clearColors.body,
        )
        TextButton(onClick = viewModel::undoMerged) { Text(stringResource(R.string.undo)) }
    }
}

@Composable
private fun DepartmentChoice(current: Department, onChoose: (Department) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(
        onClick = { open = true },
        modifier = Modifier.heightIn(min = 48.dp),
        contentPadding = PaddingValues(top = 8.dp, end = 12.dp, bottom = 8.dp),
        shape = MaterialTheme.shapes.extraSmall,
    ) {
        Text(
            text = stringResource(R.string.department_choice, stringResource(current.title)),
            modifier = Modifier.weight(1f, fill = false),
        )
        ListChevron(Modifier.padding(start = 4.dp))
    }
    if (!open) return
    ChoiceDialog(
        title = R.string.department,
        options = Department.entries,
        current = current,
        label = { stringResource(it.title) },
        onChoose = {
            open = false
            onChoose(it)
        },
        onCancel = { open = false },
    )
}
