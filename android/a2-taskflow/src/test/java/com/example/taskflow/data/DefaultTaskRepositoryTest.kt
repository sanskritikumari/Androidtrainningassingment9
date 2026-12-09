package com.example.taskflow.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.example.taskflow.data.local.AppDatabase
import com.example.taskflow.data.local.Priority
import com.example.taskflow.data.local.Task
import com.example.taskflow.data.local.TaskFilter
import com.example.taskflow.data.remote.TodoApi
import com.example.taskflow.data.remote.TodoDto
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.mockk
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.IOException

/** Repository rules on top of a real in-memory Room database and a MOCKED Retrofit API. */
@RunWith(AndroidJUnit4::class)
class DefaultTaskRepositoryTest {

    private lateinit var db: AppDatabase
    private val api = mockk<TodoApi>()
    private lateinit var repo: DefaultTaskRepository

    private val remote = listOf(
        TodoDto(id = 3, userId = 1, title = "delectus aut autem", completed = false),
        TodoDto(id = 4, userId = 2, title = "quis ut nam", completed = true)
    )

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        repo = DefaultTaskRepository(db.taskDao(), api)
    }

    @After fun tearDown() = db.close()

    private suspend fun all() = repo.observeTasks("", TaskFilter.ALL).first()

    @Test fun import_mapsEveryFieldOfTheDto() = runTest {
        coEvery { api.getTodos(10) } returns remote
        assertEquals(Result.success(2), repo.importFromNetwork())
        val byRemote = all().associateBy { it.remoteId }
        byRemote.getValue(3).let {
            assertEquals("Delectus aut autem", it.title)                         // first letter capitalised
            assertEquals("Imported from the cloud (user 1)", it.description)
            assertEquals(false, it.isDone)
            assertEquals(Priority.HIGH, it.priority)                             // id % 3 == 0 → HIGH
        }
        byRemote.getValue(4).let {
            assertEquals(true, it.isDone)
            assertEquals(Priority.MEDIUM, it.priority)
        }
    }

    @Test fun import_isIdempotent_secondRunAddsNothing() = runTest {
        coEvery { api.getTodos(any()) } returns remote
        repo.importFromNetwork()
        assertEquals(Result.success(0), repo.importFromNetwork())
        assertEquals(2, all().size)
    }

    @Test fun import_passesTheLimitToTheApi() = runTest {
        coEvery { api.getTodos(any()) } returns emptyList()
        repo.importFromNetwork(limit = 5)
        coVerify(exactly = 1) { api.getTodos(5) }
    }

    @Test fun import_networkError_becomesFailure_andWritesNothing() = runTest {
        val boom = IOException("no network")
        coEvery { api.getTodos(any()) } throws boom
        val result = repo.importFromNetwork()
        assertTrue(result.isFailure)
        assertEquals(boom, result.exceptionOrNull())
        assertEquals(0, all().size)
    }

    @Test fun import_neverSwallowsCancellation() = runTest {
        coEvery { api.getTodos(any()) } throws CancellationException("screen closed")
        try {
            repo.importFromNetwork()
            fail("CancellationException must propagate")
        } catch (e: CancellationException) {
            assertEquals("screen closed", e.message)
        }
    }

    @Test fun save_insertsNew_andUpdatesExisting() = runTest {
        val id = repo.save(Task(title = "new"))
        assertTrue(id > 0)
        val sameId = repo.save(repo.getTask(id)!!.copy(title = "renamed"))
        assertEquals(id, sameId)
        assertEquals(listOf("renamed"), all().map { it.title })
    }

    @Test fun toggleDone_markDone_delete_restore() = runTest {
        val id = repo.save(Task(title = "t"))
        repo.toggleDone(repo.getTask(id)!!); assertEquals(true, repo.getTask(id)!!.isDone)
        repo.toggleDone(repo.getTask(id)!!); assertEquals(false, repo.getTask(id)!!.isDone)
        repo.markDone(id); assertEquals(0, repo.pendingCount())
        val task = repo.getTask(id)!!
        repo.delete(task); assertEquals(null, repo.getTask(id))
        repo.restore(task); assertEquals(task, repo.getTask(id))
    }

    @Test fun observeTasks_passesFilterAndQueryToTheDao() = runTest {
        repo.save(Task(title = "done one", isDone = true))
        repo.save(Task(title = "open one"))
        assertEquals(listOf("done one"), repo.observeTasks("", TaskFilter.DONE).first().map { it.title })
        assertEquals(listOf("open one"), repo.observeTasks("open", TaskFilter.ALL).first().map { it.title })
        repo.observePendingCount().test { assertEquals(1, awaitItem()); cancelAndIgnoreRemainingEvents() }
    }
}
