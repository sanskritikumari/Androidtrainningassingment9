package com.example.conceptsdemo.ui

import android.app.Application
import android.os.Looper
import androidx.lifecycle.LiveData
import androidx.lifecycle.Observer
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.conceptsdemo.data.resetDatabaseSingleton
import com.example.conceptsdemo.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf

/**
 * ViewModel + LiveData + Room together. viewModelScope runs on a StandardTestDispatcher, so every
 * coroutine resumes on the test (main) thread when the scheduler is advanced, like on a device.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
class TaskViewModelTest {

    @get:Rule val main = MainDispatcherRule(StandardTestDispatcher())
    private val app: Application = ApplicationProvider.getApplicationContext()
    private lateinit var vm: TaskViewModel

    @Before fun setUp() { resetDatabaseSingleton(app); vm = TaskViewModel(app) }
    @After fun tearDown() = resetDatabaseSingleton(app)

    /** Observes the LiveData until [predicate] holds, pumping coroutines and the main looper. */
    private fun <T> LiveData<T>.await(predicate: (T) -> Boolean): T {
        val observer = Observer<T> { }
        observeForever(observer)
        try {
            val end = System.currentTimeMillis() + 5_000
            while (true) {
                main.dispatcher.scheduler.advanceUntilIdle()
                shadowOf(Looper.getMainLooper()).idle()
                value?.let { if (predicate(it)) return it }
                if (System.currentTimeMillis() > end) fail("LiveData never matched; last value = $value")
                Thread.sleep(10)
            }
        } finally {
            removeObserver(observer)
        }
    }

    @Test fun startsEmpty() {
        assertEquals(emptyList<Any>(), vm.tasks.await { true })
        assertEquals(0, vm.pendingCount.await { true })
    }

    @Test fun add_showsUpInTasksAndPendingCount() {
        vm.add("Read docs", "Room + LiveData")
        val list = vm.tasks.await { it.size == 1 }
        assertEquals("Read docs", list.single().title)
        assertEquals(1, vm.pendingCount.await { it == 1 })
    }

    @Test fun toggleDone_flipsTheFlag_andPendingCountIsDerived() {
        vm.add("a", ""); vm.add("b", "")
        val tasks = vm.tasks.await { it.size == 2 }
        vm.toggleDone(tasks.first { it.title == "a" })
        assertEquals(1, vm.pendingCount.await { it == 1 })
        val done = vm.tasks.await { l -> l.any { it.isDone } }.first { it.isDone }
        assertEquals("a", done.title)
        vm.toggleDone(done)                                       // toggling again makes it pending
        assertEquals(2, vm.pendingCount.await { it == 2 })
    }

    @Test fun delete_thenRestore_isAnUndo() {
        vm.add("temp", "")
        val task = vm.tasks.await { it.size == 1 }.single()
        vm.delete(task)
        vm.tasks.await { it.isEmpty() }
        vm.restore(task)
        assertEquals(task, vm.tasks.await { it.size == 1 }.single())
    }
}
