package com.example.taskflow.data.local

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Upgrading a real version-1 database (the schema of the first app) to version 2 keeps every row,
 * gives old rows priority MEDIUM and no remoteId, and passes Room's schema validation.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "migration-test.db"

    @Before fun clean() { context.deleteDatabase(name) }
    @After fun cleanUp() { context.deleteDatabase(name) }

    private fun createVersion1Database() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context).name(name)
                .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        // Exactly what Room generated for assignment 1's Task entity
                        db.execSQL("CREATE TABLE IF NOT EXISTS `tasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`title` TEXT NOT NULL, `description` TEXT NOT NULL, `isDone` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)")
                    }
                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                }).build()
        )
        helper.writableDatabase.apply {
            execSQL("INSERT INTO tasks (title, description, isDone, createdAt) VALUES ('Old task', 'from 1.0', 1, 123)")
            execSQL("INSERT INTO tasks (title, description, isDone, createdAt) VALUES ('Second', '', 0, 456)")
        }
        helper.close()
    }

    @Test fun migration1to2_keepsRows_andAddsDefaults() = runTest {
        createVersion1Database()
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(AppDatabase.MIGRATION_1_2).allowMainThreadQueries().build()
        val dao = db.taskDao()
        val old = dao.getById(1)!!
        assertEquals("Old task", old.title)
        assertEquals("from 1.0", old.description)
        assertEquals(true, old.isDone)
        assertEquals(123L, old.createdAt)
        assertEquals(Priority.MEDIUM, old.priority)       // DEFAULT 1
        assertNull(old.remoteId)
        assertEquals(1, dao.pendingCount())

        // The new unique index works after the migration
        val ids = dao.insertAll(listOf(Task(title = "r", remoteId = 9), Task(title = "r again", remoteId = 9)))
        assertEquals(listOf(-1L), ids.filter { it == -1L })
        db.close()
    }

    @Test fun withoutTheMigration_openingFails_insteadOfLosingData() = runTest {
        createVersion1Database()
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name).allowMainThreadQueries().build()
        val error = runCatching { db.taskDao().getById(1) }.exceptionOrNull()
        assertTrue("expected a missing-migration error, got $error",
            error is IllegalStateException && error.message!!.contains("migration", ignoreCase = true))
        db.close()
    }
}
