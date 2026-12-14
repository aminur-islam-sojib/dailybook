package app.daybook.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.lib.Currencies
import app.daybook.lib.Dates
import app.daybook.lib.DayRange
import app.daybook.ui.CurrencyChips
import app.daybook.ui.AppText
import app.daybook.ui.BottomSheet
import app.daybook.ui.IconButton
import app.daybook.ui.RichText
import app.daybook.ui.entry.EntryRequest
import app.daybook.ui.entry.EntrySheet
import app.daybook.ui.rememberQuery
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant

/** Height of the Income / Expenses bar, without the navigation bar under it. */
private val BOTTOM_ACTIONS_HEIGHT = 92.dp

/**
 * Home: the month at a glance, today, accounts and the last 7 days, with the
 * two big buttons at the bottom and the Add / Edit sheet over everything.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    onMenu: () -> Unit,
    onRestore: () -> Unit,
    onOpenCategory: (Long, String, DayRange) -> Unit,
    onOpenPerson: (Long) -> Unit = {},
    onOpenLoans: () -> Unit = {},
    onOpenAccount: (Long, String, DayRange) -> Unit = { _, _, _ -> },
    onMoveMoney: (String) -> Unit = {},
    onSetupAccounts: () -> Unit = {},
    onOpenTransfer: (Long) -> Unit = {},
) {
    val t = LocalTheme.current
    val app = appOf()
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val mainCurrency = settings.mainCurrency

    // Which month is shown.
    val todayDay = rememberQuery { Dates.today() }
    val now = Dates.fromEpochDay(todayDay)
    var year by rememberSaveable { mutableIntStateOf(now.year) }
    var month by rememberSaveable { mutableIntStateOf(now.month) }
    val isCurrent = year == now.year && month == now.month
    val range = remember(year, month) { Dates.monthRange(year, month) }
    val monthName = Dates.MONTHS_LONG[month - 1]
    val prevMonthName = Dates.MONTHS_LONG[Dates.addMonths(year, month, -1).second - 1]
    fun move(delta: Int) {
        val (y, m) = Dates.addMonths(year, month, delta)
        year = y; month = m
    }

    // Which currency is shown (a switcher appears once a second currency has data).
    val currencies = rememberQuery(mainCurrency) { app.queries.currenciesInUse(mainCurrency) }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    val currency = picked?.takeIf { it in currencies } ?: mainCurrency

    val anyData = rememberQuery { app.queries.hasAnyData() }
    val summary = rememberQuery(currency, range) { app.queries.periodSummary(currency, range) }

    // Add / Edit sheet. `opened` remounts the form each time so it starts fresh;
    // the request stays while the sheet slides away.
    var request by remember { mutableStateOf<EntryRequest?>(null) }
    var opened by remember { mutableIntStateOf(0) }
    var sheetVisible by remember { mutableStateOf(false) }
    fun openSheet(r: EntryRequest) {
        request = r; opened++; sheetVisible = true
    }

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(Modifier.fillMaxSize().background(t.c.bg)) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = top + 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // The welcome screen shows the name large, so the bar keeps only the menu.
                if (anyData) {
                    RichText(
                        buildAnnotatedString {
                            append("Day")
                            pushStyle(SpanStyle(color = t.c.primary)); append("Book"); pop()
                        },
                        Modifier.semantics { heading() },
                        TypeVariant.Title,
                    )
                }
                Spacer(Modifier.weight(1f))
                IconButton("menu", "Menu", onMenu)
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottom + BOTTOM_ACTIONS_HEIGHT + 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (!anyData) {
                    WelcomeCard(onRestore)
                } else {
                    PeriodSwitcher(year, month, isCurrent, onPrev = { move(-1) }, onNext = { move(1) }, onToday = {
                        year = now.year; month = now.month
                    })
                    CurrencyChips(currencies, currency) { picked = it }
                    SummaryCard(summary, currency, prevMonthName)
                    BreakdownCard(currency, range, monthName, { id -> onOpenCategory(id, currency, range) }, onOpenPerson, onOpenLoans)
                    if (isCurrent) TodayCard(currency, todayDay)
                    AccountsSetupCard(onSetupAccounts)
                    AccountsCard(currency, range, { id -> onOpenAccount(id, currency, range) }, { onMoveMoney(currency) })
                    // A past month shows its own last 7 days.
                    RecentList(currency, minOf(todayDay, range.end), todayDay, onEdit = { openSheet(EntryRequest.Edit(it)) }, onOpenTransfer = onOpenTransfer)
                }
            }
        }

        BottomActions(
            onIncome = { openSheet(EntryRequest.Add("INCOME", currency)) },
            onExpense = { openSheet(EntryRequest.Add("EXPENSE", currency)) },
            modifier = Modifier.align(Alignment.BottomCenter).background(t.c.bg).padding(bottom = bottom + 12.dp),
        )

        BottomSheet(visible = sheetVisible, onDismiss = { sheetVisible = false }) {
            val r = request
            if (r != null) key(opened) { EntrySheet(r, onClose = { sheetVisible = false }) }
        }
    }
}
