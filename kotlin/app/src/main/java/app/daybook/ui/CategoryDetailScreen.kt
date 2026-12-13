package app.daybook.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.daybook.DayBookApp
import app.daybook.data.CategoryEntryRow
import app.daybook.data.CategoryType
import app.daybook.lib.Dates
import app.daybook.lib.Money
import app.daybook.lib.Period
import app.daybook.lib.Periods
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.Space
import app.daybook.ui.theme.TypeVariant
import app.daybook.ui.theme.parseHex

private data class CategoryDayGroup(val day: Int, val total: Long, val items: List<CategoryEntryRow>)

/** One category's entries for a period, with its total, trend and bars. Port of src/app/category/[id].tsx. */
@Composable
fun CategoryDetailScreen(
    app: DayBookApp,
    categoryId: Long,
    initialCurrency: String?,
    initialPeriod: Period,
    onBack: () -> Unit,
    onEditCategory: (Long) -> Unit,
) {
    val t = LocalTheme.current
    val settings by app.settings.values.collectAsStateWithLifecycle()
    val changeTick by app.db.changes.collectAsStateWithLifecycle()

    var period by remember(categoryId) { mutableStateOf(initialPeriod) }
    val currencies = remember(changeTick, settings.mainCurrency) {
        app.queries.currenciesInUse(settings.mainCurrency)
    }
    var pickedCurrency by remember(categoryId) { mutableStateOf(initialCurrency) }
    val currency = if (pickedCurrency != null && pickedCurrency in currencies) pickedCurrency!! else settings.mainCurrency

    val category = remember(changeTick, categoryId) { app.queries.getCategory(categoryId) }
    if (category == null) {
        Column(
            Modifier.fillMaxSize().background(t.c.bg).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(Space.lg, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            AppText("This category no longer exists", variant = TypeVariant.Heading)
            PillButton("Go back", "arrow-left", onClick = onBack)
        }
        return
    }

    val rows = remember(changeTick, categoryId, currency, period.range) {
        app.queries.categoryEntries(categoryId, currency, period.range)
    }
    val dayGroups = remember(rows) {
        val out = mutableListOf<CategoryDayGroup>()
        var curDay = Int.MIN_VALUE
        var sum = 0L
        var bucket = mutableListOf<CategoryEntryRow>()
        for (r in rows) {
            if (r.epochDay != curDay) {
                if (bucket.isNotEmpty()) out += CategoryDayGroup(curDay, sum, bucket)
                curDay = r.epochDay
                sum = 0L
                bucket = mutableListOf()
            }
            bucket += r
            sum += r.amount
        }
        if (bucket.isNotEmpty()) out += CategoryDayGroup(curDay, sum, bucket)
        out
    }

    val isExpense = category.type == CategoryType.EXPENSE

    Column(
        Modifier
            .fillMaxSize()
            .background(t.c.bg)
            .statusBarsPadding()
            .navigationBarsPadding(),
    ) {
        // Header
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = Space.md, bottom = Space.sm),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Space.md),
        ) {
            IconButton("arrow-left", "Back", onBack)
            CategoryIcon(category.icon, category.isEmoji, category.color, size = 40.dp)
            Column(Modifier.weight(1f)) {
                AppText(category.name, Modifier.semantics { heading() }, TypeVariant.Heading, maxLines = 1)
                val sub = (if (isExpense) "Expense" else "Income") + (if (category.archivedAt != null) " · archived" else "")
                AppText(sub, variant = TypeVariant.Small, color = t.c.textMuted)
            }
            IconButton("pencil-outline", "Edit ${category.name}", onClick = { onEditCategory(category.id) })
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

            TrendCard(
                app = app,
                type = category.type,
                currency = currency,
                period = period,
                categoryId = category.id,
                color = parseHex(category.color),
                title = "${if (isExpense) "Spent" else "Received"} · ${Periods.periodTitle(period)}",
            )

            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                if (dayGroups.isEmpty()) {
                    AppText(
                        text = "No ${category.name} entries in this period.",
                        modifier = Modifier.fillMaxWidth(),
                        color = t.c.textMuted,
                        align = TextAlign.Center,
                    )
                } else {
                    for (g in dayGroups) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(Radius.card))
                                .background(t.c.surface)
                                .padding(horizontal = 18.dp, vertical = Space.md),
                        ) {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = Space.sm)
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = "${Dates.relativeDayLabel(g.day)}, ${Money.format(g.total, currency)}"
                                    },
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                BasicText(
                                    Dates.relativeDayLabel(g.day),
                                    style = t.type(TypeVariant.Label).copy(fontWeight = FontWeight.Bold),
                                )
                                MoneyText(g.total, currency, variant = TypeVariant.Label, color = t.c.textMuted)
                            }
                            for (e in g.items) {
                                Box(Modifier.fillMaxWidth().height(1.dp).background(t.c.border))
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(Space.md),
                                ) {
                                    AppText(
                                        text = e.note ?: "No note",
                                        modifier = Modifier.weight(1f),
                                        color = if (e.note != null) t.c.text else t.c.textMuted,
                                        maxLines = 2,
                                    )
                                    MoneyText(e.amount, currency, variant = TypeVariant.Label, bold = true)
                                }
                            }
                        }
                    }
                }
                if (rows.size == 500) {
                    AppText(
                        text = "Showing the latest 500 entries. Pick a shorter period to see the rest.",
                        modifier = Modifier.fillMaxWidth(),
                        variant = TypeVariant.Small,
                        color = t.c.textMuted,
                        align = TextAlign.Center,
                    )
                }
            }
        }
    }
}
