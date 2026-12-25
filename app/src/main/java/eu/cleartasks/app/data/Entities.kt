package eu.cleartasks.app.data

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import eu.cleartasks.app.core.Due
import eu.cleartasks.app.core.ListColor
import eu.cleartasks.app.core.ListKind
import eu.cleartasks.app.core.SortOrder
import eu.cleartasks.app.core.Subtask
import eu.cleartasks.app.core.Task
import eu.cleartasks.app.core.TaskList
import eu.cleartasks.app.core.parseRRule
import eu.cleartasks.app.core.shopping.Department
import eu.cleartasks.app.core.shopping.Good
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
    @ColumnInfo(defaultValue = "'TASKS'") val kind: String,
    /** Names with commas between them; empty for the usual order. */
    @ColumnInfo(defaultValue = "''") val departments: String,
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
    /** With spaces between them, which no tag contains. */
    @ColumnInfo(defaultValue = "''") val tags: String,
    val department: String?,
)

@Entity(
    tableName = "subtasks",
    indices = [Index("taskId")],
    foreignKeys = [
        ForeignKey(
            entity = TaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class SubtaskEntity(
    @PrimaryKey val uid: String,
    val taskId: Long,
    val title: String,
    val position: Int,
    val createdAt: Long,
    val modifiedAt: Long,
    val completedAt: Long?,
)

data class TaskWithSubtasks(
    @Embedded val task: TaskEntity,
    @Relation(parentColumn = "id", entityColumn = "taskId") val subtasks: List<SubtaskEntity>,
)

/** A good that has been on a shopping list. */
@Entity(tableName = "goods")
data class GoodEntity(
    @PrimaryKey val key: String,
    val name: String,
    val department: String?,
    val enteredAt: Long,
    val boughtAt: Long?,
    val forgotten: Boolean,
)

fun TaskList.toEntity() = ListEntity(
    id = id,
    uid = uid,
    name = name,
    sortOrder = sortOrder.name,
    createdAt = createdAt.toEpochMilli(),
    color = color?.name,
    kind = kind.name,
    departments = departments.stored(),
)

/** Empty for the usual order. */
internal fun List<Department>.stored(): String =
    if (this == Department.entries) "" else joinToString(",") { it.name }

private fun departmentOf(name: String?) = Department.entries.firstOrNull { it.name == name }

/** The departments called [names], and after them the others in the usual order. */
fun departmentsOf(names: String): List<Department> =
    (names.split(",").mapNotNull(::departmentOf) + Department.entries).distinct()

/** A colour that this version does not know is none. */
fun ListEntity.toTaskList() = TaskList(
    id = id,
    uid = uid,
    name = name,
    sortOrder = SortOrder.valueOf(sortOrder),
    createdAt = Instant.ofEpochMilli(createdAt),
    color = ListColor.entries.firstOrNull { it.name == color },
    kind = ListKind.valueOf(kind),
    departments = departmentsOf(departments),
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
    tags = tags.joinToString(" "),
    department = department?.name,
)

/** The subtasks of the task that is stored as [taskId]. */
fun Task.subtaskEntities(taskId: Long): List<SubtaskEntity> = subtasks.mapIndexed { index, it ->
    SubtaskEntity(
        uid = it.uid,
        taskId = taskId,
        title = it.title,
        position = index,
        createdAt = it.createdAt.toEpochMilli(),
        modifiedAt = it.modifiedAt.toEpochMilli(),
        completedAt = it.completedAt?.toEpochMilli(),
    )
}

private fun SubtaskEntity.toSubtask() = Subtask(
    uid = uid,
    title = title,
    completedAt = completedAt?.let(Instant::ofEpochMilli),
    createdAt = Instant.ofEpochMilli(createdAt),
    modifiedAt = Instant.ofEpochMilli(modifiedAt),
)

fun TaskWithSubtasks.toTask(): Task =
    task.toTask().copy(subtasks = subtasks.sortedBy { it.position }.map { it.toSubtask() })

fun Good.toEntity() =
    GoodEntity(key, name, department?.name, enteredAt.toEpochMilli(), boughtAt?.toEpochMilli(), forgotten)

fun GoodEntity.toGood() = Good(
    key = key,
    name = name,
    department = departmentOf(department),
    enteredAt = Instant.ofEpochMilli(enteredAt),
    boughtAt = boughtAt?.let(Instant::ofEpochMilli),
    forgotten = forgotten,
)

/** Without its subtasks, which are rows of their own. */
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
    tags = tagsOf(tags),
    department = departmentOf(department),
)

internal fun tagsOf(stored: String): List<String> = stored.split(" ").filter { it.isNotEmpty() }
