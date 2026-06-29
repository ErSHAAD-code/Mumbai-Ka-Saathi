package com.example.services

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class ThemeManager private constructor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("theme_prefs", Context.MODE_PRIVATE)

    var themeMode by mutableStateOf(prefs.getString("theme_mode", "system") ?: "system")
        private set

    fun setTheme(mode: String) {
        themeMode = mode
        prefs.edit().putString("theme_mode", mode).apply()
    }

    companion object {
        @Volatile
        private var instance: ThemeManager? = null

        fun getInstance(context: Context): ThemeManager {
            return instance ?: synchronized(this) {
                instance ?: ThemeManager(context).also { instance = it }
            }
        }
    }
}
