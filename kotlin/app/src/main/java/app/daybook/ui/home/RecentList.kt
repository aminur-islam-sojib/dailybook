package app.daybook.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.unit.dp
import app.daybook.data.CategoryType
import app.daybook.data.RECENT_DAYS
import app.daybook.data.RecentEntry
import app.daybook.data.RecentTransfer
import app.daybook.lib.DayRange
import app.daybook.lib.Dates
import app.daybook.lib.Money
import app.daybook.ui.AppText
import app.daybook.ui.CategoryIcon
import app.daybook.ui.Icon
import app.daybook.ui.MoneyText
import app.daybook.ui.RichText
import app.daybook.ui.Snackbar
import app.daybook.ui.SwipeToDelete
import app.daybook.ui.appendMoney
import app.daybook.ui.rememberQuery
import app.daybook.ui.theme.LocalTheme
import app.daybook.ui.theme.Radius
import app.daybook.ui.theme.TypeVariant

/** An entry or a transfer in the Recent list. */
sealed interface RecentItem {
    val epochDay: Int
    val at: Long

    data class EntryItem(val row: RecentEntry) : RecentItem {
        override val epochDay get() = row.epochDay
        override val at get() = row.at
    }

    data class TransferItem(val row: RecentTransfer) : RecentItem {
        override val epochDay get() = row.epochDay
        override val at get() = row.at
    }
}

data class RecentDay(val day: Int, val spent: Long, val items: List<RecentItem>)

/** Newest first; a transfer sorts above its fee (same moment). Groups by day. */
fun groupRecent(entries: List<RecentEntry>, transfers: List<RecentTransfer>): List<RecentDay> {
    val rank = { it: RecentItem -> if (it is RecentItem.TransferItem) -1 else 0 }
    val items = (entries.map { RecentItem.EntryItem(it) } + transfers.map { RecentItem.TransferItem(it) })
        .sortedWith(compareByDescending<RecentItem> { it.epochDay }.thenByDescending { it.at }.thenBy(rank))
    val groups = mutableListOf<RecentDay>()
    for (it in items) {
        val last = groups.lastOrNull()
        val spent = if (it is RecentItem.EntryItem && it.row.type == CategoryType.EXPENSE) it.row.amount else 0L
        if (last == null || last.day != it.epochDay) groups += RecentDay(it.epochDay, spent, listOf(it))
        else groups[groups.size - 1] = last.copy(spent = last.spent + spent, items = last.items + it)
    }
    return groups
}

/**
 * The last 7 days' entries, grouped by day, each day with what was spent and
 * the balance at its end. Tap to edit, swipe left to delete.
 * end: the last day shown (today, or the last day of a past month).
 */
@Composable
fun RecentList(currency: String, end: Int, today: Int, onEdit: (Long) -> Unit, onOpenTransfer: (Long) -> Unit = {}) {
    val t = LocalTheme.current
    val app = appOf()
    val days = rememberQuery(currency, end) {
        groupRecent(app.queries.recentEntries(currency, end), app.queries.recentTransfers(currency, end))
    }
    val showAccount = rememberQuery { app.queries.hasSeveralAccounts() }
    val balances = rememberQuery(currency, end) { app.queries.closingBalances(currency, DayRange(end - RECENT_DAYS + 1, end)) }
    if (days.isEmpty()) return

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            AppText("Recent", Modifier.weight(1f), TypeVariant.Heading)
            AppText("Last $RECENT_DAYS days", variant = TypeVariant.Small, color = t.c.textMuted)
        }
        days.forEach { g ->
            key(g.day) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.card))
                        .background(t.c.surface)
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Column {
                        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            AppText(Dates.relativeDayLabel(g.day, today), Modifier.weight(1f), TypeVariant.Label)
                            Column(horizontalAlignment = Alignment.End) {
                                RichText(buildAnnotatedString {
                                    append("Spent "); appendMoney(g.spent, currency, color = t.c.expense, bold = true)
                                }, variant = TypeVariant.Small, color = t.c.textMuted)
                                RichText(buildAnnotatedString {
                                    append("Balance "); appendMoney(balances[g.day] ?: 0L, currency, color = t.c.text, bold = true)
                                }, variant = TypeVariant.Small, color = t.c.textMuted)
                            }
                        }
                        Box(Modifier.fillMaxWidth().height(0.5.dp).background(t.c.border))
                    }
                    g.items.forEach { item ->
                        when (item) {
                            is RecentItem.EntryItem -> key("e${item.row.id}") {
                                EntryRow(item.row, currency, showAccount, onEdit)
                            }
                            is RecentItem.TransferItem -> key("t${item.row.id}") {
                                TransferRow(item.row, currency, onOpenTransfer)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EntryRow(r: RecentEntry, currency: String, showAccount: Boolean, onEdit: (Long) -> Unit) {
    val t = LocalTheme.current
    val app = appOf()
    val income = r.type == CategoryType.INCOME
    // "bKash · Lunch with a friend": where the money went, then the note.
    val detail = listOfNotNull(if (showAccount) r.accountName else null, r.note?.takeIf { it.isNotEmpty() }).joinToString(" · ")
    SwipeToDelete(onDelete = {
        app.entries.delete(r.id)?.let { removed -> Snackbar.show("Entry deleted", "Undo") { app.entries.restore(removed) } }
    }) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(t.c.surface)
                .clickable(role = Role.Button, onClickLabel = "Edit") { onEdit(r.id) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CategoryIcon(r.icon, r.isEmoji, r.color, 40.dp)
            Column(Modifier.weight(1f)) {
                AppText(r.categoryName, variant = TypeVariant.Label, maxLines = 1)
                if (detail.isNotEmpty()) AppText(detail, variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 1)
            }
            MoneyText(
                if (income) r.amount else -r.amount, currency,
                variant = TypeVariant.Label, sign = Money.Sign.ALWAYS, bold = true,
                color = if (income) t.c.income else t.c.text,
            )
        }
    }
}

/** "bKash → Cash": grey, no sign, because it doesn't change the total. Tapping it opens the transfer. */
@Composable
private fun TransferRow(r: RecentTransfer, currency: String, onOpen: (Long) -> Unit) {
    val t = LocalTheme.current
    val app = appOf()
    SwipeToDelete(onDelete = {
        app.transfers.delete(r.id)?.let { removed -> Snackbar.show("Transfer deleted", "Undo") { app.transfers.restore(removed) } }
    }) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(t.c.surface)
                .clickable(role = Role.Button, onClickLabel = "Edit") { onOpen(r.id) }
                .padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(40.dp).clip(RoundedCornerShape(Radius.tile)).background(t.c.surfaceSunken),
                contentAlignment = Alignment.Center,
            ) { Icon("swap-vertical", 22.dp, t.c.textMuted) }
            Column(Modifier.weight(1f)) {
                AppText("${r.fromName} → ${r.toName}", variant = TypeVariant.Label, maxLines = 1)
                AppText(if (r.note != null) "Transfer · ${r.note}" else "Transfer", variant = TypeVariant.Small, color = t.c.textMuted, maxLines = 1)
            }
            MoneyText(r.amount, currency, variant = TypeVariant.Label, color = t.c.textMuted, bold = true)
        }
    }
}
