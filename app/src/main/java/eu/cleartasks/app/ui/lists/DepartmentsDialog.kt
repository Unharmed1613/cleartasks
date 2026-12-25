package eu.cleartasks.app.ui.lists

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.cleartasks.app.R
import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.ui.ReorderColumn
import eu.cleartasks.app.ui.theme.clearColors
import eu.cleartasks.app.ui.title

/** The departments of a shopping list, to be moved up and down. Each move is kept at once. */
@Composable
fun DepartmentsDialog(order: List<Department>, onOrder: (List<Department>) -> Unit, onClose: () -> Unit) {
    val scroll = rememberScrollState()
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.order_departments)) },
        text = {
            ReorderColumn(
                items = order,
                key = { it.name },
                onMove = { from, to -> onOrder(order.toMutableList().apply { add(to, removeAt(from)) }) },
                modifier = Modifier.verticalScroll(scroll),
                scroll = scroll,
            ) { department, lifted, grip, moves ->
                Surface(
                    color = if (lifted) clearColors.raised else Color.Transparent,
                    shadowElevation = if (lifted) 6.dp else 0.dp,
                    shape = MaterialTheme.shapes.small,
                ) {
                    Row(
                        modifier = grip
                            .fillMaxWidth()
                            .semantics(mergeDescendants = true) { customActions = moves }
                            .heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_drag), contentDescription = null, tint = clearColors.body)
                        Text(
                            text = stringResource(department.title),
                            modifier = Modifier.padding(start = 12.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.ok)) } },
    )
}
