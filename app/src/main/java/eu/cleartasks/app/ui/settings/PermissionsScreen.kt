package eu.cleartasks.app.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import eu.cleartasks.app.R
import eu.cleartasks.app.reminders.openExactAlarmSettings
import eu.cleartasks.app.reminders.openNotificationSettings

/** What the system allows the app, each row leading to where that is changed. */
@Composable
fun PermissionsScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    LifecycleResumeEffect(viewModel) {
        viewModel.onReturn()
        onPauseOrDispose {}
    }
    val context = LocalContext.current
    val (notifications, exactAlarms) = viewModel.permissions

    Subscreen(R.string.permissions, onBack) { padding ->
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(padding)) {
            PermissionRow(R.string.notifications, notifications) { openNotificationSettings(context) }
            exactAlarms?.let {
                PermissionRow(R.string.exact_alarms, it) { openExactAlarmSettings(context) }
            }
        }
    }
}

@Composable
private fun PermissionRow(title: Int, allowed: Boolean, onClick: () -> Unit) {
    SettingRow(
        title = stringResource(title),
        value = stringResource(if (allowed) R.string.allowed else R.string.not_allowed),
        onClick = onClick,
    )
}
