package app.daybook.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.daybook.data.CategoryEntry
import app.daybook.data.CategoryType
import app.daybook.lib.Dates
import app.daybook.lib.Money
import app.daybook.lib.Periods
import app.daybook.ui.AppText
import app.daybook.ui.CategoryIcon
import app.daybook.ui.CurrencyChips
import app.daybook.ui.IconButton
import app.daybook.ui.MoneyText
import app.daybook.ui.categories.NotFound
import app.daybook.ui.home.appOf
import app.daybook.ui.rememberCurrencyChoice
import app.daybook.ui.rememberQuery
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant
import app.daybook.ui.theme.parseHex

private data class DayGroup(val day: Int, val total: Long, val items: List<CategoryEntry>)

/** One category's entries for a period, with its total, trend and bars. */
@Composable
fun CategoryDetailScreen(id: Long, args: Map<String, String>, onBack: () -> Unit, onEdit: (Long) -> Unit) {
    val t = LocalTheme.current
    val app = appOf()
    val (period, setPeriod) = rememberPeriod(args)
    val choice = rememberCurrencyChoice(args["currency"])
    val currency = choice.currency
    val category = rememberQuery(id) { app.queries.getCategory(id) }
    val rows = rememberQuery(id, currency, period.range) { app.queries.categoryEntries(id, currency, period.range) }
    val days = remember(rows) {
        val out = mutableListOf<DayGroup>()
        for (r in rows) {
            val last = out.lastOrNull()
            if (last == null || last.day != r.epochDay) out += DayGroup(r.epochDay, r.amount, listOf(r))
            else out[out.size - 1] = last.copy(total = last.total + r.amount, items = last.items + r)
        }
        out
    }
    if (category == null) {
        NotFound(onBack)
        return
    }
    val isExpense = category.type == CategoryType.EXPENSE
    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Column(Modifier.fillMaxSize().background(t.c.bg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = top + 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IconButton("arrow-left", "Back", onBack)
            CategoryIcon(category.icon, category.isEmoji, category.color, 40.dp)
            Column(Modifier.weight(1f)) {
                AppText(category.name, Modifier.semantics { heading() }, TypeVariant.Heading, maxLines = 1)
                AppText(
                    (if (isExpense) "Expense" else "Income") + if (category.archivedAt != null) " · archived" else "",
                    variant = TypeVariant.Small,
                    color = t.c.textMuted,
                )
            }
            IconButton("pencil-outline", "Edit ${category.name}", { onEdit(category.id) })
        }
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
            TrendCard(
                category.type, currency, period, category.id,
                color = parseHex(category.color),
                title = "${if (isExpense) "Spent" else "Received"} · ${Periods.title(period)}",
            )
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (days.isEmpty()) {
                    AppText("No ${category.name} entries in this period.", Modifier.fillMaxWidth(), color = t.c.textMuted, align = TextAlign.Center)
                } else {
                    days.forEach { g ->
                        key(g.day) {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(Radius.card))
                                    .background(t.c.surface)
                                    .padding(horizontal = 18.dp, vertical = 12.dp),
                            ) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 8.dp)
                                        .semantics(mergeDescendants = true) {
                                            contentDescription = "${Dates.relativeDayLabel(g.day)}, ${Money.format(g.total, currency)}"
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    BasicText(
                                        Dates.relativeDayLabel(g.day),
                                        Modifier.weight(1f),
                                        style = t.type(TypeVariant.Label).copy(color = t.c.text, fontWeight = FontWeight.Bold),
                                    )
                                    MoneyText(g.total, currency, variant = TypeVariant.Label, color = t.c.textMuted)
                                }
                                g.items.forEach { e ->
                                    Box(Modifier.fillMaxWidth().height(0.5.dp).background(t.c.border))
                                    Row(
                                        Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        AppText(e.note ?: "No note", Modifier.weight(1f), color = if (e.note != null) t.c.text else t.c.textMuted, maxLines = 2)
                                        MoneyText(e.amount, currency, variant = TypeVariant.Label, bold = true)
                                    }
                                }
                            }
                        }
                    }
                }
                if (rows.size == 500) {
                    AppText(
                        "Showing the latest 500 entries. Pick a shorter period to see the rest.",
                        Modifier.fillMaxWidth(), TypeVariant.Small, t.c.textMuted, align = TextAlign.Center,
                    )
                }
            }
        }
    }
}

