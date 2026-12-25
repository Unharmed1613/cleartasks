package eu.cleartasks.app.ui.search

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleartasks.app.R
import eu.cleartasks.app.core.TagCount
import eu.cleartasks.app.core.cleanTag
import eu.cleartasks.app.core.tagKey
import eu.cleartasks.app.ui.lists.NameDialog
import eu.cleartasks.app.ui.theme.clearColors

/** Tags to tap. Held, one can be renamed or deleted. */
@Composable
internal fun OfferedTags(viewModel: SearchViewModel, tags: List<TagCount>, onChoose: (String) -> Unit) {
    var renaming by rememberSaveable { mutableStateOf<String?>(null) }
    var joining by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf<String?>(null) }
    FlowRow(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tags.forEach { (name) ->
            TagButton(name, onClick = { onChoose(name) }, onRename = { renaming = name }, onDelete = { deleting = name })
        }
    }

    // The counts of all tasks, not of those found.
    val known by viewModel.tags.collectAsStateWithLifecycle(emptyList())
    fun count(name: String) = known.firstOrNull { tagKey(it.name) == tagKey(name) }?.count ?: 0
    renaming?.let { from ->
        val into = joining
        if (into == null) {
            NameDialog(
                title = R.string.rename_tag,
                initial = from,
                valid = { cleanTag(it) != null },
                onConfirm = { typed ->
                    val to = cleanTag(typed) ?: return@NameDialog
                    joining = known.firstOrNull { tagKey(it.name) == tagKey(to) && tagKey(to) != tagKey(from) }?.name
                    if (joining == null) {
                        viewModel.renameTag(from, to)
                        renaming = null
                    }
                },
                onCancel = { renaming = null },
            )
        } else {
            val close = {
                renaming = null
                joining = null
            }
            TagQuestion(
                text = stringResource(R.string.merge_tags_text, "#$from", "#$into", count(from)),
                confirm = R.string.merge,
                onConfirm = {
                    viewModel.renameTag(from, into)
                    close()
                },
                onCancel = close,
            )
        }
    }
    deleting?.let { name ->
        TagQuestion(
            text = stringResource(R.string.delete_tag_text, "#$name", count(name)),
            confirm = R.string.delete,
            onConfirm = {
                viewModel.deleteTag(name)
                deleting = null
            },
            onCancel = { deleting = null },
        )
    }
}

@Composable
private fun TagButton(name: String, onClick: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    var menu by rememberSaveable { mutableStateOf(false) }
    val rename = stringResource(R.string.rename)
    val delete = stringResource(R.string.delete)
    Box {
        Surface(
            modifier = Modifier.padding(vertical = 4.dp),
            shape = MaterialTheme.shapes.small,
            color = clearColors.raised,
            border = BorderStroke(1.dp, clearColors.tint),
        ) {
            Text(
                text = "#$name",
                modifier = Modifier
                    .combinedClickable(role = Role.Button, onLongClick = { menu = true }, onClick = onClick)
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(rename) { onRename(); true },
                            CustomAccessibilityAction(delete) { onDelete(); true },
                        )
                    }
                    .heightIn(min = 40.dp)
                    .wrapContentHeight(Alignment.CenterVertically)
                    .padding(horizontal = 12.dp),
                style = MaterialTheme.typography.labelLarge,
                color = clearColors.heading,
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            listOf(rename to onRename, delete to onDelete).forEach { (label, act) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    onClick = {
                        menu = false
                        act()
                    },
                )
            }
        }
    }
}

@Composable
private fun TagQuestion(text: String, confirm: Int, onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        text = {
            Text(text, Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodyLarge)
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(confirm)) } },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}
