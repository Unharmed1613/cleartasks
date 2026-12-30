package eu.cleartasks.app.assistant

import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionDisabledException
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import eu.cleartasks.app.App
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/**
 * The functions that Android offers to assistants, from Android 16 on (ADR 0008). They are off until the
 * user turns them on. The comments of the functions are handed to the assistants as descriptions.
 */
@RequiresApi(36)
@AppFunctionServiceEntryPoint(serviceName = "TaskFunctionService", appFunctionXmlFileName = "task_functions")
abstract class TaskFunctions : AppFunctionService() {
    /**
     * Gets all lists of the user, both lists of tasks and shopping lists.
     *
     * @return The lists.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true, isEnabled = false)
    suspend fun getLists(): List<AssistantList> = answer { it.lists() }

    /** Asks the switch each time, as Android may not have heard of it yet. */
    private suspend fun <T> answer(work: suspend (AssistantTasks) -> T): T {
        // Not App while Android makes its backup.
        val app = application as? App
        if (app == null || !app.settings.assistant.first()) {
            throw AppFunctionDisabledException("The user has not allowed assistants in the settings of cleartasks.")
        }
        return withContext(Dispatchers.Default) { work(app.assistantTasks) }
    }
}
