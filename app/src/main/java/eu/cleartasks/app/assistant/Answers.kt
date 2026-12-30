package eu.cleartasks.app.assistant

import androidx.appfunctions.AppFunctionSerializable
import java.time.LocalDate
import java.time.LocalTime

// What assistants get to see. The comments of the classes and their properties are handed to them as descriptions.

/** A list of the user. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantList(
    /** The name of the list. */
    val name: String,
    /** Whether it is a shopping list, which holds things to buy instead of tasks. */
    val isShoppingList: Boolean,
)

/** A step of a task. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantSubtask(
    /** What to do. */
    val title: String,
    /** Whether it is done already. */
    val isDone: Boolean,
)

/** An open task, or an open entry of a shopping list. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantTask(
    /** Identifies the task when it is checked off or deleted. */
    val id: Long,
    /** What to do or to buy. */
    val title: String,
    /** The day it is due, if any. */
    val date: LocalDate?,
    /** The time of day it is due, if any. */
    val time: LocalTime?,
    /** The name of the list it is on. */
    val listName: String,
    /** Whether the user has marked it as important. */
    val isImportant: Boolean,
    /** Its steps, in their order. */
    val subtasks: List<AssistantSubtask>,
)

/** The open tasks that were looked for. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class FoundTasks(
    /** At most 50 tasks, important ones first and then by due date. */
    val tasks: List<AssistantTask>,
    /** How many tasks there are in all. More than are returned here if there are more than 50. */
    val totalCount: Int,
)

/** What has been put on a shopping list. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AddedItems(
    /** The name of the shopping list. */
    val listName: String,
    /** The items, one each. */
    val items: List<String>,
)

/** A task that has been checked off. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class CheckedOffTask(
    /** The title of the task. */
    val title: String,
    /** The day a recurring task is due next. Missing if the task is done for good. */
    val nextDate: LocalDate?,
    /** The time of day a recurring task is due next, if any. */
    val nextTime: LocalTime?,
)

/** A task that has been deleted. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class RemovedTask(
    /** The title of the task. */
    val title: String,
)
