package eu.cleartasks.app.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.clickable
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.SubtaskCount
import eu.cleartasks.app.ui.chevronRotation
import eu.cleartasks.app.ui.theme.clearColors

/** How far the count reaches over the line it stands in, above and below: into the space of the row. */
private val OVERLAP = 12.dp

/** How many subtasks are done; a tap unfolds or folds them. */
@Composable
internal fun CountButton(count: SubtaskCount, unfolded: Boolean, onUnfold: () -> Unit, modifier: Modifier = Modifier) {
    val spoken = stringResource(R.string.subtasks_done, count.done, count.all)
    val state = stringResource(if (unfolded) R.string.unfolded else R.string.folded)
    Row(
        modifier = modifier
            // A finger needs more height than the line has.
            .layout { measurable, constraints ->
                val button = measurable.measure(constraints)
                val overlap = OVERLAP.roundToPx()
                layout(button.width, button.height - 2 * overlap) { button.place(0, -overlap) }
            }
            .clickable(role = Role.Button, onClick = onUnfold)
            .clearAndSetSemantics {
                contentDescription = spoken
                stateDescription = state
                role = Role.Button
                onClick { onUnfold(); true }
            }
            .heightIn(min = 48.dp)
            .widthIn(min = 48.dp)
            .padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${count.done}/${count.all}", style = MaterialTheme.typography.bodyMedium, color = clearColors.body)
        Icon(
            painter = painterResource(R.drawable.ic_chevron),
            contentDescription = null,
            modifier = Modifier.rotate(chevronRotation(unfolded, LocalLayoutDirection.current)),
            tint = clearColors.body,
        )
    }
}

/** The subtasks below their task. Those of a [locked] task can be seen but not checked off. */
@Composable
internal fun SubtaskRows(subtasks: List<Subtask>, locked: Boolean, onToggle: (Subtask) -> Unit) {
    Column(Modifier.padding(start = 48.dp, bottom = 8.dp)) {
        subtasks.forEach { subtask ->
            val done = subtask.completedAt != null
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .toggleable(value = done, enabled = !locked, role = Role.Checkbox) { onToggle(subtask) }
                    .heightIn(min = 48.dp)
                    .padding(start = 12.dp, end = 16.dp, top = 6.dp, bottom = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircleMark(done, 20.dp)
                Text(
                    text = subtask.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (done) clearColors.body else clearColors.heading,
                    textDecoration = if (done) TextDecoration.LineThrough else null,
                )
            }
        }
    }
}
