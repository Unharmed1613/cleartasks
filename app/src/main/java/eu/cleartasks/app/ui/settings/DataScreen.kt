package eu.cleartasks.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleartasks.app.R
import eu.cleartasks.app.core.CleanUp
import eu.cleartasks.app.ui.ChoiceDialog

/** What happens to the tasks as a whole: out to a file, in from one, backed up, and the done ones deleted. */
@Composable
fun DataScreen(data: DataViewModel, backup: BackupViewModel, settings: SettingsViewModel, onBack: () -> Unit) {
    val snackbar = remember { SnackbarHostState() }
    Subscreen(R.string.data, onBack, snackbar) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            DataSection(data, snackbar)
            BackupSection(backup, snackbar, enabled = !data.busy, onRead = data::readBackup)
            SwitchRow(
                title = stringResource(R.string.google_backup),
                hint = stringResource(
                    if (backup.googleAvailable) R.string.google_backup_hint else R.string.google_backup_too_old,
                ),
                on = backup.googleOn,
                enabled = backup.googleAvailable,
                onChange = backup::switchGoogle,
            )
            CleanUpSetting(settings)
        }
    }
}

/** After how long done tasks go by themselves. What would go at once is asked about first. */
@Composable
private fun CleanUpSetting(viewModel: SettingsViewModel) {
    val current by viewModel.cleanUp.collectAsStateWithLifecycle(null)
    var choosing by rememberSaveable { mutableStateOf(false) }
    val label = @Composable { choice: CleanUp ->
        choice.days?.let { pluralStringResource(R.plurals.clean_up_after, it, it) }
            ?: stringResource(R.string.clean_up_off)
    }
    SettingRow(
        title = stringResource(R.string.clean_up),
        value = current?.let { label(it) },
        onClick = { choosing = true },
    )

    val chosen = current
    if (choosing && chosen != null) {
        ChoiceDialog(
            title = R.string.clean_up,
            options = CleanUp.entries,
            current = chosen,
            label = label,
            onChoose = {
                choosing = false
                viewModel.chooseCleanUp(it)
            },
            onCancel = { choosing = false },
        )
    }
    viewModel.cleanUpQuestion?.let { (_, count) ->
        AlertDialog(
            onDismissRequest = viewModel::cancelCleanUp,
            title = { Text(stringResource(R.string.clean_up_title)) },
            text = { Text(pluralStringResource(R.plurals.clean_up_text, count, count)) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmCleanUp) { Text(stringResource(R.string.delete)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::cancelCleanUp) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
