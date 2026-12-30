package eu.cleartasks.app.core

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** How long after a reminder of an important task the next one comes; null for no fixed interval. */
enum class RemindAgain(val every: Duration?) {
    OFF(null),
    TEN_MINUTES(Duration.ofMinutes(10)),
    HALF_HOUR(Duration.ofMinutes(30)),
    HOUR(Duration.ofHours(1)),

    /** On the next day, at the time of the task. */
    DAILY(null),
}

/**
 * When a task that has been reminded of is to be reminded of again; null for never. An important task
 * comes again as [again] says, a recurring one at its next date, although it stays due at the old one.
 * Neither comes before the task is due, which lies ahead again once the clock has been set back.
 */
fun remindAgainAt(task: Task, defaultTime: LocalTime, again: RemindAgain, zone: ZoneId): Instant? {
    val due = task.due ?: return null
    val last = task.remindedAt?.atZone(zone) ?: return null
    if (!task.reminded || task.snoozedUntil != null) return null
    val first = reminderAt(task, defaultTime) ?: return null

    val time = due.time ?: defaultTime
    val important = when {
        !task.important || again == RemindAgain.OFF -> null
        first > last.toLocalDateTime() -> alarmInstant(first, last)
        again == RemindAgain.DAILY -> alarmInstant(last.toLocalDate().plusDays(1).atTime(time), last)
        else -> again.every?.let { last.toInstant() + it }
    }
    val recurring = task.recurrence?.advanced(Due(due.date, time), last.toLocalDateTime())
        ?.let { (next, _) -> alarmInstant(next.date.atTime(time), last) }
    return listOfNotNull(important, recurring).minOrNull()
}
