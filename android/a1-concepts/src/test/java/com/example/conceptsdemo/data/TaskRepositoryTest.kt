package com.example.conceptsdemo.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TaskRepositoryTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var repo: TaskRepository

    @Before fun setUp() { resetDatabaseSingleton(context); repo = TaskRepository(context) }
    @After fun tearDown() = resetDatabaseSingleton(context)

    @Test fun add_createsPendingTaskWithTitleAndDescription() = runTest {
        val id = repo.add("Write report", "for assignment 9")
        val task = repo.get(id)!!
        assertEquals("Write report", task.title)
        assertEquals("for assignment 9", task.description)
        assertEquals(false, task.isDone)
        assertEquals(1, repo.pendingCount())
    }

    @Test fun update_toggle_and_delete() = runTest {
        val id = repo.add("a", "")
        repo.update(repo.get(id)!!.copy(isDone = true))
        assertEquals(0, repo.pendingCount())
        repo.delete(repo.get(id)!!)
        assertNull(repo.get(id))
    }

    @Test fun restore_bringsBackTheSameTaskWithTheSameId() = runTest {
        val id = repo.add("undo me", "x")
        val deleted = repo.get(id)!!
        repo.delete(deleted)
        repo.restore(deleted)                        // the "Undo" in the snackbar
        assertEquals(deleted, repo.get(id))
    }

    @Test fun tasksFlow_reflectsChanges() = runTest {
        repo.tasks.test {
            assertEquals(0, awaitItem().size)
            repo.add("a", ""); assertEquals(1, awaitItem().size)
            repo.add("b", ""); assertEquals(setOf("a", "b"), awaitItem().map { it.title }.toSet())
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun database_isASingleton() {
        assertSame(AppDatabase.get(context), AppDatabase.get(context))
    }
}

/** AppDatabase keeps one instance in a private static field; tests close and clear it between runs. */
fun resetDatabaseSingleton(context: Context) {
    val field = AppDatabase::class.java.getDeclaredField("INSTANCE").apply { isAccessible = true }
    (field.get(null) as AppDatabase?)?.close()
    field.set(null, null)
    context.deleteDatabase("tasks.db")
}
