package eu.cleartasks.app.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleartasks.app.R
import eu.cleartasks.app.core.RemindAgain
import eu.cleartasks.app.core.SwipeAction
import eu.cleartasks.app.quickadd.TileRequest
import eu.cleartasks.app.quickadd.systemTileRequest
import eu.cleartasks.app.ui.ChoiceDialog
import eu.cleartasks.app.ui.deviceDuePatterns
import eu.cleartasks.app.ui.edit.ClockDialog
import eu.cleartasks.app.ui.theme.clearColors
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onBack: () -> Unit,
    tile: TileRequest? = LocalContext.current.let { remember(it) { systemTileRequest(it) } },
) {
    val snackbar = remember { SnackbarHostState() }
    // Counts the returns, so that a changed 12 or 24 hour setting is picked up too.
    var returns by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        returns++
        onPauseOrDispose {}
    }
    val time by viewModel.defaultReminderTime.collectAsStateWithLifecycle(null)
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    val pattern = remember(locale, returns) { deviceDuePatterns(context, locale).time }
    var picking by rememberSaveable { mutableStateOf(false) }

    Subscreen(R.string.settings, onBack, snackbar) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            SettingRow(
                title = stringResource(R.string.reminder_time),
                value = time?.let { DateTimeFormatter.ofPattern(pattern, locale).format(it) },
                hint = stringResource(R.string.reminder_time_hint),
                onClick = { if (time != null) picking = true },
            )
            RemindAgainSetting(viewModel)
            NewTaskSettings(viewModel, tile, snackbar)
            SwipeSettings(viewModel)
            AssistantSetting(viewModel)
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

/** How often an important task is reminded of until it is done. */
@Composable
private fun RemindAgainSetting(viewModel: SettingsViewModel) {
    val choice by viewModel.remindAgain.collectAsStateWithLifecycle(null)
    var choosing by rememberSaveable { mutableStateOf(false) }

    SettingRow(
        title = stringResource(R.string.remind_again),
        value = choice?.let { stringResource(it.label) },
        hint = stringResource(R.string.remind_again_hint),
        onClick = { choosing = true },
    )

    val current = choice
    if (!choosing || current == null) return
    ChoiceDialog(
        title = R.string.remind_again,
        options = RemindAgain.entries,
        current = current,
        label = { stringResource(it.label) },
        onChoose = {
            choosing = false
            viewModel.setRemindAgain(it)
        },
        onCancel = { choosing = false },
    )
}

private val RemindAgain.label: Int
    get() = when (this) {
        RemindAgain.OFF -> R.string.remind_again_off
        RemindAgain.TEN_MINUTES -> R.string.remind_again_10
        RemindAgain.HALF_HOUR -> R.string.remind_again_30
        RemindAgain.HOUR -> R.string.remind_again_hour
        RemindAgain.DAILY -> R.string.daily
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

/** Whether assistants may use the app; nothing where Android does not offer that. */
@Composable
private fun AssistantSetting(viewModel: SettingsViewModel) {
    if (!viewModel.assistantOffered) return
    val on by viewModel.assistant.collectAsStateWithLifecycle(null)

    // It is no part of the section above.
    HorizontalDivider(Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
    SwitchRow(
        title = stringResource(R.string.assistant),
        hint = stringResource(R.string.assistant_hint),
        on = on == true,
        enabled = on != null,
        onChange = viewModel::setAssistant,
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

/** Like [SettingRow], for what is only on or off. */
@Composable
internal fun SwitchRow(title: String, hint: String, on: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = on, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 56.dp)
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = clearColors.heading)
            Text(hint, style = MaterialTheme.typography.bodyMedium, color = clearColors.body)
        }
        Switch(checked = on, onCheckedChange = null, enabled = enabled)
    }
}
