package com.example.taskflow.data

import com.example.taskflow.data.local.Priority
import com.example.taskflow.data.local.Task
import com.example.taskflow.data.local.TaskDao
import com.example.taskflow.data.local.TaskFilter
import com.example.taskflow.data.remote.TodoApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * CONCEPT: Repository as an INTERFACE.
 * ViewModels, the Worker and the Service depend on this abstraction, so unit tests can
 * swap in a fake (see FakeTaskRepository in src/test) and Hilt binds the real one.
 */
interface TaskRepository {
    fun observeTasks(query: String, filter: TaskFilter): Flow<List<Task>>
    fun observeTask(id: Long): Flow<Task?>
    fun observePendingCount(): Flow<Int>
    suspend fun getTask(id: Long): Task?
    suspend fun pendingCount(): Int
    suspend fun save(task: Task): Long
    suspend fun toggleDone(task: Task)
    suspend fun markDone(id: Long)
    suspend fun delete(task: Task)
    suspend fun restore(task: Task)
    /** Downloads tasks from the REST API into Room. Returns how many NEW tasks were added. */
    suspend fun importFromNetwork(limit: Int = 10): Result<Int>
}

/**
 * CONCEPT: Offline-first data flow.
 * Network results are written into Room; the UI only ever observes Room.
 * So the list works offline, and a sync simply "appears" in the list.
 */
@Singleton
class DefaultTaskRepository @Inject constructor(
    private val dao: TaskDao,
    private val api: TodoApi
) : TaskRepository {

    override fun observeTasks(query: String, filter: TaskFilter) =
        dao.observe(query, filter.ordinal)

    override fun observeTask(id: Long) = dao.observeById(id)
    override fun observePendingCount() = dao.observePendingCount()
    override suspend fun getTask(id: Long) = dao.getById(id)
    override suspend fun pendingCount() = dao.pendingCount()

    override suspend fun save(task: Task): Long =
        if (task.id == 0L) dao.insert(task) else { dao.update(task); task.id }

    override suspend fun toggleDone(task: Task) = dao.update(task.copy(isDone = !task.isDone))
    override suspend fun markDone(id: Long) = dao.markDone(id)
    override suspend fun delete(task: Task) = dao.delete(task)
    override suspend fun restore(task: Task) { dao.insert(task) }

    override suspend fun importFromNetwork(limit: Int): Result<Int> = try {
        val remote = api.getTodos(limit)
        val rowIds = dao.insertAll(remote.map { dto ->
            Task(
                title = dto.title.replaceFirstChar { it.uppercase() },
                description = "Imported from the cloud (user ${dto.userId})",
                isDone = dto.completed,
                priority = if (dto.id % 3 == 0L) Priority.HIGH else Priority.MEDIUM,
                remoteId = dto.id
            )
        })
        Result.success(rowIds.count { it != -1L })   // -1 = already existed, ignored
    } catch (e: CancellationException) {
        throw e                                         // never swallow coroutine cancellation
    } catch (e: Exception) {
        Result.failure(e)
    }
}
