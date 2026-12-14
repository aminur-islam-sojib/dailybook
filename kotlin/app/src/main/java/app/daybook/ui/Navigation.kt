package app.daybook.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import app.daybook.lib.Period
import app.daybook.lib.PeriodKind
import app.daybook.lib.Periods
import app.daybook.ui.accounts.AccountEditScreen
import app.daybook.ui.accounts.AccountScreen
import app.daybook.ui.accounts.AccountsScreen
import app.daybook.ui.accounts.AccountsSetupScreen
import app.daybook.ui.accounts.TransferScreen
import app.daybook.ui.categories.CategoriesScreen
import app.daybook.ui.categories.CategoryEditScreen
import app.daybook.ui.home.HomeScreen
import app.daybook.ui.loans.LoanEditScreen
import app.daybook.ui.loans.LoansScreen
import app.daybook.ui.loans.PersonScreen
import app.daybook.ui.stats.CategoryDetailScreen
import app.daybook.ui.stats.StatsScreen
import app.daybook.ui.settings.BackupScreen
import app.daybook.ui.settings.ImportScreen
import app.daybook.ui.settings.SettingsScreen
import app.daybook.ui.theme.LocalTheme
import java.net.URLDecoder
import java.net.URLEncoder

/** A screen and its arguments, written as "name?key=value&…" so the back stack can be saved as strings. */
data class Route(val name: String, val args: Map<String, String> = emptyMap()) {
    fun encode(): String = if (args.isEmpty()) name
    else name + "?" + args.entries.joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }

    companion object {
        fun decode(s: String): Route {
            val name = s.substringBefore('?')
            val query = s.substringAfter('?', "")
            val args = if (query.isEmpty()) emptyMap() else query.split('&').associate {
                it.substringBefore('=') to URLDecoder.decode(it.substringAfter('=', ""), "UTF-8")
            }
            return Route(name, args)
        }

        fun account(id: Long, currency: String, period: Period? = null) =
            Route("account", mapOf("id" to id.toString(), "currency" to currency) + (period?.let { Periods.toArgs(it) } ?: emptyMap()))

        fun transfer(id: Long) = Route("transfer", mapOf("id" to id.toString()))

        fun newTransfer(currency: String, from: Long? = null) =
            Route("transfer", mapOf("currency" to currency) + (from?.let { mapOf("from" to it.toString()) } ?: emptyMap()))

        fun person(id: Long) = Route("person", mapOf("id" to id.toString()))

        /** A new loan record; any of the arguments may be left out. */
        fun newLoan(dir: String, currency: String, personId: Long? = null) =
            Route("loan-edit", mapOf("dir" to dir, "currency" to currency) + (personId?.let { mapOf("personId" to it.toString()) } ?: emptyMap()))

        fun categoryDetail(id: Long, currency: String, period: Period) =
            Route("category", mapOf("id" to id.toString(), "currency" to currency) + Periods.toArgs(period))
    }
}

/**
 * The app's screens as a simple back stack. Home is always at the bottom;
 * Back pops one screen. New screens slide in from the right.
 */
@Composable
fun AppNavigation() {
    val t = LocalTheme.current
    var stack by rememberSaveable { mutableStateOf(listOf("home")) }
    fun push(route: Route) { stack = stack + route.encode() }
    fun push(name: String) = push(Route(name))
    fun pop() { if (stack.size > 1) stack = stack.dropLast(1) }
    fun pop(n: Int) { stack = stack.dropLast(n).ifEmpty { listOf("home") } }
    fun home() { stack = listOf("home") }
    BackHandler(enabled = stack.size > 1) { pop() }

    Box(Modifier.fillMaxSize().background(t.c.bg)) {
        AnimatedContent(
            targetState = stack,
            transitionSpec = {
                if (targetState.size >= initialState.size) {
                    slideInHorizontally(tween(250)) { it } togetherWith slideOutHorizontally(tween(250)) { -it / 4 }
                } else {
                    slideInHorizontally(tween(250)) { -it / 4 } togetherWith slideOutHorizontally(tween(250)) { it }
                }
            },
            contentKey = { it.size.toString() + it.last() },
            label = "screens",
        ) { s ->
            val route = Route.decode(s.last())
            val a = route.args
            when (route.name) {
                "menu" -> MenuScreen(onBack = ::pop, onOpen = { push(it) })
                "settings" -> SettingsScreen(onBack = ::pop, onBackup = { push("backup") }, onImport = { push("import") })
                "backup" -> BackupScreen(onBack = ::pop, onHome = ::home, onImport = { push("import") })
                "import" -> ImportScreen(onBack = ::pop, onHome = ::home)
                "categories" -> CategoriesScreen(
                    onBack = ::pop,
                    onOpen = { push(Route("category", mapOf("id" to it.toString()))) },
                    onNew = { push(Route("category-edit", mapOf("type" to it))) },
                )
                "category-edit" -> CategoryEditScreen(a["id"]?.toLongOrNull(), a["type"], onBack = ::pop)
                "stats" -> StatsScreen(a, onBack = ::pop, onOpenCategory = { id, cur, p -> push(Route.categoryDetail(id, cur, p)) })
                "category" -> CategoryDetailScreen(
                    a["id"]?.toLongOrNull() ?: -1, a, onBack = ::pop,
                    onEdit = { push(Route("category-edit", mapOf("id" to it.toString()))) },
                )
                "loans" -> LoansScreen(
                    onBack = ::pop,
                    onOpenPerson = { push(Route.person(it)) },
                    onNew = { dir, cur -> push(Route.newLoan(dir, cur)) },
                )
                "person" -> PersonScreen(
                    a["id"]?.toLongOrNull() ?: -1,
                    onBack = ::pop,
                    onRecord = { id, dir, cur -> push(Route.newLoan(dir, cur, id)) },
                    onEditRecord = { push(Route("loan-edit", mapOf("id" to it.toString()))) },
                )
                "loan-edit" -> LoanEditScreen(a, onBack = ::pop)
                "accounts" -> AccountsScreen(
                    onBack = ::pop,
                    onOpen = { id, cur -> push(Route.account(id, cur)) },
                    onNew = { push("account-edit") },
                    onSetup = { push("accounts-setup") },
                )
                "account" -> AccountScreen(
                    a["id"]?.toLongOrNull() ?: -1, a, onBack = ::pop,
                    onEdit = { push(Route("account-edit", mapOf("id" to it.toString()))) },
                    onMove = { from, cur -> push(Route.newTransfer(cur, from)) },
                    onOpenTransfer = { push(Route.transfer(it)) },
                    onOpenLoan = { push(Route("loan-edit", mapOf("id" to it.toString()))) },
                )
                "account-edit" -> AccountEditScreen(a["id"]?.toLongOrNull(), onBack = ::pop, onDeleted = {
                    // The account's page behind this one can't show a deleted account.
                    val behind = stack.getOrNull(stack.size - 2)?.let { Route.decode(it).name }
                    if (behind == "account") pop(2) else pop()
                })
                "accounts-setup" -> AccountsSetupScreen(onBack = ::pop, onOther = { push("account-edit") })
                "transfer" -> TransferScreen(a, onBack = ::pop)
                else -> HomeScreen(
                    onMenu = { push("menu") },
                    onRestore = { push("backup") },
                    onOpenCategory = { id, cur, range -> push(Route.categoryDetail(id, cur, Period(PeriodKind.MONTH, range))) },
                    onOpenPerson = { push(Route.person(it)) },
                    onOpenLoans = { push("loans") },
                    onOpenAccount = { id, cur, range -> push(Route.account(id, cur, Period(PeriodKind.MONTH, range))) },
                    onMoveMoney = { push(Route.newTransfer(it)) },
                    onSetupAccounts = { push("accounts-setup") },
                    onOpenTransfer = { push(Route.transfer(it)) },
                )
            }
        }
        SnackbarHost()
    }
}

