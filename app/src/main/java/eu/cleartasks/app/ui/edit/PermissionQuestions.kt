package eu.cleartasks.app.ui.edit

import android.Manifest
import android.annotation.SuppressLint
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import eu.cleartasks.app.R
import eu.cleartasks.app.data.Settings
import eu.cleartasks.app.reminders.PermissionStates
import eu.cleartasks.app.reminders.PermissionStep
import eu.cleartasks.app.reminders.nextPermissionStep
import eu.cleartasks.app.reminders.openExactAlarmSettings
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val PENDING_KEY = "permissionPending"
private const val QUESTION_KEY = "permissionQuestion"

/** Which permission question is on screen after a task with a reminder has been saved. */
class PermissionViewModel(
    private val settings: Settings,
    private val states: PermissionStates,
    private val saved: SavedStateHandle,
) : ViewModel() {
    private var pendingState by mutableStateOf(saved[PENDING_KEY] ?: false)
    // Saved by name, which every version can read.
    private var questionState by mutableStateOf(
        saved.get<String>(QUESTION_KEY)?.let { name -> PermissionStep.entries.firstOrNull { it.name == name } },
    )

    /** There may be a question left to put. */
    var pending: Boolean
        get() = pendingState
        private set(value) {
            pendingState = value
            saved[PENDING_KEY] = value
        }

    /** The one being put right now. */
    var question: PermissionStep?
        get() = questionState
        private set(value) {
            questionState = value
            saved[QUESTION_KEY] = value?.name
        }

    fun start() {
        pending = true
        // The system's dialog covers the app, so a save means it is gone, answered or not.
        if (question == PermissionStep.ASK_NOTIFICATIONS) question = null
    }

    /** Makes the next question the current one and returns it; null if there is nothing to do. */
    suspend fun advance(): PermissionStep? {
        if (!pending || question != null) return null
        val step = nextPermissionStep(
            hasReminder = true,
            notificationsGranted = !states.notificationsAreAsked || states.notificationsOn,
            // With the permission there, there is nothing left to ask, on or off.
            notificationsAsked = settings.notificationsAsked.first() || !states.notificationPermissionMissing,
            exactAlarmsGranted = states.exactAlarmsOn,
            exactAlarmsExplained = settings.exactAlarmsExplained.first(),
        )
        if (step == PermissionStep.NONE) {
            pending = false
            return null
        }
        question = step
        return step
    }

    /** [step] has appeared, so it is not put again. */
    suspend fun shown(step: PermissionStep) = withContext(NonCancellable) {
        when (step) {
            PermissionStep.ASK_NOTIFICATIONS -> settings.setNotificationsAsked(true)
            PermissionStep.EXPLAIN_EXACT_ALARMS -> settings.setExactAlarmsExplained(true)
            PermissionStep.NONE -> Unit
        }
    }

    /** The system's dialog is closed; what follows depends on the answer. */
    suspend fun notificationsAnswered() {
        // The next step must not be chosen before it is stored that this one has been put.
        shown(PermissionStep.ASK_NOTIFICATIONS)
        question = null
    }

    /** Nothing follows the explanation. */
    fun explanationClosed() {
        question = null
        pending = false
    }
}

/** Puts the questions [model] has, one after the other. */
@Composable
fun PermissionQuestions(model: PermissionViewModel, onAnswered: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        scope.launch {
            model.notificationsAnswered()
            onAnswered()
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(model.pending, model.question, lifecycle) {
        if (!model.pending || model.question != null) return@LaunchedEffect
        // Only in front of the user does a question count as put.
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            if (model.advance() == PermissionStep.ASK_NOTIFICATIONS) {
                // Only returned from Android 13 on, which has the permission.
                @SuppressLint("InlinedApi")
                val permission = Manifest.permission.POST_NOTIFICATIONS
                launcher.launch(permission)
                // Not in this block: the change of question ends it.
                scope.launch { model.shown(PermissionStep.ASK_NOTIFICATIONS) }
            }
        }
    }
    if (model.question == PermissionStep.EXPLAIN_EXACT_ALARMS) {
        AlertDialog(
            onDismissRequest = model::explanationClosed,
            // A stray tap, meant for the sheet below, must not do away with it for good.
            properties = DialogProperties(dismissOnClickOutside = false),
            text = {
                LaunchedEffect(Unit) { model.shown(PermissionStep.EXPLAIN_EXACT_ALARMS) }
                Text(
                    text = stringResource(R.string.exact_alarms_explanation),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        model.explanationClosed()
                        openExactAlarmSettings(context)
                    },
                ) { Text(stringResource(R.string.open_settings)) }
            },
            dismissButton = {
                TextButton(onClick = model::explanationClosed) { Text(stringResource(R.string.later)) }
            },
        )
    }
}
