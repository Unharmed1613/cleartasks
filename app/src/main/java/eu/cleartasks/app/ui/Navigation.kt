package eu.cleartasks.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.cleartasks.app.App
import eu.cleartasks.app.R
import eu.cleartasks.app.ui.home.HomeScreen
import eu.cleartasks.app.ui.home.HomeViewModel
import java.time.ZonedDateTime

/** The app's screens and the ways between them. */
@Composable
fun AppNavigation() {
    val app = LocalContext.current.applicationContext as App
    val firstListName = stringResource(R.string.first_list)
    val home = viewModel {
        HomeViewModel(app.repository, app.settings, ZonedDateTime::now, firstListName)
    }
    // Adding and opening a task arrive with the edit sheet.
    HomeScreen(home, onAddTask = {}, onOpenTask = {})
}
