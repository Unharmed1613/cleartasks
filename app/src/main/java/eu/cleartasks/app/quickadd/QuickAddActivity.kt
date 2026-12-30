package eu.cleartasks.app.quickadd

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.cleartasks.app.App
import eu.cleartasks.app.R
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.SharedText
import eu.cleartasks.app.core.WidgetChoice
import eu.cleartasks.app.core.sharedText
import eu.cleartasks.app.leaveBackupMode
import eu.cleartasks.app.reminders.SystemPermissions
import eu.cleartasks.app.ui.edit.EditSheet
import eu.cleartasks.app.ui.edit.EditViewModel
import eu.cleartasks.app.ui.edit.PermissionQuestions
import eu.cleartasks.app.ui.edit.PermissionViewModel
import eu.cleartasks.app.ui.home.HomeTab
import eu.cleartasks.app.ui.theme.ClearTasksTheme
import eu.cleartasks.app.widget.choice
import eu.cleartasks.app.widget.putChoice
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val PRESET_KEY = "preset"
private const val OPENED_KEY = "opened"

/** The sheet for a new task over whatever is on the screen; [preset] is that of a widget, null for none. */
internal fun quickAddIntent(context: Context, preset: WidgetChoice? = null): Intent =
    Intent(context, QuickAddActivity::class.java)
        .putExtra(PRESET_KEY, preset != null)
        .apply { if (preset != null) putChoice(preset) }
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

/**
 * Nothing but the sheet for a new task, in a window of its own that shows what is behind it. It
 * goes once the task is stored or discarded. There is one at most; left without an answer it waits
 * behind the other apps for the next tap.
 */
class QuickAddActivity : ComponentActivity() {
    /** The tap that the sheet has not opened for yet. */
    private var asked by mutableStateOf<Intent?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        leaveBackupMode()
        enableEdgeToEdge()
        if (savedInstanceState?.getBoolean(OPENED_KEY) != true) asked = intent
        setContent {
            ClearTasksTheme { QuickAdd(asked, onOpened = { asked = null }, onDone = ::finish) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        asked = intent
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(OPENED_KEY, asked == null)
    }

    override fun onStart() {
        super.onStart()
        val app = application as App
        app.scope.launch { app.refresh() }
    }
}

/** Null unless another app shares something that can be a task. */
private fun Intent.sharedText(): SharedText? =
    if (action != Intent.ACTION_SEND) null
    else sharedText(
        getCharSequenceExtra(Intent.EXTRA_SUBJECT)?.toString(), getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString(),
    )

@Composable
private fun QuickAdd(asked: Intent?, onOpened: () -> Unit, onDone: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val edit = viewModel {
        EditViewModel(app.repository, app.settings, ZonedDateTime::now, createSavedStateHandle(), closesOnEnter = true, anyList = true)
    }
    val permissions = viewModel {
        PermissionViewModel(app.settings, SystemPermissions(app), createSavedStateHandle())
    }

    val firstListName = stringResource(R.string.first_list)
    val nothingShared = stringResource(R.string.read_failed)
    LaunchedEffect(asked) {
        if (asked == null) return@LaunchedEffect
        val shared = asked.sharedText()
        // A file rather than a text, for one.
        if (shared == null && asked.action == Intent.ACTION_SEND) {
            Toast.makeText(context, nothingShared, Toast.LENGTH_SHORT).show()
            return@LaunchedEffect onOpened()
        }
        // What has been typed already stays as it is, but what was shared must not vanish without a word.
        if (shared != null && edit.editor?.changed == true) {
            edit.leave()
            snapshotFlow { edit.editor }.first { it?.askingDiscard != true }
        }
        if (edit.editor?.changed != true) {
            app.repository.ensureFirstList(firstListName)
            val preset = if (asked.getBooleanExtra(PRESET_KEY, false)) asked.choice else null
            if (shared == null) edit.addAnew(presetTab(app, preset)) else edit.addShared(shared)
        }
        onOpened()
    }

    EditSheet(edit, onDelete = {})

    LaunchedEffect(edit.reminderSaved) {
        if (edit.reminderSaved) {
            permissions.start()
            edit.reminderHandled()
        }
    }
    PermissionQuestions(permissions, onAnswered = { app.scope.launch { app.reminders.refresh() } })

    // The list itself is not to be seen.
    val savedIn = edit.savedIn
    val message = savedIn?.let { stringResource(R.string.saved_in, it) }
    LaunchedEffect(savedIn) {
        if (message == null) return@LaunchedEffect
        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        edit.savedInShown()
    }
    // While the sheet is open it is said there.
    val merged = edit.merged?.takeIf { edit.editor == null }
    val there = merged?.let { stringResource(R.string.goods_merged, it.goods.merged.joinToString(", ")) }
    LaunchedEffect(merged) {
        if (merged == null) return@LaunchedEffect
        Toast.makeText(context, there, Toast.LENGTH_SHORT).show()
        edit.mergedShown()
    }
    val count = edit.added?.entered?.count
    val several = count?.let { pluralStringResource(R.plurals.import_new, it, it) }
    LaunchedEffect(several) {
        if (several == null) return@LaunchedEffect
        Toast.makeText(context, several, Toast.LENGTH_SHORT).show()
        edit.addedShown()
    }

    val done = asked == null && edit.editor == null && !edit.saving && savedIn == null && count == null && merged == null && !edit.reminderSaved &&
        !permissions.pending && permissions.question == null
    LaunchedEffect(done) { if (done) onDone() }
}

/**
 * Without a [preset], or for a list that is gone, it is the default list, or else the list that was open last, which
 * may be a shopping list.
 */
private suspend fun presetTab(app: App, preset: WidgetChoice?): HomeTab {
    if (preset == WidgetChoice.Today) return HomeTab.Today
    val lists = app.repository.lists.first()
    val ids = lists.map { it.id }
    val default = app.settings.defaultListId.first()
        ?.takeIf { id -> lists.any { it.id == id && it.kind == ListKind.TASKS } }
    val wanted = listOf((preset as? WidgetChoice.OfList)?.listId, default, app.settings.lastListId.first())
    return HomeTab.OfList(wanted.firstOrNull { it in ids } ?: ids.first())
}
