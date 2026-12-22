package eu.cleartasks.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.cleartasks.app.App
import eu.cleartasks.app.R
import eu.cleartasks.app.ui.edit.EditSheet
import eu.cleartasks.app.ui.edit.EditViewModel
import eu.cleartasks.app.ui.home.HomeScreen
import eu.cleartasks.app.ui.home.HomeTab
import eu.cleartasks.app.ui.home.HomeViewModel
import java.time.ZonedDateTime

/**
 * The app's screens and the ways between them. [requestedTask] is one to open from outside, such
 * as from a reminder; [onRequestHandled] is called once that has happened.
 */
@Composable
fun AppNavigation(requestedTask: Long?, onRequestHandled: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val firstListName = stringResource(R.string.first_list)
    val home = viewModel {
        HomeViewModel(app.repository, app.settings, ZonedDateTime::now, firstListName)
    }
    val edit = viewModel {
        EditViewModel(app.repository, app.settings, ZonedDateTime::now, createSavedStateHandle())
    }
    LaunchedEffect(requestedTask) {
        val id = requestedTask ?: return@LaunchedEffect
        // A task that is done or gone leaves it at opening the app.
        app.repository.task(id)?.takeIf { it.completedAt == null }?.let { task ->
            home.select(HomeTab.OfList(task.listId))
            edit.open(task.id)
        }
        onRequestHandled()
    }
    HomeScreen(home, onAddTask = { edit.add(home.state.value.tab) }, onOpenTask = edit::open)
    EditSheet(edit)
}
