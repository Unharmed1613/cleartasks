package eu.cleartasks.app.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [ListEntity::class, TaskEntity::class], version = 1)
abstract class TasksDb : RoomDatabase() {
    abstract fun lists(): ListDao
    abstract fun tasks(): TaskDao
}
