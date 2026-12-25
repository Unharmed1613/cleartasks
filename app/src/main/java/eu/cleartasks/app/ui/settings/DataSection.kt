package eu.cleartasks.app.ui.settings

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import eu.cleartasks.app.R
import eu.cleartasks.app.core.ics.ImportPlan
import eu.cleartasks.app.core.ics.Loss

/** Everything as a file, and back from one. */
@Composable
internal fun DataSection(viewModel: DataViewModel, snackbar: SnackbarHostState) {
    val export = rememberLauncherForActivityResult(CreateDocument("text/calendar")) { it?.let(viewModel::export) }
    val import = rememberLauncherForActivityResult(OpenDocument()) { it?.let(viewModel::read) }

    SectionHeading(R.string.data)
    SettingRow(
        title = stringResource(R.string.export_data),
        hint = stringResource(R.string.export_hint),
        enabled = !viewModel.busy,
        onClick = {
            try {
                export.launch("cleartasks-${viewModel.today()}.ics")
            } catch (_: ActivityNotFoundException) {
                viewModel.noPicker(exporting = true)
            }
        },
    )
    SettingRow(
        title = stringResource(R.string.import_data),
        hint = stringResource(R.string.import_hint),
        enabled = !viewModel.busy,
        onClick = {
            try {
                // Of any type: file managers do not agree on what an .ics file is.
                import.launch(arrayOf("*/*"))
            } catch (_: ActivityNotFoundException) {
                viewModel.noPicker(exporting = false)
            }
        },
    )

    viewModel.preview?.let { ImportDialog(it, viewModel::confirmImport, viewModel::cancelImport) }

    val message = viewModel.message ?: return
    val text = message.text()
    LaunchedEffect(message) {
        snackbar.showSnackbar(text)
        viewModel.messageShown()
    }
}

/** Says what the import would do; there is no way back after it. */
@Composable
private fun ImportDialog(plan: ImportPlan, onConfirm: () -> Unit, onCancel: () -> Unit) {
    val nothing = plan.changesNothing
    val title = when {
        !nothing -> R.string.import_title
        plan.unchanged == 0 && plan.losses.isNotEmpty() -> R.string.import_nothing
        else -> R.string.import_nothing_new
    }
    val changes = listOf(
        plan.inserts.size to @Composable { count: Int -> countText(R.plurals.import_new, count) },
        plan.updatedTasks to @Composable { count: Int -> countText(R.plurals.import_updated, count) },
        plan.unchanged to @Composable { count: Int -> countText(R.plurals.import_unchanged, count) },
        plan.subtasks to @Composable { count: Int -> stringResource(R.string.import_subtasks, count) },
        plan.newLists.size to @Composable { count: Int -> countText(R.plurals.import_new_lists, count) },
        plan.goods.size to @Composable { count: Int -> stringResource(R.string.import_goods, count) },
        plan.cleanedUp to @Composable { count: Int -> countText(R.plurals.import_cleaned_up, count) },
    ).filter { (count) -> !nothing && count > 0 }
    val losses = Loss.entries.mapNotNull { loss -> plan.losses[loss]?.let { loss to it } }

    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(title)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), Arrangement.spacedBy(4.dp)) {
                changes.forEach { (count, text) -> Line(text(count)) }
                losses.forEachIndexed { index, (loss, count) ->
                    Line(loss.text(count), Modifier.padding(top = if (index == 0 && !nothing) 12.dp else 0.dp))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = if (nothing) onCancel else onConfirm) {
                Text(stringResource(if (nothing) R.string.ok else R.string.import_now))
            }
        },
        dismissButton = if (nothing) null else {
            { TextButton(onClick = onCancel) { Text(stringResource(R.string.cancel)) } }
        },
    )
}

@Composable
private fun Line(text: String, modifier: Modifier = Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.bodyLarge)
}

@Composable
private fun countText(id: Int, count: Int): String = pluralStringResource(id, count, count)

@Composable
private fun Loss.text(count: Int): String = when (this) {
    Loss.RECURRENCE -> countText(R.plurals.lost_recurrences, count)
    Loss.UNTITLED -> countText(R.plurals.lost_untitled, count)
    Loss.UNREADABLE -> countText(R.plurals.lost_unreadable, count)
    Loss.EXCEPTION -> countText(R.plurals.lost_exceptions, count)
    Loss.SUBTASK -> countText(R.plurals.lost_subtasks, count)
    Loss.SUBTASK_DETAILS -> stringResource(R.string.lost_subtask_details, count)
    Loss.GOODS_DETAILS -> stringResource(R.string.lost_goods_details, count)
    Loss.TAGS -> countText(R.plurals.lost_tags, count)
    Loss.ALARM_TIME -> countText(R.plurals.lost_alarm_times, count)
    Loss.NOTE_CUT -> countText(R.plurals.lost_note_ends, count)
    Loss.TIME_ZONE -> countText(R.plurals.lost_time_zones, count)
    Loss.EVENT -> countText(R.plurals.lost_events, count)
}

@Composable
private fun DataMessage.text(): String = when (this) {
    is DataMessage.Exported -> pluralStringResource(R.plurals.exported, count, count)
    DataMessage.ExportFailed -> stringResource(R.string.export_failed)
    DataMessage.Imported -> stringResource(R.string.imported)
    DataMessage.ImportFailed -> stringResource(R.string.import_failed)
    DataMessage.NotACalendar -> stringResource(R.string.not_a_calendar)
    DataMessage.Incomplete -> stringResource(R.string.incomplete_file)
    DataMessage.NoTasks -> stringResource(R.string.no_tasks_in_file)
    DataMessage.TooLarge -> stringResource(R.string.file_too_large)
    DataMessage.ReadFailed -> stringResource(R.string.read_failed)
}
