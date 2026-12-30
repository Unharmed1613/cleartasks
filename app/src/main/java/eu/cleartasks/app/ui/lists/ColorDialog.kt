package eu.cleartasks.app.ui.lists

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import eu.cleartasks.app.R
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.ui.ColorDot
import eu.cleartasks.app.ui.theme.clearColors

/** No color and all there are, with [current] marked; choosing one closes the dialog. */
@Composable
fun ColorDialog(current: ListColor?, onChoose: (ListColor?) -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.list_color)) },
        text = {
            Column(Modifier.selectableGroup().verticalScroll(rememberScrollState())) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected = current == null, role = Role.RadioButton) { onChoose(null) }
                        .heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = current == null, onClick = null)
                    Text(stringResource(R.string.color_none), style = MaterialTheme.typography.bodyLarge)
                }
                FlowRow {
                    ListColor.entries.forEach { ColorChoice(it, selected = it == current) { onChoose(it) } }
                }
            }
        },
        confirmButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A circle to tap, in a ring if it is the chosen one. Only a screen reader says its name. */
@Composable
private fun ColorChoice(color: ListColor, selected: Boolean, onClick: () -> Unit) {
    val name = stringResource(color.label)
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(44.dp).border(2.dp, clearColors.heading, CircleShape))
        ColorDot(color, size = 34.dp)
    }
}

private val ListColor.label: Int
    get() = when (this) {
        ListColor.RASPBERRY -> R.string.color_raspberry
        ListColor.PINK -> R.string.color_pink
        ListColor.RED -> R.string.color_red
        ListColor.SALMON -> R.string.color_salmon
        ListColor.TANGERINE -> R.string.color_tangerine
        ListColor.ORANGE -> R.string.color_orange
        ListColor.MANGO -> R.string.color_mango
        ListColor.YELLOW -> R.string.color_yellow
        ListColor.CITRON -> R.string.color_citron
        ListColor.LIME -> R.string.color_lime
        ListColor.PISTACHIO -> R.string.color_pistachio
        ListColor.MINT -> R.string.color_mint
        ListColor.GREEN -> R.string.color_green
        ListColor.TEAL -> R.string.color_teal
        ListColor.BLUE -> R.string.color_blue
        ListColor.COBALT -> R.string.color_cobalt
        ListColor.INDIGO -> R.string.color_indigo
        ListColor.LAVENDER -> R.string.color_lavender
        ListColor.LILAC -> R.string.color_lilac
        ListColor.AMETHYST -> R.string.color_amethyst
        ListColor.PURPLE -> R.string.color_purple
        ListColor.BROWN -> R.string.color_brown
        ListColor.TAUPE -> R.string.color_taupe
        ListColor.GRAY -> R.string.color_gray
    }
