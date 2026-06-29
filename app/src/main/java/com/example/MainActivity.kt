package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ui.SaathiApp

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    
    // Initialize AuthService with context for persistent user sessions & profile images
    com.example.services.AuthService.getInstance().initialize(this)
    
    enableEdgeToEdge()
    setContent {
      SaathiApp()
    }
  }
}
