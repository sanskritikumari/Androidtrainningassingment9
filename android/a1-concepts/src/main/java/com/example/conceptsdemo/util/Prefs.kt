package com.example.conceptsdemo.util

import android.content.Context
import androidx.core.content.edit

/**
 * CONCEPT: SharedPreferences - small key/value storage for settings.
 */
object Prefs {
    private const val FILE = "settings"
    private const val KEY_NAME = "user_name"
    private const val KEY_DARK = "dark_mode"

    private fun sp(c: Context) = c.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun userName(c: Context): String = sp(c).getString(KEY_NAME, "") ?: ""
    fun isDarkMode(c: Context): Boolean = sp(c).getBoolean(KEY_DARK, false)

    fun save(c: Context, name: String, dark: Boolean) = sp(c).edit {
        putString(KEY_NAME, name)
        putBoolean(KEY_DARK, dark)
    }
}
