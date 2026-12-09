package com.example.taskflow.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * CONCEPT: Room database with a schema MIGRATION.
 * Version 1 was the schema of the first app (id, title, description, isDone, createdAt).
 * Version 2 adds priority + remoteId without losing any existing rows.
 * The instance itself is created and provided as a singleton by Hilt (see di/AppModule).
 */
@Database(entities = [Task::class], version = 2, exportSchema = false)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao

    companion object {
        const val NAME = "taskflow.db"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE tasks ADD COLUMN priority INTEGER NOT NULL DEFAULT 1")
                db.execSQL("ALTER TABLE tasks ADD COLUMN remoteId INTEGER")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_tasks_remoteId ON tasks(remoteId)")
            }
        }
    }
}
