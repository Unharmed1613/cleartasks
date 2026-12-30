package eu.cleartasks.app.core

import java.text.Collator
import java.time.LocalDateTime

/** The user's own order. Tasks without a position have not been placed yet and stand on top, newest first. */
internal val byPosition: Comparator<Task> =
    compareBy<Task, Long?>(nullsFirst()) { it.position }
        .thenByDescending { task -> task.createdAt.takeIf { task.position == null } }
        .thenBy { it.id }

/**
 * The tasks with positions from [first] on, so that they look the same in the user's own order as
 * in [order]. The star does not count: a task that loses it goes to where [order] has it.
 */
fun List<Task>.placedAsShown(
    order: SortOrder, collator: Collator, now: LocalDateTime, first: Long = 0,
): List<Task> = sortedWith(order.comparator(collator, now))
    .mapIndexed { index, task -> task.copy(position = first + index) }

/**
 * The open task [id] next to its [neighbour], among all tasks of a list. Returns those whose
 * position changes, or null where the move means nothing: one of the two is gone or done, or only
 * one is important. Important tasks and the others share one order, in which a move leaves the
 * places of the other group, and those of done tasks, as they are.
 */
fun List<Task>.moved(id: Long, neighbour: Long, below: Boolean): List<Task>? {
    fun open(id: Long) = firstOrNull { it.id == id && it.completedAt == null }
    val task = open(id) ?: return null
    val next = open(neighbour) ?: return null
    if (task == next || task.important != next.important) return null

    val all = sortedWith(byPosition)
    val slots = all.indices.filter { all[it].completedAt == null && all[it].important == task.important }
    val before = slots.map { all[it] }
    val after = (before - task).toMutableList()
    after.add(after.indexOf(next) + if (below) 1 else 0, task)
    if (after == before) return null

    val arranged = all.toMutableList()
    slots.forEachIndexed { index, slot -> arranged[slot] = after[index] }
    return arranged.withIndex().filter { (index, it) -> it.position != index.toLong() }
        .map { (index, it) -> it.copy(position = index.toLong()) }
}

/**
 * The same under headings, which stay where they are: [moved] is under that of the task [beside]
 * that it has passed last, or its own as long as there is none.
 */
fun List<SectionOfTasks>.arrangedAs(order: List<Long>, held: Long?, moved: Long?, beside: Long?): List<SectionOfTasks> {
    val home = flatMap { (section, tasks) -> tasks.map { it.id to section } }.toMap()
    val arranged = flatMap { it.tasks }.arrangedAs(order, held).groupBy {
        if (it.id == moved) home[beside] ?: home[moved] else home[it.id]
    }
    return map { it.copy(tasks = arranged[it.section].orEmpty()) }
}

/**
 * The tasks as they are shown while [held] is dragged: in [order], which may be out of date. New
 * ones stand before the task they now come before, other than [held], whose place says nothing.
 * Important ones stay on top.
 */
fun List<Task>.arrangedAs(order: List<Long>, held: Long? = null): List<Task> {
    val byId = associateBy { it.id }
    val known = order.toSet()
    val arranged = order.mapNotNull(byId::get).toMutableList()
    forEachIndexed { index, task ->
        if (task.id in known) return@forEachIndexed
        val next = subList(index + 1, size).firstOrNull { it.id in known && it.id != held }
        arranged.add(if (next == null) arranged.size else arranged.indexOf(next), task)
    }
    return arranged.sortedByDescending { it.important }
}
