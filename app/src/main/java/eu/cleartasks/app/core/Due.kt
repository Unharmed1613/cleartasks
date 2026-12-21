package eu.cleartasks.app.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class Due(val date: LocalDate, val time: LocalTime? = null)

/** Without a time a task is overdue once its day has passed, with a time from that moment on. */
fun Due.isOverdue(now: LocalDateTime): Boolean =
    if (time == null) date < now.toLocalDate() else date.atTime(time) <= now
