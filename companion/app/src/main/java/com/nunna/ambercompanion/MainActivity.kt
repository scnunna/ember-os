package com.nunna.ambercompanion

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.nunna.ambercompanion.android.AppGraph
import com.nunna.ambercompanion.android.LinkService
import com.nunna.ambercompanion.ui.*

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppGraph.init(this)
        LinkService.start(this)
        setContent {
            fun c(v: Int) = Color(v)
            val scheme = if (isSystemInDarkTheme()) darkColorScheme(
                primary = c(AmberPalette.DARK_PRIMARY), onPrimary = c(AmberPalette.DARK_ON_PRIMARY),
                background = c(AmberPalette.DARK_SURFACE), onBackground = c(AmberPalette.DARK_ON_SURFACE),
                surface = c(AmberPalette.DARK_SURFACE), onSurface = c(AmberPalette.DARK_ON_SURFACE),
                secondaryContainer = c(AmberPalette.DARK_SECONDARY_CONTAINER), onSecondaryContainer = c(AmberPalette.DARK_ON_SECONDARY_CONTAINER),
                surfaceVariant = c(AmberPalette.DARK_SURFACE_VARIANT), onSurfaceVariant = c(AmberPalette.DARK_ON_SURFACE_VARIANT),
                errorContainer = c(AmberPalette.DARK_ERROR_CONTAINER), onErrorContainer = c(AmberPalette.DARK_ON_ERROR_CONTAINER),
            ) else lightColorScheme(
                primary = c(AmberPalette.LIGHT_PRIMARY), onPrimary = c(AmberPalette.LIGHT_ON_PRIMARY),
                background = c(AmberPalette.LIGHT_SURFACE), onBackground = c(AmberPalette.LIGHT_ON_SURFACE),
                surface = c(AmberPalette.LIGHT_SURFACE), onSurface = c(AmberPalette.LIGHT_ON_SURFACE),
                secondaryContainer = c(AmberPalette.LIGHT_SECONDARY_CONTAINER), onSecondaryContainer = c(AmberPalette.LIGHT_ON_SECONDARY_CONTAINER),
                surfaceVariant = c(AmberPalette.LIGHT_SURFACE_VARIANT), onSurfaceVariant = c(AmberPalette.LIGHT_ON_SURFACE_VARIANT),
                errorContainer = c(AmberPalette.LIGHT_ERROR_CONTAINER), onErrorContainer = c(AmberPalette.LIGHT_ON_ERROR_CONTAINER),
            )
            MaterialTheme(colorScheme = scheme) {
                Surface(Modifier.fillMaxSize()) {
                    var screen by rememberSaveable { mutableStateOf(Screen.HOME.name) }
                    var openNote by rememberSaveable { mutableStateOf<String?>(null) }
                    val cur = Screen.valueOf(screen)
                    BackHandler(enabled = cur != Screen.HOME) {
                        screen = when (cur) { Screen.NOTE -> Screen.NOTES.name; Screen.BENCH -> Screen.SETTINGS.name; else -> Screen.HOME.name }
                    }
                    ConfirmDialog()
                    when (cur) {
                        Screen.HOME -> HomeScreen { screen = it.name }
                        Screen.NOTIFS -> NotifScreen { screen = Screen.HOME.name }
                        Screen.STEPS -> StepsScreen { screen = Screen.HOME.name }
                        Screen.APPS -> WatchAppsScreen { screen = Screen.HOME.name }
                        Screen.NOTES -> NotesScreen(onBack = { screen = Screen.HOME.name }, onOpen = { openNote = it; screen = Screen.NOTE.name })
                        Screen.NOTE -> NoteScreen(openNote ?: "") { screen = Screen.NOTES.name }
                        Screen.TRANSLATE -> TranslateScreen { screen = Screen.HOME.name }
                        Screen.PRACTICE -> PracticeScreen { screen = Screen.HOME.name }
                        Screen.AMBER -> AmberScreen { screen = Screen.HOME.name }
                        Screen.SETTINGS -> SettingsScreen(go = { screen = it.name }) { screen = Screen.HOME.name }
                        Screen.BENCH -> BenchScreen { screen = Screen.SETTINGS.name }
                    }
                }
            }
        }
    }
}
