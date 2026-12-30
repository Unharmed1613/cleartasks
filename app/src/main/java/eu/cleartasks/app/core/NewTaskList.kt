package eu.cleartasks.app.core

/** The user's default list, else the one opened last, else the first; only lists for tasks. */
fun listForNewTask(lists: List<TaskList>, defaultId: Long?, lastId: Long?): TaskList? {
    val forTasks = lists.filter { it.kind == ListKind.TASKS }
    return forTasks.firstOrNull { it.id == defaultId }
        ?: forTasks.firstOrNull { it.id == lastId }
        ?: forTasks.firstOrNull()
}
