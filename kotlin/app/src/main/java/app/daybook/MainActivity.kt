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
import app.daybook.lib.Dates
import app.daybook.lib.Period
import app.daybook.lib.PeriodKind
import app.daybook.lib.Periods
import app.daybook.ui.CategoriesScreen
import app.daybook.ui.CategoryDetailScreen
import app.daybook.ui.CategoryEditScreen
import app.daybook.ui.EntrySheetOverlay
import app.daybook.ui.EntrySheetRequest
import app.daybook.ui.HomeScreen
import app.daybook.ui.MenuScreen
import app.daybook.ui.PhaseOneScreen
import app.daybook.ui.SnackbarHost
import app.daybook.ui.StatsScreen
import app.daybook.ui.theme.DayBookTheme

private sealed interface Route {
    data object Home : Route
    data object Menu : Route
    data object Categories : Route
    data class CategoryEdit(val categoryId: Long?, val initialType: String) : Route
    data object Stats : Route
    data class CategoryDetail(val categoryId: Long, val currency: String?, val period: Period) : Route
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
                onOpenCategoryDetail = { id, cur, p -> push(Route.CategoryDetail(id, cur, p)) },
            )
            Route.Menu -> MenuScreen(
                onBack = ::pop,
                onOpenCategories = { push(Route.Categories) },
                onOpenStats = { push(Route.Stats) },
                onOpenBackupCheck = { push(Route.BackupCheck) },
            )
            Route.Categories -> CategoriesScreen(
                app = app,
                onBack = ::pop,
                onOpenCategoryDetail = { id ->
                    push(Route.CategoryDetail(id, null, Periods.periodAround(PeriodKind.MONTH, Dates.today())))
                },
                onOpenCategoryCreate = { type -> push(Route.CategoryEdit(null, type)) },
            )
            is Route.CategoryEdit -> CategoryEditScreen(
                app = app,
                categoryId = current.categoryId,
                initialType = current.initialType,
                onBack = ::pop,
            )
            Route.Stats -> StatsScreen(
                app = app,
                onBack = ::pop,
                onOpenCategoryDetail = { id, cur, p -> push(Route.CategoryDetail(id, cur, p)) },
            )
            is Route.CategoryDetail -> CategoryDetailScreen(
                app = app,
                categoryId = current.categoryId,
                initialCurrency = current.currency,
                initialPeriod = current.period,
                onBack = ::pop,
                onEditCategory = { id -> push(Route.CategoryEdit(id, "EXPENSE")) },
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
