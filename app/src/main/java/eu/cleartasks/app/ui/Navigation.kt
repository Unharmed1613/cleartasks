package eu.cleartasks.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import eu.cleartasks.app.App
import eu.cleartasks.app.R
import eu.cleartasks.app.core.WidgetChoice
import eu.cleartasks.app.data.TaskRepository
import eu.cleartasks.app.reminders.SystemPermissions
import eu.cleartasks.app.ui.edit.EditSheet
import eu.cleartasks.app.ui.edit.EditViewModel
import eu.cleartasks.app.ui.edit.PermissionQuestions
import eu.cleartasks.app.ui.edit.PermissionViewModel
import eu.cleartasks.app.ui.home.AppPage
import eu.cleartasks.app.ui.home.HomeScreen
import eu.cleartasks.app.ui.home.HomeTab
import eu.cleartasks.app.ui.home.HomeViewModel
import eu.cleartasks.app.ui.search.SearchScreen
import eu.cleartasks.app.ui.search.SearchViewModel
import eu.cleartasks.app.ui.settings.BackupViewModel
import eu.cleartasks.app.ui.settings.DataScreen
import eu.cleartasks.app.ui.settings.DataViewModel
import eu.cleartasks.app.ui.settings.InfoScreen
import eu.cleartasks.app.ui.settings.LicenseScreen
import eu.cleartasks.app.ui.settings.PermissionsScreen
import eu.cleartasks.app.ui.settings.SettingsScreen
import eu.cleartasks.app.ui.settings.SettingsViewModel
import eu.cleartasks.app.ui.settings.SystemDocuments
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.ZonedDateTime

private enum class Screen { HOME, SEARCH, SETTINGS, PERMISSIONS, DATA, INFO, APACHE_LICENSE, BSD_LICENSE }

/** What the app is asked for from outside, by a tap on a reminder or on a widget. */
sealed interface OutsideRequest {
    data class OpenTab(val choice: WidgetChoice) : OutsideRequest
    data class OpenTask(val id: Long) : OutsideRequest
    data object OpenData : OutsideRequest
}

/** Null when the list is gone. */
private suspend fun WidgetChoice.tab(repository: TaskRepository): HomeTab? = when (this) {
    WidgetChoice.Today -> HomeTab.Today
    is WidgetChoice.OfList -> HomeTab.OfList(listId).takeIf { repository.lists.first().any { it.id == listId } }
}

/** The app's screens and the ways between them. [onRequestHandled] follows a [request] done. */
@Composable
fun AppNavigation(request: OutsideRequest?, onRequestHandled: () -> Unit) {
    val app = LocalContext.current.applicationContext as App
    val firstListName = stringResource(R.string.first_list)
    val home = viewModel {
        HomeViewModel(app.repository, app.settings, ZonedDateTime::now, firstListName)
    }
    val edit = viewModel {
        EditViewModel(app.repository, app.settings, ZonedDateTime::now, createSavedStateHandle())
    }
    val permissions = viewModel {
        PermissionViewModel(app.settings, SystemPermissions(app), createSavedStateHandle())
    }
    val settings = viewModel {
        SettingsViewModel(
            app.repository,
            app.settings,
            SystemPermissions(app),
            refreshReminders = { app.scope.launch { app.reminders.refresh() } },
        )
    }
    val unnamed = stringResource(R.string.import_list)
    val data = viewModel { DataViewModel(app.repository, SystemDocuments(app), ZonedDateTime::now, unnamed) }
    val backup = viewModel { BackupViewModel(app.backups) }
    val search = viewModel { SearchViewModel(app.repository, createSavedStateHandle()) }
    // By name: saved state is read by later versions too, where R8 has named the classes anew.
    var screenName by rememberSaveable { mutableStateOf(Screen.HOME.name) }
    val screen = Screen.entries.firstOrNull { it.name == screenName } ?: Screen.HOME
    fun show(next: Screen) {
        screenName = next.name
    }
    // Keeps what each screen has of its own, such as how far it is scrolled, while another shows.
    val screens = rememberSaveableStateHolder()
    fun showHome() {
        // Opened again, the search is empty, and the pages of the menu and what lies behind them start at the top.
        search.clear()
        data.cancelImport()
        (Screen.entries - Screen.HOME).forEach { screens.removeState(it.name) }
        show(Screen.HOME)
    }
    LaunchedEffect(request) {
        when (request) {
            null -> return@LaunchedEffect
            // Lists and tasks that are gone, and tasks that are done, leave it at opening the app.
            is OutsideRequest.OpenTab -> request.choice.tab(app.repository)?.let { tab ->
                showHome()
                home.select(tab)
                edit.leave()
            }
            OutsideRequest.OpenData -> {
                edit.leave()
                // Left as it is where it shows already: a preview may be open in it.
                if (screen != Screen.DATA) {
                    showHome()
                    show(Screen.DATA)
                }
            }
            is OutsideRequest.OpenTask ->
                app.repository.task(request.id)?.takeIf { it.completedAt == null }?.let { task ->
                    showHome()
                    home.select(HomeTab.OfList(task.listId))
                    edit.open(task.id)
                }
        }
        onRequestHandled()
    }
    screens.SaveableStateProvider(screen.name) {
        when (screen) {
            Screen.HOME -> HomeScreen(
                home,
                onAddTask = { edit.add(home.state.value.tab) },
                onOpenTask = edit::open,
                onOpenPage = { page ->
                    show(
                        when (page) {
                            AppPage.SETTINGS -> Screen.SETTINGS
                            AppPage.PERMISSIONS -> Screen.PERMISSIONS
                            AppPage.DATA -> Screen.DATA
                            AppPage.INFO -> Screen.INFO
                        },
                    )
                },
                onSearch = { show(Screen.SEARCH) },
                onTag = { name ->
                    search.showTag(name)
                    show(Screen.SEARCH)
                },
            )
            Screen.SEARCH -> SearchScreen(
                search,
                home,
                onOpenTask = edit::open,
                onBack = ::showHome,
            )
            Screen.SETTINGS -> SettingsScreen(settings, onBack = ::showHome)
            Screen.PERMISSIONS -> PermissionsScreen(settings, onBack = ::showHome)
            Screen.DATA -> DataScreen(data, backup, settings, onBack = ::showHome)
            Screen.INFO -> InfoScreen(
                onBack = ::showHome,
                onApacheLicense = { show(Screen.APACHE_LICENSE) },
                onBsdLicense = { show(Screen.BSD_LICENSE) },
            )
            Screen.APACHE_LICENSE -> LicenseScreen(
                title = R.string.license_apache,
                text = R.raw.apache_license_2_0,
                onBack = { show(Screen.INFO) },
            )
            Screen.BSD_LICENSE -> LicenseScreen(
                title = R.string.license_bsd,
                text = R.raw.bsd_3_clause_protobuf,
                onBack = { show(Screen.INFO) },
            )
        }
    }
    EditSheet(edit, onDelete = home::delete)

    LaunchedEffect(edit.added) {
        edit.added?.let(home::announce)
        edit.addedShown()
    }
    // In the open sheet it is said there.
    LaunchedEffect(edit.merged, edit.editor == null) {
        if (edit.editor != null) return@LaunchedEffect
        edit.merged?.let(home::announce)
        edit.mergedShown()
    }
    LaunchedEffect(edit.reminderSaved) {
        if (edit.reminderSaved) {
            permissions.start()
            edit.reminderHandled()
        }
    }
    LaunchedEffect(data.remindersImported) {
        if (data.remindersImported) {
            permissions.start()
            data.remindersHandled()
        }
    }
    PermissionQuestions(permissions, onAnswered = { app.scope.launch { app.reminders.refresh() } })
}
