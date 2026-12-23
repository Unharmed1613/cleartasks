package eu.cleartasks.app.core

import java.time.Instant
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime

/** The reminders to show now, the earliest first, and when the next one is due. */
data class ReminderPlan(val showNow: List<Task>, val nextAt: Instant?)

/**
 * A due date is local time and compared as such. A snoozed reminder comes at a fixed moment
 * instead, so that an hour stays an hour when the clocks change.
 */
fun planReminders(tasks: List<Task>, defaultTime: LocalTime, now: ZonedDateTime): ReminderPlan {
    val localNow = now.toLocalDateTime()
    val pending = tasks.filterNot { it.reminded }
        .mapNotNull { task -> reminderAt(task, defaultTime)?.let { task to it } }
    val (passed, coming) = pending.partition { (task, at) ->
        task.snoozedUntil?.let { it <= now.toInstant() } ?: (at <= localNow)
    }
    return ReminderPlan(
        showNow = passed
            .sortedBy { (task, at) -> task.snoozedUntil?.atZone(now.zone)?.toLocalDateTime() ?: at }
            .map { (task, _) -> task },
        nextAt = coming.minOfOrNull { (task, at) -> task.snoozedUntil ?: alarmInstant(at, now) },
    )
}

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
