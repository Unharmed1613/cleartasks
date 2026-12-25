package eu.cleartasks.app.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.ui.theme.clearColors

/** Whether [count] pasted lines are to be so many tasks or one. */
@Composable
internal fun LinesChoice(count: Int, asOne: Boolean, onChoose: (asOne: Boolean) -> Unit) {
    Column(Modifier.selectableGroup()) {
        Text(
            text = stringResource(R.string.lines_pasted, count),
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyMedium,
            color = clearColors.body,
        )
        val choices = listOf(
            false to pluralStringResource(R.plurals.import_new, count, count),
            true to stringResource(R.string.one_task),
        )
        choices.forEach { (one, label) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = asOne == one, role = Role.RadioButton) { onChoose(one) }
                    .heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RadioButton(selected = asOne == one, onClick = null)
                Text(label, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** The tasks that the lines will be, with what was recognized in them. */
@Composable
internal fun LinesPreview(drafts: List<EditDraft>, write: (Due) -> String) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        drafts.forEach { draft ->
            Column(Modifier.fillMaxWidth().padding(start = 12.dp).semantics(mergeDescendants = true) {}) {
                Text(draft.title, style = MaterialTheme.typography.bodyLarge, color = clearColors.heading)
                val known = listOfNotNull(
                    draft.date?.let { write(Due(it, draft.time)) },
                    draft.recurrence?.let { recurrenceText(it) },
                    draft.tags.takeIf { it.isNotEmpty() }?.joinToString(" ") { "#$it" },
                )
                if (known.isNotEmpty()) {
                    Text(
                        text = known.joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = clearColors.body,
                    )
                }
            }
        }
    }
}
