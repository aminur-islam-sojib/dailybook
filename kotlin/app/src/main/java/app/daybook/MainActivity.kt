package app.daybook

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.ui.EntrySheetOverlay
import app.daybook.ui.EntrySheetRequest
import app.daybook.ui.HomeScreen
import app.daybook.ui.MenuScreen
import app.daybook.ui.PhaseOneScreen
import app.daybook.ui.SnackbarHost
import app.daybook.ui.theme.DayBookTheme

private sealed interface Route {
    data object Home : Route
    data object Menu : Route
    data object BackupCheck : Route
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as DayBookApp
        setContent {
            val settings by app.settings.values.collectAsStateWithLifecycle()
            val dark = settings.themeMode == "dark" || (settings.themeMode == "system" && isSystemInDarkTheme())
            LaunchedEffect(dark) {
                val style = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            DayBookTheme(settings.themeMode, settings.textScale.toFloat()) {
                DayBookRoot(app)
            }
        }
    }
}

@Composable
fun DayBookRoot(app: DayBookApp) {
    val stack = remember { mutableStateListOf<Route>(Route.Home) }
    var sheetRequest by remember { mutableStateOf<EntrySheetRequest?>(null) }
    var sheetOpenKey by remember { mutableIntStateOf(0) }

    fun push(route: Route) {
        if (stack.lastOrNull() != route) stack += route
    }

    fun pop() {
        if (stack.size > 1) stack.removeAt(stack.lastIndex)
    }

    val current = stack.last()
    if (stack.size > 1 && sheetRequest == null) {
        BackHandler(onBack = ::pop)
    }

    Box(Modifier.fillMaxSize()) {
        when (current) {
            Route.Home -> HomeScreen(
                app = app,
                onOpenMenu = { push(Route.Menu) },
                onOpenBackupCheck = { push(Route.BackupCheck) },
                onOpenSheet = { req ->
                    sheetOpenKey++
                    sheetRequest = req
                },
            )
            Route.Menu -> MenuScreen(
                onBack = ::pop,
                onOpenBackupCheck = { push(Route.BackupCheck) },
            )
            Route.BackupCheck -> PhaseOneScreen(app = app, onBack = ::pop)
        }

        EntrySheetOverlay(
            app = app,
            request = sheetRequest,
            openKey = sheetOpenKey,
            onDismiss = { sheetRequest = null },
        )

        SnackbarHost(bottomOffset = if (current == Route.Home) 96.dp else 16.dp)
    }
}
