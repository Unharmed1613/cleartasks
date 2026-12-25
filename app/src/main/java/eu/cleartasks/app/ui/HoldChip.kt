package eu.cleartasks.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.cleartasks.app.ui.theme.clearColors

/** A chip that offers [actions] in a menu when held, and to a screen reader right away. */
@Composable
internal fun HoldChip(text: String, actions: List<Pair<String, () -> Unit>>, onClick: () -> Unit) {
    var menu by remember { mutableStateOf(false) }
    Box {
        Surface(
            modifier = Modifier.padding(vertical = 4.dp),
            shape = MaterialTheme.shapes.small,
            color = clearColors.raised,
            border = BorderStroke(1.dp, clearColors.tint),
        ) {
            Text(
                text = text,
                modifier = Modifier
                    .combinedClickable(role = Role.Button, onLongClick = { menu = true }, onClick = onClick)
                    .semantics {
                        customActions = actions.map { (label, act) -> CustomAccessibilityAction(label) { act(); true } }
                    }
                    .heightIn(min = 40.dp)
                    .wrapContentHeight(Alignment.CenterVertically)
                    .padding(horizontal = 12.dp),
                style = MaterialTheme.typography.labelLarge,
                color = clearColors.heading,
            )
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            actions.forEach { (label, act) ->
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
