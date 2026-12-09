package com.example.conceptsdemo.util

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PrefsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Before fun clear() = context.getSharedPreferences("settings", Context.MODE_PRIVATE).edit().clear().commit().let { }

    @Test fun defaults_areEmptyNameAndLightMode() {
        assertEquals("", Prefs.userName(context))
        assertFalse(Prefs.isDarkMode(context))
    }

    @Test fun save_thenRead_returnsTheSavedValues() {
        Prefs.save(context, "Sanskriti", dark = true)
        assertEquals("Sanskriti", Prefs.userName(context))
        assertTrue(Prefs.isDarkMode(context))
    }

    @Test fun save_overwritesPreviousValues_andUsesTheSettingsFile() {
        Prefs.save(context, "A", dark = true)
        Prefs.save(context, "B", dark = false)
        assertEquals("B", Prefs.userName(context))
        assertFalse(Prefs.isDarkMode(context))
        val raw = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
        assertEquals("B", raw.getString("user_name", null))
        assertEquals(false, raw.getBoolean("dark_mode", true))
    }
}
