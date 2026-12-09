package com.example.conceptsdemo.data

import android.content.Context
import kotlinx.coroutines.flow.Flow

/**
 * CONCEPT: Repository pattern. A single source of truth that hides WHERE data
 * comes from (here Room; could also be a network API) from the UI layer.
 */
class TaskRepository(context: Context) {
    private val dao = AppDatabase.get(context).taskDao()

    val tasks: Flow<List<Task>> = dao.observeAll()

    suspend fun get(id: Long) = dao.getById(id)
    suspend fun pendingCount() = dao.pendingCount()
    suspend fun add(title: String, description: String) =
        dao.insert(Task(title = title, description = description))
    suspend fun update(task: Task) = dao.update(task)
    suspend fun delete(task: Task) = dao.delete(task)
    suspend fun restore(task: Task) = dao.insert(task)
}
