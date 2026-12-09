package com.example.taskflow.ui.detail

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.example.taskflow.data.local.Priority
import com.example.taskflow.data.local.Task
import com.example.taskflow.service.FocusState
import com.example.taskflow.service.FocusTimer
import com.example.taskflow.testutil.FakeTaskRepository
import com.example.taskflow.testutil.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Robolectric only for android.net.Uri (share link). The logic itself runs on fakes. */
@RunWith(AndroidJUnit4::class)
class TaskDetailViewModelTest {

    @get:Rule val main = MainDispatcherRule()
    private val repo = FakeTaskRepository()
    private val focus = FocusTimer()
    private val existing = Task(id = 5, title = "Write report", description = "assignment 9",
        priority = Priority.HIGH, createdAt = 777, remoteId = 42)

    private fun vm(vararg args: Pair<String, Any?>) = TaskDetailViewModel(SavedStateHandle(mapOf(*args)), repo, focus)

    @Test fun newTask_startsEmpty() {
        val s = vm().state.value
        assertTrue(s.isNew); assertFalse(s.isLoading)
        assertEquals("", s.title); assertEquals(Priority.MEDIUM, s.priority)
    }

    @Test fun save_blankTitle_showsError_andSavesNothing() = runTest {
        val vm = vm()
        vm.onTitleChange("   ")
        vm.save()
        assertTrue(vm.state.value.titleError)
        assertEquals(emptyList<Task>(), repo.saved)
        vm.onTitleChange("x")
        assertFalse("typing clears the error", vm.state.value.titleError)
    }

    @Test fun save_newTask_trimsFields_andCloses() = runTest {
        val vm = vm()
        vm.events.test {
            vm.onTitleChange("  Plan trip "); vm.onDescriptionChange(" Goa  "); vm.onPriorityChange(Priority.LOW)
            vm.save()
            assertEquals(DetailEvent.Close, awaitItem())
        }
        val saved = repo.saved.single()
        assertEquals("Plan trip", saved.title); assertEquals("Goa", saved.description); assertEquals(Priority.LOW, saved.priority)
        assertEquals(1L, saved.id)                    // the fake assigns id 1 to a new task
    }

    @Test fun existingTask_isLoadedFromTheRepository() {
        repo.seed(existing)
        val s = vm("taskId" to 5L).state.value
        assertFalse(s.isNew); assertFalse(s.isLoading)
        assertEquals("Write report", s.title); assertEquals("assignment 9", s.description)
        assertEquals(Priority.HIGH, s.priority)
    }

    @Test fun editingExisting_keepsId_createdAt_andRemoteId() = runTest {
        repo.seed(existing)
        val vm = vm("taskId" to 5L)
        vm.onTitleChange("Write final report"); vm.onDoneChange(true)
        vm.save()
        val saved = repo.saved.last()
        assertEquals(existing.copy(title = "Write final report", isDone = true), saved)
    }

    @Test fun draft_survivesProcessDeath_andIsNotOverwrittenByTheDatabase() {
        repo.seed(existing)
        val vm = vm("taskId" to 5L, "draft_title" to "Unsaved edit", "draft_desc" to "typed before rotation",
            "draft_priority" to Priority.LOW.level, "has_draft" to true)
        val s = vm.state.value
        assertEquals("Unsaved edit", s.title)
        assertEquals("typed before rotation", s.description)
        assertEquals(Priority.LOW, s.priority)
        assertFalse(s.isLoading)
    }

    @Test fun firstEdit_snapshotsAllFieldsIntoSavedState() {
        repo.seed(existing)
        val handle = SavedStateHandle(mapOf("taskId" to 5L))
        val vm = TaskDetailViewModel(handle, repo, focus)
        vm.onPriorityChange(Priority.LOW)
        assertEquals(true, handle.get<Boolean>("has_draft"))
        assertEquals("Write report", handle.get<String>("draft_title"))
        assertEquals("assignment 9", handle.get<String>("draft_desc"))
        assertEquals(Priority.LOW.level, handle.get<Int>("draft_priority"))
    }

    @Test fun taskDeletedElsewhere_closesTheScreen() = runTest {
        repo.seed(existing)
        val vm = vm("taskId" to 5L)
        vm.events.test {
            repo.tasks.value = emptyList()
            assertEquals(DetailEvent.Close, awaitItem())
        }
    }

    @Test fun doneTickedByTheFocusService_appearsLive() {
        repo.seed(existing)
        val vm = vm("taskId" to 5L)
        repo.tasks.value = listOf(existing.copy(isDone = true))
        assertTrue(vm.state.value.isDone)
    }

    /**
     * FINDING: deleting sends Close TWICE: once from delete() and once from the observer that sees
     * the task disappear. If the screen pops the back stack on every Close, it can pop one screen
     * too many. This test documents the current behaviour.
     */
    @Test fun delete_existing_closes_butNewTaskCannotBeDeleted() = runTest {
        repo.seed(existing)
        val vm = vm("taskId" to 5L)
        vm.events.test {
            vm.delete()
            assertEquals(DetailEvent.Close, awaitItem())     // observer: task is gone
            assertEquals(DetailEvent.Close, awaitItem())     // delete() itself
            expectNoEvents()
        }
        assertEquals(listOf(existing), repo.deleted)

        val fresh = vm()
        fresh.events.test { fresh.delete(); expectNoEvents() }
    }

    @Test fun share_buildsTextWithDeepLink() = runTest {
        repo.seed(existing)
        val vm = vm("taskId" to 5L)
        vm.events.test {
            vm.share()
            assertEquals(DetailEvent.Share("Write report\nassignment 9\n\nOpen in TaskFlow: taskflow://task/5"), awaitItem())
            vm.onDescriptionChange("")
            vm.share()
            assertEquals(DetailEvent.Share("Write report\n\nOpen in TaskFlow: taskflow://task/5"), awaitItem())
        }
    }

    @Test fun startFocus_onlyForSavedTasks() = runTest {
        val fresh = vm()
        fresh.events.test { fresh.startFocus(1500); expectNoEvents() }
        repo.seed(existing)
        val vm = vm("taskId" to 5L)
        vm.events.test { vm.startFocus(1500); assertEquals(DetailEvent.StartFocus(5, "Write report", 1500), awaitItem()) }
    }

    @Test fun focusState_isExposedFromTheSharedTimer() {
        val vm = vm()
        focus.update(FocusState.Running(5, "Write report", 30, 60))
        assertEquals(FocusState.Running(5, "Write report", 30, 60), vm.focus.value)
    }
}
