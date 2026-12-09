package com.example.conceptsdemo.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.asLiveData
import androidx.lifecycle.map
import androidx.lifecycle.viewModelScope
import com.example.conceptsdemo.data.Task
import com.example.conceptsdemo.data.TaskRepository
import kotlinx.coroutines.launch

/**
 * CONCEPT: ViewModel + LiveData (MVVM).
 * - Survives configuration changes (rotate the phone: the list is not reloaded).
 * - Shared by TaskListFragment and AddTaskFragment via `activityViewModels()`.
 *
 * COMBINATION: Room Flow -> LiveData -> observed by Fragments (lifecycle-aware).
 */
class TaskViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = TaskRepository(app)

    val tasks: LiveData<List<Task>> = repo.tasks.asLiveData()

    // Derived LiveData: recomputed automatically whenever `tasks` changes
    val pendingCount: LiveData<Int> = tasks.map { list -> list.count { !it.isDone } }

    fun add(title: String, description: String) = viewModelScope.launch {
        repo.add(title, description)
    }

    fun toggleDone(task: Task) = viewModelScope.launch {
        repo.update(task.copy(isDone = !task.isDone))
    }

    fun delete(task: Task) = viewModelScope.launch { repo.delete(task) }

    fun restore(task: Task) = viewModelScope.launch { repo.restore(task) }
}
