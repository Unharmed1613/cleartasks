package eu.cleartasks.app.ui.edit

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import eu.cleartasks.app.R
import eu.cleartasks.app.core.MAX_SUBTASKS
import eu.cleartasks.app.core.SubtaskDraft
import eu.cleartasks.app.ui.ReorderColumn
import eu.cleartasks.app.ui.theme.clearColors

/** The subtasks in the sheet, which scrolls by [scroll]. */
@Composable
internal fun SubtaskFields(viewModel: EditViewModel, subtasks: List<SubtaskDraft>, scroll: ScrollState) {
    // The field that the cursor goes to next.
    var next by remember { mutableStateOf<String?>(null) }
    ReorderColumn(subtasks, SubtaskDraft::uid, viewModel::moveSubtask, scroll = scroll) { subtask, lifted, grip, moves ->
        SubtaskField(
            subtask = subtask,
            lifted = lifted,
            grip = grip,
            moves = moves,
            focused = next == subtask.uid,
            onFocused = { next = null },
            onType = { text ->
                val at = viewModel.typeSubtask(subtask.uid, text)
                if (at != null && at != subtask.uid) next = at
                at != null
            },
            onEnter = { viewModel.addSubtask(after = subtask.uid)?.let { next = it } },
            onDelete = { viewModel.deleteSubtask(subtask.uid) },
        )
    }
    if (viewModel.tooManySubtasks) {
        Text(
            text = stringResource(R.string.subtasks_full, MAX_SUBTASKS),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = clearColors.error,
        )
    }
    if (subtasks.size < MAX_SUBTASKS) {
        TextButton(onClick = { next = viewModel.addSubtask() }) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null, Modifier.size(18.dp))
            Text(stringResource(R.string.add_subtask), Modifier.padding(start = 8.dp))
        }
    }
}

@Composable
private fun SubtaskField(
    subtask: SubtaskDraft,
    lifted: Boolean,
    grip: Modifier,
    moves: List<CustomAccessibilityAction>,
    focused: Boolean,
    onFocused: () -> Unit,
    /** False if the text was not taken. */
    onType: (String) -> Boolean,
    onEnter: () -> Unit,
    onDelete: () -> Unit,
) {
    val title = subtask.title
    var field by remember { mutableStateOf(TextFieldValue(title, TextRange(title.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(focused) {
        if (focused) {
            focus.requestFocus()
            onFocused()
        }
    }
    val done = stringResource(R.string.checked_off).takeIf { subtask.done }
    Surface(
        color = if (lifted) clearColors.raised else Color.Transparent,
        shadowElevation = if (lifted) 6.dp else 0.dp,
        shape = MaterialTheme.shapes.small,
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(grip.size(48.dp), contentAlignment = Alignment.Center) {
                // A screen reader moves the row by the actions of the field.
                Icon(painterResource(R.drawable.ic_drag), contentDescription = null, tint = clearColors.body)
            }
            TextField(
                value = field.copy(text = title),
                onValueChange = { typed -> if (typed.text == title || onType(typed.text)) field = typed },
                modifier = Modifier.weight(1f).focusRequester(focus).onPreviewKeyEvent { key ->
                    // Of a real keyboard: a line break would only end the line.
                    (key.key == Key.Enter || key.key == Key.NumPadEnter).also { if (it && key.type == KeyEventType.KeyDown) onEnter() }
                }.semantics {
                    customActions = moves
                    if (done != null) stateDescription = done
                },
                textStyle = MaterialTheme.typography.bodyLarge.copy(
                    textDecoration = if (subtask.done) TextDecoration.LineThrough else null,
                ),
                placeholder = { Text(stringResource(R.string.subtask)) },
                // Wraps, so that a long one can be read.
                maxLines = 5,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Next,
                ),
                // Of its own, so that the keyboard stays for the next one.
                keyboardActions = KeyboardActions(onNext = { onEnter() }),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )
            IconButton(onClick = onDelete) {
                Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.delete_subtask, title),
                    tint = clearColors.body,
                )
            }
        }
    }
}
