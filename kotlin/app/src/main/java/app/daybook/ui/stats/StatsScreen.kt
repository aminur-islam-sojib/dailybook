package app.daybook.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.daybook.data.CategoryType
import app.daybook.lib.Dates
import app.daybook.lib.Period
import app.daybook.lib.PeriodKind
import app.daybook.lib.Periods
import app.daybook.ui.CurrencyChips
import app.daybook.ui.ScreenHeader
import app.daybook.ui.home.CategoryBreakdown
import app.daybook.ui.home.Tabs
import app.daybook.ui.home.appOf
import app.daybook.ui.rememberCurrencyChoice
import app.daybook.ui.rememberQuery
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant

/** The period a screen shows, kept across rotation as kind + start + end. */
@Composable
internal fun rememberPeriod(args: Map<String, String>): Pair<Period, (Period) -> Unit> {
    var kind by rememberSaveable { mutableStateOf<String?>(null) }
    var start by rememberSaveable { mutableStateOf(0) }
    var end by rememberSaveable { mutableStateOf(0) }
    val period = if (kind != null) Periods.fromArgs(mapOf("kind" to kind!!, "start" to "$start", "end" to "$end"), Periods.around(PeriodKind.MONTH, Dates.today()))
    else Periods.fromArgs(args, Periods.around(PeriodKind.MONTH, Dates.today()))
    return period to { p: Period -> kind = p.kind.key; start = p.range.start; end = p.range.end }
}

/** Statistics: totals, trend and categories for a week, month, year or any range. */
@Composable
fun StatsScreen(args: Map<String, String>, onBack: () -> Unit, onOpenCategory: (Long, String, Period) -> Unit) {
    val t = LocalTheme.current
    val app = appOf()
    val (period, setPeriod) = rememberPeriod(args)
    var type by rememberSaveable { mutableStateOf(CategoryType.EXPENSE) }
    val choice = rememberCurrencyChoice(args["currency"])
    val currency = choice.currency
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    // Same sums as Home's summary card (entries only; loans have their own screen).
    val totals = rememberQuery(currency, period.range) {
        app.queries.typeTotal(CategoryType.INCOME, currency, period.range).total to app.queries.typeTotal(CategoryType.EXPENSE, currency, period.range).total
    }
    val (income, expense) = totals
    val left = income - expense
    val title = Periods.title(period)

    Column(Modifier.fillMaxSize().background(t.c.bg)) {
        ScreenHeader("Statistics", onBack)
        Column(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottom + 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            PeriodPicker(period, setPeriod)
            CurrencyChips(choice.currencies, currency, choice.set)

            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.card))
                    .background(t.c.surface)
                    .height(IntrinsicSize.Min)
                    .padding(vertical = 14.dp, horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Figure("Income", income, currency, t.c.income, Modifier.weight(1f))
                Box(Modifier.width(0.5.dp).fillMaxHeight().background(t.c.border))
                Figure("Expenses", expense, currency, t.c.expense, Modifier.weight(1f))
                Box(Modifier.width(0.5.dp).fillMaxHeight().background(t.c.border))
                Figure(if (left < 0) "Overspent" else "Left over", kotlin.math.abs(left), currency, t.c.text, Modifier.weight(1f))
            }

            Tabs(listOf(CategoryType.EXPENSE to "Expenses", CategoryType.INCOME to "Income"), type) { type = it }

            TrendCard(
                type, currency, period,
                color = if (type == CategoryType.EXPENSE) t.c.expense else t.c.income,
                title = if (type == CategoryType.EXPENSE) "Spent · $title" else "Income · $title",
            )

            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.card)).background(t.c.surface).padding(18.dp)) {
                BasicText("By category", style = t.type(TypeVariant.Label).copy(color = t.c.text, fontWeight = FontWeight.Bold))
                CategoryBreakdown(
                    type = type,
                    currency = currency,
                    range = period.range,
                    label = if (type == CategoryType.EXPENSE) "Spent" else "Income",
                    emptyText = if (type == CategoryType.EXPENSE) "No expenses in this period." else "No income in this period.",
                    onPressCategory = { id -> onOpenCategory(id, currency, period) },
                )
            }
        }
    }
}

