package com.example.taskflow.ui.tasks

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.taskflow.data.NetworkMonitor
import com.example.taskflow.data.TaskRepository
import com.example.taskflow.data.local.Task
import com.example.taskflow.data.local.TaskFilter
import com.example.taskflow.service.FocusState
import com.example.taskflow.service.FocusTimer
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** One immutable object describing everything the list screen shows (UDF). */
data class TasksUiState(
    val tasks: List<Task> = emptyList(),
    val filter: TaskFilter = TaskFilter.ALL,
    val pendingCount: Int = 0,
    val isOnline: Boolean = true,
    val isImporting: Boolean = false,
    val focus: FocusState = FocusState.Idle
)

/** One-off events (snackbars) - delivered once, unlike state. */
data class TasksEvent(val message: String, val undo: Task? = null)

/**
 * CONCEPT: Unidirectional Data Flow with StateFlow + advanced Flow operators.
 *
 * COMBINATION: five independent sources merge into ONE UI state:
 *   search text (debounced) + filter --flatMapLatest--> Room query
 *   + pending count (Room) + connectivity (callbackFlow) + focus timer (Service state)
 *   + import progress  ->  combine  ->  stateIn  ->  Compose
 */
@HiltViewModel
class TasksViewModel @Inject constructor(
    private val repository: TaskRepository,
    networkMonitor: NetworkMonitor,
    private val focusTimer: FocusTimer
) : ViewModel() {

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()   // drives the TextField directly

    private val filter = MutableStateFlow(TaskFilter.ALL)
    private val importing = MutableStateFlow(false)

    private val _events = Channel<TasksEvent>(Channel.BUFFERED)
    val events: Flow<TasksEvent> = _events.receiveAsFlow()

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private val visibleTasks: Flow<List<Task>> =
        combine(_query.debounce(SEARCH_DEBOUNCE_MS), filter) { q, f -> q.trim() to f }
            .distinctUntilChanged()
            .flatMapLatest { (q, f) -> repository.observeTasks(q, f) }  // cancels the old query

    val uiState: StateFlow<TasksUiState> = combine(
        visibleTasks,
        repository.observePendingCount(),
        networkMonitor.isOnline,
        focusTimer.state,
        combine(filter, importing) { f, i -> f to i }
    ) { tasks, pending, online, focus, (f, importing) ->
        TasksUiState(tasks, f, pending, online, importing, focus)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TasksUiState())

    fun onQueryChange(text: String) { _query.value = text }
    fun onFilterChange(newFilter: TaskFilter) { filter.value = newFilter }

    fun toggleDone(task: Task) = viewModelScope.launch { repository.toggleDone(task) }

    fun delete(task: Task) = viewModelScope.launch {
        repository.delete(task)
        _events.send(TasksEvent("Deleted \"${task.title}\"", undo = task))
    }

    fun undoDelete(task: Task) = viewModelScope.launch { repository.restore(task) }

    fun importFromCloud() {
        if (importing.value) return
        viewModelScope.launch {
            importing.value = true
            repository.importFromNetwork()
                .onSuccess { added ->
                    _events.send(TasksEvent(if (added == 0) "Already up to date" else "Imported $added task(s)"))
                }
                .onFailure { e -> _events.send(TasksEvent("Import failed: ${e.message ?: "network error"}")) }
            importing.value = false
        }
    }

    fun dismissFocusResult() = focusTimer.update(FocusState.Idle)

    companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
    }
}
