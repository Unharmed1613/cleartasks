package eu.cleartasks.app.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleartasks.app.R
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.ui.ChoiceDialog
import eu.cleartasks.app.ui.ColorDot

/** What the dialog for the default list offers. */
private sealed interface ListChoice {
    data object LastOpened : ListChoice
    data class Existing(val list: TaskList) : ListChoice
    data object NewInbox : ListChoice
}

/** Where new tasks go. */
@Composable
internal fun NewTaskSettings(viewModel: SettingsViewModel) {
    val state by viewModel.defaultList.collectAsStateWithLifecycle(null)
    var choosing by rememberSaveable { mutableStateOf(false) }

    SectionHeading(R.string.new_tasks)
    SettingRow(
        title = stringResource(R.string.default_list),
        value = state?.let { it.chosen?.name ?: stringResource(R.string.default_list_last) },
        hint = stringResource(R.string.default_list_hint),
        onClick = { choosing = true },
    )

    val current = state
    if (!choosing || current == null) return
    val inbox = stringResource(R.string.inbox)
    ChoiceDialog(
        title = R.string.default_list,
        options = buildList {
            add(ListChoice.LastOpened)
            current.lists.forEach { add(ListChoice.Existing(it)) }
            if (current.lists.none { it.name == inbox }) add(ListChoice.NewInbox)
        },
        current = current.chosen?.let { ListChoice.Existing(it) } ?: ListChoice.LastOpened,
        label = {
            when (it) {
                ListChoice.LastOpened -> stringResource(R.string.default_list_last)
                is ListChoice.Existing -> it.list.name
                ListChoice.NewInbox -> stringResource(R.string.default_list_new, inbox)
            }
        },
        onChoose = {
            choosing = false
            when (it) {
                ListChoice.LastOpened -> viewModel.setDefaultList(null)
                is ListChoice.Existing -> viewModel.setDefaultList(it.list.id)
                ListChoice.NewInbox -> viewModel.useInbox(inbox)
            }
        },
        onCancel = { choosing = false },
        leading = {
            val color = (it as? ListChoice.Existing)?.list?.color
            if (color != null) ColorDot(color, size = 16.dp) else Spacer(Modifier.size(16.dp))
        },
    )
}
