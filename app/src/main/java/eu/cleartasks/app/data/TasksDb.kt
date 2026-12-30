package eu.cleartasks.app.data

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [ListEntity::class, TaskEntity::class, SubtaskEntity::class, GoodEntity::class],
    version = 6,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6),
    ],
)
abstract class TasksDb : RoomDatabase() {
    abstract fun lists(): ListDao
    abstract fun tasks(): TaskDao
    abstract fun goods(): GoodDao
}
