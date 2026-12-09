package com.example.taskflow.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The search / filter / sort SQL and the idempotent import, on a real in-memory SQLite. */
@RunWith(AndroidJUnit4::class)
class TaskDaoTest {

    private lateinit var db: AppDatabase
    private lateinit var dao: TaskDao

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries().build()
        dao = db.taskDao()
    }

    @After fun tearDown() = db.close()

    private suspend fun seed() {
        dao.insert(Task(title = "Buy milk", description = "2 litres", createdAt = 1))
        dao.insert(Task(title = "Call mom", description = "about the MILK delivery", priority = Priority.HIGH, createdAt = 2))
        dao.insert(Task(title = "Pay rent", description = "", isDone = true, priority = Priority.HIGH, createdAt = 3))
        dao.insert(Task(title = "Read book", description = "", priority = Priority.LOW, createdAt = 4))
        dao.insert(Task(title = "Walk", description = "", priority = Priority.MEDIUM, createdAt = 5))
    }

    private suspend fun titles(query: String = "", filter: TaskFilter = TaskFilter.ALL) =
        dao.observe(query, filter.ordinal).first().map { it.title }

    @Test fun sort_isPendingFirst_thenPriorityHighToLow_thenNewestFirst() = runTest {
        seed()
        assertEquals(listOf("Call mom", "Walk", "Buy milk", "Read book", "Pay rent"), titles())
    }

    @Test fun filter_pending_and_done() = runTest {
        seed()
        assertEquals(listOf("Call mom", "Walk", "Buy milk", "Read book"), titles(filter = TaskFilter.PENDING))
        assertEquals(listOf("Pay rent"), titles(filter = TaskFilter.DONE))
    }

    @Test fun search_matchesTitleOrDescription_caseInsensitively() = runTest {
        seed()
        assertEquals(listOf("Call mom", "Buy milk"), titles("milk"))       // title AND description match
        assertEquals(listOf("Pay rent"), titles("RENT"))
        assertEquals(emptyList<String>(), titles("nothing like this"))
    }

    @Test fun search_and_filter_combine() = runTest {
        seed()
        assertEquals(emptyList<String>(), titles("milk", TaskFilter.DONE))
        assertEquals(listOf("Call mom", "Buy milk"), titles("milk", TaskFilter.PENDING))
    }

    @Test fun insertAll_ignoresRowsWhoseRemoteIdAlreadyExists() = runTest {
        val first = dao.insertAll(listOf(Task(title = "a", remoteId = 1), Task(title = "b", remoteId = 2)))
        val again = dao.insertAll(listOf(Task(title = "a2", remoteId = 1), Task(title = "c", remoteId = 3)))
        assertEquals(2, first.count { it != -1L })
        assertEquals(listOf(-1L), again.filter { it == -1L })               // remoteId 1 skipped
        assertEquals(setOf("a", "b", "c"), titles().toSet())
    }

    @Test fun localTasksWithoutRemoteId_neverConflict() = runTest {
        val ids = dao.insertAll(listOf(Task(title = "x"), Task(title = "y")))
        assertEquals(2, ids.count { it != -1L })                           // NULLs are distinct in a UNIQUE index
    }

    @Test fun markDone_and_pendingCounts() = runTest {
        seed()
        assertEquals(4, dao.pendingCount())
        val walk = dao.observe("Walk", 0).first().single()
        dao.markDone(walk.id)
        assertEquals(3, dao.pendingCount())
        assertEquals(true, dao.getById(walk.id)!!.isDone)
    }

    @Test fun observeById_and_pendingCountFlow_updateLive() = runTest {
        val id = dao.insert(Task(title = "live"))
        dao.observePendingCount().test {
            assertEquals(1, awaitItem())
            dao.markDone(id)
            assertEquals(0, awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
        dao.observeById(id).test {
            assertEquals("live", awaitItem()!!.title)
            dao.delete(dao.getById(id)!!)
            assertNull(awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun priority_isStoredThroughTheTypeConverter() = runTest {
        val id = dao.insert(Task(title = "p", priority = Priority.LOW))
        assertEquals(Priority.LOW, dao.getById(id)!!.priority)
        val raw = db.openHelper.readableDatabase.query("SELECT priority FROM tasks WHERE id = $id")
        raw.moveToFirst()
        assertEquals(0, raw.getInt(0))
        raw.close()
    }
}
