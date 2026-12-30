package eu.cleartasks.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Queries that change rows return how many they changed. */
@Dao
interface ListDao {
    @Query("SELECT * FROM lists ORDER BY createdAt, id")
    fun all(): Flow<List<ListEntity>>

    @Query("SELECT COUNT(*) FROM lists WHERE kind = 'TASKS'")
    suspend fun countForTasks(): Int

    @Query("SELECT kind FROM lists WHERE id = :id")
    suspend fun kind(id: Long): String?

    @Query("UPDATE lists SET departments = :departments WHERE id = :id AND departments != :departments")
    suspend fun setDepartments(id: Long, departments: String): Int

    @Query("SELECT EXISTS(SELECT 1 FROM lists WHERE id = :id)")
    suspend fun exists(id: Long): Boolean

    @Insert
    suspend fun insert(list: ListEntity): Long

    @Update
    suspend fun update(list: ListEntity)

    @Query("UPDATE lists SET name = :name WHERE id = :id AND name != :name")
    suspend fun rename(id: Long, name: String): Int

    @Query("UPDATE lists SET sortOrder = :sortOrder WHERE id = :id AND sortOrder != :sortOrder")
    suspend fun setSortOrder(id: Long, sortOrder: String): Int

    @Query("SELECT sortOrder FROM lists WHERE id = :id")
    suspend fun sortOrder(id: Long): String?

    @Query("UPDATE lists SET color = :color WHERE id = :id AND color IS NOT :color")
    suspend fun setColor(id: Long, color: String?): Int

    @Query("DELETE FROM lists WHERE id = :id")
    suspend fun delete(id: Long): Int
}

private const val OF_TASK_LISTS = "listId IN (SELECT id FROM lists WHERE kind = 'TASKS')"

private const val TO_BE_REMINDED_OF = "completedAt IS NULL AND dueDate IS NOT NULL AND remind = 1"

@Dao
interface TaskDao {
    @Transaction
    @Query("SELECT * FROM tasks ORDER BY id")
    fun all(): Flow<List<TaskWithSubtasks>>

    @Transaction
    @Query("SELECT * FROM tasks WHERE listId = :listId ORDER BY id")
    fun inList(listId: Long): Flow<List<TaskWithSubtasks>>

    @Transaction
    @Query("SELECT * FROM tasks WHERE completedAt IS NULL AND dueDate IS NOT NULL ORDER BY id")
    fun openWithDue(): Flow<List<TaskWithSubtasks>>

    /** As they are stored, for each task that has any. */
    @Query("SELECT tags FROM tasks WHERE tags != ''")
    fun tags(): Flow<List<String>>

    @Transaction
    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun get(id: Long): TaskWithSubtasks?

    @Query("SELECT EXISTS(SELECT 1 FROM tasks WHERE uid = :uid)")
    suspend fun exists(uid: String): Boolean

    @Query("SELECT COUNT(*) FROM tasks WHERE listId = :listId")
    suspend fun count(listId: Long): Int

    /** Not yet dealt with. */
    @Transaction
    @Query("SELECT * FROM tasks WHERE $TO_BE_REMINDED_OF AND reminded = 0 ORDER BY id")
    suspend fun notReminded(): List<TaskWithSubtasks>

    /** Not yet dealt with, or of a kind that can be reminded of again. */
    @Transaction
    @Query(
        "SELECT * FROM tasks WHERE $TO_BE_REMINDED_OF AND " +
            "(reminded = 0 OR snoozedUntil IS NULL AND (important = 1 OR rrule IS NOT NULL)) ORDER BY id",
    )
    suspend fun remindable(): List<TaskWithSubtasks>

    /** What has been dealt with counts from [now], unless it counts from an earlier moment already. */
    @Query(
        "UPDATE tasks SET remindedAt = :now WHERE $TO_BE_REMINDED_OF AND reminded = 1 " +
            "AND (remindedAt IS NULL OR remindedAt > :now)",
    )
    suspend fun startCounting(now: Long)

    @Query("UPDATE tasks SET remindedAt = NULL WHERE completedAt IS NULL AND remindedAt IS NOT NULL")
    suspend fun countAnew()

    @Insert
    suspend fun insert(task: TaskEntity): Long

    @Update
    suspend fun update(task: TaskEntity)

    @Query("SELECT * FROM subtasks WHERE taskId = :taskId ORDER BY position")
    suspend fun subtasks(taskId: Long): List<SubtaskEntity>

    @Insert
    suspend fun insertSubtasks(subtasks: List<SubtaskEntity>)

    @Query("DELETE FROM subtasks WHERE taskId = :taskId")
    suspend fun deleteSubtasks(taskId: Long)

    /** Only while the task is still the one that was to be reminded of. */
    @Query(
        "UPDATE tasks SET reminded = 1 WHERE id = :id AND dueDate IS :dueDate " +
            "AND dueTime IS :dueTime AND remind = 1 AND completedAt IS NULL",
    )
    suspend fun markReminded(id: Long, dueDate: String?, dueTime: String?)

    /** As [markReminded], for a reminder that has been shown, unless it was snoozed meanwhile. */
    @Query(
        "UPDATE tasks SET reminded = 1, shown = 1, snoozedUntil = NULL, remindedAt = :now WHERE id = :id " +
            "AND dueDate IS :dueDate AND dueTime IS :dueTime AND snoozedUntil IS :snoozedUntil " +
            "AND remind = 1 AND completedAt IS NULL",
    )
    suspend fun markShown(id: Long, dueDate: String?, dueTime: String?, snoozedUntil: Long?, now: Long)

    /** Open, without a time, to be reminded of, dealt with but never shown. */
    @Transaction
    @Query(
        "SELECT * FROM tasks WHERE completedAt IS NULL AND dueDate IS NOT NULL " +
            "AND dueTime IS NULL AND remind = 1 AND reminded = 1 AND shown = 0 ORDER BY id",
    )
    suspend fun passedUnshown(): List<TaskWithSubtasks>

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun delete(id: Long): Int

    @Query("DELETE FROM tasks WHERE listId = :listId AND completedAt IS NOT NULL")
    suspend fun deleteDone(listId: Long): Int

    @Query("SELECT MIN(position) FROM tasks WHERE listId = :listId")
    suspend fun topPosition(listId: Long): Long?

    @Query("UPDATE tasks SET position = :position WHERE id = :id")
    suspend fun setPosition(id: Long, position: Long?)

    @Query("SELECT COUNT(*) FROM tasks WHERE completedAt < :moment AND $OF_TASK_LISTS")
    suspend fun countDoneBefore(moment: Long): Int

    @Query("DELETE FROM tasks WHERE completedAt < :moment AND $OF_TASK_LISTS")
    suspend fun deleteDoneBefore(moment: Long): Int
}

@Dao
interface GoodDao {
    @Query("SELECT * FROM goods")
    fun all(): Flow<List<GoodEntity>>

    @Upsert
    suspend fun put(good: GoodEntity)

    @Query("DELETE FROM goods WHERE `key` = :key")
    suspend fun delete(key: String)

    @Query("UPDATE goods SET forgotten = 1 WHERE `key` = :key")
    suspend fun forget(key: String)
}
