package com.example.taskflow.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/**
 * CONCEPT: Advanced Room queries.
 * - One parameterised query handles search + filter + multi-column sort.
 * - Flow return types make every screen update itself when data changes.
 * - IGNORE conflict strategy + unique remoteId = idempotent network import.
 */
@Dao
interface TaskDao {

    @Query(
        """
        SELECT * FROM tasks
        WHERE (title LIKE '%' || :query || '%' OR description LIKE '%' || :query || '%')
          AND (:filter = 0 OR (:filter = 1 AND isDone = 0) OR (:filter = 2 AND isDone = 1))
        ORDER BY isDone ASC, priority DESC, createdAt DESC
        """
    )
    fun observe(query: String, filter: Int): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE id = :id")
    fun observeById(id: Long): Flow<Task?>

    @Query("SELECT * FROM tasks WHERE id = :id")
    suspend fun getById(id: Long): Task?

    @Query("SELECT COUNT(*) FROM tasks WHERE isDone = 0")
    fun observePendingCount(): Flow<Int>

    @Query("SELECT COUNT(*) FROM tasks WHERE isDone = 0")
    suspend fun pendingCount(): Int

    @Insert
    suspend fun insert(task: Task): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(tasks: List<Task>): List<Long>

    @Update
    suspend fun update(task: Task)

    @Query("UPDATE tasks SET isDone = 1 WHERE id = :id")
    suspend fun markDone(id: Long)

    @Delete
    suspend fun delete(task: Task)
}
