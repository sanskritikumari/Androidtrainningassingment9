package com.example.lifecycledemo

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** The data each lifecycle method saves and restores (draft, visit counter, launch counter). */
@RunWith(AndroidJUnit4::class)
class AppDataTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before fun setUp() { AppData.init(context); AppData.reset() }

    @Test fun defaults_afterReset() {
        assertEquals("", AppData.draft)
        assertEquals(0, AppData.screenBVisits)
        assertEquals(0, AppData.launchCount)
    }

    @Test fun values_roundTrip_andPersistInTheSharedPreferencesFile() {
        AppData.draft = "half-typed note"
        AppData.screenBVisits = 3
        AppData.flush()
        val raw = context.getSharedPreferences("lifecycle_demo", Context.MODE_PRIVATE)
        assertEquals("half-typed note", raw.getString("draft", null))
        assertEquals(3, raw.getInt("screenBVisits", -1))
    }

    @Test fun launchCount_incrementsLikeApplicationOnCreate() {
        repeat(3) { AppData.launchCount += 1 }
        AppData.init(context)                               // a new process re-initialises
        assertEquals(3, AppData.launchCount)
    }

    @Test fun reset_clearsEverything() {
        AppData.draft = "x"; AppData.launchCount = 9
        AppData.reset()
        assertEquals("", AppData.draft); assertEquals(0, AppData.launchCount)
    }
}
