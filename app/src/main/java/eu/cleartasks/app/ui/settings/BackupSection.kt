package eu.cleartasks.app.ui.settings

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Intent
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleartasks.app.R
import eu.cleartasks.app.backup.BackupLink
import eu.cleartasks.app.backup.BackupMessage
import eu.cleartasks.app.backup.BackupProblem
import eu.cleartasks.app.backup.SavedBackup
import eu.cleartasks.app.reminders.SystemPermissions
import eu.cleartasks.app.ui.theme.clearColors
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Backups in the user's Koofr. [onRead] gets one that is to be restored. */
@Composable
internal fun BackupSection(
    viewModel: BackupViewModel,
    snackbar: SnackbarHostState,
    enabled: Boolean,
    onRead: (ByteArray) -> Unit,
) {
    val current by viewModel.link.collectAsStateWithLifecycle()
    val link = current
    val ready = enabled && !viewModel.busy
    var switching by rememberSaveable { mutableStateOf(false) }

    SettingRow(
        title = stringResource(R.string.backup_automatic),
        value = if (link == null) stringResource(R.string.backup_off) else "Koofr",
        hint = if (link == null) stringResource(R.string.backup_hint) else statusOf(link),
        enabled = ready,
        onClick = { switching = true },
    )
    if (link?.problem == BackupProblem.SIGN_IN_AGAIN) {
        SettingRow(stringResource(R.string.backup_sign_in_again), viewModel::connect, enabled = ready)
    } else if (link != null) {
        SettingRow(stringResource(R.string.backup_now), viewModel::saveNow, enabled = ready)
        SettingRow(
            title = stringResource(R.string.backup_restore),
            hint = stringResource(R.string.backup_restore_hint),
            enabled = ready,
            onClick = viewModel::choose,
        )
    }

    val choice = viewModel.choice
    when {
        choice != null -> ChoiceOfBackup(choice, onChoose = { viewModel.read(it, onRead) }, viewModel::closeChoice)
        switching -> Question(
            title = if (link == null) R.string.backup_connect_title else R.string.backup_disconnect_title,
            text = if (link == null) R.string.backup_connect_text else R.string.backup_disconnect_text,
            yes = if (link == null) R.string.backup_connect else R.string.backup_disconnect,
            no = R.string.cancel,
            onYes = {
                switching = false
                if (link == null) viewModel.connect() else viewModel.disconnect()
            },
            onNo = { switching = false },
        )
        // Only an answer closes it: until then nothing is backed up.
        link != null && link.found && ready && link.problem != BackupProblem.SIGN_IN_AGAIN -> Question(
            title = R.string.backup_found_title,
            text = R.string.backup_found_text,
            yes = R.string.backup_found_choose,
            no = R.string.backup_found_not_now,
            onYes = viewModel::choose,
            onNo = viewModel::restoreNothing,
            mustAnswer = true,
        )
    }
    OpenPage(viewModel)
    ShowMessage(viewModel, snackbar)
}

@Composable
private fun statusOf(link: BackupLink): String {
    val context = LocalContext.current
    val saved = link.savedAt?.let {
        val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH
        stringResource(R.string.backup_saved_at, DateUtils.formatDateTime(context, it, flags))
    } ?: stringResource(R.string.backup_never)
    val problem = when (link.problem) {
        BackupProblem.NO_ANSWER -> R.string.backup_failed
        BackupProblem.SIGN_IN_AGAIN -> R.string.backup_signed_out
        BackupProblem.STORAGE_FULL -> R.string.backup_full
        BackupProblem.TOO_LARGE -> R.string.backup_too_large
        null -> return saved
    }
    return "$saved\n${stringResource(problem)}"
}

@Composable
private fun Question(
    title: Int,
    text: Int,
    yes: Int,
    no: Int,
    onYes: () -> Unit,
    onNo: () -> Unit,
    mustAnswer: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = { if (!mustAnswer) onNo() },
        properties = DialogProperties(dismissOnBackPress = !mustAnswer, dismissOnClickOutside = !mustAnswer),
        title = { Text(stringResource(title)) },
        text = {
            Text(
                text = stringResource(text),
                modifier = Modifier.verticalScroll(rememberScrollState()),
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        confirmButton = { TextButton(onClick = onYes) { Text(stringResource(yes)) } },
        dismissButton = { TextButton(onClick = onNo) { Text(stringResource(no)) } },
    )
}

@Composable
private fun ChoiceOfBackup(backups: List<SavedBackup>, onChoose: (SavedBackup) -> Unit, onClose: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(R.string.backup_choose)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                backups.forEach { backup ->
                    BackupButton(
                        day = format.format(backup.day),
                        origin = stringResource(if (backup.own) R.string.backup_this_device else R.string.backup_other_device),
                        onClick = { onChoose(backup) },
                    )
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A filled surface and an arrow, so that it looks like something to tap. */
@Composable
private fun BackupButton(day: String, origin: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
        shape = MaterialTheme.shapes.medium,
        color = clearColors.soft,
    ) {
        Row(
            modifier = Modifier.heightIn(min = 64.dp).padding(start = 16.dp, top = 10.dp, end = 12.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(day, style = MaterialTheme.typography.titleMedium, color = clearColors.heading)
                Text(origin, style = MaterialTheme.typography.bodyMedium, color = clearColors.body)
            }
            Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = clearColors.mark)
        }
    }
}

@Composable
private fun OpenPage(viewModel: BackupViewModel) {
    val context = LocalContext.current
    val page = viewModel.page ?: return
    LaunchedEffect(page) {
        val opened = try {
            context.startActivity(Intent(Intent.ACTION_VIEW, page.toUri()))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
        viewModel.pageOpened(opened)
    }
}

@Composable
private fun ShowMessage(viewModel: BackupViewModel, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    // Whatever the answer: without the permission a notice about failed backups stays on the data page.
    val ask = rememberLauncherForActivityResult(RequestPermission()) {}
    val current by viewModel.message.collectAsStateWithLifecycle()
    val message = current ?: return
    val text = stringResource(
        when (message) {
            BackupMessage.CONNECTED -> R.string.backup_connected
            BackupMessage.NOT_CONNECTED -> R.string.backup_not_connected
            BackupMessage.NOTHING_TO_SAVE -> R.string.backup_nothing
            BackupMessage.SAVED -> R.string.backup_done
            BackupMessage.NOT_SAVED -> R.string.backup_not_done
            BackupMessage.NO_BACKUPS -> R.string.backup_none
            BackupMessage.NOT_READ -> R.string.backup_not_read
        },
    )
    LaunchedEffect(message) {
        if (message == BackupMessage.CONNECTED && SystemPermissions(context).notificationPermissionMissing) {
            // Only missing from Android 13 on, which has the permission.
            @SuppressLint("InlinedApi")
            val permission = Manifest.permission.POST_NOTIFICATIONS
            ask.launch(permission)
        }
        snackbar.showSnackbar(text)
        viewModel.messageShown()
    }
}
