package eu.cleartasks.app.data

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ListEntity::class, TaskEntity::class],
    version = 2,
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class TasksDb : RoomDatabase() {
    abstract fun lists(): ListDao
    abstract fun tasks(): TaskDao
}
