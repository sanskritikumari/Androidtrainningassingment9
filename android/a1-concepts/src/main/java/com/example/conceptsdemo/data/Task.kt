package com.example.conceptsdemo.data

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * CONCEPT: Room @Entity = one table in the SQLite database.
 */
@Entity(tableName = "tasks")
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val description: String,
    val isDone: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)
