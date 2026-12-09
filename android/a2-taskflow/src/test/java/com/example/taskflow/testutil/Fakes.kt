package com.example.taskflow.testutil

import com.example.taskflow.data.NetworkMonitor
import com.example.taskflow.data.TaskRepository
import com.example.taskflow.data.local.Task
import com.example.taskflow.data.local.TaskFilter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update

/** In-memory TaskRepository: possible because the ViewModels depend on the interface, not on Room. */
class FakeTaskRepository : TaskRepository {
    val tasks = MutableStateFlow<List<Task>>(emptyList())
    var importResult: Result<Int> = Result.success(0)
    /** When set, importFromNetwork suspends until the test completes it (to test "busy" states). */
    var importGate: CompletableDeferred<Unit>? = null
    var importCalls = 0
    val saved = mutableListOf<Task>()
    val deleted = mutableListOf<Task>()
    /** Every (query, filter) the ViewModel subscribed to, and which subscriptions are still active. */
    val queries = mutableListOf<Pair<String, TaskFilter>>()
    val activeQueries = mutableSetOf<Pair<String, TaskFilter>>()
    private var nextId = 1L

    override fun observeTasks(query: String, filter: TaskFilter): Flow<List<Task>> =
        tasks.map { list ->
            list.filter { t ->
                (t.title.contains(query, true) || t.description.contains(query, true)) &&
                    when (filter) {
                        TaskFilter.ALL -> true
                        TaskFilter.PENDING -> !t.isDone
                        TaskFilter.DONE -> t.isDone
                    }
            }
        }
            .onStart { queries += query to filter; activeQueries += query to filter }
            .onCompletion { activeQueries -= query to filter }

    override fun observeTask(id: Long) = tasks.map { l -> l.firstOrNull { it.id == id } }
    override fun observePendingCount() = tasks.map { l -> l.count { !it.isDone } }
    override suspend fun getTask(id: Long) = tasks.value.firstOrNull { it.id == id }
    override suspend fun pendingCount() = tasks.value.count { !it.isDone }

    override suspend fun save(task: Task): Long {
        val t = if (task.id == 0L) task.copy(id = nextId++) else task
        saved += t
        tasks.update { l -> l.filterNot { it.id == t.id } + t }
        return t.id
    }

    override suspend fun toggleDone(task: Task) { save(task.copy(isDone = !task.isDone)) }
    override suspend fun markDone(id: Long) { getTask(id)?.let { save(it.copy(isDone = true)) } }
    override suspend fun delete(task: Task) { deleted += task; tasks.update { l -> l.filterNot { it.id == task.id } } }
    override suspend fun restore(task: Task) { save(task) }

    override suspend fun importFromNetwork(limit: Int): Result<Int> {
        importCalls++
        importGate?.await()
        return importResult
    }

    fun seed(vararg t: Task) { tasks.value = t.toList(); nextId = (t.maxOfOrNull { it.id } ?: 0) + 1 }
}

class FakeNetworkMonitor(online: Boolean = true) : NetworkMonitor {
    val online = MutableStateFlow(online)
    override val isOnline: Flow<Boolean> = this.online
}
