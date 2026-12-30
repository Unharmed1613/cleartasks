package eu.cleartasks.app.core

import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime

/** The reminders to show now, the earliest first, and when the next one is due. */
data class ReminderPlan(val showNow: List<Task>, val nextAt: Instant?)

/**
 * A due date is local time and compared as such. A snoozed reminder comes at a fixed moment
 * instead, so that an hour stays an hour when the clocks change; so does one that comes again.
 */
fun planReminders(
    tasks: List<Task>,
    defaultTime: LocalTime,
    now: ZonedDateTime,
    again: RemindAgain = RemindAgain.OFF,
): ReminderPlan {
    val localNow = now.toLocalDateTime()
    val instant = now.toInstant()
    // Each with its fixed moment, if it has one, and its local time.
    val pending = tasks.mapNotNull { task ->
        val moment = if (task.reminded) remindAgainAt(task, defaultTime, again, now.zone) ?: return@mapNotNull null
            else task.snoozedUntil
        val due = reminderAt(task, defaultTime) ?: return@mapNotNull null
        Pending(task, moment, moment?.atZone(now.zone)?.toLocalDateTime() ?: due)
    }
    val (passed, coming) = pending.partition { it.moment?.let { at -> at <= instant } ?: (it.at <= localNow) }
    val showNow = passed.sortedBy { it.at }.map { it.task }
    // Nobody else sets the alarm for the second reminder once the first is shown.
    val after = showNow.mapNotNull {
        val shown = it.copy(reminded = true, snoozedUntil = null, remindedAt = instant)
        remindAgainAt(shown, defaultTime, again, now.zone)
    }
    return ReminderPlan(showNow, (coming.map { it.moment ?: alarmInstant(it.at, now) } + after).minOrNull())
}

private class Pending(val task: Task, val moment: Instant?, val at: LocalDateTime)

/**
 * The moment to wake up for the local time [at], which lies after [now].
 *
 * A time the clocks skip in spring is reached when they jump. Any later moment would hold back a
 * reminder that is due right after the gap. In the hour that happens twice when the clocks go back,
 * the first occurrence may have passed already; an alarm set for it would go off at once, again and
 * again.
 */
fun alarmInstant(at: LocalDateTime, now: ZonedDateTime): Instant {
    val transition = now.zone.rules.getTransition(at)
    if (transition != null && transition.isGap) return transition.instant
    val first = at.atZone(now.zone)
    return (if (first.isAfter(now)) first else first.withLaterOffsetAtOverlap()).toInstant()
}
