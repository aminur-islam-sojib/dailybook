package app.daybook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.DayBookApp
import app.daybook.data.CategoryType
import app.daybook.lib.Dates
import app.daybook.lib.Period
import app.daybook.lib.PeriodKind
import app.daybook.lib.Periods
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.Space
import app.daybook.ui.theme.TypeVariant
import kotlin.math.abs

private val STATS_TYPE_TABS = listOf(
    TabItem(CategoryType.EXPENSE, "Expenses"),
    TabItem(CategoryType.INCOME, "Income"),
)

/** Port of src/app/stats.tsx. */
@Composable
fun StatsScreen(
    app: DayBookApp,
    onBack: () -> Unit,
    onOpenCategoryDetail: (categoryId: Long, currency: String, period: Period) -> Unit,
) {
    val t = LocalTheme.current
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val changeTick by app.db.changes.collectAsStateWithLifecycle()

    var period by remember { mutableStateOf(Periods.periodAround(PeriodKind.MONTH, Dates.today())) }
    var type by remember { mutableStateOf(CategoryType.EXPENSE) }

    val currencies = remember(changeTick, settings.mainCurrency) {
        app.queries.currenciesInUse(settings.mainCurrency)
    }
    var pickedCurrency by remember { mutableStateOf<String?>(null) }
    val currency = if (pickedCurrency != null && pickedCurrency in currencies) pickedCurrency!! else settings.mainCurrency

    val incomeTotal = remember(changeTick, currency, period.range) {
        app.queries.typeTotal(CategoryType.INCOME, currency, period.range).total
    }
    val expenseTotal = remember(changeTick, currency, period.range) {
        app.queries.typeTotal(CategoryType.EXPENSE, currency, period.range).total
    }
    val cats = remember(changeTick, type, currency, period.range) {
        app.queries.totalsByCategory(type, currency, period.range)
    }

    val left = incomeTotal - expenseTotal
    val title = Periods.periodTitle(period)

    Column(
        Modifier
            .fillMaxSize()
            .background(t.c.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = Space.md, bottom = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            IconButton("arrow-left", "Back", onBack)
            AppText("Statistics", Modifier.semantics { heading() }, TypeVariant.Heading)
        }

        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = Space.xs, bottom = Space.xxl),
            verticalArrangement = Arrangement.spacedBy(Space.lg),
        ) {
            PeriodPicker(period = period, onChange = { period = it })

            if (currencies.size > 1) {
                CurrencyChipsRow(currencies = currencies, selected = currency, onSelect = { pickedCurrency = it })
            }

            // Summary strip
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .clip(RoundedCornerShape(Radius.card))
                    .background(t.c.surface)
                    .padding(vertical = 14.dp, horizontal = Space.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StripFigure("Income", incomeTotal, currency, t.c.income, Modifier.weight(1f))
                Box(Modifier.width(1.dp).fillMaxHeight().background(t.c.border))
                StripFigure("Expenses", expenseTotal, currency, t.c.expense, Modifier.weight(1f))
                Box(Modifier.width(1.dp).fillMaxHeight().background(t.c.border))
                StripFigure(if (left < 0) "Overspent" else "Left over", abs(left), currency, t.c.text, Modifier.weight(1f))
            }

            Tabs(tabs = STATS_TYPE_TABS, value = type, onChange = { type = it })

            TrendCard(
                app = app,
                type = type,
                currency = currency,
                period = period,
                color = if (type == CategoryType.EXPENSE) t.c.expense else t.c.income,
                title = if (type == CategoryType.EXPENSE) "Spent · $title" else "Income · $title",
            )

            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.card))
                    .background(t.c.surface)
                    .padding(18.dp),
            ) {
                BasicText("By category", style = t.type(TypeVariant.Label).copy(fontWeight = FontWeight.Bold))
                CategoryBreakdownPanel(
                    rows = cats,
                    currency = currency,
                    label = if (type == CategoryType.EXPENSE) "Spent" else "Income",
                    emptyText = if (type == CategoryType.EXPENSE) "No expenses in this period." else "No income in this period.",
                    onPressCategory = { catId -> onOpenCategoryDetail(catId, currency, period) },
                )
            }
        }
    }
}

@Composable
private fun StripFigure(label: String, minor: Long, currency: String, color: Color, modifier: Modifier = Modifier) {
    val t = LocalTheme.current
    Column(
        modifier.padding(horizontal = Space.xs),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        AppText(label, variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 1)
        MoneyText(minor, currency, variant = TypeVariant.Label, color = color, fit = true, bold = true)
    }
}
