package eu.cleartasks.app.assistant

import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionAppUnknownException
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionDeniedException
import androidx.appfunctions.AppFunctionDisabledException
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import eu.cleartasks.app.App
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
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

    /**
     * Finds open tasks and open entries of shopping lists. Without any parameter it finds all of them. With a
     * date range, tasks without a due date are left out.
     *
     * @param listName The name of the list to look in. All lists if missing.
     * @param from The first due day. If missing, overdue tasks are found too.
     * @param to The last due day. If missing, there is no last day.
     * @param titleWords Words that the title has to contain, in any order.
     * @return The open tasks. They have no notes, as those are private to the user.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true, isEnabled = false)
    suspend fun findTasks(
        listName: String? = null,
        from: LocalDate? = null,
        to: LocalDate? = null,
        titleWords: String? = null,
    ): FoundTasks = answer { it.find(listName, from, to, titleWords) }

    /**
     * Creates a task. A task with a due date reminds the user.
     *
     * @param title What to do, without the date and time.
     * @param date The day it is due.
     * @param time The time of day it is due. Only together with a date.
     * @param note Further text for the user.
     * @param isImportant Whether the task is marked as important, which puts it on top. Not important if missing.
     * @param listName The name of the list of tasks it goes to. The default list of the user if missing.
     * @return The new task.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true, isEnabled = false)
    suspend fun createTask(
        title: String,
        date: LocalDate? = null,
        time: LocalTime? = null,
        note: String? = null,
        isImportant: Boolean = false,
        listName: String? = null,
    ): AssistantTask = answer { it.create(title, date, time, note, isImportant, listName) }

    /**
     * Puts things to buy on a shopping list. What is on the list already is not added twice.
     *
     * @param items The things to buy, one each, with their quantity if there is one, such as "2 l milk".
     * @param listName The name of the shopping list. Needed only if the user has several.
     * @return What was put on which list.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true, isEnabled = false)
    suspend fun addToShoppingList(items: List<String>, listName: String? = null): AddedItems =
        answer { it.addGoods(items, listName) }

    /**
     * Checks off one open task or entry of a shopping list. A recurring task moves on to its next date.
     *
     * @param id The id of the task, as returned by findTasks.
     * @param date The due day of the task, as returned by findTasks. Missing if it has none.
     * @param time The due time of the task, as returned by findTasks. Missing if it has none.
     * @return The task that was checked off.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true, isEnabled = false)
    suspend fun checkOffTask(id: Long, date: LocalDate? = null, time: LocalTime? = null): CheckedOffTask =
        answer { it.checkOff(id, date, time) }

    /**
     * Deletes one open task or entry of a shopping list. A recurring task is deleted with all its future dates.
     * The user gets a notification that can undo it; without notifications nothing is deleted. To complete a
     * task, checkOffTask is the right function.
     *
     * @param id The id of the task, as returned by findTasks.
     * @param date The due day of the task, as returned by findTasks. Missing if it has none.
     * @param time The due time of the task, as returned by findTasks. Missing if it has none.
     * @return The task that was deleted.
     */
    @AppFunctionDeclaration(isDescribedByKDoc = true, isEnabled = false)
    suspend fun deleteTask(id: Long, date: LocalDate? = null, time: LocalTime? = null): RemovedTask =
        answer { it.delete(id, date, time) }

    /** Asks the switch each time, as Android may not have heard of it yet. */
    private suspend fun <T> answer(work: suspend (AssistantTasks) -> T): T {
        // Not App while Android makes its backup.
        val app = application as? App
        if (app == null || !app.settings.assistant.first()) {
            throw AppFunctionDisabledException("The user has not allowed assistants in the settings of cleartasks.")
        }
        return try {
            withContext(Dispatchers.Default) { work(app.assistantTasks) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: NotUnderstood) {
            throw AppFunctionInvalidArgumentException(e.message)
        } catch (e: NotThere) {
            throw AppFunctionElementNotFoundException(e.message)
        } catch (e: NotAllowed) {
            throw AppFunctionDeniedException(e.message)
        } catch (_: Exception) {
            // Without its message, which could hold words of the user.
            throw AppFunctionAppUnknownException("Something went wrong in cleartasks.")
        }
    }
}
