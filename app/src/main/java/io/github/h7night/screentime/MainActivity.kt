package io.github.h7night.screentime

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.h7night.screentime.ui.AppContent
import io.github.h7night.screentime.ui.theme.AppearanceTheme

class MainActivity : ComponentActivity() {
    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(io.github.h7night.screentime.ui.theme.languageContext(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { AppearanceTheme { AppContent() } }
    }
}
