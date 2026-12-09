package com.example.taskflow.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.TypeConverter

/**
 * CONCEPT: Room entity, version 2 of the schema.
 * New in 2.0: [priority] (stored through a TypeConverter) and [remoteId]
 * (links a row to a task imported from the REST API, unique so re-imports never duplicate).
 */
@Entity(
    tableName = "tasks",
    indices = [Index(value = ["remoteId"], unique = true)]
)
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String = "",
    val isDone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    @ColumnInfo(defaultValue = "1") val priority: Priority = Priority.MEDIUM,
    val remoteId: Long? = null
)

enum class Priority(val level: Int, val label: String) {
    LOW(0, "Low"), MEDIUM(1, "Medium"), HIGH(2, "High");

    companion object {
        fun fromLevel(level: Int) = entries.firstOrNull { it.level == level } ?: MEDIUM
    }
}

enum class TaskFilter(val label: String) { ALL("All"), PENDING("Pending"), DONE("Done") }

/** CONCEPT: TypeConverter - teaches Room how to store a type it doesn't know. */
class Converters {
    @TypeConverter fun fromPriority(priority: Priority): Int = priority.level
    @TypeConverter fun toPriority(level: Int): Priority = Priority.fromLevel(level)
}
