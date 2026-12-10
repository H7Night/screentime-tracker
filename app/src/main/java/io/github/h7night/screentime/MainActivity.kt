package io.github.h7night.screentime

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.h7night.screentime.ui.AppContent
import io.github.h7night.screentime.ui.theme.AppTheme
import io.github.h7night.screentime.ui.theme.AppWindowEffects

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppTheme { AppWindowEffects(); AppContent() } }
    }
}
