package com.example.ui.theme

import android.content.Context
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.example.services.ThemeManager

// CompositionLocal to allow any Composable in the hierarchy to access the ThemeManager
val LocalThemeManager = staticCompositionLocalOf<ThemeManager> {
    error("No ThemeManager provided. Make sure to wrap your application with ThemeProvider.")
}

@Composable
fun ThemeProvider(
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val themeManager = remember { ThemeManager.getInstance(context) }
    
    CompositionLocalProvider(LocalThemeManager provides themeManager) {
        val themeMode = themeManager.themeMode
        val useDarkTheme = when (themeMode) {
            "light" -> false
            "dark" -> true
            else -> isSystemInDarkTheme()
        }
        
        MyApplicationTheme(darkTheme = useDarkTheme) {
            content()
        }
    }
}
