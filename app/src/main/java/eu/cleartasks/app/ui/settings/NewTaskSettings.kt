package eu.cleartasks.app.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import eu.cleartasks.app.R
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.quickadd.TileAnswer
import eu.cleartasks.app.quickadd.TileRequest
import eu.cleartasks.app.ui.ChoiceDialog
import eu.cleartasks.app.ui.ColorDot
import kotlinx.coroutines.launch

/** What the dialog for the default list offers. */
private sealed interface ListChoice {
    data object LastOpened : ListChoice
    data class Existing(val list: TaskList) : ListChoice
    data object NewInbox : ListChoice
}

/** Where new tasks go, and the tile to add them with; without [tile] that is not offered. */
@Composable
internal fun NewTaskSettings(viewModel: SettingsViewModel, tile: TileRequest?, snackbar: SnackbarHostState) {
    val state by viewModel.defaultList.collectAsStateWithLifecycle(null)
    var choosing by rememberSaveable { mutableStateOf(false) }

    SectionHeading(R.string.new_tasks)
    SettingRow(
        title = stringResource(R.string.default_list),
        value = state?.let { it.chosen?.name ?: stringResource(R.string.default_list_last) },
        hint = stringResource(R.string.default_list_hint),
        onClick = { choosing = true },
    )
    if (tile != null) AddTileRow(tile, snackbar)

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

@Composable
private fun AddTileRow(tile: TileRequest, snackbar: SnackbarHostState) {
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    SettingRow(
        title = stringResource(R.string.add_tile),
        hint = stringResource(R.string.add_tile_hint),
        onClick = {
            tile.ask { answer ->
                val message = when (answer) {
                    TileAnswer.ADDED -> R.string.tile_added
                    TileAnswer.ALREADY_THERE -> R.string.tile_there
                    TileAnswer.NOT_ADDED -> R.string.tile_not_added
                }
                scope.launch {
                    snackbar.currentSnackbarData?.dismiss()
                    snackbar.showSnackbar(resources.getString(message))
                }
            }
        },
    )
}
