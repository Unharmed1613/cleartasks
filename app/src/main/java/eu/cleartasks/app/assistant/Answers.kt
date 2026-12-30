package eu.cleartasks.app.assistant

import androidx.appfunctions.AppFunctionSerializable

// What assistants get to see. The comments of the classes and their properties are handed to them as descriptions.

/** A list of the user. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AssistantList(
    /** The name of the list. */
    val name: String,
    /** Whether it is a shopping list, which holds things to buy instead of tasks. */
    val isShoppingList: Boolean,
)
