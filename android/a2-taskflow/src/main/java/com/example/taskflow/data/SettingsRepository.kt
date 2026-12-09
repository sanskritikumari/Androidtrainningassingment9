package com.example.taskflow.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class UserSettings(
    val userName: String = "",
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val dynamicColor: Boolean = true,
    val autoSync: Boolean = false
)

/**
 * CONCEPT: Jetpack DataStore (replaces SharedPreferences from 1.0).
 * Asynchronous, transactional and exposed as a Flow, so the whole app re-themes
 * the moment a setting changes, with no restart and no onResume() re-reading.
 */
@Singleton
class SettingsRepository @Inject constructor(
    private val dataStore: DataStore<Preferences>
) {
    private object Keys {
        val NAME = stringPreferencesKey("user_name")
        val THEME = stringPreferencesKey("theme_mode")
        val DYNAMIC = booleanPreferencesKey("dynamic_color")
        val AUTO_SYNC = booleanPreferencesKey("auto_sync")
    }

    val settings: Flow<UserSettings> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            UserSettings(
                userName = p[Keys.NAME] ?: "",
                themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME] ?: "") }
                    .getOrDefault(ThemeMode.SYSTEM),
                dynamicColor = p[Keys.DYNAMIC] ?: true,
                autoSync = p[Keys.AUTO_SYNC] ?: false
            )
        }

    suspend fun setUserName(name: String) = dataStore.edit { it[Keys.NAME] = name }
    suspend fun setThemeMode(mode: ThemeMode) = dataStore.edit { it[Keys.THEME] = mode.name }
    suspend fun setDynamicColor(on: Boolean) = dataStore.edit { it[Keys.DYNAMIC] = on }
    suspend fun setAutoSync(on: Boolean) = dataStore.edit { it[Keys.AUTO_SYNC] = on }
}
