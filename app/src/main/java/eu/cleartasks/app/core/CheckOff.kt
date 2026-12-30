package eu.cleartasks.app.core

import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime

/** When [task] is to be reminded of; null without a due date, with reminding off or once done. */
fun reminderAt(task: Task, defaultTime: LocalTime): LocalDateTime? {
    val due = task.due
    if (due == null || !task.remind || task.completedAt != null) return null
    return due.date.atTime(due.time ?: defaultTime)
}

/** [task] is what the checked-off task has become, [doneCopy] the record a recurring one leaves. */
data class CheckOffResult(val task: Task, val doneCopy: Task?)

/**
 * A recurring task stays open and moves to its next date. Any other task is done, and so is a
 * recurring one without a next date, which is a one-off task from then on.
 */
fun checkOff(task: Task, now: ZonedDateTime, newUid: () -> String): CheckOffResult {
    val instant = now.toInstant()
    val done = task.copy(
        completedAt = instant, modifiedAt = instant, snoozedUntil = null, subtasks = task.subtasks.allDone(instant),
    )
    val (due, recurrence) = task.due?.let { task.recurrence?.checkedOff(it, now.toLocalDateTime()) }
        ?: return CheckOffResult(done.copy(recurrence = null), doneCopy = null)

    return CheckOffResult(
        task = task.copy(
            due = due,
            recurrence = recurrence,
            reminded = false,
            shown = false,
            modifiedAt = instant,
            snoozedUntil = null,
            remindedAt = null,
            subtasks = task.subtasks.allOpen(instant),
        ),
        doneCopy = done.copy(
            id = 0,
            uid = newUid(),
            recurrence = null,
            createdAt = instant,
            remindedAt = null,
            subtasks = done.subtasks.map { it.copy(uid = newUid()) },
        ),
    )
}

/**
 * A done task made open again. A reminder that has been shown does not come again, and one whose
 * time has passed is not made up for.
 */
fun reopen(done: Task, now: ZonedDateTime, defaultTime: LocalTime): Task {
    val open = done.copy(completedAt = null, modifiedAt = now.toInstant(), remindedAt = null)
    val reminder = reminderAt(open, defaultTime)
    return open.copy(reminded = open.shown || reminder != null && reminder <= now.toLocalDateTime())
}
