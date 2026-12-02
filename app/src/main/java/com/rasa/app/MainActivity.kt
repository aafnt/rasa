package com.rasa.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.rasa.app.core.design.RasaTheme
import com.rasa.app.data.ThemeMode
import com.rasa.app.navigation.RasaNavHost

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val settings = (application as RasaApp).container.settings
        setContent {
            val mode by settings.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
            val reduce by settings.reduceMotion.collectAsState(initial = false)
            RasaTheme(mode, reduce) { RasaNavHost() }
        }
    }
}
