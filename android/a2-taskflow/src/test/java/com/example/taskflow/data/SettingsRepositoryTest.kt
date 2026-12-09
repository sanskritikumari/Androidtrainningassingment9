package com.example.taskflow.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import app.cash.turbine.test
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** DataStore-backed settings on the plain JVM (a real preferences file in a temp folder). */
class SettingsRepositoryTest {

    @get:Rule val tmp = TemporaryFolder()

    private fun kotlinx.coroutines.test.TestScope.newStore(): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(scope = backgroundScope) { File(tmp.root, "settings.preferences_pb") }

    @Test fun defaults_whenNothingIsStored() = runTest {
        val repo = SettingsRepository(newStore())
        assertEquals(UserSettings("", ThemeMode.SYSTEM, dynamicColor = true, autoSync = false), repo.settings.first())
    }

    @Test fun everySetter_isReflectedInTheFlow() = runTest {
        val repo = SettingsRepository(newStore())
        repo.settings.test {
            assertEquals(UserSettings(), awaitItem())
            repo.setUserName("Sanskriti"); assertEquals("Sanskriti", awaitItem().userName)
            repo.setThemeMode(ThemeMode.DARK); assertEquals(ThemeMode.DARK, awaitItem().themeMode)
            repo.setDynamicColor(false); assertEquals(false, awaitItem().dynamicColor)
            repo.setAutoSync(true); assertEquals(true, awaitItem().autoSync)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun valuesSurviveANewRepositoryOnTheSameFile() = runTest {
        val store = newStore()
        SettingsRepository(store).setThemeMode(ThemeMode.LIGHT)
        assertEquals(ThemeMode.LIGHT, SettingsRepository(store).settings.first().themeMode)
    }

    @Test fun unknownThemeValue_fallsBackToSystem() = runTest {
        val store = newStore()
        store.edit { it[stringPreferencesKey("theme_mode")] = "PURPLE" }      // e.g. written by a newer version
        assertEquals(ThemeMode.SYSTEM, SettingsRepository(store).settings.first().themeMode)
    }

    @Test fun unreadableFile_givesDefaults_insteadOfCrashing() = runTest {
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IOException("disk error") }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = error("unused")
        }
        assertEquals(UserSettings(), SettingsRepository(broken).settings.first())
    }

    @Test fun otherErrors_areNotHidden() = runTest {
        val broken = object : DataStore<Preferences> {
            override val data: Flow<Preferences> = flow { throw IllegalStateException("bug") }
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = error("unused")
        }
        val error = runCatching { SettingsRepository(broken).settings.first() }.exceptionOrNull()
        assertTrue(error is IllegalStateException)
    }
}
