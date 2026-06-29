package com.example.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.example.navigation.AppNavHost
import com.example.ui.theme.ThemeProvider

@Composable
fun SaathiApp() {
    ThemeProvider {
        Surface(
            modifier = Modifier.fillMaxSize()
        ) {
            AppNavHost()
        }
    }
}

