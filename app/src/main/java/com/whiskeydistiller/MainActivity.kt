package com.whiskeydistiller

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val database = GameDatabase(this)
        setContent {
            val dark = isSystemInDarkTheme()
            MaterialTheme(
                colorScheme = if (dark) {
                    darkColorScheme(
                        primary = Color(0xFFE0B873),
                        secondary = Color(0xFFE2B780),
                        background = Color(0xFF17120F),
                        surface = Color(0xFF261D17),
                        onBackground = Color(0xFFF4E4D4),
                        onSurface = Color(0xFFF4E4D4),
                        onSurfaceVariant = Color(0xFFD8C4B2),
                    )
                } else {
                    lightColorScheme(
                        primary = Color(0xFF704214),
                        secondary = Color(0xFF9C6535),
                        background = Color(0xFFFFF8F0),
                        surface = Color(0xFFFFFBF6),
                    )
                },
            ) {
                WhiskeyDistillerApp(database)
            }
        }
    }
}
