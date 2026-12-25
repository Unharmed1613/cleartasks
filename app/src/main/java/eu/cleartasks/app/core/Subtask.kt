package eu.cleartasks.app.core

import java.time.Instant

/** A step of a [Task]. Its place is that in [Task.subtasks]. */
data class Subtask(
    val uid: String,
    val title: String,
    val completedAt: Instant? = null,
    val createdAt: Instant,
    val modifiedAt: Instant,
)
