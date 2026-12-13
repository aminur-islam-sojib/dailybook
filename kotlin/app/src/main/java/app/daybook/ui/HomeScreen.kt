package app.daybook.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.DayBookApp
import app.daybook.data.CategoryTotal
import app.daybook.data.CategoryType
import app.daybook.data.DayStats
import app.daybook.data.Entries
import app.daybook.data.LoanBalanceRow
import app.daybook.data.PeriodSummary
import app.daybook.data.Queries
import app.daybook.data.RecentEntryRow
import app.daybook.data.RecentTransferRow
import app.daybook.lib.Currencies
import app.daybook.lib.Dates
import app.daybook.lib.DayRange
import app.daybook.lib.Money
import app.daybook.lib.Period
import app.daybook.lib.PeriodKind
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.Space
import app.daybook.ui.theme.TypeVariant
import app.daybook.ui.theme.parseHex
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private enum class BreakdownTab { EXPENSE, INCOME, LOANS }

private val BREAKDOWN_TABS = listOf(
    TabItem(BreakdownTab.EXPENSE, "Expenses"),
    TabItem(BreakdownTab.INCOME, "Income"),
    TabItem(BreakdownTab.LOANS, "Loans"),
)

private const val MAX_DONUT_SLICES = 5

@Composable
fun HomeScreen(
    app: DayBookApp,
    onOpenMenu: () -> Unit,
    onOpenBackupCheck: () -> Unit,
    onOpenSheet: (EntrySheetRequest) -> Unit,
    onOpenCategoryDetail: (categoryId: Long, currency: String, period: Period) -> Unit,
) {
    val t = LocalTheme.current
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val changeTick by app.db.changes.collectAsStateWithLifecycle()

    val todayDay = Dates.today()
    val now = remember(todayDay) { Dates.fromEpochDay(todayDay) }
    var ym by remember { mutableStateOf(now.year to now.month) }
    val isCurrent = ym.first == now.year && ym.second == now.month
    val range = remember(ym) { Dates.monthRange(ym.first, ym.second) }
    val monthName = Dates.MONTHS_LONG[ym.second - 1]
    val prevMonthName = remember(ym) {
        val prev = Dates.addMonths(ym.first, ym.second, -1)
        Dates.MONTHS_LONG[prev.second - 1]
    }

    val currencies = remember(changeTick, settings.mainCurrency) {
        app.queries.currenciesInUse(settings.mainCurrency)
    }
    var pickedCurrency by remember { mutableStateOf<String?>(null) }
    val currency = if (pickedCurrency != null && pickedCurrency in currencies) pickedCurrency!! else settings.mainCurrency

    val anyData = remember(changeTick) { app.queries.hasAnyData() }
    val summary = remember(changeTick, currency, range) { app.queries.periodSummary(currency, range) }
    val expenseCats = remember(changeTick, currency, range) {
        app.queries.totalsByCategory(CategoryType.EXPENSE, currency, range)
    }
    val incomeCats = remember(changeTick, currency, range) {
        app.queries.totalsByCategory(CategoryType.INCOME, currency, range)
    }
    val loanRows = remember(changeTick, currency) { app.queries.loanBalances(currency) }
    val todayStats = remember(changeTick, currency, todayDay, isCurrent) {
        if (isCurrent) app.queries.dayStats(currency, todayDay) else null
    }

    val recentEnd = minOf(todayDay, range.end)
    val recentEntries = remember(changeTick, currency, recentEnd) {
        app.queries.recentEntries(currency, recentEnd)
    }
    val recentTransfers = remember(changeTick, currency, recentEnd) {
        app.queries.recentTransfers(currency, recentEnd)
    }
    val showAccount = remember(changeTick) { app.queries.hasSeveralAccounts() }
    val closingBalances = remember(changeTick, currency, recentEnd) {
        app.queries.closingBalances(currency, DayRange(recentEnd - Queries.RECENT_DAYS + 1, recentEnd))
    }

    Box(Modifier.fillMaxSize().background(t.c.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            // Fixed top bar
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(top = Space.md, bottom = Space.sm),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (anyData) {
                    val title = buildAnnotatedString {
                        append("Day")
                        withStyle(SpanStyle(color = t.c.primary)) { append("Book") }
                    }
                    BasicText(
                        text = title,
                        modifier = Modifier.semantics { heading() },
                        style = t.type(TypeVariant.Title),
                    )
                } else {
                    Spacer(Modifier.size(1.dp))
                }
                IconButton("menu", "Menu", onOpenMenu)
            }

            // Scrollable content
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = Space.xs, bottom = 108.dp),
                verticalArrangement = Arrangement.spacedBy(Space.lg),
            ) {
                if (!anyData) {
                    WelcomeCard(onRestoreBackup = onOpenBackupCheck)
                } else {
                    PeriodSwitcher(
                        year = ym.first,
                        month = ym.second,
                        isCurrent = isCurrent,
                        onPrev = { ym = Dates.addMonths(ym.first, ym.second, -1) },
                        onNext = { ym = Dates.addMonths(ym.first, ym.second, 1) },
                        onToday = { ym = now.year to now.month },
                    )

                    if (currencies.size > 1) {
                        CurrencyChipsRow(
                            currencies = currencies,
                            selected = currency,
                            onSelect = { pickedCurrency = it },
                        )
                    }

                    SummaryCard(summary = summary, currency = currency, previousMonthName = prevMonthName)

                    BreakdownCard(
                        currency = currency,
                        monthName = monthName,
                        expenseCats = expenseCats,
                        incomeCats = incomeCats,
                        loanRows = loanRows,
                        onPressCategory = { catId ->
                            onOpenCategoryDetail(catId, currency, Period(PeriodKind.MONTH, range))
                        },
                    )

                    if (todayStats != null) {
                        TodayCard(stats = todayStats, currency = currency, day = todayDay)
                    }

                    RecentList(
                        currency = currency,
                        today = todayDay,
                        entries = recentEntries,
                        transfers = recentTransfers,
                        balances = closingBalances,
                        showAccount = showAccount,
                        onEdit = { id -> onOpenSheet(EntrySheetRequest.Edit(id)) },
                        onDeleteEntry = { id ->
                            val removed = Entries.delete(app.db, id)
                            if (removed != null) {
                                SnackbarBus.show("Entry deleted", "Undo") { Entries.restore(app.db, removed) }
                            }
                        },
                    )
                }
            }
        }

        BottomActions(
            modifier = Modifier.align(Alignment.BottomCenter),
            onIncome = { onOpenSheet(EntrySheetRequest.Add(CategoryType.INCOME, currency)) },
            onExpense = { onOpenSheet(EntrySheetRequest.Add(CategoryType.EXPENSE, currency)) },
        )
    }
}

@Composable
private fun WelcomeCard(onRestoreBackup: () -> Unit) {
    val t = LocalTheme.current
    val features = listOf(
        Triple("lightning-bolt", "Add in seconds", "Type the amount, tap a category, done."),
        Triple("chart-donut", "See where it goes", "Monthly totals, categories and charts."),
        Triple("account-cash-outline", "Lend & borrow", "Know who owes you, and whom you owe."),
        Triple("shield-lock-outline", "Yours alone", "Stays on this phone. Works offline."),
    )
    Column(
        Modifier.fillMaxWidth().padding(top = Space.sm),
        verticalArrangement = Arrangement.spacedBy(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.sm)) {
            Logo(size = 88.dp)
            val title = buildAnnotatedString {
                append("Welcome to Day")
                withStyle(SpanStyle(color = t.c.primary)) { append("Book") }
            }
            BasicText(
                text = title,
                modifier = Modifier.semantics { heading() },
                style = t.type(TypeVariant.Title).copy(textAlign = TextAlign.Center),
            )
            AppText("Your money, day by day.", color = t.c.textMuted, align = TextAlign.Center)
        }

        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.card))
                .background(t.c.surface)
                .padding(horizontal = Space.lg, vertical = Space.sm),
        ) {
            for ((icon, title, detail) in features) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(Radius.tile))
                            .background(t.c.primary.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(icon, 22.dp, t.c.primary)
                    }
                    Column(Modifier.weight(1f)) {
                        BasicText(title, style = t.type(TypeVariant.Label).copy(fontWeight = FontWeight.Bold))
                        AppText(detail, variant = TypeVariant.Small, color = t.c.textMuted)
                    }
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            BasicText(
                text = "Start with Income or Expenses below",
                style = t.type(TypeVariant.Label).copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            )
            Icon("arrow-down", 22.dp, t.c.primary)
        }

        Box(
            Modifier
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(Radius.pill))
                .clickable(role = Role.Button, onClick = onRestoreBackup)
                .padding(horizontal = Space.md, vertical = Space.sm),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "New phone? Restore a DayBook backup",
                style = t.type(TypeVariant.Small).copy(
                    color = t.c.textMuted,
                    textDecoration = TextDecoration.Underline,
                ),
            )
        }
    }
}

@Composable
private fun PeriodSwitcher(
    year: Int,
    month: Int,
    isCurrent: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onToday: () -> Unit,
) {
    val t = LocalTheme.current
    val label = "${Dates.MONTHS_LONG[month - 1]} $year"
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        IconButton("chevron-left", "Previous month", onPrev)
        Column(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable(enabled = !isCurrent, role = Role.Button, onClick = onToday)
                .semantics { contentDescription = if (isCurrent) label else "Back to this month" },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AppText(label, variant = TypeVariant.Heading)
            if (!isCurrent) {
                AppText("Back to this month", variant = TypeVariant.Small, color = t.c.primary)
            }
        }
        IconButton("chevron-right", "Next month", onNext)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CurrencyChipsRow(currencies: List<String>, selected: String, onSelect: (String) -> Unit) {
    val t = LocalTheme.current
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Space.sm),
        verticalArrangement = Arrangement.spacedBy(Space.sm),
    ) {
        for (code in currencies) {
            val active = code == selected
            Box(
                Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(Radius.pill))
                    .background(if (active) t.c.ink else t.c.surface)
                    .clickable(role = Role.RadioButton) { onSelect(code) }
                    .semantics { this.selected = active }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                AppText(
                    text = "${Currencies.get(code).symbol} $code",
                    variant = TypeVariant.Small,
                    color = if (active) t.c.onInk else t.c.text,
                )
            }
        }
    }
}

@Composable
private fun SummaryCard(summary: PeriodSummary, currency: String, previousMonthName: String) {
    val t = LocalTheme.current
    val showCarry = summary.carriedOver != 0L
    val showLent = summary.totals.lent > 0L
    val showGot = summary.totals.gotBack > 0L
    val showAdjusted = summary.totals.adjusted != 0L

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.card))
            .background(t.c.surface)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            StatColumn("Income", t.c.income, Modifier.weight(1f)) {
                MoneyText(summary.totals.income, currency, variant = TypeVariant.Amount, fit = true)
            }
            StatColumn("Expense", t.c.expense, Modifier.weight(1f)) {
                MoneyText(summary.totals.expense, currency, variant = TypeVariant.Amount, fit = true)
            }
            StatColumn("Balance", t.c.ink, Modifier.weight(1f)) {
                MoneyText(summary.balance, currency, variant = TypeVariant.Amount, fit = true)
            }
        }

        if (showCarry || showLent || showGot || showAdjusted) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(t.c.border))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                if (showCarry) {
                    AppText(
                        text = "Includes ${Money.format(summary.carriedOver, currency)} carried over from $previousMonthName",
                        variant = TypeVariant.Small,
                        color = t.c.textMuted,
                    )
                }
                if (showLent || showGot) {
                    val parts = buildList {
                        if (showLent) add("${Money.format(summary.totals.lent, currency)} lent")
                        if (showGot) add("${Money.format(summary.totals.gotBack, currency)} paid back")
                    }
                    AppText(
                        text = "Loans this month: ${parts.joinToString(", ")}",
                        variant = TypeVariant.Small,
                        color = t.c.textMuted,
                    )
                }
                if (showAdjusted) {
                    AppText(
                        text = "Balance corrections this month: ${Money.format(summary.totals.adjusted, currency, Money.Sign.ALWAYS)}",
                        variant = TypeVariant.Small,
                        color = t.c.textMuted,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatColumn(label: String, dot: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val t = LocalTheme.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            AppText(label, variant = TypeVariant.Small, color = t.c.textMuted)
        }
        content()
    }
}

@Composable
private fun BreakdownCard(
    currency: String,
    monthName: String,
    expenseCats: List<CategoryTotal>,
    incomeCats: List<CategoryTotal>,
    loanRows: List<LoanBalanceRow>,
    onPressCategory: (Long) -> Unit,
) {
    val t = LocalTheme.current
    var tab by remember { mutableStateOf(BreakdownTab.EXPENSE) }

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.card))
            .background(t.c.surface)
            .padding(start = 18.dp, end = 18.dp, bottom = 18.dp),
    ) {
        Tabs(tabs = BREAKDOWN_TABS, value = tab, onChange = { tab = it })
        when (tab) {
            BreakdownTab.LOANS -> LoansPanel(currency = currency, rows = loanRows)
            BreakdownTab.EXPENSE -> CategoryBreakdownPanel(
                rows = expenseCats,
                currency = currency,
                label = "Spent in $monthName",
                emptyText = "No expenses in $monthName.",
                onPressCategory = onPressCategory,
            )
            BreakdownTab.INCOME -> CategoryBreakdownPanel(
                rows = incomeCats,
                currency = currency,
                label = "Income in $monthName",
                emptyText = "No income in $monthName.",
                onPressCategory = onPressCategory,
            )
        }
    }
}

@Composable
fun CategoryBreakdownPanel(
    rows: List<CategoryTotal>,
    currency: String,
    label: String,
    emptyText: String,
    onPressCategory: ((Long) -> Unit)? = null,
) {
    val t = LocalTheme.current
    val total = remember(rows) { rows.sumOf { it.total } }
    val slices = remember(rows, t.c.textFaint) {
        val top = rows.take(MAX_DONUT_SLICES).map { DonutSlice(it.categoryId, it.total, parseHex(it.color)) }
        val rest = rows.drop(MAX_DONUT_SLICES).sumOf { it.total }
        if (rest > 0L) top + DonutSlice(null, rest, t.c.textFaint) else top
    }
    val spoken = remember(rows, total, label, currency) {
        "$label: ${Money.format(total, currency)}. " +
            rows.joinToString(", ") { "${it.name} ${Money.percentOf(it.total, total)} percent" }
    }

    Column(
        Modifier.fillMaxWidth().padding(top = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.fillMaxWidth().padding(vertical = Space.xs), contentAlignment = Alignment.Center) {
            Donut(
                slices = slices,
                accessibilityLabel = spoken,
                onPressSlice = if (onPressCategory != null) {
                    { key -> if (key != null) onPressCategory(key) }
                } else {
                    null
                },
            ) {
                AppText(label, variant = TypeVariant.Small, color = t.c.textMuted, align = TextAlign.Center)
                MoneyText(total, currency, variant = TypeVariant.AmountXL, fit = true, align = TextAlign.Center)
            }
        }
        if (rows.isEmpty()) {
            AppText(emptyText, Modifier.fillMaxWidth(), color = t.c.textMuted, align = TextAlign.Center)
        } else {
            for (r in rows) {
                val pct = Money.percentOf(r.total, total)
                val rowMod = if (onPressCategory != null) {
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(Radius.tile))
                        .clickable(role = Role.Button) { onPressCategory(r.categoryId) }
                        .semantics { contentDescription = "${r.name}, $pct percent, ${Money.format(r.total, currency)}" }
                } else {
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                }
                Row(
                    modifier = rowMod,
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    CategoryIcon(r.icon, r.isEmoji, r.color, size = 44.dp)
                    Column(Modifier.weight(1f)) {
                        AppText(r.name, variant = TypeVariant.Label, maxLines = 1)
                        AppText("$pct%", variant = TypeVariant.Small, color = t.c.textMuted)
                    }
                    MoneyText(r.total, currency, variant = TypeVariant.Label, bold = true)
                    if (onPressCategory != null) {
                        Icon("chevron-right", 20.dp, t.c.textFaint)
                    }
                }
            }
        }
    }
}

@Composable
private fun LoansPanel(currency: String, rows: List<LoanBalanceRow>) {
    val t = LocalTheme.current
    val toGet = remember(rows) { rows.filter { it.balance > 0 }.sumOf { it.balance } }
    val toGive = remember(rows) { rows.filter { it.balance < 0 }.sumOf { -it.balance } }

    Column(
        Modifier.fillMaxWidth().padding(top = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.md)) {
            Column(Modifier.weight(1f)) {
                AppText("You'll get", variant = TypeVariant.Small, color = t.c.textMuted)
                MoneyText(toGet, currency, variant = TypeVariant.Amount, color = t.c.income, fit = true)
            }
            Column(Modifier.weight(1f)) {
                AppText("You'll give", variant = TypeVariant.Small, color = t.c.textMuted)
                MoneyText(toGive, currency, variant = TypeVariant.Amount, color = t.c.expense, fit = true)
            }
        }
        if (rows.isEmpty()) {
            AppText("No open loans.", color = t.c.textMuted)
        } else {
            for (r in rows) {
                val owesYou = r.balance > 0
                val color = if (owesYou) t.c.income else t.c.expense
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                ) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(color),
                        contentAlignment = Alignment.Center,
                    ) {
                        val initial = r.name.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?"
                        AppText(initial, variant = TypeVariant.Heading, color = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        AppText(r.name, variant = TypeVariant.Label, maxLines = 1)
                        AppText(if (owesYou) "Owes you" else "You owe", variant = TypeVariant.Small, color = t.c.textMuted)
                    }
                    MoneyText(abs(r.balance), currency, variant = TypeVariant.Label, color = color, bold = true)
                }
            }
        }
    }
}

@Composable
private fun TodayCard(stats: DayStats, currency: String, day: Int) {
    val t = LocalTheme.current
    val diff = stats.expense - stats.weekAverage

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.card))
            .background(t.c.surface)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            AppText("Today", variant = TypeVariant.Heading)
            val countSuffix = when {
                stats.count == 1L -> " · 1 entry"
                stats.count > 1L -> " · ${stats.count} entries"
                else -> ""
            }
            AppText("${Dates.formatDay(day, day)}$countSuffix", variant = TypeVariant.Small, color = t.c.textMuted)
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Space.sm)) {
            StatColumn("Spent", t.c.expense, Modifier.weight(1f)) {
                MoneyText(stats.expense, currency, variant = TypeVariant.Amount, fit = true)
            }
            StatColumn("Earned", t.c.income, Modifier.weight(1f)) {
                MoneyText(stats.income, currency, variant = TypeVariant.Amount, fit = true)
            }
        }

        Box(Modifier.fillMaxWidth().height(1.dp).background(t.c.border))

        val comparison = when {
            stats.weekAverage == 0L && stats.count == 0L ->
                buildAnnotatedString { append("Nothing added yet today.") }
            stats.weekAverage == 0L ->
                buildAnnotatedString { append("No spending in the 7 days before today.") }
            stats.expense == 0L ->
                buildAnnotatedString {
                    append("Nothing spent yet. Your 7-day average is ${Money.format(stats.weekAverage, currency)}/day")
                }
            diff == 0L ->
                buildAnnotatedString { append("Right on your 7-day average.") }
            else -> buildAnnotatedString {
                withStyle(SpanStyle(color = if (diff > 0) t.c.expense else t.c.income, fontWeight = FontWeight.Bold)) {
                    append(Money.format(abs(diff), currency))
                }
                append(if (diff > 0) " more" else " less")
                append(" than your 7-day average of ${Money.format(stats.weekAverage, currency)}/day")
            }
        }
        BasicText(
            text = comparison,
            style = t.type(TypeVariant.Small).copy(color = t.c.textMuted),
        )
    }
}

private sealed interface RecentItem {
    val epochDay: Int
    val at: Long
    data class EntryItem(val row: RecentEntryRow) : RecentItem {
        override val epochDay get() = row.epochDay
        override val at get() = row.at
    }
    data class TransferItem(val row: RecentTransferRow) : RecentItem {
        override val epochDay get() = row.epochDay
        override val at get() = row.at
    }
}

private data class RecentDayGroup(val day: Int, val spent: Long, val items: List<RecentItem>)

@Composable
private fun RecentList(
    currency: String,
    today: Int,
    entries: List<RecentEntryRow>,
    transfers: List<RecentTransferRow>,
    balances: Map<Int, Long>,
    showAccount: Boolean,
    onEdit: (Long) -> Unit,
    onDeleteEntry: (Long) -> Unit,
) {
    val t = LocalTheme.current
    val groups = remember(entries, transfers) {
        val merged = (entries.map { RecentItem.EntryItem(it) } + transfers.map { RecentItem.TransferItem(it) })
            .sortedWith(
                compareByDescending<RecentItem> { it.epochDay }
                    .thenByDescending { it.at }
                    .thenBy { if (it is RecentItem.TransferItem) 0 else 1 },
            )
        val out = mutableListOf<RecentDayGroup>()
        var curDay = Int.MIN_VALUE
        var spent = 0L
        var bucket = mutableListOf<RecentItem>()
        for (item in merged) {
            if (item.epochDay != curDay) {
                if (bucket.isNotEmpty()) out += RecentDayGroup(curDay, spent, bucket)
                curDay = item.epochDay
                spent = 0L
                bucket = mutableListOf()
            }
            bucket += item
            if (item is RecentItem.EntryItem && item.row.type == CategoryType.EXPENSE) {
                spent += item.row.amount
            }
        }
        if (bucket.isNotEmpty()) out += RecentDayGroup(curDay, spent, bucket)
        out
    }

    if (groups.isEmpty()) return

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            AppText("Recent", variant = TypeVariant.Heading)
            AppText("Last ${Queries.RECENT_DAYS} days", variant = TypeVariant.Small, color = t.c.textMuted)
        }

        for (g in groups) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.card))
                    .background(t.c.surface)
                    .padding(Space.lg),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = Space.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Space.sm),
                ) {
                    AppText(
                        text = Dates.relativeDayLabel(g.day, today),
                        modifier = Modifier.weight(1f),
                        variant = TypeVariant.Label,
                    )
                    Column(horizontalAlignment = Alignment.End) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            AppText("Spent", variant = TypeVariant.Small, color = t.c.textMuted)
                            MoneyText(g.spent, currency, variant = TypeVariant.Small, color = t.c.expense, bold = true)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            AppText("Balance", variant = TypeVariant.Small, color = t.c.textMuted)
                            MoneyText(balances[g.day] ?: 0L, currency, variant = TypeVariant.Small, color = t.c.text, bold = true)
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(t.c.border))

                for (it in g.items) {
                    when (it) {
                        is RecentItem.EntryItem -> RecentEntryItemRow(
                            row = it.row,
                            currency = currency,
                            showAccount = showAccount,
                            onEdit = { onEdit(it.row.id) },
                            onDelete = { onDeleteEntry(it.row.id) },
                        )
                        is RecentItem.TransferItem -> RecentTransferItemRow(
                            row = it.row,
                            currency = currency,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentEntryItemRow(
    row: RecentEntryRow,
    currency: String,
    showAccount: Boolean,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    val t = LocalTheme.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val thresholdPx = with(density) { 80.dp.toPx() }
    val offsetX = remember(row.id) { Animatable(0f) }

    val income = row.type == CategoryType.INCOME
    val detail = remember(row.accountName, row.note, showAccount) {
        listOfNotNull(if (showAccount) row.accountName else null, row.note).joinToString(" · ")
    }

    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.tile))) {
        if (offsetX.value < -2f) {
            Row(
                Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(Radius.tile))
                    .background(t.c.expense)
                    .padding(end = Space.lg),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon("trash-can-outline", 22.dp, t.c.onPrimary)
                    BasicText(
                        "Delete",
                        style = t.type(TypeVariant.Small).copy(color = t.c.onPrimary, fontWeight = FontWeight.Bold),
                    )
                }
            }
        }

        Row(
            Modifier
                .offset { IntOffset(offsetX.value.roundToInt(), 0) }
                .fillMaxWidth()
                .background(t.c.surface)
                .pointerInput(row.id) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { _, dragAmount ->
                            val next = (offsetX.value + dragAmount).coerceIn(-thresholdPx * 1.4f, 0f)
                            scope.launch { offsetX.snapTo(next) }
                        },
                        onDragEnd = {
                            scope.launch {
                                if (offsetX.value <= -thresholdPx) {
                                    onDelete()
                                } else {
                                    offsetX.animateTo(0f)
                                }
                            }
                        },
                        onDragCancel = {
                            scope.launch { offsetX.animateTo(0f) }
                        },
                    )
                }
                .clickable(role = Role.Button, onClick = onEdit)
                .semantics {
                    customActions = listOf(
                        CustomAccessibilityAction("Delete") {
                            onDelete()
                            true
                        },
                    )
                }
                .padding(vertical = Space.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            CategoryIcon(row.icon, row.isEmoji, row.color, size = 40.dp)
            Column(Modifier.weight(1f)) {
                AppText(row.categoryName, variant = TypeVariant.Label, maxLines = 1)
                if (detail.isNotEmpty()) {
                    AppText(detail, variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 1)
                }
            }
            MoneyText(
                minor = if (income) row.amount else -row.amount,
                currency = currency,
                variant = TypeVariant.Label,
                sign = Money.Sign.ALWAYS,
                color = if (income) t.c.income else t.c.text,
                bold = true,
            )
        }
    }
}

@Composable
private fun RecentTransferItemRow(row: RecentTransferRow, currency: String) {
    val t = LocalTheme.current
    Row(
        Modifier.fillMaxWidth().padding(vertical = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Box(
            Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(Radius.tile))
                .background(t.c.surfaceSunken),
            contentAlignment = Alignment.Center,
        ) {
            Icon("swap-vertical", 22.dp, t.c.textMuted)
        }
        Column(Modifier.weight(1f)) {
            AppText("${row.fromName} → ${row.toName}", variant = TypeVariant.Label, maxLines = 1)
            AppText(
                text = if (row.note != null) "Transfer · ${row.note}" else "Transfer",
                variant = TypeVariant.Small,
                color = t.c.textMuted,
                maxLines = 1,
            )
        }
        MoneyText(row.amount, currency, variant = TypeVariant.Label, color = t.c.textMuted, bold = true)
    }
}

@Composable
private fun BottomActions(
    modifier: Modifier = Modifier,
    onIncome: () -> Unit,
    onExpense: () -> Unit,
) {
    val t = LocalTheme.current
    Row(
        modifier
            .fillMaxWidth()
            .background(t.c.bg)
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = Space.md),
        horizontalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        Row(
            Modifier
                .weight(1f)
                .height(60.dp)
                .clip(RoundedCornerShape(Radius.pill))
                .background(t.c.ink)
                .clickable(role = Role.Button, onClick = onIncome)
                .semantics { contentDescription = "Add income" },
            horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon("plus", 22.dp, t.c.onInk)
            AppText("Income", variant = TypeVariant.Heading, color = t.c.onInk)
        }
        Row(
            Modifier
                .weight(1f)
                .height(60.dp)
                .clip(RoundedCornerShape(Radius.pill))
                .background(t.c.primary)
                .clickable(role = Role.Button, onClick = onExpense)
                .semantics { contentDescription = "Add expense" },
            horizontalArrangement = Arrangement.spacedBy(Space.sm, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon("minus", 22.dp, t.c.onPrimary)
            AppText("Expenses", variant = TypeVariant.Heading, color = t.c.onPrimary)
        }
    }
}
