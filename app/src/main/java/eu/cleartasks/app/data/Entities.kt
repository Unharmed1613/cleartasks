package eu.cleartasks.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.parseRRule
import eu.cleartasks.app.core.toRRule
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

@Entity(tableName = "lists", indices = [Index("uid", unique = true)])
data class ListEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val uid: String,
    val name: String,
    val sortOrder: String,
    val createdAt: Long,
    val color: String?,
)

/** Dates and times are ISO texts, moments are milliseconds since the epoch. */
@Entity(
    tableName = "tasks",
    indices = [Index("uid", unique = true), Index("listId")],
    foreignKeys = [
        ForeignKey(
            entity = ListEntity::class,
            parentColumns = ["id"],
            childColumns = ["listId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long,
    val uid: String,
    val listId: Long,
    val title: String,
    val dueDate: String?,
    val dueTime: String?,
    val rrule: String?,
    val remind: Boolean,
    val reminded: Boolean,
    val shown: Boolean,
    val createdAt: Long,
    val modifiedAt: Long,
    val completedAt: Long?,
    @ColumnInfo(defaultValue = "0") val important: Boolean,
    @ColumnInfo(defaultValue = "''") val note: String,
    val snoozedUntil: Long?,
    val position: Long?,
)

fun TaskList.toEntity() =
    ListEntity(id, uid, name, sortOrder.name, createdAt.toEpochMilli(), color?.name)

/** A colour that this version does not know is none. */
fun ListEntity.toTaskList() = TaskList(
    id = id,
    uid = uid,
    name = name,
    sortOrder = SortOrder.valueOf(sortOrder),
    createdAt = Instant.ofEpochMilli(createdAt),
    color = ListColor.entries.firstOrNull { it.name == color },
)

fun Task.toEntity() = TaskEntity(
    id = id,
    uid = uid,
    listId = listId,
    title = title,
    dueDate = due?.date?.toString(),
    dueTime = due?.time?.toString(),
    rrule = recurrence?.toRRule(),
    remind = remind,
    reminded = reminded,
    shown = shown,
    createdAt = createdAt.toEpochMilli(),
    modifiedAt = modifiedAt.toEpochMilli(),
    completedAt = completedAt?.toEpochMilli(),
    important = important,
    note = note,
    snoozedUntil = snoozedUntil?.toEpochMilli(),
    position = position,
)

fun TaskEntity.toTask() = Task(
    id = id,
    uid = uid,
    listId = listId,
    title = title,
    due = dueDate?.let { Due(LocalDate.parse(it), dueTime?.let(LocalTime::parse)) },
    recurrence = rrule?.let(::parseRRule),
    remind = remind,
    reminded = reminded,
    shown = shown,
    createdAt = Instant.ofEpochMilli(createdAt),
    modifiedAt = Instant.ofEpochMilli(modifiedAt),
    completedAt = completedAt?.let(Instant::ofEpochMilli),
    important = important,
    note = note,
    snoozedUntil = snoozedUntil?.let(Instant::ofEpochMilli),
    position = position,
)
