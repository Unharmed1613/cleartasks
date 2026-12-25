package eu.cleartasks.app.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleartasks.app.R
import eu.cleartasks.app.core.MAX_TAGS
import eu.cleartasks.app.core.cleanTag
import eu.cleartasks.app.core.tagBeingTyped
import eu.cleartasks.app.core.tagKey

private const val MAX_OFFERED = 5

/** The tags the task will have; a tap takes one away. */
@Composable
internal fun TagChips(tags: List<String>, onRemove: (String) -> Unit) {
    if (tags.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tags.forEach { tag ->
            InputChip(
                selected = false,
                onClick = { onRemove(tag) },
                label = { Text("#$tag") },
                trailingIcon = {
                    Icon(painterResource(R.drawable.ic_close), stringResource(R.string.remove_tag), Modifier.size(18.dp))
                },
            )
        }
    }
}

/**
 * The known tags that the one being typed at the [cursor] of [title] may become. [onPick] gets the
 * title and the cursor with the tag written out.
 */
@Composable
internal fun OfferedTags(viewModel: EditViewModel, title: String, cursor: Int, onPick: (String, Int) -> Unit) {
    val typed = tagBeingTyped(title, cursor) ?: return
    val known by viewModel.tags.collectAsStateWithLifecycle(emptyList())
    val start = tagKey(title.substring(typed).drop(1))
    val chosen = viewModel.result?.tags.orEmpty().map(::tagKey) - start
    if (chosen.size >= MAX_TAGS) return
    val offered = known.map { it.name }
        .filter { name -> tagKey(name).let { it.startsWith(start) && it != start && it !in chosen } }
        .take(MAX_OFFERED)
    if (offered.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        offered.forEach { name ->
            SuggestionChip(
                onClick = {
                    val rest = title.substring(cursor)
                    val before = title.substring(0, typed.first) + "#$name "
                    onPick(before + rest.trimStart(), before.length)
                },
                label = { Text("#$name") },
            )
        }
    }
}

/** All tags to choose from, and a field for a new one. */
@Composable
internal fun TagDialog(viewModel: EditViewModel, onClose: () -> Unit) {
    val known by viewModel.tags.collectAsStateWithLifecycle(emptyList())
    val chosen = viewModel.result?.tags.orEmpty()
    val keys = chosen.map(::tagKey)
    // Those that no task has yet stand behind the others.
    val all = (known.map { it.name } + chosen).distinctBy(::tagKey)
    val full = chosen.size >= MAX_TAGS
    var name by rememberSaveable { mutableStateOf("") }
    val new = cleanTag(name)
    fun addNew() {
        if (new == null || full) return
        viewModel.addTag(new)
        name = ""
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.tags)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                all.forEach { tag ->
                    val on = tagKey(tag) in keys
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .toggleable(value = on, enabled = on || !full, role = Role.Checkbox) {
                                if (on) viewModel.removeTag(tag) else viewModel.addTag(tag)
                            }
                            .heightIn(min = 48.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = on, onCheckedChange = null, enabled = on || !full)
                        Text("#$tag", style = MaterialTheme.typography.bodyLarge)
                    }
                }
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !full,
                    label = { Text(stringResource(R.string.new_tag)) },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = ::addNew, enabled = new != null && !full) {
                            Icon(painterResource(R.drawable.ic_add), stringResource(R.string.new_tag))
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { addNew() }),
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    // What has been typed but not added is meant to count.
                    addNew()
                    onClose()
                },
            ) { Text(stringResource(R.string.ok)) }
        },
    )
}
