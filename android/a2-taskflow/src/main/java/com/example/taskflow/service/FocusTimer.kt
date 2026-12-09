package com.example.taskflow.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** The states a focus session can be in: a sealed type, so `when` must handle all of them. */
sealed interface FocusState {
    data object Idle : FocusState
    data class Running(
        val taskId: Long,
        val taskTitle: String,
        val remainingSeconds: Int,
        val totalSeconds: Int
    ) : FocusState {
        val progress: Float get() = 1f - remainingSeconds / totalSeconds.toFloat()
    }
    data class Finished(val taskId: Long, val taskTitle: String) : FocusState
}

/**
 * CONCEPT: Shared state through dependency injection.
 * The FocusTimerService WRITES this @Singleton, and the Compose UI READS it through a
 * ViewModel. No binding, broadcasts or callbacks are needed between the Service and the screen.
 */
@Singleton
class FocusTimer @Inject constructor() {
    private val _state = MutableStateFlow<FocusState>(FocusState.Idle)
    val state: StateFlow<FocusState> = _state.asStateFlow()

    fun update(state: FocusState) { _state.value = state }
}
