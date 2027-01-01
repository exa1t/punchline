package com.pill.island

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.pill.island.ui.AppsScreen
import com.pill.island.ui.HomeScreen
import com.pill.island.ui.PillTheme
import com.pill.island.ui.PositionScreen

class MainActivity : ComponentActivity() {
    private enum class Page { HOME, POSITION, APPS }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            PillTheme {
                var page by rememberSaveable { mutableStateOf(Page.HOME) }
                val goHome = { page = Page.HOME }
                BackHandler(enabled = page != Page.HOME, onBack = goHome)
                when (page) {
                    Page.HOME -> HomeScreen(
                        pillSettings,
                        onOpenPosition = { page = Page.POSITION },
                        onOpenApps = { page = Page.APPS },
                    )
                    Page.POSITION -> PositionScreen(pillSettings, onBack = goHome)
                    Page.APPS -> AppsScreen(pillSettings, onBack = goHome)
                }
            }
        }
    }
}
