package eu.cleartasks.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleartasks.app.R
import eu.cleartasks.app.core.CleanUp
import eu.cleartasks.app.core.SwipeAction
import eu.cleartasks.app.reminders.openExactAlarmSettings
import eu.cleartasks.app.reminders.openNotificationSettings
import eu.cleartasks.app.ui.ChoiceDialog
import eu.cleartasks.app.ui.deviceDuePatterns
import eu.cleartasks.app.ui.edit.ClockDialog
import eu.cleartasks.app.ui.theme.clearColors
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    data: DataViewModel,
    backup: BackupViewModel,
    onBack: () -> Unit,
    onInfo: () -> Unit,
) {
    // Counts the returns, so that a changed 12 or 24 hour setting is picked up too.
    var returns by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(viewModel) {
        viewModel.onReturn()
        returns++
        onPauseOrDispose {}
    }
    val time by viewModel.defaultReminderTime.collectAsStateWithLifecycle(null)
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val pattern = remember(locale, returns) { deviceDuePatterns(context, locale).time }
    var picking by rememberSaveable { mutableStateOf(false) }

    val snackbar = remember { SnackbarHostState() }

    Subscreen(R.string.settings, onBack, snackbar) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            SettingRow(
                title = stringResource(R.string.reminder_time),
                value = time?.let { DateTimeFormatter.ofPattern(pattern, locale).format(it) },
                hint = stringResource(R.string.reminder_time_hint),
                onClick = { if (time != null) picking = true },
            )
            SwipeSettings(viewModel)
            val (notifications, exactAlarms) = viewModel.permissions
            if (notifications != null || exactAlarms != null) {
                SectionHeading(R.string.permissions)
                notifications?.let {
                    PermissionRow(R.string.notifications, it) { openNotificationSettings(context) }
                }
                exactAlarms?.let {
                    PermissionRow(R.string.exact_alarms, it) { openExactAlarmSettings(context) }
                }
            }
            DataSection(data, snackbar)
            BackupSection(backup, snackbar, enabled = !data.busy, onRead = data::readBackup)
            CleanUpSetting(viewModel)
            SettingRow(title = stringResource(R.string.info), onClick = onInfo)
        }
    }

    val start = time
    if (picking && start != null) {
        ClockDialog(
            title = R.string.reminder_time,
            start = start,
            onConfirm = viewModel::setDefaultReminderTime,
            onClose = { picking = false },
        )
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

/** What swiping a task to either side does. */
@Composable
private fun SwipeSettings(viewModel: SettingsViewModel) {
    val right by viewModel.swipeRight.collectAsStateWithLifecycle(null)
    val left by viewModel.swipeLeft.collectAsStateWithLifecycle(null)
    // Whether the action for the right, or that for the left, is being chosen.
    var choosingRight by rememberSaveable { mutableStateOf<Boolean?>(null) }

    SectionHeading(R.string.swiping)
    SettingRow(
        title = stringResource(R.string.swipe_right),
        value = right?.let { stringResource(it.label) },
        onClick = { choosingRight = true },
    )
    SettingRow(
        title = stringResource(R.string.swipe_left),
        value = left?.let { stringResource(it.label) },
        onClick = { choosingRight = false },
    )

    val toRight = choosingRight ?: return
    val current = (if (toRight) right else left) ?: return
    ChoiceDialog(
        title = if (toRight) R.string.swipe_right else R.string.swipe_left,
        options = SwipeAction.entries,
        current = current,
        label = { stringResource(it.label) },
        onChoose = {
            choosingRight = null
            if (toRight) viewModel.setSwipeRight(it) else viewModel.setSwipeLeft(it)
        },
        onCancel = { choosingRight = null },
    )
}

private val SwipeAction.label: Int
    get() = when (this) {
        SwipeAction.DONE -> R.string.checked_off
        SwipeAction.DELETE -> R.string.delete
        SwipeAction.NONE -> R.string.nothing
    }

@Composable
private fun PermissionRow(title: Int, allowed: Boolean, onClick: () -> Unit) {
    SettingRow(
        title = stringResource(title),
        value = stringResource(if (allowed) R.string.allowed else R.string.not_allowed),
        onClick = onClick,
    )
}

/** A screen reached from the main one: a title with a way back, on the page's colour. */
@Composable
internal fun Subscreen(
    title: Int,
    onBack: () -> Unit,
    snackbar: SnackbarHostState? = null,
    content: @Composable (PaddingValues) -> Unit,
) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            // Opaque, because the content scrolls on behind it.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(clearColors.page)
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    )
                    .padding(start = 4.dp, end = 20.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_back),
                        contentDescription = stringResource(R.string.back),
                        tint = clearColors.heading,
                    )
                }
                Text(
                    text = stringResource(title),
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp)
                        .heightIn(min = 48.dp)
                        .wrapContentHeight()
                        .semantics { heading() },
                    style = MaterialTheme.typography.titleLarge,
                    color = clearColors.heading,
                )
            }
        },
        snackbarHost = { if (snackbar != null) SnackbarHost(snackbar) },
        containerColor = clearColors.page,
        contentWindowInsets = WindowInsets.safeDrawing,
        content = content,
    )
}

@Composable
internal fun SectionHeading(title: Int) {
    Text(
        text = stringResource(title),
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 4.dp)
            .semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = clearColors.mark,
    )
}

/** One line to tap: what it is, how it is set, and what that means, each under the other. */
@Composable
internal fun SettingRow(
    title: String,
    onClick: () -> Unit,
    value: String? = null,
    hint: String? = null,
    enabled: Boolean = true,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp)
            .wrapContentHeight(),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, color = clearColors.heading)
        value?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = clearColors.mark) }
        hint?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = clearColors.body) }
    }
}
