package eu.cleartasks.app.ui.edit

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import eu.cleartasks.app.R
import eu.cleartasks.app.core.RecurrenceEnd
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private const val DEFAULT_COUNT = 10

private enum class EndKind(val text: Int) {
    NEVER(R.string.ends_never), DATE(R.string.ends_on_date), COUNT(R.string.ends_after_count)
}

/** What is chosen in the dialog; texts only, which survive a rotation without further ado. */
internal class EndChoice(kind: MutableState<String>, date: MutableState<String>, count: MutableState<String>) {
    var kind by kind
    var date by date
    var count by count

    private val number get() = count.toIntOrNull()?.takeIf { it in 1..RecurrenceEnd.MAX_COUNT }

    val valid get() = kind != EndKind.COUNT.name || number != null

    val value: RecurrenceEnd?
        get() = when (kind) {
            EndKind.DATE.name -> RecurrenceEnd.OnDate(LocalDate.parse(date))
            EndKind.COUNT.name -> number?.let { RecurrenceEnd.AfterCount(it) }
            else -> null
        }
}

/** [due] is the date the end starts with, and the first one that can be chosen. */
@Composable
internal fun rememberEndChoice(current: RecurrenceEnd?, due: LocalDate): EndChoice {
    val kind = rememberSaveable {
        mutableStateOf(
            when (current) {
                null -> EndKind.NEVER
                is RecurrenceEnd.OnDate -> EndKind.DATE
                is RecurrenceEnd.AfterCount -> EndKind.COUNT
            }.name,
        )
    }
    val date = rememberSaveable { mutableStateOf(((current as? RecurrenceEnd.OnDate)?.date ?: due).toString()) }
    val count = rememberSaveable {
        mutableStateOf(((current as? RecurrenceEnd.AfterCount)?.count ?: DEFAULT_COUNT).toString())
    }
    return EndChoice(kind, date, count)
}

@Composable
private fun dateText(date: LocalDate): String =
    DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG)
        .withLocale(LocalConfiguration.current.locales[0]).format(date)

@Composable
internal fun endText(end: RecurrenceEnd): String = when (end) {
    is RecurrenceEnd.OnDate -> stringResource(R.string.until_date, dateText(end.date))
    is RecurrenceEnd.AfterCount -> pluralStringResource(R.plurals.times_left, end.count, end.count)
}

@Composable
internal fun RecurrenceEndFields(choice: EndChoice, due: LocalDate) {
    var picking by rememberSaveable { mutableStateOf(false) }
    Text(
        text = stringResource(R.string.ends),
        modifier = Modifier.padding(top = 16.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
    )
    Column(Modifier.selectableGroup()) {
        EndKind.entries.forEach { kind ->
            RadioRow(stringResource(kind.text), selected = choice.kind == kind.name) { choice.kind = kind.name }
        }
    }
    when (choice.kind) {
        EndKind.DATE.name ->
            TextButton(onClick = { picking = true }) { Text(dateText(LocalDate.parse(choice.date))) }
        EndKind.COUNT.name -> OutlinedTextField(
            value = choice.count,
            onValueChange = { typed -> choice.count = typed.filter(Char::isDigit).take(3) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.ends_count)) },
            supportingText = { Text(stringResource(R.string.ends_count_range)) },
            isError = !choice.valid,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        )
    }
    if (picking) EndDateDialog(choice, due) { picking = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EndDateDialog(choice: EndChoice, due: LocalDate, onClose: () -> Unit) {
    val first = due.toPickerMillis()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = LocalDate.parse(choice.date).toPickerMillis(),
        initialDisplayMode = if (isLowWindow()) DisplayMode.Input else DisplayMode.Picker,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis >= first
            override fun isSelectableYear(year: Int) = year >= due.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { choice.date = pickerDate(it).toString() }
                    onClose()
                },
            ) { Text(stringResource(R.string.ok)) }
        },
        dismissButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    ) {
        DatePicker(state, Modifier.verticalScroll(rememberScrollState()))
    }
}
