package eu.cleartasks.app.core

import java.time.Instant
import java.time.ZonedDateTime

/** After how many days done tasks go by themselves. */
enum class CleanUp(val days: Int?) { OFF(null), DAYS_7(7), DAYS_30(30), DAYS_90(90) }

/** What was done before this moment goes; null for nothing. Counted are the days of the calendar. */
fun CleanUp.before(now: ZonedDateTime): Instant? =
    days?.let { now.toLocalDate().minusDays(it - 1L).atStartOfDay(now.zone).toInstant() }
