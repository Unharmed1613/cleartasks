package eu.cleartasks.app.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import eu.cleartasks.app.R
import eu.cleartasks.app.ui.lists.ListAction
import eu.cleartasks.app.ui.theme.clearColors

/** The screens of the app itself that the menu leads to. */
enum class AppPage(val title: Int) {
    SETTINGS(R.string.settings),
    PERMISSIONS(R.string.permissions),
    DATA(R.string.data),
    INFO(R.string.info),
}

/**
 * The menu of the main screen. [onList] says whether a list is open, which the first four entries
 * are about, and [canDelete] whether that list may go.
 */
@Composable
fun HomeMenu(
    onList: Boolean,
    shopping: Boolean,
    canDelete: Boolean,
    onAction: (ListAction) -> Unit,
    onPage: (AppPage) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }

    @Composable
    fun Entry(action: ListAction, text: Int, enabled: Boolean = true) {
        DropdownMenuItem(
            text = { Text(stringResource(text)) },
            onClick = {
                open = false
                onAction(action)
            },
            enabled = enabled,
        )
    }

    Box(modifier) {
        IconButton(onClick = { open = true }) {
            Icon(
                painter = painterResource(R.drawable.ic_more),
                contentDescription = stringResource(R.string.more_options),
                tint = clearColors.heading,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (onList) {
                if (shopping) Entry(ListAction.DEPARTMENTS, R.string.order_departments)
                else Entry(ListAction.SORT, R.string.sort)
                Entry(ListAction.RENAME, R.string.rename_list)
                Entry(ListAction.COLOR, R.string.list_color)
                Entry(ListAction.DELETE, R.string.delete_list, enabled = canDelete)
            }
            Entry(ListAction.NEW, R.string.new_list)
            HorizontalDivider()
            AppPage.entries.forEach { page ->
                DropdownMenuItem(
                    text = { Text(stringResource(page.title)) },
                    onClick = {
                        open = false
                        onPage(page)
                    },
                )
            }
        }
    }
}
