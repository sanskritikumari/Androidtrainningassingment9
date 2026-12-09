package com.example.taskflow.ui.tasks

import app.cash.turbine.test
import com.example.taskflow.data.local.Task
import com.example.taskflow.data.local.TaskFilter
import com.example.taskflow.service.FocusState
import com.example.taskflow.service.FocusTimer
import com.example.taskflow.testutil.FakeNetworkMonitor
import com.example.taskflow.testutil.FakeTaskRepository
import com.example.taskflow.testutil.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.IOException

/**
 * The list screen's logic with fakes and VIRTUAL time: the 300 ms search debounce is checked to the
 * millisecond without waiting, and no Android or database is needed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TasksViewModelTest {

    @get:Rule val main = MainDispatcherRule(StandardTestDispatcher())

    private val repo = FakeTaskRepository().apply {
        seed(
            Task(id = 1, title = "Buy milk", description = "2 litres"),
            Task(id = 2, title = "Call mom", description = "about milk delivery"),
            Task(id = 3, title = "Pay rent", isDone = true)
        )
    }
    private val network = FakeNetworkMonitor()
    private val focus = FocusTimer()
    // Created lazily, i.e. inside the test AFTER MainDispatcherRule has installed the test dispatcher:
    // viewModelScope captures Dispatchers.Main.immediate when the ViewModel is constructed.
    private val vm by lazy { TasksViewModel(repo, network, focus) }

    /** uiState is WhileSubscribed: keep one collector alive, like the screen does. */
    private fun TestScope.collectState() =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect {} }

    private fun runVmTest(block: suspend TestScope.() -> Unit) = runTest(main.dispatcher) {
        collectState(); advanceUntilIdle(); block()
    }

    private val titles get() = vm.uiState.value.tasks.map { it.title }

    @Test fun initialState_combinesAllSources() = runVmTest {
        val s = vm.uiState.value
        assertEquals(3, s.tasks.size)
        assertEquals(2, s.pendingCount)
        assertEquals(TaskFilter.ALL, s.filter)
        assertTrue(s.isOnline)
        assertFalse(s.isImporting)
        assertEquals(FocusState.Idle, s.focus)
    }

    @Test fun search_waitsExactly300msAfterTheLastKeystroke() = runVmTest {
        vm.onQueryChange("rent")
        assertEquals("rent", vm.query.value)                 // the text field updates at once
        advanceTimeBy(299); runCurrent()
        assertEquals(3, titles.size)                         // …but the query has not run yet
        advanceTimeBy(2); runCurrent()
        assertEquals(listOf("Pay rent"), titles)
    }

    @Test fun fastTyping_runsOnlyTheFinalQuery() = runVmTest {
        vm.onQueryChange("m"); advanceTimeBy(100)
        vm.onQueryChange("mi"); advanceTimeBy(100)
        vm.onQueryChange("mil"); advanceTimeBy(400)
        assertEquals(listOf("" to TaskFilter.ALL, "mil" to TaskFilter.ALL), repo.queries)
        assertEquals(setOf("Buy milk", "Call mom"), titles.toSet())       // description matches too
    }

    @Test fun query_isTrimmed_andUnchangedQueriesDoNotResubscribe() = runVmTest {
        vm.onQueryChange("  milk  "); advanceTimeBy(301)
        vm.onQueryChange("milk"); advanceTimeBy(301)
        assertEquals(listOf("" to TaskFilter.ALL, "milk" to TaskFilter.ALL), repo.queries)
    }

    @Test fun newQuery_cancelsThePreviousDatabaseSubscription() = runVmTest {
        vm.onQueryChange("milk"); advanceTimeBy(301)
        assertEquals(setOf("milk" to TaskFilter.ALL), repo.activeQueries)   // flatMapLatest dropped ""
        vm.onFilterChange(TaskFilter.DONE); advanceUntilIdle()
        assertEquals(setOf("milk" to TaskFilter.DONE), repo.activeQueries)
    }

    @Test fun filters() = runVmTest {
        vm.onFilterChange(TaskFilter.PENDING); advanceUntilIdle()
        assertEquals(setOf("Buy milk", "Call mom"), titles.toSet())
        assertEquals(TaskFilter.PENDING, vm.uiState.value.filter)
        vm.onFilterChange(TaskFilter.DONE); advanceUntilIdle()
        assertEquals(listOf("Pay rent"), titles)
    }

    @Test fun toggleDone_updatesListAndPendingCount() = runVmTest {
        vm.toggleDone(repo.tasks.value.first { it.id == 1L }); advanceUntilIdle()
        assertEquals(1, vm.uiState.value.pendingCount)
    }

    @Test fun delete_sendsUndoEvent_andUndoRestores() = runVmTest {
        val milk = repo.tasks.value.first { it.id == 1L }
        vm.events.test {
            vm.delete(milk); advanceUntilIdle()
            assertEquals(TasksEvent("Deleted \"Buy milk\"", undo = milk), awaitItem())
        }
        assertEquals(2, vm.uiState.value.tasks.size)
        vm.undoDelete(milk); advanceUntilIdle()
        assertEquals(3, vm.uiState.value.tasks.size)
    }

    @Test fun importMessages_forEveryOutcome() = runVmTest {
        vm.events.test {
            repo.importResult = Result.success(0); vm.importFromCloud(); advanceUntilIdle()
            assertEquals("Already up to date", awaitItem().message)
            repo.importResult = Result.success(3); vm.importFromCloud(); advanceUntilIdle()
            assertEquals("Imported 3 task(s)", awaitItem().message)
            repo.importResult = Result.failure(IOException("timeout")); vm.importFromCloud(); advanceUntilIdle()
            assertEquals("Import failed: timeout", awaitItem().message)
            repo.importResult = Result.failure(IOException()); vm.importFromCloud(); advanceUntilIdle()
            assertEquals("Import failed: network error", awaitItem().message)     // null message
        }
    }

    @Test fun import_whileBusy_isIgnored_andShowsProgress() = runVmTest {
        val gate = CompletableDeferred<Unit>()
        repo.importGate = gate
        vm.importFromCloud(); advanceUntilIdle()
        assertTrue(vm.uiState.value.isImporting)
        vm.importFromCloud(); vm.importFromCloud(); advanceUntilIdle()      // double taps
        assertEquals(1, repo.importCalls)
        gate.complete(Unit); advanceUntilIdle()
        assertFalse(vm.uiState.value.isImporting)
    }

    @Test fun connectivity_and_focusTimer_flowIntoTheState() = runVmTest {
        network.online.value = false; advanceUntilIdle()
        assertFalse(vm.uiState.value.isOnline)
        focus.update(FocusState.Finished(2, "Call mom")); advanceUntilIdle()
        assertEquals(FocusState.Finished(2, "Call mom"), vm.uiState.value.focus)
        vm.dismissFocusResult(); advanceUntilIdle()
        assertEquals(FocusState.Idle, vm.uiState.value.focus)
    }
}
