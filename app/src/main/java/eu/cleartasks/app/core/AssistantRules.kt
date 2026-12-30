package eu.cleartasks.app.core

import java.time.LocalDate

/** So many tasks an assistant gets at once. */
const val MAX_FOUND = 50

/** The lists an assistant can mean by [name]: those of exactly this name, else those that differ in case only. */
fun listsCalled(name: String, lists: List<TaskList>): List<TaskList> {
    val wanted = name.trim()
    return lists.filter { it.name.trim() == wanted }
        .ifEmpty { lists.filter { it.name.trim().equals(wanted, ignoreCase = true) } }
}

/** What an assistant looks for; null for anything. A range leaves out tasks without a date. */
data class Wanted(
    val listId: Long? = null,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val words: String? = null,
)

/** The open ones of [tasks] that are [wanted], important ones first and then by due date. */
fun openTasks(tasks: List<Task>, wanted: Wanted): List<Task> = tasks.filter { task ->
    val date = task.due?.date
    task.completedAt == null &&
        (wanted.listId == null || task.listId == wanted.listId) &&
        (wanted.from == null || date != null && date >= wanted.from) &&
        (wanted.to == null || date != null && date <= wanted.to) &&
        (wanted.words == null || titleMatches(task.title, wanted.words))
}.sortedWith(importantFirst.then(byDue))
