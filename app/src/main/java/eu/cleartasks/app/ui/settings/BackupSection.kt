package eu.cleartasks.app.ui.settings

import android.Manifest
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import eu.cleartasks.app.backup.BackupService
import eu.cleartasks.app.backup.SavedBackup
import eu.cleartasks.app.reminders.SystemPermissions
import eu.cleartasks.app.ui.theme.clearColors
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Backups in a folder on the phone or in the user's own cloud storage. [onRead] gets one that is to be restored. */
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
    var wantedName by rememberSaveable { mutableStateOf<String?>(null) }

    SettingRow(
        title = stringResource(R.string.backup_automatic),
        value = if (link == null) stringResource(R.string.backup_off) else nameOf(link.service),
        hint = if (link == null) stringResource(R.string.backup_hint) else statusOf(link),
        enabled = ready,
        onClick = { if (link == null) viewModel.chooseService() else switching = true },
    )
    if (link?.problem == BackupProblem.FOLDER_GONE) {
        SettingRow(stringResource(R.string.backup_folder_choose), { viewModel.connect(link.service) }, enabled = ready)
    }
    if (link?.problem == BackupProblem.SIGN_IN_AGAIN) {
        SettingRow(stringResource(R.string.backup_sign_in_again), { viewModel.connect(link.service) }, enabled = ready)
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
    val services = viewModel.services
    val service = BackupService.entries.firstOrNull { it.name == wantedName }
    when {
        choice != null -> ChoiceOfBackup(choice, onChoose = { viewModel.read(it, onRead) }, viewModel::closeChoice)
        services != null -> ChoiceOfService(
            services,
            onChoose = {
                viewModel.closeServices()
                wantedName = it.name
            },
            onClose = viewModel::closeServices,
        )
        service == BackupService.FOLDER && link == null -> Question(
            title = stringResource(R.string.backup_folder_title),
            text = stringResource(R.string.backup_folder_text),
            yes = R.string.backup_folder_choose,
            no = R.string.cancel,
            onYes = {
                wantedName = null
                viewModel.connect(service)
            },
            onNo = { wantedName = null },
        )
        service != null && link == null -> Question(
            title = stringResource(R.string.backup_connect_title, service.title),
            text = stringResource(R.string.backup_connect_text, service.title) + " " + stringResource(
                if (service == BackupService.KOOFR) R.string.backup_koofr_access else R.string.backup_own_files,
            ),
            yes = R.string.backup_connect,
            no = R.string.cancel,
            onYes = {
                wantedName = null
                viewModel.connect(service)
            },
            onNo = { wantedName = null },
        )
        switching && link != null -> Question(
            title = stringResource(R.string.backup_disconnect_title),
            text = if (link.service == BackupService.FOLDER) stringResource(R.string.backup_folder_kept)
            else stringResource(R.string.backup_disconnect_text, link.service.title),
            yes = R.string.backup_disconnect,
            no = R.string.cancel,
            onYes = {
                switching = false
                viewModel.disconnect()
            },
            onNo = { switching = false },
        )
        // Only an answer closes it: until then nothing is backed up.
        link != null && link.found && ready && link.problem != BackupProblem.SIGN_IN_AGAIN -> Question(
            title = stringResource(R.string.backup_found_title),
            text = if (link.service == BackupService.FOLDER) stringResource(R.string.backup_folder_found)
            else stringResource(R.string.backup_found_text, link.service.title),
            yes = R.string.backup_found_choose,
            no = R.string.backup_found_not_now,
            onYes = viewModel::choose,
            onNo = viewModel::restoreNothing,
            mustAnswer = true,
        )
    }
    OpenSignIn(viewModel)
    ShowMessage(viewModel, snackbar)
}

@Composable
private fun nameOf(service: BackupService): String =
    if (service == BackupService.FOLDER) stringResource(R.string.backup_folder) else service.title

@Composable
private fun statusOf(link: BackupLink): String {
    val context = LocalContext.current
    val saved = link.savedAt?.let {
        val flags = DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_ABBREV_MONTH
        stringResource(R.string.backup_saved_at, DateUtils.formatDateTime(context, it, flags))
    } ?: stringResource(R.string.backup_never)
    val problem = when (link.problem) {
        BackupProblem.NO_ANSWER -> stringResource(R.string.backup_failed)
        BackupProblem.SIGN_IN_AGAIN -> stringResource(R.string.backup_signed_out)
        BackupProblem.STORAGE_FULL ->
            if (link.service == BackupService.FOLDER) stringResource(R.string.backup_folder_full)
            else stringResource(R.string.backup_full, link.service.title)
        BackupProblem.FOLDER_GONE -> stringResource(R.string.backup_folder_gone)
        BackupProblem.TOO_LARGE -> stringResource(R.string.backup_too_large)
        null -> null
    }
    return listOfNotNull(link.account, saved, problem).joinToString("\n")
}

@Composable
private fun Question(
    title: String,
    text: String,
    yes: Int,
    no: Int,
    onYes: () -> Unit,
    onNo: () -> Unit,
    mustAnswer: Boolean = false,
) {
    AlertDialog(
        onDismissRequest = { if (!mustAnswer) onNo() },
        properties = DialogProperties(dismissOnBackPress = !mustAnswer, dismissOnClickOutside = !mustAnswer),
        title = { Text(title) },
        text = {
            Text(
                text = text,
                modifier = Modifier.verticalScroll(rememberScrollState()),
                style = MaterialTheme.typography.bodyLarge,
            )
        },
        confirmButton = { TextButton(onClick = onYes) { Text(stringResource(yes)) } },
        dismissButton = { TextButton(onClick = onNo) { Text(stringResource(no)) } },
    )
}

@Composable
private fun ChoiceOfService(services: List<BackupService>, onChoose: (BackupService) -> Unit, onClose: () -> Unit) =
    Choice(R.string.backup_where, onClose) {
        services.forEach { service -> ChoiceButton(nameOf(service), null, onClick = { onChoose(service) }) }
    }

@Composable
private fun ChoiceOfBackup(backups: List<SavedBackup>, onChoose: (SavedBackup) -> Unit, onClose: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val format = remember(locale) { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale) }
    Choice(R.string.backup_choose, onClose) {
        backups.forEach { backup ->
            ChoiceButton(
                title = format.format(backup.day),
                hint = stringResource(if (backup.own) R.string.backup_this_device else R.string.backup_other_device),
                onClick = { onChoose(backup) },
            )
        }
    }
}

@Composable
private fun Choice(title: Int, onClose: () -> Unit, buttons: @Composable ColumnScope.() -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(stringResource(title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                content = buttons,
            )
        },
        confirmButton = { TextButton(onClick = onClose) { Text(stringResource(R.string.cancel)) } },
    )
}

/** A filled surface and an arrow, so that it looks like something to tap. */
@Composable
private fun ChoiceButton(title: String, hint: String?, onClick: () -> Unit) {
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
                Text(title, style = MaterialTheme.typography.titleMedium, color = clearColors.heading)
                if (hint != null) Text(hint, style = MaterialTheme.typography.bodyMedium, color = clearColors.body)
            }
            Icon(painterResource(R.drawable.ic_chevron), contentDescription = null, tint = clearColors.mark)
        }
    }
}

/** Only folders on the phone itself: those of other apps may need a network. */
private object PickFolder : ActivityResultContracts.OpenDocumentTree() {
    override fun createIntent(context: Context, input: Uri?): Intent =
        super.createIntent(context, input).putExtra(Intent.EXTRA_LOCAL_ONLY, true)
}

@Composable
private fun OpenSignIn(viewModel: BackupViewModel) {
    val context = LocalContext.current
    val window = rememberLauncherForActivityResult(StartIntentSenderForResult()) { viewModel.googleAnswered(it.data) }
    val folder = rememberLauncherForActivityResult(PickFolder) { viewModel.folderPicked(it?.toString()) }
    val step = viewModel.step ?: return
    LaunchedEffect(step) {
        val opened = try {
            when (step) {
                is SignInStep.Page -> context.startActivity(Intent(Intent.ACTION_VIEW, step.url.toUri()))
                is SignInStep.Window -> window.launch(IntentSenderRequest.Builder(step.window.intentSender).build())
                SignInStep.Folder -> folder.launch(null)
            }
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
        viewModel.stepTaken(opened)
    }
}

@Composable
private fun ShowMessage(viewModel: BackupViewModel, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    // Whatever the answer: without the permission a notice about failed backups stays on the data page.
    val ask = rememberLauncherForActivityResult(RequestPermission()) {}
    val current by viewModel.message.collectAsStateWithLifecycle()
    val told = current ?: return
    val message = told.message
    val inFolder = told.service == BackupService.FOLDER
    val text = stringResource(
        when (message) {
            BackupMessage.CONNECTED -> if (inFolder) R.string.backup_folder_on else R.string.backup_connected
            BackupMessage.NOT_CONNECTED -> if (inFolder) R.string.backup_folder_gone else R.string.backup_not_connected
            BackupMessage.NOTHING_TO_SAVE -> R.string.backup_nothing
            BackupMessage.SAVED -> R.string.backup_done
            BackupMessage.NOT_SAVED -> R.string.backup_not_done
            BackupMessage.NO_BACKUPS -> if (inFolder) R.string.backup_folder_none else R.string.backup_none
            BackupMessage.NOT_READ -> R.string.backup_not_read
        },
        // Left over where the sentence does not name the service.
        told.service.title,
    )
    LaunchedEffect(told) {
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
