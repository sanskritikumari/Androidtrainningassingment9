package com.example.taskflow.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.taskflow.data.TaskRepository
import com.example.taskflow.data.local.Priority
import com.example.taskflow.data.local.Task
import com.example.taskflow.service.FocusState
import com.example.taskflow.service.FocusTimer
import com.example.taskflow.util.Notifications
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TaskDetailUiState(
    val isNew: Boolean = true,
    val isLoading: Boolean = false,
    val title: String = "",
    val description: String = "",
    val priority: Priority = Priority.MEDIUM,
    val isDone: Boolean = false,
    val titleError: Boolean = false
)

sealed interface DetailEvent {
    data object Close : DetailEvent
    data class StartFocus(val taskId: Long, val title: String, val seconds: Int) : DetailEvent
    data class Share(val text: String) : DetailEvent
}

/**
 * CONCEPT: SavedStateHandle.
 *  - Receives the "taskId" navigation argument (also filled in by deep links).
 *  - Stores unsaved form drafts, which survive rotation AND process death.
 *
 * COMBINATION: observes the task in Room, so if the FocusTimerService finishes while
 * this screen is open, "Done" ticks on by itself.
 */
@HiltViewModel
class TaskDetailViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: TaskRepository,
    focusTimer: FocusTimer
) : ViewModel() {

    private val taskId: Long = savedStateHandle.get<Long>("taskId") ?: 0L
    private var original: Task? = null

    private val _state = MutableStateFlow(
        TaskDetailUiState(
            isNew = taskId == 0L,
            isLoading = taskId != 0L,
            title = savedStateHandle[KEY_TITLE] ?: "",
            description = savedStateHandle[KEY_DESC] ?: "",
            priority = savedStateHandle.get<Int>(KEY_PRIORITY)?.let(Priority::fromLevel) ?: Priority.MEDIUM
        )
    )
    val state: StateFlow<TaskDetailUiState> = _state.asStateFlow()

    val focus: StateFlow<FocusState> = focusTimer.state

    private val _events = Channel<DetailEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    init {
        if (taskId != 0L) {
            viewModelScope.launch {
                repository.observeTask(taskId).collect { task ->
                    if (task == null) {                      // deleted elsewhere / bad deep link
                        _events.send(DetailEvent.Close); return@collect
                    }
                    original = task
                    val draftExists = savedStateHandle.get<Boolean>(KEY_DRAFT) == true
                    _state.update {
                        if (draftExists) it.copy(isDone = task.isDone, isLoading = false)
                        else it.copy(
                            title = task.title, description = task.description,
                            priority = task.priority, isDone = task.isDone, isLoading = false
                        )
                    }
                }
            }
        }
    }

    fun onTitleChange(v: String) {
        savedStateHandle[KEY_TITLE] = v; markDraft()
        _state.update { it.copy(title = v, titleError = false) }
    }

    fun onDescriptionChange(v: String) {
        savedStateHandle[KEY_DESC] = v; markDraft()
        _state.update { it.copy(description = v) }
    }

    fun onPriorityChange(p: Priority) {
        savedStateHandle[KEY_PRIORITY] = p.level; markDraft()
        _state.update { it.copy(priority = p) }
    }

    fun onDoneChange(done: Boolean) = _state.update { it.copy(isDone = done) }

    private fun markDraft() {
        if (savedStateHandle.get<Boolean>(KEY_DRAFT) != true) {
            // Snapshot every field the first time the user edits anything
            val s = _state.value
            if (!savedStateHandle.contains(KEY_TITLE)) savedStateHandle[KEY_TITLE] = s.title
            if (!savedStateHandle.contains(KEY_DESC)) savedStateHandle[KEY_DESC] = s.description
            if (!savedStateHandle.contains(KEY_PRIORITY)) savedStateHandle[KEY_PRIORITY] = s.priority.level
            savedStateHandle[KEY_DRAFT] = true
        }
    }

    fun save() {
        val s = _state.value
        if (s.title.isBlank()) { _state.update { it.copy(titleError = true) }; return }
        viewModelScope.launch {
            val base = original ?: Task(title = "")
            repository.save(
                base.copy(
                    title = s.title.trim(), description = s.description.trim(),
                    priority = s.priority, isDone = s.isDone
                )
            )
            _events.send(DetailEvent.Close)
        }
    }

    fun delete() {
        val task = original ?: return
        viewModelScope.launch {
            repository.delete(task)
            _events.send(DetailEvent.Close)
        }
    }

    fun share() {
        val s = _state.value
        val text = buildString {
            append(s.title)
            if (s.description.isNotBlank()) append("\n").append(s.description)
            append("\n\nOpen in TaskFlow: ").append(Notifications.deepLinkUri(taskId))
        }
        viewModelScope.launch { _events.send(DetailEvent.Share(text)) }
    }

    fun startFocus(seconds: Int) {
        if (taskId == 0L) return
        viewModelScope.launch {
            _events.send(DetailEvent.StartFocus(taskId, _state.value.title, seconds))
        }
    }

    private companion object {
        const val KEY_TITLE = "draft_title"
        const val KEY_DESC = "draft_desc"
        const val KEY_PRIORITY = "draft_priority"
        const val KEY_DRAFT = "has_draft"
    }
}
