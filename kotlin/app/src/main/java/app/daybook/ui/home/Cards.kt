package app.daybook.ui.home

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.ui.TintBadge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.daybook.DayBookApp
import app.daybook.data.CategoryType
import app.daybook.data.PeriodSummary
import app.daybook.lib.Dates
import app.daybook.lib.DayRange
import app.daybook.lib.Money
import app.daybook.ui.AppText
import app.daybook.ui.CategoryIcon
import app.daybook.ui.DotLabel
import app.daybook.ui.Icon
import app.daybook.ui.IconButton
import app.daybook.ui.MoneyText
import app.daybook.ui.RichText
import app.daybook.ui.appendMoney
import app.daybook.ui.rememberQuery
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant
import app.daybook.ui.theme.parseHex

@Composable
private fun SurfaceCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val t = LocalTheme.current
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).then(modifier)) { content() }
}

@Composable
private fun Hairline() {
    Box(Modifier.fillMaxWidth().height(0.5.dp).background(LocalTheme.current.c.border))
}

/** ‹ December 2026 › — tap the title to jump back to this month. */
@Composable
fun PeriodSwitcher(year: Int, month: Int, isCurrent: Boolean, onPrev: () -> Unit, onNext: () -> Unit, onToday: () -> Unit) {
    val t = LocalTheme.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton("chevron-left", "Previous month", onPrev)
        Column(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clickable(enabled = !isCurrent, role = Role.Button, onClickLabel = "Back to this month", onClick = onToday),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AppText("${Dates.MONTHS_LONG[month - 1]} $year", variant = TypeVariant.Heading)
            if (!isCurrent) AppText("Back to this month", variant = TypeVariant.Small, color = t.c.primary)
        }
        IconButton("chevron-right", "Next month", onNext)
    }
}

/** Income · Expense · Balance, plus what the balance includes. */
@Composable
fun SummaryCard(summary: PeriodSummary, currency: String, previousMonthName: String) {
    val t = LocalTheme.current
    val s = summary.totals
    SurfaceCard(Modifier.padding(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatColumn("Income", t.c.income) { MoneyText(s.income, currency, variant = TypeVariant.Amount, fit = true) }
                StatColumn("Expense", t.c.expense) { MoneyText(s.expense, currency, variant = TypeVariant.Amount, fit = true) }
                StatColumn("Balance", t.c.ink) { MoneyText(summary.balance, currency, variant = TypeVariant.Amount, fit = true) }
            }
            val showCarry = summary.carriedOver != 0L
            val showLent = s.lent > 0
            val showGot = s.gotBack > 0
            val showAdjusted = s.adjusted != 0L
            if (showCarry || showLent || showGot || showAdjusted) {
                Hairline()
                Column(Modifier.padding(top = 0.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val muted = t.c.textMuted
                    if (showCarry) {
                        RichText(buildAnnotatedString {
                            append("Includes "); appendMoney(summary.carriedOver, currency); append(" carried over from $previousMonthName")
                        }, variant = TypeVariant.Small, color = muted)
                    }
                    if (showLent || showGot) {
                        RichText(buildAnnotatedString {
                            append("Loans this month: ")
                            if (showLent) { appendMoney(s.lent, currency); append(" lent") }
                            if (showLent && showGot) append(", ")
                            if (showGot) { appendMoney(s.gotBack, currency); append(" paid back") }
                        }, variant = TypeVariant.Small, color = muted)
                    }
                    if (showAdjusted) {
                        RichText(buildAnnotatedString {
                            append("Balance corrections this month: "); appendMoney(s.adjusted, currency, Money.Sign.ALWAYS)
                        }, variant = TypeVariant.Small, color = muted)
                    }
                }
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.StatColumn(label: String, dot: Color, content: @Composable () -> Unit) {
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        DotLabel(label, dot)
        content()
    }
}

/** Expenses | Income | Loans tabs, each with its own panel. */
@Composable
fun BreakdownCard(
    currency: String,
    range: DayRange,
    monthName: String,
    onPressCategory: ((Long) -> Unit)? = null,
    onOpenPerson: (Long) -> Unit = {},
    onOpenLoans: () -> Unit = {},
) {
    var tab by rememberSaveable { mutableStateOf(CategoryType.EXPENSE) }
    SurfaceCard(Modifier.padding(start = 18.dp, end = 18.dp, bottom = 18.dp)) {
        Column {
            Tabs(listOf(CategoryType.EXPENSE to "Expenses", CategoryType.INCOME to "Income", "LOANS" to "Loans"), tab) { tab = it }
            if (tab == "LOANS") {
                LoansPanel(currency, onOpenPerson, onOpenLoans)
            } else {
                CategoryBreakdown(
                    type = tab,
                    currency = currency,
                    range = range,
                    label = if (tab == CategoryType.EXPENSE) "Spent in $monthName" else "Income in $monthName",
                    emptyText = if (tab == CategoryType.EXPENSE) "No expenses in $monthName." else "No income in $monthName.",
                    onPressCategory = onPressCategory,
                )
            }
        }
    }
}

@Composable
fun Tabs(tabs: List<Pair<String, String>>, value: String, onChange: (String) -> Unit) {
    val t = LocalTheme.current
    Column {
        Row {
            tabs.forEach { (key, label) ->
                val active = key == value
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Tab) { onChange(key) }
                        .padding(top = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    BasicText(
                        label,
                        style = t.type(TypeVariant.Label).copy(
                            color = if (active) t.c.text else t.c.textMuted,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        ),
                    )
                    Box(Modifier.fillMaxWidth().height(3.dp).clip(RoundedCornerShape(2.dp)).background(if (active) t.c.primary else Color.Transparent))
                }
            }
        }
        Hairline()
    }
}

/** The donut shows the 5 biggest categories; the rest share one grey slice. */
private const val MAX_SLICES = 5

/** Donut of the biggest categories, then every category with its share and total. */
@Composable
fun CategoryBreakdown(
    type: String,
    currency: String,
    range: DayRange,
    label: String,
    emptyText: String,
    onPressCategory: ((Long) -> Unit)? = null,
) {
    val t = LocalTheme.current
    val app = appOf()
    val rows = rememberQuery(type, currency, range) { app.queries.totalsByCategory(type, currency, range) }
    val total = rows.sumOf { it.total }
    val top = rows.take(MAX_SLICES).map { DonutSlice(it.categoryId, it.total, parseHex(it.color)) }
    val rest = rows.drop(MAX_SLICES).sumOf { it.total }
    val slices = if (rest > 0) top + DonutSlice("other", rest, t.c.textFaint) else top
    val spoken = "$label: ${Money.format(total, currency)}. " +
        rows.joinToString(", ") { "${it.name} ${Money.percentOf(it.total, total)} percent" }

    Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
            Donut(
                slices,
                description = spoken,
                // The grey "other" slice is several categories, so only real ones open.
                onPressSlice = onPressCategory?.let { open -> { key: Any -> if (key is Long) open(key) } },
            ) {
                AppText(label, variant = TypeVariant.Small, color = t.c.textMuted, align = TextAlign.Center)
                MoneyText(total, currency, variant = TypeVariant.AmountXL, fit = true, align = TextAlign.Center)
            }
        }
        if (rows.isEmpty()) {
            AppText(emptyText, Modifier.fillMaxWidth(), color = t.c.textMuted, align = TextAlign.Center)
        } else {
            rows.forEach { r ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .then(if (onPressCategory != null) Modifier.clickable(role = Role.Button) { onPressCategory(r.categoryId) } else Modifier),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CategoryIcon(r.icon, r.isEmoji, r.color, 44.dp)
                    Column(Modifier.weight(1f)) {
                        AppText(r.name, variant = TypeVariant.Label, maxLines = 1)
                        AppText("${Money.percentOf(r.total, total)}%", variant = TypeVariant.Small, color = t.c.textMuted)
                    }
                    MoneyText(r.total, currency, variant = TypeVariant.Label, bold = true)
                    if (onPressCategory != null) Icon("chevron-right", 20.dp, t.c.textFaint)
                }
            }
        }
    }
}

/** Who owes you and whom you owe; a row opens that person, the button opens Lend & Borrow. */
@Composable
private fun LoansPanel(currency: String, onOpenPerson: (Long) -> Unit, onOpenLoans: () -> Unit) {
    val t = LocalTheme.current
    val app = appOf()
    val rows = rememberQuery(currency) { app.queries.loanBalances(currency) }
    val get = rows.filter { it.balance > 0 }.sumOf { it.balance }
    val give = rows.filter { it.balance < 0 }.sumOf { -it.balance }
    Column(Modifier.padding(top = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                AppText("You'll get", variant = TypeVariant.Small, color = t.c.textMuted)
                MoneyText(get, currency, variant = TypeVariant.Amount, color = t.c.income, fit = true)
            }
            Column(Modifier.weight(1f)) {
                AppText("You'll give", variant = TypeVariant.Small, color = t.c.textMuted)
                MoneyText(give, currency, variant = TypeVariant.Amount, color = t.c.expense, fit = true)
            }
        }
        if (rows.isEmpty()) {
            AppText("No open loans.", color = t.c.textMuted)
        } else {
            rows.forEach { r ->
                val owesYou = r.balance > 0
                val color = if (owesYou) t.c.income else t.c.expense
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { onOpenPerson(r.personId) }
                        .clearAndSetSemantics {
                            contentDescription = "${r.name}, ${if (owesYou) "owes you" else "you owe"} ${Money.format(Math.abs(r.balance), currency)}"
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(color), contentAlignment = Alignment.Center) {
                        AppText(r.name.trim().take(1).uppercase().ifEmpty { "?" }, variant = TypeVariant.Heading, color = Color.White)
                    }
                    Column(Modifier.weight(1f)) {
                        AppText(r.name, variant = TypeVariant.Label, maxLines = 1)
                        AppText(if (owesYou) "Owes you" else "You owe", variant = TypeVariant.Small, color = t.c.textMuted)
                    }
                    MoneyText(Math.abs(r.balance), currency, variant = TypeVariant.Label, color = color, bold = true)
                    Icon("chevron-right", 20.dp, t.c.textFaint)
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(48.dp)
                .clip(RoundedCornerShape(Radius.pill))
                .border(1.5.dp, t.c.border, RoundedCornerShape(Radius.pill))
                .clickable(role = Role.Button, onClick = onOpenLoans),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppText(if (rows.isEmpty()) "Lend & Borrow" else "See everyone", variant = TypeVariant.Label, bold = true)
            Icon("chevron-right", 20.dp, t.c.text)
        }
    }
}

/** Today's spending and income, and how the spending compares with the week before. */
@Composable
fun TodayCard(currency: String, day: Int) {
    val t = LocalTheme.current
    val app = appOf()
    val s = rememberQuery(currency, day) { app.queries.dayStats(currency, day) }
    val diff = s.expense - s.weekAverage
    val muted = t.c.textMuted
    SurfaceCard(Modifier.padding(18.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppText("Today", Modifier.weight(1f), TypeVariant.Heading)
                AppText(
                    Dates.formatDay(day, day) + if (s.count > 0) " · ${s.count} ${if (s.count == 1) "entry" else "entries"}" else "",
                    variant = TypeVariant.Small,
                    color = muted,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatColumn("Spent", t.c.expense) { MoneyText(s.expense, currency, variant = TypeVariant.Amount, fit = true) }
                StatColumn("Earned", t.c.income) { MoneyText(s.income, currency, variant = TypeVariant.Amount, fit = true) }
            }
            Hairline()
            RichText(buildAnnotatedString {
                when {
                    s.weekAverage == 0L -> append(if (s.count == 0) "Nothing added yet today." else "No spending in the 7 days before today.")
                    s.expense == 0L -> {
                        append("Nothing spent yet. Your 7-day average is "); appendMoney(s.weekAverage, currency); append("/day")
                    }
                    diff == 0L -> append("Right on your 7-day average.")
                    else -> {
                        appendMoney(Math.abs(diff), currency, color = if (diff > 0) t.c.expense else t.c.income, bold = true)
                        append(if (diff > 0) " more" else " less")
                        append(" than your 7-day average of "); appendMoney(s.weekAverage, currency); append("/day")
                    }
                }
            }, variant = TypeVariant.Small, color = muted)
        }
    }
}

/** "Where your money is": each account's balance at the end of the month. Hidden while there is only Cash. */
@Composable
fun AccountsCard(currency: String, range: DayRange, onOpen: (Long) -> Unit = {}, onMove: () -> Unit = {}) {
    val t = LocalTheme.current
    val app = appOf()
    val accounts = rememberQuery(currency, range.end) { app.queries.accountBalances(currency, range.end) }
    if (accounts.size < 2) return
    SurfaceCard(Modifier.padding(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 14.dp)) {
        Column {
            Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppText("Where your money is", Modifier.weight(1f).semantics { heading() }, TypeVariant.Heading)
                MoneyText(accounts.sumOf { it.balance }, currency, variant = TypeVariant.Label, color = t.c.textMuted)
            }
            accounts.forEach { a ->
                Hairline()
                Row(
                    Modifier
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button) { onOpen(a.id) }
                        .clearAndSetSemantics {
                            contentDescription = "${a.name}${if (a.archived) ", archived" else ""}, ${Money.format(a.balance, currency)}"
                        },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    TintBadge(a.icon, a.color, 36.dp, 20.dp)
                    Column(Modifier.weight(1f)) {
                        AppText(a.name, variant = TypeVariant.Label, maxLines = 1)
                        if (a.archived) AppText("Archived", variant = TypeVariant.Small, color = t.c.textMuted)
                    }
                    MoneyText(a.balance, currency, variant = TypeVariant.Label, bold = true, color = if (a.balance < 0) t.c.expense else t.c.text)
                    Icon("chevron-right", 20.dp, t.c.textFaint)
                }
            }
            if (accounts.count { !it.archived } > 1) {
                Row(
                    Modifier
                        .padding(top = 6.dp)
                        .fillMaxWidth()
                        .height(44.dp)
                        .clip(RoundedCornerShape(Radius.pill))
                        .border(1.dp, t.c.border, RoundedCornerShape(Radius.pill))
                        .clickable(role = Role.Button, onClick = onMove),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon("swap-vertical", 18.dp, t.c.text)
                    AppText("Move money", variant = TypeVariant.Label)
                }
            }
        }
    }
}

/**
 * Once, on Home: "Where do you keep money?" Gone after setup, after "Not
 * now", or as soon as a second account exists.
 */
@Composable
fun AccountsSetupCard(onSetup: () -> Unit) {
    val t = LocalTheme.current
    val app = appOf()
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val several = rememberQuery { app.queries.hasSeveralAccounts() }
    if (settings.accountsSetupDismissed || several) return
    SurfaceCard(Modifier.padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(44.dp).clip(RoundedCornerShape(Radius.tile)).background(t.c.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) { Icon("cash-multiple", 24.dp, t.c.primary) }
                Column(Modifier.weight(1f)) {
                    AppText("Keep money in bKash or a bank too?", variant = TypeVariant.Label, bold = true)
                    AppText("Add your accounts to see how much is in each. Takes a minute.", variant = TypeVariant.Small, color = t.c.textMuted)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(Radius.pill)).background(t.c.bg)
                        .clickable(role = Role.Button) { app.settings.update { it.copy(accountsSetupDismissed = true) } },
                    contentAlignment = Alignment.Center,
                ) { AppText("Not now", variant = TypeVariant.Label) }
                Box(
                    Modifier.weight(1f).height(46.dp).clip(RoundedCornerShape(Radius.pill)).background(t.c.ink)
                        .clickable(role = Role.Button, onClick = onSetup),
                    contentAlignment = Alignment.Center,
                ) { AppText("Set up accounts", variant = TypeVariant.Label, color = t.c.onInk, bold = true) }
            }
        }
    }
}

private val FEATURES = listOf(
    Triple("lightning-bolt", "Add in seconds", "Type the amount, tap a category, done."),
    Triple("chart-donut", "See where it goes", "Monthly totals, categories and charts."),
    Triple("account-cash-outline", "Lend & borrow", "Know who owes you, and whom you owe."),
    Triple("shield-lock-outline", "Yours alone", "Stays on this phone. Works offline."),
)

/** First launch: nothing recorded yet. */
@Composable
fun WelcomeCard(onRestore: () -> Unit) {
    val t = LocalTheme.current
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(app.daybook.R.drawable.logo),
                contentDescription = null,
                modifier = Modifier.size(88.dp),
            )
            RichText(
                buildAnnotatedString {
                    append("Welcome to Day")
                    pushStyle(androidx.compose.ui.text.SpanStyle(color = t.c.primary)); append("Book"); pop()
                },
                Modifier.semantics { heading() },
                TypeVariant.Title,
            )
            AppText("Your money, day by day.", color = t.c.textMuted, align = TextAlign.Center)
        }
        SurfaceCard(Modifier.padding(vertical = 8.dp, horizontal = 16.dp)) {
            Column {
                FEATURES.forEach { (icon, title, detail) ->
                    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(44.dp).clip(RoundedCornerShape(Radius.tile)).background(t.c.primary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) { Icon(icon, 22.dp, t.c.primary) }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            BasicText(title, style = t.type(TypeVariant.Label).copy(fontWeight = FontWeight.Bold))
                            AppText(detail, variant = TypeVariant.Small, color = t.c.textMuted)
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BasicText(
                "Start with Income or Expenses below",
                style = t.type(TypeVariant.Label).copy(fontWeight = FontWeight.Bold, textAlign = TextAlign.Center),
            )
            Icon("arrow-down", 22.dp, t.c.primary)
        }
        Box(
            Modifier
                .align(Alignment.CenterHorizontally)
                .heightIn(min = 44.dp)
                .clickable(role = Role.Button, onClick = onRestore)
                .padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                "New phone? Restore a DayBook backup",
                style = t.type(TypeVariant.Small).copy(color = t.c.textMuted, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline),
            )
        }
    }
}

/** The two big buttons, always within thumb reach. */
@Composable
fun BottomActions(onIncome: () -> Unit, onExpense: () -> Unit, modifier: Modifier = Modifier) {
    val t = LocalTheme.current
    Row(
        modifier
            .fillMaxWidth()
            .background(t.c.bg)
            .padding(start = 20.dp, end = 20.dp, top = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ActionButton("Income", "plus", "Add income", t.c.ink, t.c.onInk, onIncome)
        ActionButton("Expenses", "minus", "Add expense", t.c.primary, t.c.onPrimary, onExpense)
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.ActionButton(
    label: String, icon: String, spoken: String, bg: Color, fg: Color, onClick: () -> Unit,
) {
    Row(
        Modifier
            .weight(1f)
            .height(60.dp)
            .clip(RoundedCornerShape(Radius.pill))
            .background(bg)
            .clickable(role = Role.Button, onClickLabel = spoken, onClick = onClick),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, 22.dp, fg)
        AppText(label, variant = TypeVariant.Heading, color = fg)
    }
}

@Composable
internal fun appOf(): DayBookApp = androidx.compose.ui.platform.LocalContext.current.applicationContext as DayBookApp
