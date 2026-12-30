package eu.cleartasks.app.assistant

import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.data.TaskRepository
import kotlinx.coroutines.flow.first

/** What an assistant can do with the tasks. Notes are never handed out. */
class AssistantTasks(private val repository: TaskRepository) {
    suspend fun lists(): List<AssistantList> =
        repository.lists.first().map { AssistantList(it.name, it.kind == ListKind.SHOPPING) }
}
