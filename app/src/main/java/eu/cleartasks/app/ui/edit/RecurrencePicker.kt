package eu.cleartasks.app.ui.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import eu.cleartasks.app.R
import eu.cleartasks.app.core.Frequency
import eu.cleartasks.app.core.Recurrence
import eu.cleartasks.app.core.RecurrenceEnd
import eu.cleartasks.app.ui.enumerated
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.WeekFields

private fun nameOf(frequency: Frequency?): Int = when (frequency) {
    null -> R.string.never
    Frequency.DAILY -> R.string.daily
    Frequency.WEEKLY -> R.string.weekly
    Frequency.MONTHLY -> R.string.monthly
    Frequency.YEARLY -> R.string.yearly
}

/** "Weekly", or "Every 2 weeks" for a wider interval. */
@Composable
private fun frequencyText(frequency: Frequency, interval: Int): String {
    if (interval == 1) return stringResource(nameOf(frequency))
    val every = when (frequency) {
        Frequency.DAILY -> R.plurals.every_days
        Frequency.WEEKLY -> R.plurals.every_weeks
        Frequency.MONTHLY -> R.plurals.every_months
        Frequency.YEARLY -> R.plurals.every_years
    }
    return pluralStringResource(every, interval, interval)
}

/** A rule in a few words, with the weekdays of a weekly one, what it counts from if not the due date, and the end. */
@Composable
fun recurrenceText(rule: Recurrence): String {
    val end = rule.end?.let { " · ${endText(it)}" }.orEmpty()
    val text = frequencyText(rule.frequency, rule.interval) +
        if (rule.fromDone) " · ${stringResource(R.string.repeat_after_done)}" else ""
    if (rule.frequency != Frequency.WEEKLY) return text + end
    val days = inWeekOrder().filter { it in rule.weekdays }
    val locale = LocalConfiguration.current.locales[0]
    return "$text: " + enumerated(days.map { it.getDisplayName(TextStyle.SHORT, locale) }, locale) + end
}

private fun bitOf(day: DayOfWeek): Int = 1 shl day.ordinal

/** The weekdays from the one the week starts with here. */
@Composable
private fun inWeekOrder(): List<DayOfWeek> {
    val first = WeekFields.of(LocalConfiguration.current.locales[0]).firstDayOfWeek
    return List(7) { first.plus(it.toLong()) }
}

/**
 * Asks how a task due on [due] repeats. Its weekday is preselected for a weekly rule; at least one
 * day stays chosen.
 */
@Composable
fun RecurrenceDialog(
    current: Recurrence?,
    due: LocalDate,
    onConfirm: (
        frequency: Frequency?, interval: Int, weekdays: Set<DayOfWeek>, end: RecurrenceEnd?, fromDone: Boolean,
    ) -> Unit,
    onCancel: () -> Unit,
) {
    var frequencyName by rememberSaveable { mutableStateOf(current?.frequency?.name) }
    val frequency = Frequency.entries.firstOrNull { it.name == frequencyName }
    var interval by rememberSaveable { mutableStateOf((current?.interval ?: 1).toString()) }
    // One bit per chosen weekday: a number survives a rotation without further ado.
    var days by rememberSaveable {
        mutableIntStateOf(current?.weekdays.orEmpty().ifEmpty { setOf(due.dayOfWeek) }.sumOf(::bitOf))
    }
    val count = interval.toIntOrNull()?.takeIf { it in 1..99 }
    var fromDone by rememberSaveable { mutableStateOf(current?.fromDone == true) }
    val end = rememberEndChoice(current?.end, due)

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.repeat)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Column(Modifier.selectableGroup()) {
                    (listOf(null) + Frequency.entries).forEach { option ->
                        RadioRow(stringResource(nameOf(option)), option == frequency) { frequencyName = option?.name }
                    }
                }
                val chosen = frequency ?: return@Column
                if (chosen == Frequency.WEEKLY) {
                    val locale = LocalConfiguration.current.locales[0]
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        inWeekOrder().forEach { day ->
                            val name = day.getDisplayName(TextStyle.FULL, locale)
                            FilterChip(
                                selected = days and bitOf(day) != 0,
                                onClick = {
                                    val next = days xor bitOf(day)
                                    if (next != 0) days = next
                                },
                                label = { Text(day.getDisplayName(TextStyle.SHORT, locale)) },
                                modifier = Modifier.semantics { contentDescription = name },
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = interval,
                    onValueChange = { typed -> interval = typed.filter(Char::isDigit).take(2) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.interval)) },
                    // What the number stands for, or what may be typed.
                    supportingText = {
                        Text(if (count != null) frequencyText(chosen, count) else stringResource(R.string.interval_range))
                    },
                    isError = count == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                // Weekdays are fixed, whenever the task is done.
                if (chosen != Frequency.WEEKLY) CountsFrom(fromDone) { fromDone = it }
                RecurrenceEndFields(end, due)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val weekdays = DayOfWeek.entries.filter { days and bitOf(it) != 0 }.toSet()
                    onConfirm(frequency, count ?: 1, weekdays, end.value, fromDone)
                },
                enabled = frequency == null || count != null && end.valid,
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun CountsFrom(done: Boolean, onChoose: (done: Boolean) -> Unit) {
    Text(
        text = stringResource(R.string.repeat_from),
        modifier = Modifier.padding(top = 16.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
    )
    Column(Modifier.selectableGroup()) {
        RadioRow(stringResource(R.string.repeat_from_due), !done) { onChoose(false) }
        RadioRow(stringResource(R.string.repeat_from_done), done) { onChoose(true) }
    }
}

@Composable
internal fun RadioRow(text: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}
