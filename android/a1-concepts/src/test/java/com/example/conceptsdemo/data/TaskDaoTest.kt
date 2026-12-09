package com.example.conceptsdemo.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The SQL in TaskDao, run against a real (in-memory) SQLite database through Robolectric. */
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

    @Test fun insert_assignsIdAndRowCanBeReadBack() = runTest {
        val id = dao.insert(Task(title = "Buy milk", description = "2 litres", createdAt = 10))
        assertEquals(Task(id, "Buy milk", "2 litres", false, 10), dao.getById(id))
    }

    @Test fun getById_unknownId_returnsNull() = runTest {
        assertNull(dao.getById(42))
    }

    @Test fun observeAll_listsPendingFirst_thenNewestFirst() = runTest {
        dao.insert(Task(title = "done-old", description = "", isDone = true, createdAt = 1))
        dao.insert(Task(title = "pending-old", description = "", createdAt = 2))
        dao.insert(Task(title = "pending-new", description = "", createdAt = 3))
        dao.insert(Task(title = "done-new", description = "", isDone = true, createdAt = 4))
        dao.observeAll().test {
            assertEquals(listOf("pending-new", "pending-old", "done-new", "done-old"), awaitItem().map { it.title })
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun pendingCount_countsOnlyUnfinishedTasks() = runTest {
        dao.insert(Task(title = "a", description = ""))
        dao.insert(Task(title = "b", description = "", isDone = true))
        dao.insert(Task(title = "c", description = ""))
        assertEquals(2, dao.pendingCount())
    }

    @Test fun update_and_delete_changeTheTable() = runTest {
        val id = dao.insert(Task(title = "a", description = ""))
        dao.update(dao.getById(id)!!.copy(isDone = true, title = "A"))
        assertEquals(Task(id, "A", "", true, dao.getById(id)!!.createdAt), dao.getById(id))
        assertEquals(0, dao.pendingCount())
        dao.delete(dao.getById(id)!!)
        assertNull(dao.getById(id))
    }

    @Test fun observeAll_emitsAgainAfterEveryChange() = runTest {
        dao.observeAll().test {
            assertEquals(emptyList<Task>(), awaitItem())
            val id = dao.insert(Task(title = "a", description = ""))
            assertEquals(listOf("a"), awaitItem().map { it.title })
            dao.update(Task(id, "a", "", isDone = true, createdAt = 0))
            assertEquals(true, awaitItem().single().isDone)
            dao.delete(Task(id, "a", "", true, 0))
            assertEquals(emptyList<Task>(), awaitItem())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
